package io.github.aethermusic.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import kotlin.math.min

/**
 * Wraps an HTTP [DataSource] and issues bounded `Range` sub-requests (default 1.5 MB each)
 * so progressive media CDNs do not throttle long-lived single-connection streams.
 * Automatically passes through non-HTTP URIs or responses that do not advertise total length.
 */
@OptIn(UnstableApi::class)
internal class ChunkedRangeDataSourceFactory(
    private val upstreamFactory: DataSource.Factory,
    private val chunkSizeBytes: Long = DEFAULT_CHUNK_BYTES,
) : DataSource.Factory {
    override fun createDataSource(): DataSource {
        return ChunkedRangeDataSource(upstreamFactory.createDataSource(), chunkSizeBytes)
    }

    companion object {
        const val DEFAULT_CHUNK_BYTES = 1_536L * 1024L // 1.5 MB chunks
    }
}

@OptIn(UnstableApi::class)
private class ChunkedRangeDataSource(
    private val upstream: DataSource,
    private val chunkSizeBytes: Long,
) : DataSource {

    private var baseSpec: DataSpec? = null
    private var currentPosition = 0L
    private var bytesRemaining = C.LENGTH_UNSET.toLong()
    private var chunkBytesRemaining = 0L
    private var totalKnown = false
    private var upstreamOpened = false

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        baseSpec = dataSpec
        currentPosition = dataSpec.position
        val scheme = dataSpec.uri.scheme
        // Skip chunking for non-HTTP, HLS playlists, or already-bounded short reads.
        val isHttp = scheme == "http" || scheme == "https"
        val isAlreadySmall = dataSpec.length != C.LENGTH_UNSET.toLong() && dataSpec.length <= chunkSizeBytes
        if (!isHttp || dataSpec.uri.toString().contains(".m3u8") || isAlreadySmall) {
            totalKnown = false
            upstreamOpened = true
            return upstream.open(dataSpec)
        }

        totalKnown = true
        bytesRemaining = dataSpec.length
        val firstLength = nextChunkLength()
        val chunkSpec = dataSpec.buildUpon()
            .setPosition(currentPosition)
            .setLength(firstLength)
            .build()
        val opened = upstream.open(chunkSpec)
        upstreamOpened = true
        chunkBytesRemaining = opened
        if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
            val contentRangeTotal = parseContentRangeTotal(upstream.responseHeaders)
            if (contentRangeTotal != null && contentRangeTotal >= currentPosition) {
                bytesRemaining = contentRangeTotal - currentPosition
            } else if (opened == C.LENGTH_UNSET.toLong()) {
                // If upstream neither supplies Content-Range total nor chunk length, fall back.
                totalKnown = false
            }
        }
        return if (bytesRemaining != C.LENGTH_UNSET.toLong()) bytesRemaining else C.LENGTH_UNSET.toLong()
    }

    private fun parseContentRangeTotal(headers: Map<String, List<String>>): Long? {
        val raw = headers.entries.firstOrNull {
            it.key.equals("Content-Range", ignoreCase = true)
        }?.value?.firstOrNull() ?: return null
        // Format: "bytes 0-1572863/12345678"
        val slashIdx = raw.lastIndexOf('/')
        if (slashIdx < 0 || slashIdx == raw.lastIndex) return null
        val totalPart = raw.substring(slashIdx + 1).trim()
        if (totalPart == "*") return null
        return totalPart.toLongOrNull()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (!totalKnown) {
            return upstream.read(buffer, offset, length)
        }
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        val read = upstream.read(buffer, offset, length)
        if (read != C.RESULT_END_OF_INPUT) {
            currentPosition += read
            if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
                bytesRemaining -= read
            }
            if (chunkBytesRemaining != C.LENGTH_UNSET.toLong()) {
                chunkBytesRemaining -= read
            }
            return read
        }

        // Current chunk ended. If we know we hit the requested end, stop.
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        // Open the next bounded chunk seamlessly.
        val spec = baseSpec ?: return C.RESULT_END_OF_INPUT
        val prevChunkWasShort = chunkBytesRemaining > 0L
        closeUpstream()
        if (prevChunkWasShort) {
            return C.RESULT_END_OF_INPUT
        }

        val nextLen = nextChunkLength()
        val nextSpec = spec.buildUpon()
            .setPosition(currentPosition)
            .setLength(nextLen)
            .build()
        val opened = try {
            upstream.open(nextSpec)
        } catch (_: Throwable) {
            return C.RESULT_END_OF_INPUT
        }
        upstreamOpened = true
        chunkBytesRemaining = opened
        if (opened == 0L) return C.RESULT_END_OF_INPUT

        val nextRead = upstream.read(buffer, offset, length)
        if (nextRead != C.RESULT_END_OF_INPUT) {
            currentPosition += nextRead
            if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
                bytesRemaining -= nextRead
            }
            if (chunkBytesRemaining != C.LENGTH_UNSET.toLong()) {
                chunkBytesRemaining -= nextRead
            }
        }
        return nextRead
    }

    private fun nextChunkLength(): Long {
        return if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            min(chunkSizeBytes, bytesRemaining)
        } else {
            chunkSizeBytes
        }
    }

    private fun closeUpstream() {
        if (upstreamOpened) {
            upstreamOpened = false
            runCatching { upstream.close() }
        }
    }

    override fun getUri(): Uri? = if (upstreamOpened) upstream.uri else baseSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        closeUpstream()
        baseSpec = null
    }
}
