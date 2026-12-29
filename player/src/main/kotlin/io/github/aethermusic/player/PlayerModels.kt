package io.github.aethermusic.player

import android.net.Uri
import java.util.concurrent.ConcurrentHashMap

enum class PlaybackRepeatMode {
    OFF,
    ALL,
    ONE,
}

enum class PlaybackMediaMode(val label: String) {
    AUDIO("Audio"),
    VIDEO("Video"),
}

enum class VideoResolutionOption(val maxHeight: Int?, val label: String) {
    AUTO(1080, "Auto"),
    P1080(1080, "1080p"),
    P720(720, "720p"),
    P480(480, "480p"),
    P360(360, "360p"),
}

enum class SleepTimerOption(val label: String, val durationMs: Long?) {
    OFF("Off", null),
    MIN_15("15 min", 15 * 60_000L),
    MIN_30("30 min", 30 * 60_000L),
    MIN_45("45 min", 45 * 60_000L),
    MIN_60("60 min", 60 * 60_000L),
    END_OF_TRACK("End of track", -1L),
}

data class PlayableTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long? = null,
    val artworkUrl: String? = null,
    val isVideo: Boolean = false,
    val channelId: String? = null,
    val localUri: String? = null,
    val sourceId: String = "youtube_music",
    val sourceLabel: String = "YouTube Music",
    val externalUrl: String? = null,
    val isDspPermitted: Boolean = true,
) {
    val internalUri: Uri
        get() = localUri?.let(Uri::parse) ?: Uri.Builder()
            .scheme(INTERNAL_SCHEME)
            .authority(INTERNAL_HOST)
            .appendPath(id)
            .build()

    val isLocal: Boolean
        get() = !localUri.isNullOrBlank()

    companion object {
        const val INTERNAL_SCHEME = "aether"
        const val INTERNAL_HOST = "track"

        fun extractTrackId(uri: Uri): String? {
            return if (uri.scheme == INTERNAL_SCHEME && uri.host == INTERNAL_HOST) {
                uri.lastPathSegment
            } else {
                null
            }
        }
    }
}

data class ResolvedStream(
    val url: String,
    val mimeType: String? = null,
    val expiresInSeconds: Long = 14_400L,
    val headers: Map<String, String> = emptyMap(),
    val clientName: String = "",
    val bitrateBps: Int? = null,
    val sampleRateHz: Int? = null,
    val isLossless: Boolean = false,
    val qualityFallbackNotice: String? = null,
)

data class ResolvedVideoTrack(
    val url: String,
    val mimeType: String? = null,
    val height: Int = 0,
    val isMuxed: Boolean = false,
    val isHls: Boolean = false,
    val headers: Map<String, String> = emptyMap(),
)

data class AudioLanguageOption(
    val id: String,
    val languageCode: String,
    val displayName: String,
    val isDefault: Boolean = false,
    val isAutoDubbed: Boolean = false,
) {
    val shortBadge: String
        get() = languageCode.substringBefore('-').uppercase().ifBlank { "AUD" }
}

data class ResolvedMediaBundle(
    val audio: ResolvedStream,
    val video: ResolvedVideoTrack? = null,
    val availableHeights: List<Int> = emptyList(),
    val availableLanguages: List<AudioLanguageOption> = emptyList(),
    val selectedLanguageId: String? = null,
)

fun interface StreamResolver {
    suspend fun resolve(trackId: String): ResolvedStream
}

fun interface MediaBundleResolver {
    suspend fun resolve(
        trackId: String,
        videoQuality: VideoResolutionOption,
        audioLanguageId: String?,
    ): ResolvedMediaBundle
}

/**
 * Thread-safe TTL cache wrapping [StreamResolver] to avoid redundant stream lookups.
 */
class CachingStreamResolver(
    private val delegate: StreamResolver,
    private val defaultTtlSeconds: Long = 14_400L,
) : StreamResolver {

    private data class Entry(val stream: ResolvedStream, val expiresAtMs: Long)

    private val cache = ConcurrentHashMap<String, Entry>()

    override suspend fun resolve(trackId: String): ResolvedStream {
        val now = System.currentTimeMillis()
        cache[trackId]?.let { entry ->
            if (entry.expiresAtMs > now) return entry.stream
            cache.remove(trackId)
        }
        val resolved = delegate.resolve(trackId)
        val ttlSeconds = resolved.expiresInSeconds.coerceIn(300L, defaultTtlSeconds)
        cache[trackId] = Entry(resolved, now + ttlSeconds * 1000L)
        return resolved
    }

    fun invalidate(trackId: String) {
        cache.remove(trackId)
    }

    fun clear() {
        cache.clear()
    }
}

data class PlaybackUiState(
    val queue: List<PlayableTrack> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: PlaybackRepeatMode = PlaybackRepeatMode.OFF,
    val mediaMode: PlaybackMediaMode = PlaybackMediaMode.AUDIO,
    val videoQuality: VideoResolutionOption = VideoResolutionOption.AUTO,
    val availableVideoHeights: List<Int> = emptyList(),
    val activeVideoHeight: Int? = null,
    val availableAudioLanguages: List<AudioLanguageOption> = emptyList(),
    val selectedAudioLanguageId: String? = null,
    val playbackSpeed: Float = 1.0f,
    val videoDecodingEnabled: Boolean = true,
    val offScreenPlayEnabled: Boolean = true,
    val isFullscreen: Boolean = false,
    val isInPip: Boolean = false,
    val isSwitchingMode: Boolean = false,
    val crossfadeDurationSec: Int = 0, // 0..10 (0 = off)
    val skipNonMusicEnabled: Boolean = false,
    val sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    val sleepTimerRemainingMs: Long? = null,
    val audioEffects: AudioEffectsState = AudioEffectsState(),
    val cachedTrackIds: Set<String> = emptySet(),
    val downloadingTrackIds: Set<String> = emptySet(),
    val skippedNotice: String? = null,
    val errorMessage: String? = null,
) {
    val currentTrack: PlayableTrack?
        get() = queue.getOrNull(currentIndex)

    val crossfadeEnabled: Boolean
        get() = crossfadeDurationSec > 0
}

object AetherSessionCommands {
    const val ACTION_SWITCH_MEDIA_MODE = "io.github.aethermusic.player.SWITCH_MEDIA_MODE"
    const val ACTION_SET_VIDEO_DECODING = "io.github.aethermusic.player.SET_VIDEO_DECODING"
    const val ACTION_RECONNECT_AUDIO = "io.github.aethermusic.player.RECONNECT_AUDIO"
    const val EXTRA_MEDIA_MODE = "media_mode"
    const val EXTRA_VIDEO_QUALITY = "video_quality"
    const val EXTRA_AUDIO_LANGUAGE_ID = "audio_language_id"
    const val EXTRA_FORCE_REFRESH = "force_refresh"
    const val EXTRA_ENABLED = "enabled"
    const val EXTRA_RESULT_MODE = "result_mode"
    const val EXTRA_RESULT_HEIGHT = "result_height"
}

/**
 * Runtime registry used by [AetherPlaybackService] so the app module can wire
 * its decoupled stream resolvers without hard dependencies from :player to :innertube.
 */
object PlayerRuntimeConfig {
    @Volatile
    var streamResolver: StreamResolver? = null

    @Volatile
    var mediaBundleResolver: MediaBundleResolver? = null

    @Volatile
    var invalidateStream: ((String) -> Unit)? = null

    @Volatile
    var rotateStreamClient: ((String) -> Boolean)? = null

    @Volatile
    var resetStreamRotation: ((String) -> Unit)? = null

    @Volatile
    var activeStreamClient: ((String) -> String?)? = null

    @Volatile
    var crossfadeDurationSec: Int = 0

    @Volatile
    var skipNonMusicEnabled: Boolean = false

    @Volatile
    var offScreenPlayEnabled: Boolean = true

    @Volatile
    var preferredMediaMode: PlaybackMediaMode = PlaybackMediaMode.AUDIO

    @Volatile
    var preferredVideoQuality: VideoResolutionOption = VideoResolutionOption.AUTO

    @Volatile
    var preferredAudioLanguageId: String? = null

    @Volatile
    var telemetryUiActive: Boolean = false

    @Volatile
    var activeSourceLabel: String = "YouTube Music"

    @Volatile
    var activeFallbackNotice: String? = null

    val audioEffectsManager: AudioEffectsManager = AudioEffectsManager()
    val dspProcessor: io.github.aethermusic.player.dsp.AetherDspAudioProcessor =
        io.github.aethermusic.player.dsp.AetherDspAudioProcessor()
    val telemetry = kotlinx.coroutines.flow.MutableStateFlow(
        io.github.aethermusic.player.dsp.AudioPipelineTelemetry(),
    )

    var onSegmentSkipped: ((String) -> Unit)? = null

    var onMediaModeChanged: ((PlaybackMediaMode, Int?, List<Int>, List<AudioLanguageOption>, String?) -> Unit)? = null

    var onModeSwitchError: ((String) -> Unit)? = null

    val crossfadeEnabled: Boolean
        get() = crossfadeDurationSec > 0

    val crossfadeDurationMs: Long
        get() = (crossfadeDurationSec.coerceIn(0, 10) * 1_000L)
}
