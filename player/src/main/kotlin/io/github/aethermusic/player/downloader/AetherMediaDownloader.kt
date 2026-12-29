package io.github.aethermusic.player.downloader

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import io.github.aethermusic.player.AetherCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicReference

enum class DownloadMediaType(
    val label: String,
    val extension: String,
    val mimeType: String,
    val relativeFolder: String,
) {
    AUDIO(
        label = "Audio (M4A)",
        extension = "m4a",
        mimeType = "audio/mp4",
        relativeFolder = "Music/Aether",
    ),
    VIDEO(
        label = "Video (MP4)",
        extension = "mp4",
        mimeType = "video/mp4",
        relativeFolder = "Movies/Aether",
    ),
}

data class DownloadTaskState(
    val trackId: String,
    val title: String,
    val mediaType: DownloadMediaType,
    val progress: Float = 0f,
    val statusText: String = "Preparing...",
    val isRunning: Boolean = true,
    val error: String? = null,
)

data class DownloadSpec(
    val trackId: String,
    val title: String,
    val artist: String,
    val mediaType: DownloadMediaType,
    val audioUrl: String,
    val audioMimeType: String = "audio/mp4",
    val videoUrl: String? = null,
    val videoMimeType: String? = null,
    val isMuxedVideo: Boolean = false,
    val headers: Map<String, String> = emptyMap(),
    val qualityLabel: String? = null,
    val expectedAudioBytes: Long? = null,
    val expectedVideoBytes: Long? = null,
)

data class CompletedMediaDownload(
    val trackId: String,
    val mediaType: DownloadMediaType,
    val fileName: String,
    val relativePath: String,
    val contentUri: String,
    val sizeBytes: Long,
    val formatLabel: String,
)

/**
 * Native Android `MediaExtractor` + `MediaMuxer` + `MediaStore` downloader.
 * Zero FFmpeg dependency and zero extra runtime storage permissions on API 29+.
 *
 * Uses chunked HTTP `Range` downloads (2 MB segments) to avoid media CDN throttling
 * and resets on adaptive streams, and clamps MediaMuxer buffers/flags/PTS for broad
 * compatibility across Android 8–16 devices.
 */
object AetherMediaDownloader {

    private const val CHUNK_BYTES = 2L * 1024L * 1024L // 2 MB per range chunk
    private const val MIN_MUX_BUFFER_BYTES = 2 * 1024 * 1024 // 2 MB minimum for 1080p keyframes

    private val _tasks = MutableStateFlow<Map<String, DownloadTaskState>>(emptyMap())
    val tasks: StateFlow<Map<String, DownloadTaskState>> = _tasks.asStateFlow()

    fun sanitizeFileName(raw: String, maxLength: Int = 72): String {
        val cleaned = raw
            .replace(Regex("""[\\/:*?"<>|]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('.')
        return cleaned.ifBlank { "Aether_Media" }.take(maxLength).trim()
    }

    suspend fun download(
        context: Context,
        spec: DownloadSpec,
    ): CompletedMediaDownload = withContext(Dispatchers.IO) {
        val taskKey = "${spec.trackId}_${spec.mediaType.name}"
        updateTask(
            taskKey,
            DownloadTaskState(
                trackId = spec.trackId,
                title = spec.title,
                mediaType = spec.mediaType,
                progress = 0.02f,
                statusText = "Downloading ${spec.mediaType.label}...",
                isRunning = true,
            ),
        )

        val tempDir = File(context.cacheDir, "aether_dl_tmp").apply { mkdirs() }
        val token = "${spec.trackId}_${System.currentTimeMillis()}"
        val audioTemp = File(tempDir, "${token}_audio.tmp")
        val videoTemp = File(tempDir, "${token}_video.tmp")
        val muxedTemp = File(tempDir, "${token}_out.${spec.mediaType.extension}")

        try {
            if (spec.audioMimeType.equals("application/x-mpegURL", ignoreCase = true) ||
                spec.audioUrl.contains(".m3u8")
            ) {
                throw IOException("HLS playlist stream cannot be saved directly as MP4/M4A")
            }

            val baseName = sanitizeFileName("${spec.artist} - ${spec.title}".trim(' ', '-'))

            when {
                spec.mediaType == DownloadMediaType.AUDIO -> {
                    downloadRangeAware(
                        url = spec.audioUrl,
                        headers = spec.headers,
                        expectedLength = spec.expectedAudioBytes,
                        target = audioTemp,
                    ) { p ->
                        updateProgress(taskKey, p * 0.85f, "Downloading audio...")
                    }

                    val isWebm = spec.audioMimeType.contains("webm", ignoreCase = true)
                    val (finalExt, finalMime, finalLabel, sourceFile) = if (isWebm) {
                        Quad("webm", "audio/webm", "WEBM", audioTemp)
                    } else {
                        updateProgress(taskKey, 0.90f, "Finalizing M4A...")
                        val remuxed = runCatching {
                            remuxToMp4(
                                audioPath = audioTemp.absolutePath,
                                videoPath = null,
                                outputPath = muxedTemp.absolutePath,
                            )
                        }.isSuccess
                        Quad(
                            "m4a",
                            "audio/mp4",
                            "M4A",
                            if (remuxed && muxedTemp.length() > 0L) muxedTemp else audioTemp,
                        )
                    }

                    val fileName = "$baseName.$finalExt"
                    val published = publishToMediaStore(
                        context = context,
                        sourceFile = sourceFile,
                        fileName = fileName,
                        mimeType = finalMime,
                        mediaType = DownloadMediaType.AUDIO,
                        title = spec.title,
                        artist = spec.artist,
                    )
                    clearTask(taskKey)
                    CompletedMediaDownload(
                        trackId = spec.trackId,
                        mediaType = DownloadMediaType.AUDIO,
                        fileName = fileName,
                        relativePath = "${DownloadMediaType.AUDIO.relativeFolder}/",
                        contentUri = published.toString(),
                        sizeBytes = sourceFile.length(),
                        formatLabel = finalLabel,
                    )
                }

                spec.isMuxedVideo && !spec.videoUrl.isNullOrBlank() -> {
                    downloadRangeAware(
                        url = spec.videoUrl,
                        headers = spec.headers,
                        expectedLength = spec.expectedVideoBytes,
                        target = muxedTemp,
                    ) { p ->
                        updateProgress(taskKey, p * 0.92f, "Downloading video...")
                    }
                    val fileName = "$baseName.mp4"
                    updateProgress(taskKey, 0.95f, "Saving to Movies/Aether...")
                    val published = publishToMediaStore(
                        context = context,
                        sourceFile = muxedTemp,
                        fileName = fileName,
                        mimeType = "video/mp4",
                        mediaType = DownloadMediaType.VIDEO,
                        title = spec.title,
                        artist = spec.artist,
                    )
                    clearTask(taskKey)
                    CompletedMediaDownload(
                        trackId = spec.trackId,
                        mediaType = DownloadMediaType.VIDEO,
                        fileName = fileName,
                        relativePath = "${DownloadMediaType.VIDEO.relativeFolder}/",
                        contentUri = published.toString(),
                        sizeBytes = muxedTemp.length(),
                        formatLabel = spec.qualityLabel?.let { "MP4 • $it" } ?: "MP4",
                    )
                }

                !spec.videoUrl.isNullOrBlank() -> {
                    val videoProgress = AtomicReference(0f)
                    val audioProgress = AtomicReference(0f)
                    fun report() {
                        val combined = (videoProgress.get() * 0.72f + audioProgress.get() * 0.16f).coerceIn(0f, 0.88f)
                        updateProgress(taskKey, combined, "Downloading video & audio...")
                    }
                    coroutineScope {
                        val vJob = async {
                            downloadRangeAware(
                                url = spec.videoUrl,
                                headers = spec.headers,
                                expectedLength = spec.expectedVideoBytes,
                                target = videoTemp,
                            ) { p ->
                                videoProgress.set(p)
                                report()
                            }
                        }
                        val aJob = async {
                            downloadRangeAware(
                                url = spec.audioUrl,
                                headers = spec.headers,
                                expectedLength = spec.expectedAudioBytes,
                                target = audioTemp,
                            ) { p ->
                                audioProgress.set(p)
                                report()
                            }
                        }
                        vJob.await()
                        aJob.await()
                    }
                    updateProgress(taskKey, 0.90f, "Muxing MP4 with MediaMuxer...")
                    remuxToMp4(
                        audioPath = audioTemp.absolutePath,
                        videoPath = videoTemp.absolutePath,
                        outputPath = muxedTemp.absolutePath,
                    )
                    val fileName = "$baseName.mp4"
                    updateProgress(taskKey, 0.96f, "Saving to Movies/Aether...")
                    val published = publishToMediaStore(
                        context = context,
                        sourceFile = muxedTemp,
                        fileName = fileName,
                        mimeType = "video/mp4",
                        mediaType = DownloadMediaType.VIDEO,
                        title = spec.title,
                        artist = spec.artist,
                    )
                    clearTask(taskKey)
                    CompletedMediaDownload(
                        trackId = spec.trackId,
                        mediaType = DownloadMediaType.VIDEO,
                        fileName = fileName,
                        relativePath = "${DownloadMediaType.VIDEO.relativeFolder}/",
                        contentUri = published.toString(),
                        sizeBytes = muxedTemp.length(),
                        formatLabel = spec.qualityLabel?.let { "MP4 • $it" } ?: "MP4",
                    )
                }

                else -> throw IOException("No downloadable video stream URL available")
            }
        } catch (t: Throwable) {
            updateTask(
                taskKey,
                DownloadTaskState(
                    trackId = spec.trackId,
                    title = spec.title,
                    mediaType = spec.mediaType,
                    progress = 0f,
                    statusText = "Failed",
                    isRunning = false,
                    error = t.message ?: "Download failed",
                ),
            )
            throw t
        } finally {
            audioTemp.delete()
            videoTemp.delete()
            muxedTemp.delete()
        }
    }

    fun dismissTask(trackId: String, mediaType: DownloadMediaType) {
        clearTask("${trackId}_${mediaType.name}")
    }

    fun deleteDownloaded(context: Context, contentUri: String): Boolean {
        return runCatching {
            val uri = Uri.parse(contentUri)
            when (uri.scheme) {
                "content" -> context.contentResolver.delete(uri, null, null) > 0
                "file" -> uri.path?.let { File(it).delete() } ?: false
                else -> File(contentUri).delete()
            }
        }.getOrDefault(false)
    }

    /**
     * Downloads a media stream using 2 MB HTTP `Range` chunks to avoid CDN throttling/resets.
     * Falls back seamlessly to a single GET stream if the server does not return `206 Partial Content`.
     */
    private fun downloadRangeAware(
        url: String,
        headers: Map<String, String>,
        expectedLength: Long?,
        target: File,
        onProgress: (Float) -> Unit,
    ) {
        if (target.exists()) target.delete()
        var totalLength = expectedLength?.takeIf { it > 0L } ?: -1L
        var offset = 0L
        val buffer = ByteArray(64 * 1024)

        target.outputStream().use { output ->
            while (true) {
                val endByte = if (totalLength > 0L) {
                    minOf(offset + CHUNK_BYTES - 1L, totalLength - 1L)
                } else {
                    offset + CHUNK_BYTES - 1L
                }

                val requestBuilder = Request.Builder()
                    .url(url)
                    .header("Range", "bytes=$offset-$endByte")
                headers.forEach { (k, v) -> requestBuilder.header(k, v) }

                var chunkOk = false
                var lastErr: Throwable? = null
                for (attempt in 0 until 2) {
                    try {
                        AetherCache.okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                            when (response.code) {
                                200 -> {
                                    // Server returned full content in one shot (no partial range support).
                                    val body = response.body ?: throw IOException("Empty download response")
                                    val len = body.contentLength()
                                    var copied = 0L
                                    var lastReport = 0L
                                    body.byteStream().use { input ->
                                        var read = input.read(buffer)
                                        while (read >= 0) {
                                            output.write(buffer, 0, read)
                                            copied += read
                                            if (len > 0L && (copied - lastReport >= 128 * 1024L || copied == len)) {
                                                lastReport = copied
                                                onProgress((copied.toFloat() / len.toFloat()).coerceIn(0f, 1f))
                                            }
                                            read = input.read(buffer)
                                        }
                                    }
                                    onProgress(1f)
                                    return
                                }

                                206 -> {
                                    if (totalLength <= 0L) {
                                        val contentRange = response.header("Content-Range")
                                        totalLength = contentRange?.substringAfter('/')?.toLongOrNull() ?: -1L
                                    }
                                    val body = response.body ?: throw IOException("Empty chunk response")
                                    var received = 0L
                                    body.byteStream().use { input ->
                                        var read = input.read(buffer)
                                        while (read >= 0) {
                                            output.write(buffer, 0, read)
                                            received += read
                                            read = input.read(buffer)
                                        }
                                    }
                                    offset += received
                                    if (totalLength > 0L) {
                                        onProgress((offset.toFloat() / totalLength.toFloat()).coerceIn(0f, 1f))
                                    }
                                    chunkOk = true
                                    if (received == 0L || (totalLength > 0L && offset >= totalLength)) {
                                        onProgress(1f)
                                        return
                                    }
                                }

                                416 -> {
                                    // Satisfied entire file.
                                    onProgress(1f)
                                    return
                                }

                                else -> throw IOException("HTTP ${response.code} while downloading media")
                            }
                        }
                        if (chunkOk) break
                    } catch (t: Throwable) {
                        lastErr = t
                        if (t.message?.contains("HTTP 403") == true || t.message?.contains("HTTP 404") == true) {
                            throw t
                        }
                    }
                }
                if (!chunkOk) {
                    throw (lastErr ?: IOException("Chunked download interrupted at byte $offset"))
                }
            }
        }
    }

    /**
     * Remuxes adaptive MP4/M4A tracks into a single MPEG-4 container using Android's native
     * [MediaExtractor] and [MediaMuxer] without re-encoding or external native libraries.
     */
    private fun remuxToMp4(
        audioPath: String?,
        videoPath: String?,
        outputPath: String,
    ) {
        val outFile = File(outputPath)
        if (outFile.exists()) outFile.delete()

        val muxer = MediaMuxer(outputPath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val extractors = mutableListOf<Triple<MediaExtractor, Int, Int>>() // extractor, muxTrackIdx, maxInputSize
        var started = false

        try {
            if (!videoPath.isNullOrBlank()) {
                val videoExtractor = MediaExtractor().apply { setDataSource(videoPath) }
                val videoTrackIdx = findTrackIndex(videoExtractor, "video/")
                if (videoTrackIdx >= 0) {
                    videoExtractor.selectTrack(videoTrackIdx)
                    val format: MediaFormat = videoExtractor.getTrackFormat(videoTrackIdx)
                    val maxSize = format.getOptionalInt(MediaFormat.KEY_MAX_INPUT_SIZE, MIN_MUX_BUFFER_BYTES)
                    val muxTrackIdx = muxer.addTrack(format)
                    extractors += Triple(videoExtractor, muxTrackIdx, maxSize)
                } else {
                    videoExtractor.release()
                }
            }

            if (!audioPath.isNullOrBlank()) {
                val audioExtractor = MediaExtractor().apply { setDataSource(audioPath) }
                val audioTrackIdx = findTrackIndex(audioExtractor, "audio/")
                if (audioTrackIdx >= 0) {
                    audioExtractor.selectTrack(audioTrackIdx)
                    val format: MediaFormat = audioExtractor.getTrackFormat(audioTrackIdx)
                    val maxSize = format.getOptionalInt(MediaFormat.KEY_MAX_INPUT_SIZE, MIN_MUX_BUFFER_BYTES)
                    val muxTrackIdx = muxer.addTrack(format)
                    extractors += Triple(audioExtractor, muxTrackIdx, maxSize)
                } else {
                    audioExtractor.release()
                }
            }

            if (extractors.isEmpty()) {
                throw IOException("No compatible media tracks found for muxing")
            }

            muxer.start()
            started = true

            val bufferCapacity = maxOf(MIN_MUX_BUFFER_BYTES, extractors.maxOf { it.third })
            var buffer = ByteBuffer.allocateDirect(bufferCapacity)
            val bufferInfo = MediaCodec.BufferInfo()

            for ((extractor, muxTrackIdx, _) in extractors) {
                var lastPtsUs = -1L
                while (true) {
                    buffer.clear()
                    val sampleSize = try {
                        extractor.readSampleData(buffer, 0)
                    } catch (_: IllegalArgumentException) {
                        buffer = ByteBuffer.allocateDirect(buffer.capacity() * 2)
                        extractor.readSampleData(buffer, 0)
                    }
                    if (sampleSize < 0) break

                    val rawPts = extractor.sampleTime.coerceAtLeast(0L)
                    val safePts = if (lastPtsUs >= 0L && rawPts <= lastPtsUs) lastPtsUs + 1L else rawPts
                    lastPtsUs = safePts

                    val isKeyFrame = (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                    bufferInfo.offset = 0
                    bufferInfo.size = sampleSize
                    bufferInfo.presentationTimeUs = safePts
                    bufferInfo.flags = if (isKeyFrame) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0

                    muxer.writeSampleData(muxTrackIdx, buffer, bufferInfo)
                    extractor.advance()
                }
            }
        } finally {
            extractors.forEach { (ex, _, _) -> runCatching { ex.release() } }
            if (started) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }

        if (!outFile.exists() || outFile.length() == 0L) {
            throw IOException("Muxed output file is empty")
        }
    }

    private fun MediaFormat.getOptionalInt(key: String, defaultValue: Int): Int {
        return if (containsKey(key)) runCatching { getInteger(key) }.getOrDefault(defaultValue) else defaultValue
    }

    private fun findTrackIndex(extractor: MediaExtractor, mimePrefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith(mimePrefix)) return i
        }
        return -1
    }

    private fun publishToMediaStore(
        context: Context,
        sourceFile: File,
        fileName: String,
        mimeType: String,
        mediaType: DownloadMediaType,
        title: String,
        artist: String,
    ): Uri {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val collection = when (mediaType) {
                DownloadMediaType.AUDIO -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                DownloadMediaType.VIDEO -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${mediaType.relativeFolder}/")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
                if (mediaType == DownloadMediaType.AUDIO) {
                    put(MediaStore.Audio.Media.TITLE, title)
                    put(MediaStore.Audio.Media.ARTIST, artist)
                    put(MediaStore.Audio.Media.IS_MUSIC, 1)
                } else {
                    put(MediaStore.Video.Media.TITLE, title)
                }
            }
            val itemUri = resolver.insert(collection, values)
                ?: throw IOException("Unable to create MediaStore entry for $fileName")
            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    sourceFile.inputStream().use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                } ?: throw IOException("Unable to open MediaStore output stream")

                val doneValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(itemUri, doneValues, null, null)
                return itemUri
            } catch (t: Throwable) {
                resolver.delete(itemUri, null, null)
                throw t
            }
        } else {
            // API 26-28 fallback: app-specific external media directory (zero storage permissions needed).
            val dirType = if (mediaType == DownloadMediaType.AUDIO) {
                Environment.DIRECTORY_MUSIC
            } else {
                Environment.DIRECTORY_MOVIES
            }
            val baseDir = context.getExternalFilesDir(dirType) ?: context.filesDir
            val folder = File(baseDir, "Aether").apply { mkdirs() }
            val dest = File(folder, fileName)
            sourceFile.copyTo(dest, overwrite = true)
            return Uri.fromFile(dest)
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    private fun updateTask(key: String, state: DownloadTaskState) {
        _tasks.update { it + (key to state) }
    }

    private fun updateProgress(key: String, progress: Float, statusText: String) {
        _tasks.update { map ->
            val current = map[key] ?: return@update map
            map + (key to current.copy(progress = progress.coerceIn(0f, 1f), statusText = statusText))
        }
    }

    private fun clearTask(key: String) {
        _tasks.update { it - key }
    }
}
