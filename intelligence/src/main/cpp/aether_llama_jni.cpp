#include <jni.h>
#include <android/log.h>
#include <algorithm>
#include <atomic>
#include <chrono>
#include <cstdio>
#include <cstring>
#include <mutex>
#include <sstream>
#include <string>
#include <vector>
#include "llama.h"

#define LOG_TAG "AetherLlama"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

std::once_flag g_backend_init_flag;
std::mutex g_last_error_mu;
std::string g_last_error;
std::atomic<bool> g_global_load_abort{false};

void set_last_error(const std::string & msg) {
    std::lock_guard<std::mutex> lock(g_last_error_mu);
    g_last_error = msg;
}

std::string get_last_error() {
    std::lock_guard<std::mutex> lock(g_last_error_mu);
    return g_last_error;
}

long long read_process_rss_bytes() {
    FILE * f = std::fopen("/proc/self/status", "r");
    if (f == nullptr) return 0LL;
    char line[256];
    long long rss_kb = 0LL;
    while (std::fgets(line, sizeof(line), f) != nullptr) {
        if (std::strncmp(line, "VmRSS:", 6) == 0) {
            std::sscanf(line + 6, "%lld", &rss_kb);
            break;
        }
    }
    std::fclose(f);
    return rss_kb > 0LL ? rss_kb * 1024LL : 0LL;
}

struct LlamaHandle {
    llama_model * model = nullptr;
    llama_context * ctx = nullptr;
    std::mutex mu;
    std::atomic<bool> abort_flag{false};
    long long load_rss_delta_bytes = 0LL;
    int32_t n_ctx = 512;
};

struct LoadProgressCtx {
    JNIEnv * env = nullptr;
    jobject callback = nullptr;
    jmethodID on_progress_method = nullptr;
    int last_reported_pct = -1;
};

bool load_progress_cb(float progress, void * user_data) {
    if (g_global_load_abort.load(std::memory_order_relaxed)) {
        return false;
    }
    auto * pctx = static_cast<LoadProgressCtx *>(user_data);
    if (pctx == nullptr || pctx->env == nullptr || pctx->callback == nullptr || pctx->on_progress_method == nullptr) {
        return true;
    }
    int pct = static_cast<int>(std::clamp(progress, 0.0f, 1.0f) * 100.0f);
    if (pct != pctx->last_reported_pct || pct == 0 || pct == 100) {
        pctx->last_reported_pct = pct;
        pctx->env->CallVoidMethod(pctx->callback, pctx->on_progress_method, std::clamp(progress, 0.0f, 1.0f));
        if (pctx->env->ExceptionCheck()) {
            pctx->env->ExceptionClear();
        }
    }
    return !g_global_load_abort.load(std::memory_order_relaxed);
}

bool abort_cb(void * data) {
    auto * handle = static_cast<LlamaHandle *>(data);
    return handle != nullptr && handle->abort_flag.load(std::memory_order_relaxed);
}

std::string token_to_string(const llama_vocab * vocab, llama_token token) {
    char buf[128];
    int n = llama_token_to_piece(vocab, token, buf, sizeof(buf), 0, false);
    if (n < 0) {
        std::vector<char> large(-n + 1);
        n = llama_token_to_piece(vocab, token, large.data(), static_cast<int32_t>(large.size()), 0, false);
        if (n > 0) return std::string(large.data(), n);
        return "";
    }
    return std::string(buf, n);
}

std::string sanitize_field(const std::string & s) {
    std::string out;
    out.reserve(s.size());
    for (char c : s) {
        if (c == '\t' || c == '\r' || c == '\n') {
            out.push_back(' ');
        } else {
            out.push_back(c);
        }
    }
    return out;
}

std::string format_result(
    const char * status,
    int prompt_tokens,
    int generated_tokens,
    long long prefill_ms,
    long long decode_ms,
    long long total_ms,
    double tokens_per_sec,
    const std::string & payload
) {
    std::ostringstream oss;
    oss << status << '\t'
        << prompt_tokens << '\t'
        << generated_tokens << '\t'
        << prefill_ms << '\t'
        << decode_ms << '\t'
        << total_ms << '\t'
        << tokens_per_sec << '\t'
        << sanitize_field(payload);
    return oss.str();
}

} // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_io_github_aethermusic_intelligence_LlamaBridge_nativeGetLastError(
    JNIEnv * env,
    jobject /* thiz */
) {
    return env->NewStringUTF(get_last_error().c_str());
}

extern "C" JNIEXPORT jlong JNICALL
Java_io_github_aethermusic_intelligence_LlamaBridge_nativeGetProcessRssBytes(
    JNIEnv * /* env */,
    jobject /* thiz */
) {
    return static_cast<jlong>(read_process_rss_bytes());
}

extern "C" JNIEXPORT jlong JNICALL
Java_io_github_aethermusic_intelligence_LlamaBridge_nativeGetModelRamDeltaBytes(
    JNIEnv * /* env */,
    jobject /* thiz */,
    jlong j_handle
) {
    if (j_handle == 0L) return 0L;
    auto * handle = reinterpret_cast<LlamaHandle *>(j_handle);
    return static_cast<jlong>(std::max(0LL, handle->load_rss_delta_bytes));
}

extern "C" JNIEXPORT void JNICALL
Java_io_github_aethermusic_intelligence_LlamaBridge_nativeCancelLoad(
    JNIEnv * /* env */,
    jobject /* thiz */
) {
    g_global_load_abort.store(true, std::memory_order_relaxed);
}

extern "C" JNIEXPORT jlong JNICALL
Java_io_github_aethermusic_intelligence_LlamaBridge_nativeLoadModel(
    JNIEnv * env,
    jobject /* thiz */,
    jstring j_path,
    jint n_ctx,
    jint n_threads,
    jobject j_progress_listener
) {
    set_last_error("");
    g_global_load_abort.store(false, std::memory_order_relaxed);

    std::call_once(g_backend_init_flag, []() {
        llama_backend_init();
    });

    if (j_path == nullptr) {
        set_last_error("Model file path was null");
        return 0L;
    }

    const char * c_path = env->GetStringUTFChars(j_path, nullptr);
    if (c_path == nullptr) {
        set_last_error("Unable to read model path string");
        return 0L;
    }
    std::string model_path(c_path);
    env->ReleaseStringUTFChars(j_path, c_path);

    long long rss_before = read_process_rss_bytes();

    LoadProgressCtx pctx;
    pctx.env = env;
    pctx.callback = j_progress_listener;
    if (j_progress_listener != nullptr) {
        jclass cls = env->GetObjectClass(j_progress_listener);
        if (cls != nullptr) {
            pctx.on_progress_method = env->GetMethodID(cls, "onProgress", "(F)V");
            if (env->ExceptionCheck()) {
                env->ExceptionClear();
                pctx.on_progress_method = nullptr;
            }
            env->DeleteLocalRef(cls);
        }
    }

    llama_model_params mparams = llama_model_default_params();
    mparams.load_mode = LLAMA_LOAD_MODE_MMAP;
    mparams.n_gpu_layers = 0;
    mparams.progress_callback = load_progress_cb;
    mparams.progress_callback_user_data = &pctx;

    llama_model * model = llama_model_load_from_file(model_path.c_str(), mparams);
    if (model == nullptr) {
        if (g_global_load_abort.load(std::memory_order_relaxed)) {
            set_last_error("Model loading cancelled");
        } else {
            set_last_error("Failed to load GGUF model from file (file may be incomplete, corrupted, or unsupported)");
        }
        LOGE("Failed to load GGUF model from %s", model_path.c_str());
        return 0L;
    }

    if (g_global_load_abort.load(std::memory_order_relaxed)) {
        llama_model_free(model);
        set_last_error("Model loading cancelled");
        return 0L;
    }

    int safe_ctx = std::max(256, std::min(static_cast<int>(n_ctx), 1024));
    int safe_threads = std::max(1, std::min(static_cast<int>(n_threads), 3));

    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = static_cast<uint32_t>(safe_ctx);
    cparams.n_batch = 128;
    cparams.n_threads = safe_threads;
    cparams.n_threads_batch = safe_threads;
    cparams.no_perf = true;

    llama_context * ctx = llama_init_from_model(model, cparams);
    if (ctx == nullptr) {
        set_last_error("Failed to initialize llama.cpp inference context (insufficient RAM?)");
        LOGE("Failed to create llama_context");
        llama_model_free(model);
        return 0L;
    }

    long long rss_after = read_process_rss_bytes();
    long long delta = std::max(0LL, rss_after - rss_before);

    auto * handle = new LlamaHandle();
    handle->model = model;
    handle->ctx = ctx;
    handle->load_rss_delta_bytes = delta;
    handle->n_ctx = static_cast<int32_t>(llama_n_ctx(ctx));
    llama_set_abort_callback(ctx, abort_cb, handle);

    if (pctx.on_progress_method != nullptr) {
        env->CallVoidMethod(pctx.callback, pctx.on_progress_method, 1.0f);
        if (env->ExceptionCheck()) env->ExceptionClear();
    }

    LOGI("Loaded Qwen model (%d ctx, %d threads, +%lld MB RSS)", handle->n_ctx, safe_threads, delta / (1024LL * 1024LL));
    return reinterpret_cast<jlong>(handle);
}

extern "C" JNIEXPORT jstring JNICALL
Java_io_github_aethermusic_intelligence_LlamaBridge_nativeGenerateWithStats(
    JNIEnv * env,
    jobject /* thiz */,
    jlong j_handle,
    jstring j_prompt,
    jint max_tokens,
    jfloat temperature
) {
    auto t_start = std::chrono::steady_clock::now();

    if (j_handle == 0L || j_prompt == nullptr) {
        const std::string res = format_result("ERROR", 0, 0, 0, 0, 0, 0.0, "Model handle or prompt is null");
        return env->NewStringUTF(res.c_str());
    }

    auto * handle = reinterpret_cast<LlamaHandle *>(j_handle);
    std::lock_guard<std::mutex> lock(handle->mu);
    if (handle->model == nullptr || handle->ctx == nullptr) {
        const std::string res = format_result("ERROR", 0, 0, 0, 0, 0, 0.0, "Model is not loaded");
        return env->NewStringUTF(res.c_str());
    }
    handle->abort_flag.store(false, std::memory_order_relaxed);

    const char * c_prompt = env->GetStringUTFChars(j_prompt, nullptr);
    if (c_prompt == nullptr) {
        const std::string res = format_result("ERROR", 0, 0, 0, 0, 0, 0.0, "Unable to read prompt string");
        return env->NewStringUTF(res.c_str());
    }
    std::string prompt(c_prompt);
    env->ReleaseStringUTFChars(j_prompt, c_prompt);

    const llama_vocab * vocab = llama_model_get_vocab(handle->model);
    if (vocab == nullptr) {
        const std::string res = format_result("ERROR", 0, 0, 0, 0, 0, 0.0, "Model vocabulary missing");
        return env->NewStringUTF(res.c_str());
    }

    // Reset KV cache cleanly for each independent ranking request
    llama_memory_t mem = llama_get_memory(handle->ctx);
    if (mem != nullptr) {
        llama_memory_clear(mem, true);
    }

    int32_t prompt_len = static_cast<int32_t>(prompt.size());
    int32_t n_est = -llama_tokenize(vocab, prompt.c_str(), prompt_len, nullptr, 0, true, true);
    if (n_est <= 0) n_est = prompt_len + 8;
    std::vector<llama_token> tokens(static_cast<size_t>(n_est));
    int32_t n_tokens = llama_tokenize(
        vocab, prompt.c_str(), prompt_len,
        tokens.data(), static_cast<int32_t>(tokens.size()),
        true, true
    );
    if (n_tokens <= 0) {
        set_last_error("Tokenization failed for prompt");
        LOGE("Tokenization failed for prompt");
        const std::string res = format_result("ERROR", 0, 0, 0, 0, 0, 0.0, "Tokenization failed for prompt");
        return env->NewStringUTF(res.c_str());
    }
    tokens.resize(static_cast<size_t>(n_tokens));

    const int32_t max_ctx = handle->n_ctx > 64 ? handle->n_ctx : 512;
    if (n_tokens >= max_ctx - 16) {
        tokens.resize(static_cast<size_t>(max_ctx - 16));
    }
    const int prompt_tokens_used = static_cast<int>(tokens.size());

    // Prefill prompt in chunks to keep peak scratch RAM small
    auto t_prefill_start = std::chrono::steady_clock::now();
    const int chunk = 128;
    for (size_t i = 0; i < tokens.size(); i += chunk) {
        if (handle->abort_flag.load(std::memory_order_relaxed)) {
            auto total_ms = std::chrono::duration_cast<std::chrono::milliseconds>(
                std::chrono::steady_clock::now() - t_start
            ).count();
            const std::string res = format_result("ABORTED", prompt_tokens_used, 0, 0, 0, total_ms, 0.0, "Generation stopped");
            return env->NewStringUTF(res.c_str());
        }
        int32_t cur = static_cast<int32_t>(std::min(static_cast<size_t>(chunk), tokens.size() - i));
        llama_batch batch = llama_batch_get_one(tokens.data() + i, cur);
        int32_t rc = llama_decode(handle->ctx, batch);
        if (rc != 0) {
            std::string err = "llama_decode prompt failed with rc=" + std::to_string(rc);
            set_last_error(err);
            LOGE("%s", err.c_str());
            auto total_ms = std::chrono::duration_cast<std::chrono::milliseconds>(
                std::chrono::steady_clock::now() - t_start
            ).count();
            const std::string res = format_result("ERROR", prompt_tokens_used, 0, 0, 0, total_ms, 0.0, err);
            return env->NewStringUTF(res.c_str());
        }
    }
    auto t_prefill_end = std::chrono::steady_clock::now();
    long long prefill_ms = std::chrono::duration_cast<std::chrono::milliseconds>(
        t_prefill_end - t_prefill_start
    ).count();

    llama_sampler_chain_params sparams = llama_sampler_chain_default_params();
    llama_sampler * smpl = llama_sampler_chain_init(sparams);
    if (temperature <= 0.05f) {
        llama_sampler_chain_add(smpl, llama_sampler_init_greedy());
    } else {
        llama_sampler_chain_add(smpl, llama_sampler_init_top_k(20));
        llama_sampler_chain_add(smpl, llama_sampler_init_temp(temperature));
        llama_sampler_chain_add(smpl, llama_sampler_init_dist(42));
    }

    std::string output;
    int generated_count = 0;
    int limit = std::max(8, std::min(static_cast<int>(max_tokens), 96));
    auto t_decode_start = std::chrono::steady_clock::now();
    bool decode_error = false;
    std::string decode_err_msg;

    for (int i = 0; i < limit; ++i) {
        if (handle->abort_flag.load(std::memory_order_relaxed)) break;
        llama_token tok = llama_sampler_sample(smpl, handle->ctx, -1);
        if (llama_vocab_is_eog(vocab, tok)) break;
        output += token_to_string(vocab, tok);
        generated_count++;

        // Stop early once a closing bracket finishes the ranked index list
        if (output.find(']') != std::string::npos) break;

        llama_batch next_batch = llama_batch_get_one(&tok, 1);
        int32_t rc = llama_decode(handle->ctx, next_batch);
        if (rc != 0) {
            decode_error = true;
            decode_err_msg = "llama_decode token failed with rc=" + std::to_string(rc);
            LOGE("%s", decode_err_msg.c_str());
            break;
        }
    }

    auto t_end = std::chrono::steady_clock::now();
    llama_sampler_free(smpl);

    long long decode_ms = std::chrono::duration_cast<std::chrono::milliseconds>(t_end - t_decode_start).count();
    long long total_ms = std::chrono::duration_cast<std::chrono::milliseconds>(t_end - t_start).count();
    double tok_per_sec = decode_ms > 0
        ? (static_cast<double>(generated_count) * 1000.0) / static_cast<double>(decode_ms)
        : (generated_count > 0 ? static_cast<double>(generated_count) * 1000.0 : 0.0);

    if (handle->abort_flag.load(std::memory_order_relaxed)) {
        const std::string res = format_result("ABORTED", prompt_tokens_used, generated_count, prefill_ms, decode_ms, total_ms, tok_per_sec, "Generation stopped");
        return env->NewStringUTF(res.c_str());
    }
    if (decode_error && output.empty()) {
        set_last_error(decode_err_msg);
        const std::string res = format_result("ERROR", prompt_tokens_used, generated_count, prefill_ms, decode_ms, total_ms, tok_per_sec, decode_err_msg);
        return env->NewStringUTF(res.c_str());
    }
    if (generated_count == 0 || output.empty()) {
        set_last_error("Model returned empty output");
        const std::string res = format_result("ERROR", prompt_tokens_used, 0, prefill_ms, decode_ms, total_ms, 0.0, "Model returned empty output");
        return env->NewStringUTF(res.c_str());
    }

    LOGI("Qwen generated %d tokens in %lldms (prefill=%lldms, decode=%lldms, %.2f tok/s): %s",
         generated_count, total_ms, prefill_ms, decode_ms, tok_per_sec, output.c_str());
    const std::string res = format_result("OK", prompt_tokens_used, generated_count, prefill_ms, decode_ms, total_ms, tok_per_sec, output);
    return env->NewStringUTF(res.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_io_github_aethermusic_intelligence_LlamaBridge_nativeStopGeneration(
    JNIEnv * /* env */,
    jobject /* thiz */,
    jlong j_handle
) {
    if (j_handle == 0L) return;
    auto * handle = reinterpret_cast<LlamaHandle *>(j_handle);
    handle->abort_flag.store(true, std::memory_order_relaxed);
}

extern "C" JNIEXPORT void JNICALL
Java_io_github_aethermusic_intelligence_LlamaBridge_nativeFreeModel(
    JNIEnv * /* env */,
    jobject /* thiz */,
    jlong j_handle
) {
    if (j_handle == 0L) return;
    auto * handle = reinterpret_cast<LlamaHandle *>(j_handle);
    handle->abort_flag.store(true, std::memory_order_relaxed);
    {
        std::lock_guard<std::mutex> lock(handle->mu);
        if (handle->ctx != nullptr) {
            llama_free(handle->ctx);
            handle->ctx = nullptr;
        }
        if (handle->model != nullptr) {
            llama_model_free(handle->model);
            handle->model = nullptr;
        }
    }
    delete handle;
    LOGI("Unloaded Qwen model and freed native memory");
}
