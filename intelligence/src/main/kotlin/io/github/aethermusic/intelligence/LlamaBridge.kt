package io.github.aethermusic.intelligence

/**
 * Callback interface invoked from llama.cpp's native `progress_callback` during GGUF loading.
 * Kept by `consumer-rules.pro` for ProGuard/R8 safety.
 */
interface LoadProgressListener {
    fun onProgress(progress: Float)
}

/**
 * Parsed result returned from [LlamaBridge.nativeGenerateWithStats].
 */
data class NativeGenerationResult(
    val ok: Boolean,
    val aborted: Boolean,
    val promptTokens: Int,
    val generatedTokens: Int,
    val prefillTimeMs: Long,
    val decodeTimeMs: Long,
    val totalTimeMs: Long,
    val tokensPerSec: Float,
    val output: String,
    val errorMessage: String? = null,
) {
    companion object {
        fun parse(encoded: String): NativeGenerationResult {
            val parts = encoded.split('\t', limit = 8)
            if (parts.size < 8) {
                return NativeGenerationResult(
                    ok = false,
                    aborted = false,
                    promptTokens = 0,
                    generatedTokens = 0,
                    prefillTimeMs = 0L,
                    decodeTimeMs = 0L,
                    totalTimeMs = 0L,
                    tokensPerSec = 0f,
                    output = "",
                    errorMessage = encoded.ifBlank { "Malformed native generation response" },
                )
            }
            val status = parts[0]
            val promptTokens = parts[1].toIntOrNull() ?: 0
            val generatedTokens = parts[2].toIntOrNull() ?: 0
            val prefillMs = parts[3].toLongOrNull() ?: 0L
            val decodeMs = parts[4].toLongOrNull() ?: 0L
            val totalMs = parts[5].toLongOrNull() ?: 0L
            val tokPerSec = parts[6].toFloatOrNull() ?: 0f
            val payload = parts[7]
            return when (status) {
                "OK" -> NativeGenerationResult(
                    ok = true,
                    aborted = false,
                    promptTokens = promptTokens,
                    generatedTokens = generatedTokens,
                    prefillTimeMs = prefillMs,
                    decodeTimeMs = decodeMs,
                    totalTimeMs = totalMs,
                    tokensPerSec = tokPerSec,
                    output = payload,
                    errorMessage = null,
                )
                "ABORTED" -> NativeGenerationResult(
                    ok = false,
                    aborted = true,
                    promptTokens = promptTokens,
                    generatedTokens = generatedTokens,
                    prefillTimeMs = prefillMs,
                    decodeTimeMs = decodeMs,
                    totalTimeMs = totalMs,
                    tokensPerSec = tokPerSec,
                    output = "",
                    errorMessage = payload.ifBlank { "Generation aborted" },
                )
                else -> NativeGenerationResult(
                    ok = false,
                    aborted = false,
                    promptTokens = promptTokens,
                    generatedTokens = generatedTokens,
                    prefillTimeMs = prefillMs,
                    decodeTimeMs = decodeMs,
                    totalTimeMs = totalMs,
                    tokensPerSec = tokPerSec,
                    output = "",
                    errorMessage = payload.ifBlank { "Native inference error" },
                )
            }
        }
    }
}

/**
 * Thin JNI wrapper around libaether_llama.so (llama.cpp CPU inference engine).
 * Safely guards native library loading so devices without arm64-v8a report an explicit error.
 */
object LlamaBridge {
    val loadError: String?
    val isNativeAvailable: Boolean

    init {
        var err: String? = null
        val ok = try {
            System.loadLibrary("aether_llama")
            true
        } catch (t: UnsatisfiedLinkError) {
            err = t.message ?: "libaether_llama.so not available for this device ABI"
            false
        } catch (t: Throwable) {
            err = t.message ?: "Failed to load native inference library"
            false
        }
        isNativeAvailable = ok
        loadError = err
    }

    external fun nativeLoadModel(
        path: String,
        nCtx: Int,
        nThreads: Int,
        progressListener: LoadProgressListener?,
    ): Long

    external fun nativeCancelLoad()

    external fun nativeGetLastError(): String

    external fun nativeGetProcessRssBytes(): Long

    external fun nativeGetModelRamDeltaBytes(handle: Long): Long

    external fun nativeGenerateWithStats(
        handle: Long,
        prompt: String,
        maxTokens: Int,
        temperature: Float,
    ): String

    external fun nativeStopGeneration(handle: Long)

    external fun nativeFreeModel(handle: Long)
}
