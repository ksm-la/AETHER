package io.github.aethermusic.player.downloader

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import io.github.aethermusic.player.AetherCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

enum class PrivateDownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED,
}

data class PrivateDownloadJobState(
    val key: String,
    val trackId: String,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val isVideo: Boolean,
    val qualityLabel: String,
    val formatLabel: String,
    val status: PrivateDownloadStatus,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long? = null,
    val filePath: String? = null,
    val errorMessage: String? = null,
) {
    val progress: Float
        get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class PrivateDownloadRequest(
    val trackId: String,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val streamUrl: String,
    val headers: Map<String, String> = emptyMap(),
    val isVideo: Boolean,
    val extension: String, // e.g. "m4a", "opus", "webm", "mp4"
    val formatLabel: String,
    val qualityLabel: String,
    val expectedTotalBytes: Long = 0L,
    val expiresAtMs: Long? = null,
)

/**
 * App-private offline download manager storing authorized media strictly inside
 * `context.filesDir/aether_offline/` (invisible to Gallery, Files, MediaStore, and other players).
 *
 * Features real HTTP Range pause/resume, live speed/ETA telemetry, Wi-Fi-only gating,
 * retry, cancel, individual/bulk deletion, and storage accounting.
 */
object PrivateOfflineDownloader {
    private const val DIR_NAME = "aether_offline"
    private const val BUFFER_BYTES = 32 * 1024

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val lastRequests = ConcurrentHashMap<String, PrivateDownloadRequest>()

    private val _states = MutableStateFlow<Map<String, PrivateDownloadJobState>>(emptyMap())
    val states: StateFlow<Map<String, PrivateDownloadJobState>> = _states.asStateFlow()

    @Volatile
    var wifiOnlyEnabled: Boolean = false

    fun privateDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        // Add .nomedia sentinel so media scanners never index this directory even on rooted devices
        val nomedia = File(dir, ".nomedia")
        if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        return dir
    }

    fun taskKey(trackId: String, isVideo: Boolean): String =
        "${trackId}_${if (isVideo) "VIDEO" else "AUDIO"}"

    fun isWifiConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun enqueue(
        context: Context,
        request: PrivateDownloadRequest,
        onCompleted: (file: File, sizeBytes: Long) -> Unit = { _, _ -> },
    ) {
        val appContext = context.applicationContext
        val key = taskKey(request.trackId, request.isVideo)
        lastRequests[key] = request

        if (wifiOnlyEnabled && !isWifiConnected(appContext)) {
            _states.update {
                it + (key to PrivateDownloadJobState(
                    key = key,
                    trackId = request.trackId,
                    title = request.title,
                    artist = request.artist,
                    artworkUrl = request.artworkUrl,
                    isVideo = request.isVideo,
                    qualityLabel = request.qualityLabel,
                    formatLabel = request.formatLabel,
                    status = PrivateDownloadStatus.PAUSED,
                    totalBytes = request.expectedTotalBytes,
                    errorMessage = "Waiting for Wi-Fi (Wi-Fi-only enabled)",
                ))
            }
            return
        }

        jobs[key]?.cancel()
        val job = scope.launch {
            runDownload(appContext, key, request, onCompleted)
        }
        jobs[key] = job
    }

    fun pause(key: String) {
        jobs.remove(key)?.cancel()
        _states.update { map ->
            val cur = map[key] ?: return@update map
            map + (key to cur.copy(
                status = PrivateDownloadStatus.PAUSED,
                speedBytesPerSec = 0L,
                etaSeconds = null,
            ))
        }
    }

    fun resume(
        context: Context,
        key: String,
        onCompleted: (file: File, sizeBytes: Long) -> Unit = { _, _ -> },
    ) {
        val req = lastRequests[key] ?: return
        enqueue(context, req, onCompleted)
    }

    fun retry(
        context: Context,
        key: String,
        onCompleted: (file: File, sizeBytes: Long) -> Unit = { _, _ -> },
    ) = resume(context, key, onCompleted)

    fun cancelAndDeletePartial(context: Context, key: String) {
        jobs.remove(key)?.cancel()
        val req = lastRequests.remove(key)
        if (req != null) {
            val part = partFile(context, key, req.extension)
            if (part.exists()) part.delete()
        }
        _states.update { it - key }
    }

    fun deleteFile(filePath: String?): Boolean {
        if (filePath.isNullOrBlank()) return false
        return runCatching {
            val f = File(filePath)
            if (f.exists()) f.delete() else true
        }.getOrDefault(false)
    }

    fun totalStorageBytes(context: Context): Long {
        val dir = privateDir(context)
        return dir.listFiles()?.filter { it.isFile && it.name != ".nomedia" }?.sumOf { it.length() } ?: 0L
    }

    fun clearAllPrivateFiles(context: Context): Long {
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        lastRequests.clear()
        _states.value = emptyMap()
        val dir = privateDir(context)
        var freed = 0L
        dir.listFiles()?.forEach { f ->
            if (f.isFile && f.name != ".nomedia") {
                freed += f.length()
                runCatching { f.delete() }
            }
        }
        return freed
    }

    private fun partFile(context: Context, key: String, ext: String): File =
        File(privateDir(context), "$key.$ext.part")

    private fun finalFile(context: Context, key: String, ext: String): File =
        File(privateDir(context), "$key.$ext")

    private suspend fun runDownload(
        context: Context,
        key: String,
        req: PrivateDownloadRequest,
        onCompleted: (File, Long) -> Unit,
    ) {
        val part = partFile(context, key, req.extension)
        val out = finalFile(context, key, req.extension)
        val existingBytes = if (part.exists()) part.length() else 0L

        _states.update {
            it + (key to PrivateDownloadJobState(
                key = key,
                trackId = req.trackId,
                title = req.title,
                artist = req.artist,
                artworkUrl = req.artworkUrl,
                isVideo = req.isVideo,
                qualityLabel = req.qualityLabel,
                formatLabel = req.formatLabel,
                status = PrivateDownloadStatus.DOWNLOADING,
                bytesDownloaded = existingBytes,
                totalBytes = req.expectedTotalBytes,
            ))
        }

        try {
            val client = AetherCache.okHttpClient
            val builder = Request.Builder().url(req.streamUrl)
            req.headers.forEach { (k, v) -> builder.header(k, v) }
            if (existingBytes > 0L) {
                builder.header("Range", "bytes=$existingBytes-")
            }

            client.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful && response.code != 206) {
                    throw IOException("HTTP ${response.code}: ${response.message}")
                }
                val body = response.body ?: throw IOException("Empty download response")
                val append = response.code == 206 && existingBytes > 0L
                val startBytes = if (append) existingBytes else 0L
                val total = parseTotalBytes(
                    contentRange = response.header("Content-Range"),
                    contentLength = body.contentLength(),
                    startBytes = startBytes,
                    fallback = req.expectedTotalBytes,
                )

                var downloaded = startBytes
                var lastTickMs = System.currentTimeMillis()
                var bytesSinceTick = 0L
                val buffer = ByteArray(BUFFER_BYTES)

                FileOutputStream(part, append).use { fos ->
                    body.byteStream().use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            fos.write(buffer, 0, read)
                            downloaded += read
                            bytesSinceTick += read

                            val now = System.currentTimeMillis()
                            val dt = now - lastTickMs
                            if (dt >= 250L) {
                                val speed = (bytesSinceTick * 1000L) / dt.coerceAtLeast(1L)
                                val remaining = (total - downloaded).coerceAtLeast(0L)
                                val eta = if (speed > 0L && total > 0L) remaining / speed else null
                                _states.update { map ->
                                    val cur = map[key] ?: return@update map
                                    map + (key to cur.copy(
                                        bytesDownloaded = downloaded,
                                        totalBytes = maxOf(total, downloaded),
                                        speedBytesPerSec = speed,
                                        etaSeconds = eta,
                                    ))
                                }
                                lastTickMs = now
                                bytesSinceTick = 0L
                            }
                        }
                    }
                }

                if (out.exists()) out.delete()
                if (!part.renameTo(out)) {
                    part.copyTo(out, overwrite = true)
                    part.delete()
                }
                val finalSize = out.length()
                _states.update { map ->
                    val cur = map[key] ?: return@update map
                    map + (key to cur.copy(
                        status = PrivateDownloadStatus.COMPLETED,
                        bytesDownloaded = finalSize,
                        totalBytes = finalSize,
                        speedBytesPerSec = 0L,
                        etaSeconds = 0L,
                        filePath = out.absolutePath,
                        errorMessage = null,
                    ))
                }
                onCompleted(out, finalSize)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            _states.update { map ->
                val cur = map[key] ?: return@update map
                map + (key to cur.copy(
                    status = PrivateDownloadStatus.FAILED,
                    speedBytesPerSec = 0L,
                    etaSeconds = null,
                    errorMessage = t.message ?: "Download failed",
                ))
            }
        } finally {
            jobs.remove(key)
        }
    }

    internal fun parseTotalBytes(
        contentRange: String?,
        contentLength: Long,
        startBytes: Long,
        fallback: Long,
    ): Long {
        if (!contentRange.isNullOrBlank()) {
            val totalStr = contentRange.substringAfter('/', "").trim()
            val parsed = totalStr.toLongOrNull()
            if (parsed != null && parsed > 0L) return parsed
        }
        return when {
            contentLength > 0L -> startBytes + contentLength
            fallback > 0L -> fallback
            else -> 0L
        }
    }
}
