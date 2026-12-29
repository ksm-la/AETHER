package io.github.aethermusic.innertube.parser

import io.github.aethermusic.innertube.model.AudioFormat
import io.github.aethermusic.innertube.model.AudioQuality
import io.github.aethermusic.innertube.model.StreamResult
import io.github.aethermusic.innertube.model.VideoFormat
import io.github.aethermusic.innertube.model.VideoQuality
import io.github.aethermusic.innertube.parser.JsonNav.arr
import io.github.aethermusic.innertube.parser.JsonNav.double
import io.github.aethermusic.innertube.parser.JsonNav.int
import io.github.aethermusic.innertube.parser.JsonNav.long
import io.github.aethermusic.innertube.parser.JsonNav.obj
import io.github.aethermusic.innertube.parser.JsonNav.path
import io.github.aethermusic.innertube.parser.JsonNav.str
import kotlinx.serialization.json.JsonObject

class StreamExtractionException(message: String) : RuntimeException(message)

object PlayerParser {
    private val codecsRegex = Regex("""codecs="([^"]+)"""")

    fun parsePlayer(
        root: JsonObject,
        quality: AudioQuality = AudioQuality.HIGH,
        requestHeaders: Map<String, String> = emptyMap(),
        clientName: String = "",
    ): StreamResult {
        val playabilityStatus = root.path("playabilityStatus", "status").str()
        if (playabilityStatus != null && playabilityStatus != "OK") {
            val reason = root.path("playabilityStatus", "reason").str() ?: playabilityStatus
            throw StreamExtractionException("Track is not playable: $reason")
        }

        val details = root["videoDetails"].obj()
        val trackId = details?.get("videoId").str()
            ?: throw StreamExtractionException("Missing track identifier in player response")
        val title = details?.get("title").str().orEmpty()
        val artist = details?.get("author").str().orEmpty()
        val durationMs = details?.get("lengthSeconds").long()?.times(1000L)
        val artwork = ThumbnailHelper.pickBestUrl(details.path("thumbnail", "thumbnails").arr())

        val streamingData = root["streamingData"].obj()
            ?: throw StreamExtractionException("Missing streaming data for track $trackId")

        val expiresIn = streamingData["expiresInSeconds"].long() ?: 14_400L
        val hlsUrl = streamingData["hlsManifestUrl"].str()?.takeIf { it.startsWith("http") }

        val adaptive = streamingData["adaptiveFormats"].arr().orEmpty()
        val combined = streamingData["formats"].arr().orEmpty()

        val audioFormats = (adaptive + combined).mapNotNull { entry ->
            val obj = entry.obj() ?: return@mapNotNull null
            if (!obj["drmFamilies"].arr().isNullOrEmpty()) return@mapNotNull null
            val mimeRaw = obj["mimeType"].str() ?: return@mapNotNull null
            if (!mimeRaw.startsWith("audio/")) return@mapNotNull null
            val directUrl = obj["url"].str()?.takeIf { it.startsWith("http") }
                ?: return@mapNotNull null
            val itag = obj["itag"].int() ?: return@mapNotNull null
            val bitrate = obj["averageBitrate"].int() ?: obj["bitrate"].int() ?: 0

            val audioTrackObj = obj["audioTrack"].obj()
            val trackLangId = audioTrackObj?.get("id").str()?.trim()?.ifBlank { null }
            val rawDisplayName = audioTrackObj?.get("displayName").str()?.trim()?.ifBlank { null }
            val isDefault = audioTrackObj?.get("audioIsDefault").bool() == true
            val isAutoDubbed = audioTrackObj?.get("isAutoDubbed").bool() == true ||
                rawDisplayName?.contains("auto-dub", ignoreCase = true) == true
            val langCode = trackLangId?.substringBefore('.')?.ifBlank { null }

            AudioFormat(
                itag = itag,
                url = directUrl,
                mimeType = mimeRaw.substringBefore(';').trim(),
                bitrate = bitrate,
                contentLength = obj["contentLength"].long(),
                loudnessDb = obj["loudnessDb"].double(),
                sampleRate = obj["audioSampleRate"].int(),
                codecs = extractCodecs(mimeRaw),
                audioTrackId = trackLangId,
                audioTrackDisplayName = rawDisplayName,
                languageCode = langCode,
                isDefaultTrack = isDefault,
                isAutoDubbed = isAutoDubbed,
            )
        }

        val availableAudioTracks = extractAudioTrackOptions(audioFormats)

        val videoFormats = adaptive.mapNotNull { entry ->
            parseVideoFormat(entry.obj(), isMuxed = false)
        }.sortedWith(
            compareByDescending<VideoFormat> { it.height }
                .thenByDescending { if (it.isAvcMp4) 1 else 0 }
                .thenByDescending { it.fps }
                .thenByDescending { it.bitrate },
        )

        val muxedFormats = combined.mapNotNull { entry ->
            parseVideoFormat(entry.obj(), isMuxed = true)
        }.sortedWith(
            compareByDescending<VideoFormat> { it.height }
                .thenByDescending { it.bitrate },
        )

        if (audioFormats.isEmpty()) {
            // Fall back to muxed mp4 formats with direct URLs (only if no audio-only streams exist).
            val muxedAsAudio = muxedFormats.map { vf ->
                AudioFormat(
                    itag = vf.itag,
                    url = vf.url,
                    mimeType = vf.mimeType,
                    bitrate = if (vf.bitrate > 0) vf.bitrate else 96_000,
                    contentLength = vf.contentLength,
                    codecs = vf.codecs,
                )
            }
            if (muxedAsAudio.isNotEmpty()) {
                val selectedMuxed = selectFormat(muxedAsAudio, quality)
                return StreamResult(
                    trackId = trackId,
                    title = title,
                    artist = artist,
                    artworkUrl = artwork,
                    durationMs = durationMs,
                    selectedFormat = selectedMuxed,
                    availableFormats = muxedAsAudio.sortedByDescending { it.bitrate },
                    videoFormats = videoFormats,
                    muxedFormats = muxedFormats,
                    hlsManifestUrl = hlsUrl,
                    expiresInSeconds = expiresIn,
                    requestHeaders = requestHeaders,
                    clientName = clientName,
                )
            }
            if (hlsUrl != null) {
                val hlsFormat = AudioFormat(
                    itag = 0,
                    url = hlsUrl,
                    mimeType = "application/x-mpegURL",
                    bitrate = 128_000,
                )
                return StreamResult(
                    trackId = trackId,
                    title = title,
                    artist = artist,
                    artworkUrl = artwork,
                    durationMs = durationMs,
                    selectedFormat = hlsFormat,
                    availableFormats = listOf(hlsFormat),
                    videoFormats = videoFormats,
                    muxedFormats = muxedFormats,
                    hlsManifestUrl = hlsUrl,
                    expiresInSeconds = expiresIn,
                    requestHeaders = requestHeaders,
                    isHls = true,
                    clientName = clientName,
                )
            }
            throw StreamExtractionException("No direct playable audio formats found for track $trackId")
        }

        val selected = selectFormat(audioFormats, quality)

        return StreamResult(
            trackId = trackId,
            title = title,
            artist = artist,
            artworkUrl = artwork,
            durationMs = durationMs,
            selectedFormat = selected,
            availableFormats = audioFormats.sortedByDescending { it.bitrate },
            availableAudioTracks = availableAudioTracks,
            videoFormats = videoFormats,
            muxedFormats = muxedFormats,
            hlsManifestUrl = hlsUrl,
            expiresInSeconds = expiresIn,
            requestHeaders = requestHeaders,
            clientName = clientName,
        )
    }

    private fun parseVideoFormat(obj: JsonObject?, isMuxed: Boolean): VideoFormat? {
        if (obj == null) return null
        if (!obj["drmFamilies"].arr().isNullOrEmpty()) return null
        val mimeRaw = obj["mimeType"].str() ?: return null
        if (!mimeRaw.startsWith("video/")) return null
        val directUrl = obj["url"].str()?.takeIf { it.startsWith("http") } ?: return null
        val itag = obj["itag"].int() ?: return null
        val height = obj["height"].int() ?: 0
        val width = obj["width"].int() ?: 0
        val fps = obj["fps"].int() ?: 30
        val bitrate = obj["averageBitrate"].int() ?: obj["bitrate"].int() ?: 0

        return VideoFormat(
            itag = itag,
            url = directUrl,
            mimeType = mimeRaw.substringBefore(';').trim(),
            width = width,
            height = height,
            fps = fps,
            bitrate = bitrate,
            contentLength = obj["contentLength"].long(),
            codecs = extractCodecs(mimeRaw),
            qualityLabel = obj["qualityLabel"].str(),
            isMuxed = isMuxed,
        )
    }

    private fun extractCodecs(mimeRaw: String): String? {
        return codecsRegex.find(mimeRaw)?.groupValues?.getOrNull(1)?.trim()?.ifBlank { null }
    }

    private fun kotlinx.serialization.json.JsonElement?.bool(): Boolean? {
        return runCatching {
            this?.let { kotlinx.serialization.json.JsonPrimitive::class.java.cast(it) }?.let { prim ->
                prim.content.toBooleanStrictOrNull()
            }
        }.getOrNull() ?: this.str()?.toBooleanStrictOrNull()
    }

    internal fun extractAudioTrackOptions(
        formats: List<AudioFormat>,
    ): List<io.github.aethermusic.innertube.model.AudioTrackOption> {
        val byId = linkedMapOf<String, io.github.aethermusic.innertube.model.AudioTrackOption>()
        for (fmt in formats) {
            val id = fmt.audioTrackId ?: continue
            val existing = byId[id]
            val lang = fmt.languageCode ?: id.substringBefore('.')
            val name = fmt.audioTrackDisplayName ?: lang.uppercase()
            if (existing == null || (!existing.isDefault && fmt.isDefaultTrack)) {
                byId[id] = io.github.aethermusic.innertube.model.AudioTrackOption(
                    id = id,
                    languageCode = lang,
                    displayName = name,
                    isDefault = fmt.isDefaultTrack || existing?.isDefault == true,
                    isAutoDubbed = fmt.isAutoDubbed || existing?.isAutoDubbed == true,
                )
            }
        }
        return byId.values.sortedWith(
            compareByDescending<io.github.aethermusic.innertube.model.AudioTrackOption> { it.isDefault }
                .thenBy { it.isAutoDubbed }
                .thenBy { it.displayName.lowercase() },
        )
    }

    fun selectFormat(
        formats: List<AudioFormat>,
        quality: AudioQuality,
        preferredAudioTrackId: String? = null,
    ): AudioFormat {
        val pool = filterByAudioTrack(formats, preferredAudioTrackId)
        // Prefer widely compatible mp4/aac when tied, then match target quality tier.
        val sorted = pool.sortedWith(
            compareBy<AudioFormat> { it.bitrate }
                .thenBy { if (it.mimeType == "audio/mp4") 1 else 0 },
        )
        return when (quality) {
            AudioQuality.LOW -> sorted.first()
            AudioQuality.MEDIUM -> sorted.minBy { kotlin.math.abs(it.bitrate - 128_000) }
            AudioQuality.HIGH -> sorted.maxBy {
                val containerBonus = if (it.mimeType == "audio/mp4") 12_000 else 0
                it.bitrate + containerBonus
            }
        }
    }

    /**
     * Selects the best audio format for M4A / MediaMuxer MP4 downloads, respecting
     * [preferredAudioTrackId] when chosen and strongly preferring `audio/mp4` (`mp4a`/AAC).
     */
    fun selectDownloadAudioFormat(
        formats: List<AudioFormat>,
        preferredAudioTrackId: String? = null,
    ): AudioFormat? {
        if (formats.isEmpty()) return null
        val trackPool = filterByAudioTrack(formats, preferredAudioTrackId)
        val mp4Aac = trackPool.filter {
            it.mimeType.equals("audio/mp4", ignoreCase = true) &&
                (it.codecs == null || it.codecs.startsWith("mp4a", ignoreCase = true))
        }
        val pool = if (mp4Aac.isNotEmpty()) mp4Aac else trackPool
        return pool.maxByOrNull { it.bitrate }
    }

    private fun filterByAudioTrack(
        formats: List<AudioFormat>,
        preferredAudioTrackId: String?,
    ): List<AudioFormat> {
        if (!preferredAudioTrackId.isNullOrBlank()) {
            val exact = formats.filter { it.audioTrackId == preferredAudioTrackId }
            if (exact.isNotEmpty()) return exact
            val targetLang = preferredAudioTrackId.substringBefore('.')
            val byLang = formats.filter {
                it.languageCode.equals(targetLang, ignoreCase = true) ||
                    it.languageCode?.startsWith("$targetLang-", ignoreCase = true) == true
            }
            if (byLang.isNotEmpty()) return byLang
        }
        // Default to the original/default audio track so users never accidentally hear a random dub.
        val defaults = formats.filter { it.isDefaultTrack }
        if (defaults.isNotEmpty()) return defaults
        return formats
    }

    /**
     * Selects the best video stream matching [quality] (capped at 1080p for smooth decoding
     * and native MediaMuxer compatibility). When [preferAvcMp4] is true, prefers H.264/MP4.
     */
    fun selectVideoFormat(
        formats: List<VideoFormat>,
        quality: VideoQuality,
        preferAvcMp4: Boolean = true,
    ): VideoFormat? {
        if (formats.isEmpty()) return null
        val cap = (quality.maxHeight ?: 1080).coerceAtMost(1080)
        val filteredByCodec = if (preferAvcMp4) {
            formats.filter { it.isAvcMp4 }.ifEmpty { formats }
        } else {
            formats
        }
        val withinCap = filteredByCodec.filter { it.height in 1..cap }
        if (withinCap.isNotEmpty()) {
            return withinCap.maxWithOrNull(
                compareBy<VideoFormat> { it.height }
                    .thenBy { if (it.isAvcMp4) 1 else 0 }
                    .thenBy { it.fps }
                    .thenBy { it.bitrate },
            )
        }
        // If every format exceeds the cap, return the smallest available format.
        return filteredByCodec.minWithOrNull(
            compareBy<VideoFormat> { if (it.height > 0) it.height else Int.MAX_VALUE }
                .thenBy { it.bitrate },
        )
    }
}
