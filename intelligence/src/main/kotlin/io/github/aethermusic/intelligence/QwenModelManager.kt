package io.github.aethermusic.intelligence

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

enum class ModelDownloadStatus {
    NOT_INSTALLED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
}

data class QwenModelState(
    val status: ModelDownloadStatus = ModelDownloadStatus.NOT_INSTALLED,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = QwenModelManager.EXPECTED_MODEL_BYTES,
    val bytesPerSecond: Long = 0L,
    val etaSeconds: Long? = null,
    val errorMessage: String? = null,
    val wifiOnly: Boolean = true,
) {
    val progress: Float
        get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

    val isInstalled: Boolean
        get() = status == ModelDownloadStatus.COMPLETED
}

/**
 * Resumable, app-private downloader for `Qwen2.5-0.5B-Instruct Q4_K_M GGUF`.
 * Supports progress, speed, ETA, HTTP Range pause/resume, cancel, Wi-Fi-only guard, and deletion.
 * Stores weights strictly under `context.filesDir/aether_ai/` with zero external servers or API keys.
 */
class QwenModelManager(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val dir: File = File(appContext.filesDir, MODEL_DIR_NAME).apply { mkdirs() }
    val modelFile: File get() = File(dir, MODEL_FILENAME)
    private val partialFile: File get() = File(dir, "$MODEL_FILENAME.part")

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var downloadJob: Job? = null

    private val _state = MutableStateFlow(computeInitialState())
    val state: StateFlow<QwenModelState> = _state.asStateFlow()

    private fun computeInitialState(): QwenModelState {
        return when {
            modelFile.exists() && modelFile.length() >= MIN_VALID_MODEL_BYTES -> QwenModelState(
                status = ModelDownloadStatus.COMPLETED,
                bytesDownloaded = modelFile.length(),
                totalBytes = modelFile.length(),
            )
            partialFile.exists() && partialFile.length() > 0L -> QwenModelState(
                status = ModelDownloadStatus.PAUSED,
                bytesDownloaded = partialFile.length(),
                totalBytes = EXPECTED_MODEL_BYTES,
            )
            else -> QwenModelState(status = ModelDownloadStatus.NOT_INSTALLED)
        }
    }

    fun setWifiOnly(enabled: Boolean) {
        _state.update { it.copy(wifiOnly = enabled) }
    }

    fun storageUsedBytes(): Long {
        var total = 0L
        if (modelFile.exists()) total += modelFile.length()
        if (partialFile.exists()) total += partialFile.length()
        return total
    }

    fun startOrResumeDownload() {
        if (downloadJob?.isActive == true) return
        if (modelFile.exists() && modelFile.length() >= MIN_VALID_MODEL_BYTES) {
            _state.update {
                it.copy(
                    status = ModelDownloadStatus.COMPLETED,
                    bytesDownloaded = modelFile.length(),
                    totalBytes = modelFile.length(),
                    bytesPerSecond = 0L,
                    etaSeconds = null,
                    errorMessage = null,
                )
            }
            return
        }
        if (_state.value.wifiOnly && !isOnUnmeteredWifi()) {
            _state.update {
                it.copy(
                    status = if (partialFile.exists() && partialFile.length() > 0L) ModelDownloadStatus.PAUSED else ModelDownloadStatus.FAILED,
                    errorMessage = "Connect to Wi-Fi or turn off Wi-Fi-only download",
                )
            }
            return
        }

        downloadJob = scope.launch {
            dir.mkdirs()
            val existing = if (partialFile.exists()) partialFile.length() else 0L
            _state.update {
                it.copy(
                    status = ModelDownloadStatus.DOWNLOADING,
                    bytesDownloaded = existing,
                    bytesPerSecond = 0L,
                    etaSeconds = null,
                    errorMessage = null,
                )
            }

            try {
                val reqBuilder = Request.Builder().url(MODEL_URL)
                if (existing > 0L) {
                    reqBuilder.header("Range", "bytes=$existing-")
                }
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 206) {
                        throw IllegalStateException("Download failed (HTTP ${resp.code})")
                    }
                    val body = resp.body ?: throw IllegalStateException("Empty download response")
                    val append = resp.code == 206 && existing > 0L
                    val contentLen = body.contentLength().takeIf { it > 0L }
                    val total = when {
                        append && contentLen != null -> existing + contentLen
                        !append && contentLen != null -> contentLen
                        else -> EXPECTED_MODEL_BYTES
                    }
                    var downloaded = if (append) existing else 0L
                    var lastReportMs = System.currentTimeMillis()
                    var bytesSinceReport = 0L

                    _state.update { it.copy(bytesDownloaded = downloaded, totalBytes = total) }

                    body.byteStream().use { input ->
                        FileOutputStream(partialFile, append).use { out ->
                            val buf = ByteArray(64 * 1024)
                            while (isActive) {
                                val read = input.read(buf)
                                if (read < 0) break
                                out.write(buf, 0, read)
                                downloaded += read
                                bytesSinceReport += read

                                val now = System.currentTimeMillis()
                                val dt = now - lastReportMs
                                if (dt >= 350L) {
                                    val bps = (bytesSinceReport * 1000L) / dt.coerceAtLeast(1L)
                                    val remaining = (total - downloaded).coerceAtLeast(0L)
                                    val eta = if (bps > 10_000L) remaining / bps else null
                                    _state.update {
                                        it.copy(
                                            status = ModelDownloadStatus.DOWNLOADING,
                                            bytesDownloaded = downloaded,
                                            totalBytes = total,
                                            bytesPerSecond = bps,
                                            etaSeconds = eta,
                                        )
                                    }
                                    lastReportMs = now
                                    bytesSinceReport = 0L
                                }
                            }
                            out.fd.sync()
                        }
                    }

                    if (!isActive) {
                        _state.update {
                            it.copy(
                                status = ModelDownloadStatus.PAUSED,
                                bytesDownloaded = downloaded,
                                totalBytes = total,
                                bytesPerSecond = 0L,
                                etaSeconds = null,
                            )
                        }
                        return@launch
                    }

                    if (partialFile.length() < MIN_VALID_MODEL_BYTES) {
                        throw IllegalStateException("Downloaded file is incomplete (${partialFile.length()} bytes)")
                    }
                    if (modelFile.exists()) modelFile.delete()
                    if (!partialFile.renameTo(modelFile)) {
                        partialFile.copyTo(modelFile, overwrite = true)
                        partialFile.delete()
                    }
                    _state.update {
                        it.copy(
                            status = ModelDownloadStatus.COMPLETED,
                            bytesDownloaded = modelFile.length(),
                            totalBytes = modelFile.length(),
                            bytesPerSecond = 0L,
                            etaSeconds = 0L,
                            errorMessage = null,
                        )
                    }
                }
            } catch (t: Throwable) {
                if (!isActive) {
                    _state.update {
                        it.copy(
                            status = ModelDownloadStatus.PAUSED,
                            bytesDownloaded = if (partialFile.exists()) partialFile.length() else 0L,
                            bytesPerSecond = 0L,
                            etaSeconds = null,
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            status = ModelDownloadStatus.FAILED,
                            bytesDownloaded = if (partialFile.exists()) partialFile.length() else 0L,
                            bytesPerSecond = 0L,
                            etaSeconds = null,
                            errorMessage = t.message ?: "Download interrupted",
                        )
                    }
                }
            }
        }
    }

    fun pauseDownload() {
        val job = downloadJob ?: return
        if (job.isActive) {
            job.cancel()
        }
        val curBytes = if (partialFile.exists()) partialFile.length() else 0L
        _state.update {
            it.copy(
                status = if (curBytes > 0L) ModelDownloadStatus.PAUSED else ModelDownloadStatus.NOT_INSTALLED,
                bytesDownloaded = curBytes,
                bytesPerSecond = 0L,
                etaSeconds = null,
            )
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        runCatching { partialFile.delete() }
        _state.update {
            it.copy(
                status = if (modelFile.exists() && modelFile.length() >= MIN_VALID_MODEL_BYTES) {
                    ModelDownloadStatus.COMPLETED
                } else {
                    ModelDownloadStatus.NOT_INSTALLED
                },
                bytesDownloaded = if (modelFile.exists()) modelFile.length() else 0L,
                bytesPerSecond = 0L,
                etaSeconds = null,
                errorMessage = null,
            )
        }
    }

    fun deleteModel(onBeforeDelete: () -> Unit = {}) {
        downloadJob?.cancel()
        downloadJob = null
        onBeforeDelete()
        runCatching { modelFile.delete() }
        runCatching { partialFile.delete() }
        _state.update {
            it.copy(
                status = ModelDownloadStatus.NOT_INSTALLED,
                bytesDownloaded = 0L,
                totalBytes = EXPECTED_MODEL_BYTES,
                bytesPerSecond = 0L,
                etaSeconds = null,
                errorMessage = null,
            )
        }
    }

    private fun isOnUnmeteredWifi(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    companion object {
        const val MODEL_NAME = "Qwen2.5-0.5B-Instruct (Q4_K_M)"
        const val MODEL_FILENAME = "qwen2.5-0.5b-instruct-q4_k_m.gguf"
        const val MODEL_DIR_NAME = "aether_ai"
        const val MODEL_URL =
            "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf"
        const val EXPECTED_MODEL_BYTES = 491_400_032L
        const val MIN_VALID_MODEL_BYTES = 200_000_000L
    }
}
