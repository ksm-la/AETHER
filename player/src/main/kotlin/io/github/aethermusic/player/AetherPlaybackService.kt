package io.github.aethermusic.player

import android.app.PendingIntent
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground Media3 [MediaSessionService] providing gapless background audio & video playback,
 * seamless mid-playback Audio <-> Video switching via [MergingMediaSource], lock-screen &
 * notification controls, configurable 0-10s crossfade volume ramps, native Equalizer/BassBoost,
 * and multi-category SponsorBlock auto-skipping.
 */
@OptIn(UnstableApi::class)
class AetherPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private lateinit var player: ExoPlayer
    private lateinit var defaultMediaSourceFactory: DefaultMediaSourceFactory
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var crossfadeJob: Job? = null
    private var segmentsFetchJob: Job? = null
    private var modeSwitchJob: Job? = null

    private val sponsorBlockClient = SponsorBlockClient()
    private var activeSegmentsTrackId: String? = null
    private var activeSkipSegments: List<SkipSegment> = emptyList()
    private val skippedSegmentIds = mutableSetOf<String>()
    private var activeTrackMode: PlaybackMediaMode = PlaybackMediaMode.AUDIO
    private var activeSourceTrackId: String? = null
    private var inFlightSwapKey: String? = null
    private var lastSpeedTrackId: String? = null
    private var isSwappingSameTrack: Boolean = false
    private var cachedDeviceName: String = "Phone Speaker"
    private var cachedDeviceType: io.github.aethermusic.player.dsp.AudioOutputDeviceType =
        io.github.aethermusic.player.dsp.AudioOutputDeviceType.SPEAKER
    private var audioManagerRef: android.media.AudioManager? = null
    private val audioDeviceCallback = object : android.media.AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out android.media.AudioDeviceInfo>?) {
            refreshCachedOutputDevice()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out android.media.AudioDeviceInfo>?) {
            refreshCachedOutputDevice()
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManagerRef = getSystemService(android.content.Context.AUDIO_SERVICE) as? android.media.AudioManager
        refreshCachedOutputDevice()
        runCatching { audioManagerRef?.registerAudioDeviceCallback(audioDeviceCallback, null) }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        defaultMediaSourceFactory = DefaultMediaSourceFactory(AetherCache.createDataSourceFactory(this))

        val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 12_000,
                /* maxBufferMs = */ 30_000,
                /* bufferForPlaybackMs = */ 1_000,
                /* bufferForPlaybackAfterRebufferMs = */ 2_000,
            )
            .setTargetBufferBytes(24 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()

        val renderersFactory = object : androidx.media3.exoplayer.DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): androidx.media3.exoplayer.audio.AudioSink {
                return androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(PlayerRuntimeConfig.dspProcessor))
                    .build()
            }
        }

        player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(defaultMediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setHandleAudioBecomingNoisy(true)
            .build()

        // Attach native 5-band Equalizer and BassBoost to the active audio session.
        PlayerRuntimeConfig.audioEffectsManager.attachToSession(player.audioSessionId)

        player.addListener(
            object : Player.Listener {
                override fun onAudioSessionIdChanged(audioSessionId: Int) {
                    PlayerRuntimeConfig.audioEffectsManager.attachToSession(audioSessionId)
                }

                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    val trackId = mediaItem?.mediaId
                    loadSkipSegmentsFor(trackId)

                    // Always default playback speed back to 1.0x when starting a DIFFERENT track/video
                    // (never when swapping quality/language/mode on the same track).
                    if (trackId != null && trackId != lastSpeedTrackId && !isSwappingSameTrack) {
                        lastSpeedTrackId = trackId
                        if (player.playbackParameters.speed != 1.0f) {
                            player.setPlaybackSpeed(1.0f)
                        }
                    }

                    // If user is browsing/watching in VIDEO mode and advances to another remote item,
                    // upgrade the source to include video automatically (without duplicating an in-flight swap).
                    if (trackId != null &&
                        PlayerRuntimeConfig.preferredMediaMode == PlaybackMediaMode.VIDEO &&
                        !(activeSourceTrackId == trackId && activeTrackMode == PlaybackMediaMode.VIDEO)
                    ) {
                        val uri = mediaItem.localConfiguration?.uri
                        if (uri != null && PlayableTrack.extractTrackId(uri) != null) {
                            swapCurrentMediaMode(
                                targetMode = PlaybackMediaMode.VIDEO,
                                videoQuality = PlayerRuntimeConfig.preferredVideoQuality,
                                preservePosition = false,
                                forceRefresh = false,
                            )
                        }
                    }

                    if (PlayerRuntimeConfig.crossfadeEnabled &&
                        PlayerRuntimeConfig.preferredMediaMode == PlaybackMediaMode.AUDIO &&
                        reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
                    ) {
                        runFadeIn()
                    } else {
                        crossfadeJob?.cancel()
                        player.volume = 1f
                    }
                }

                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    val trackId = player.currentMediaItem?.mediaId ?: return
                    val uri = player.currentMediaItem?.localConfiguration?.uri
                    val isRemoteDirectVideo = activeTrackMode == PlaybackMediaMode.VIDEO &&
                        uri != null && PlayableTrack.extractTrackId(uri) == null &&
                        (uri.scheme == "http" || uri.scheme == "https")
                    val isHttpError = error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                        error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_IO_UNSPECIFIED

                    if (isRemoteDirectVideo && isHttpError) {
                        val rotated = PlayerRuntimeConfig.rotateStreamClient?.invoke(trackId) ?: false
                        if (rotated) {
                            swapCurrentMediaMode(
                                targetMode = PlaybackMediaMode.VIDEO,
                                videoQuality = PlayerRuntimeConfig.preferredVideoQuality,
                                preservePosition = true,
                                forceRefresh = true,
                            )
                        }
                    }
                }
            },
        )

        val sessionActivity = packageManager.getLaunchIntentForPackage(packageName)?.let { intent ->
            PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val sessionCallback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): MediaSession.ConnectionResult {
                val baseCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                    .buildUpon()
                    .add(SessionCommand(AetherSessionCommands.ACTION_SWITCH_MEDIA_MODE, Bundle.EMPTY))
                    .add(SessionCommand(AetherSessionCommands.ACTION_SET_VIDEO_DECODING, Bundle.EMPTY))
                    .add(SessionCommand(AetherSessionCommands.ACTION_RECONNECT_AUDIO, Bundle.EMPTY))
                    .build()
                val playerCommands = MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
                    .buildUpon()
                    .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_PLAY_PAUSE)
                    .add(Player.COMMAND_SET_SPEED_AND_PITCH)
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(baseCommands)
                    .setAvailablePlayerCommands(playerCommands)
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle,
            ): ListenableFuture<SessionResult> {
                return when (customCommand.customAction) {
                    AetherSessionCommands.ACTION_SWITCH_MEDIA_MODE -> {
                        val modeName = args.getString(AetherSessionCommands.EXTRA_MEDIA_MODE)
                        val qualityName = args.getString(AetherSessionCommands.EXTRA_VIDEO_QUALITY)
                        val langId = args.getString(AetherSessionCommands.EXTRA_AUDIO_LANGUAGE_ID)
                        val forceRefresh = args.getBoolean(AetherSessionCommands.EXTRA_FORCE_REFRESH, false)
                        val targetMode = PlaybackMediaMode.entries
                            .firstOrNull { it.name == modeName } ?: PlaybackMediaMode.AUDIO
                        val targetQuality = VideoResolutionOption.entries
                            .firstOrNull { it.name == qualityName } ?: PlayerRuntimeConfig.preferredVideoQuality
                        swapCurrentMediaMode(
                            targetMode = targetMode,
                            videoQuality = targetQuality,
                            audioLanguageId = langId,
                            preservePosition = true,
                            forceRefresh = forceRefresh,
                        )
                        Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }

                    AetherSessionCommands.ACTION_SET_VIDEO_DECODING -> {
                        val enabled = args.getBoolean(AetherSessionCommands.EXTRA_ENABLED, true)
                        applyVideoDecodingEnabled(enabled)
                        Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }

                    AetherSessionCommands.ACTION_RECONNECT_AUDIO -> {
                        val resumePos = player.currentPosition.coerceAtLeast(0L)
                        val wasPlaying = player.playWhenReady
                        PlayerRuntimeConfig.dspProcessor.reset()
                        player.stop()
                        player.prepare()
                        if (resumePos > 0L) player.seekTo(resumePos)
                        player.playWhenReady = wasPlaying
                        Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }

                    else -> super.onCustomCommand(session, controller, customCommand, args)
                }
            }
        }

        val sessionBuilder = MediaSession.Builder(this, player)
            .setCallback(sessionCallback)
        if (sessionActivity != null) {
            sessionBuilder.setSessionActivity(sessionActivity)
        }
        mediaSession = sessionBuilder.build()

        // Battery-friendly monitor for crossfade, SponsorBlock auto-skipping, and on-demand telemetry.
        serviceScope.launch {
            while (isActive) {
                val uiActive = PlayerRuntimeConfig.telemetryUiActive
                PlayerRuntimeConfig.dspProcessor.visualizerActive = uiActive && player.isPlaying
                val needsFastTick = player.isPlaying && (
                    PlayerRuntimeConfig.crossfadeEnabled || PlayerRuntimeConfig.skipNonMusicEnabled || uiActive
                )
                delay(
                    when {
                        needsFastTick -> 300L
                        player.isPlaying -> 1_000L
                        else -> 1_500L
                    },
                )
                if (uiActive) {
                    publishTelemetry()
                }
                if (!player.isPlaying) continue

                val duration = player.duration
                val position = player.currentPosition

                // Crossfade fade-out ramp (0s..10s, Audio mode only)
                if (PlayerRuntimeConfig.crossfadeEnabled &&
                    activeTrackMode == PlaybackMediaMode.AUDIO &&
                    duration > 0L &&
                    player.hasNextMediaItem()
                ) {
                    val fadeMs = PlayerRuntimeConfig.crossfadeDurationMs.coerceIn(1_000L, 10_000L)
                    if (duration > fadeMs * 2) {
                        val remaining = duration - position
                        if (remaining in 1..fadeMs) {
                            val t = (remaining.toFloat() / fadeMs.toFloat()).coerceIn(0f, 1f)
                            player.volume = (t * t * (3f - 2f * t)).coerceIn(0.05f, 1f)
                        }
                    }
                }

                // Multi-category SponsorBlock auto-skip (`sponsor`, `intro`, `outro`, `selfpromo`, `music_offtopic`)
                if (PlayerRuntimeConfig.skipNonMusicEnabled &&
                    player.currentMediaItem?.mediaId == activeSegmentsTrackId &&
                    activeSkipSegments.isNotEmpty()
                ) {
                    val seg = SponsorBlockParser.findSegmentToSkip(
                        segments = activeSkipSegments,
                        positionMs = position,
                        alreadySkippedIds = skippedSegmentIds,
                    )
                    if (seg != null) {
                        skippedSegmentIds.add(seg.id)
                        player.seekTo(seg.endMs)
                        PlayerRuntimeConfig.onSegmentSkipped?.invoke(
                            SponsorBlockParser.noticeForCategory(seg.category),
                        )
                    }
                }
            }
        }
    }

    private fun applyVideoDecodingEnabled(enabled: Boolean) {
        val current = player.trackSelectionParameters
        player.trackSelectionParameters = current.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !enabled)
            .build()
    }

    private fun swapCurrentMediaMode(
        targetMode: PlaybackMediaMode,
        videoQuality: VideoResolutionOption,
        audioLanguageId: String? = PlayerRuntimeConfig.preferredAudioLanguageId,
        preservePosition: Boolean,
        forceRefresh: Boolean = false,
    ) {
        val currentItem = player.currentMediaItem ?: return
        val currentIndex = player.currentMediaItemIndex.coerceAtLeast(0)
        val trackId = currentItem.mediaId
        val swapKey = "${trackId}_${targetMode.name}_${videoQuality.name}_${audioLanguageId.orEmpty()}"

        // Avoid cancelling & duplicating an identical in-flight swap (e.g. setMediaItems + customCommand race).
        if (!forceRefresh && modeSwitchJob?.isActive == true && inFlightSwapKey == swapKey) {
            return
        }

        modeSwitchJob?.cancel()
        inFlightSwapKey = swapKey
        PlayerRuntimeConfig.preferredMediaMode = targetMode
        PlayerRuntimeConfig.preferredVideoQuality = videoQuality
        PlayerRuntimeConfig.preferredAudioLanguageId = audioLanguageId

        val localUri = currentItem.localConfiguration?.uri

        // For local MediaStore/file URIs (e.g. downloaded MP4/M4A), just toggle video track rendering.
        if (localUri != null && (localUri.scheme == "content" || localUri.scheme == "file")) {
            activeTrackMode = targetMode
            activeSourceTrackId = trackId
            inFlightSwapKey = null
            applyVideoDecodingEnabled(targetMode == PlaybackMediaMode.VIDEO)
            PlayerRuntimeConfig.onMediaModeChanged?.invoke(targetMode, null, emptyList(), emptyList(), null)
            return
        }

        val bundleResolver = PlayerRuntimeConfig.mediaBundleResolver ?: run {
            activeTrackMode = PlaybackMediaMode.AUDIO
            inFlightSwapKey = null
            PlayerRuntimeConfig.onMediaModeChanged?.invoke(PlaybackMediaMode.AUDIO, null, emptyList(), emptyList(), null)
            return
        }

        val savedPositionMs = if (preservePosition) player.currentPosition.coerceAtLeast(0L) else 0L
        val wasPlaying = player.playWhenReady
        val savedSpeed = player.playbackParameters
        val queueSnapshot = (0 until player.mediaItemCount).map { idx -> player.getMediaItemAt(idx) }

        modeSwitchJob = serviceScope.launch {
            try {
                val bundleResult = withContext(Dispatchers.IO) {
                    runCatching { bundleResolver.resolve(trackId, videoQuality, audioLanguageId) }
                }
                val bundle = bundleResult.getOrNull()
                if (bundle == null) {
                    val msg = bundleResult.exceptionOrNull()?.message ?: "Unable to switch stream mode"
                    PlayerRuntimeConfig.onModeSwitchError?.invoke(msg)
                    return@launch
                }

                // Re-capture position right before swapping so we land on the exact millisecond.
                val exactPosMs = if (preservePosition && player.currentMediaItem?.mediaId == trackId) {
                    player.currentPosition.coerceAtLeast(0L)
                } else {
                    savedPositionMs
                }

                val videoTrack = bundle.video
                val useVideo = targetMode == PlaybackMediaMode.VIDEO && videoTrack != null
                val targetMediaSource: MediaSource = when {
                    useVideo -> buildVideoMediaSource(currentItem, bundle.audio, videoTrack)
                    !audioLanguageId.isNullOrBlank() && !bundle.audio.url.contains(".m3u8") -> {
                        val audioFactory = ChunkedRangeDataSourceFactory(buildOkHttpFactory(bundle.audio.headers))
                        val dubbedItem = currentItem.buildUpon()
                            .setUri(Uri.parse(bundle.audio.url))
                            .apply { if (!bundle.audio.mimeType.isNullOrBlank()) setMimeType(bundle.audio.mimeType) }
                            .build()
                        ProgressiveMediaSource.Factory(audioFactory).createMediaSource(dubbedItem)
                    }
                    else -> {
                        val cleanAudioItem = currentItem.buildUpon()
                            .setUri(PlayableTrack(trackId, "", "").internalUri)
                            .build()
                        defaultMediaSourceFactory.createMediaSource(cleanAudioItem)
                    }
                }

                val sources = queueSnapshot.mapIndexed { idx, item ->
                    if (idx == currentIndex && item.mediaId == trackId) {
                        targetMediaSource
                    } else {
                        val safeUri = item.localConfiguration?.uri?.let { u ->
                            if (u.scheme == "content" || u.scheme == "file") u
                            else PlayableTrack(item.mediaId, "", "").internalUri
                        } ?: PlayableTrack(item.mediaId, "", "").internalUri
                        defaultMediaSourceFactory.createMediaSource(item.buildUpon().setUri(safeUri).build())
                    }
                }

                activeTrackMode = if (useVideo) PlaybackMediaMode.VIDEO else PlaybackMediaMode.AUDIO
                activeSourceTrackId = trackId
                lastSpeedTrackId = trackId

                isSwappingSameTrack = true
                try {
                    applyVideoDecodingEnabled(useVideo)
                    player.setMediaSources(sources, currentIndex, exactPosMs)
                    player.playbackParameters = savedSpeed
                    player.prepare()
                    player.playWhenReady = wasPlaying
                } finally {
                    isSwappingSameTrack = false
                }

                if (targetMode == PlaybackMediaMode.VIDEO && videoTrack == null) {
                    PlayerRuntimeConfig.onModeSwitchError?.invoke("No playable video stream available for this track")
                }

                PlayerRuntimeConfig.onMediaModeChanged?.invoke(
                    activeTrackMode,
                    if (useVideo) videoTrack.height.takeIf { it > 0 } else null,
                    bundle.availableHeights,
                    bundle.availableLanguages,
                    bundle.selectedLanguageId,
                )
            } finally {
                if (inFlightSwapKey == swapKey) {
                    inFlightSwapKey = null
                }
            }
        }
    }

    private fun buildOkHttpFactory(headers: Map<String, String>): OkHttpDataSource.Factory {
        val ua = headers["User-Agent"] ?: headers["user-agent"]
        val extra = headers.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
        return OkHttpDataSource.Factory(AetherCache.okHttpClient).apply {
            if (!ua.isNullOrBlank()) setUserAgent(ua)
            if (extra.isNotEmpty()) setDefaultRequestProperties(extra)
        }
    }

    private fun buildVideoMediaSource(
        item: MediaItem,
        audio: ResolvedStream,
        video: ResolvedVideoTrack,
    ): MediaSource {
        val videoHeaders = if (video.headers.isNotEmpty()) video.headers else audio.headers
        val videoDataFactory = buildOkHttpFactory(videoHeaders)

        val audioIsHls = audio.mimeType.equals("application/x-mpegURL", ignoreCase = true) ||
            audio.url.contains(".m3u8")

        if (video.isHls || video.url.contains(".m3u8")) {
            val hlsItem = item.buildUpon()
                .setUri(Uri.parse(video.url))
                .setMimeType("application/x-mpegURL")
                .build()
            return HlsMediaSource.Factory(videoDataFactory)
                .setAllowChunklessPreparation(true)
                .createMediaSource(hlsItem)
        }

        val videoItem = item.buildUpon()
            .setUri(Uri.parse(video.url))
            .apply { if (!video.mimeType.isNullOrBlank()) setMimeType(video.mimeType) }
            .build()
        val videoSource = ProgressiveMediaSource.Factory(ChunkedRangeDataSourceFactory(videoDataFactory))
            .createMediaSource(videoItem)

        // Play muxed stream directly, or if audio leg is HLS (incompatible with MergingMediaSource).
        if (video.isMuxed || audioIsHls) {
            return videoSource
        }

        val audioDataFactory = buildOkHttpFactory(audio.headers)
        val audioItem = MediaItem.Builder()
            .setMediaId("${item.mediaId}_audio")
            .setUri(Uri.parse(audio.url))
            .apply { if (!audio.mimeType.isNullOrBlank()) setMimeType(audio.mimeType) }
            .build()
        val audioSource = ProgressiveMediaSource.Factory(ChunkedRangeDataSourceFactory(audioDataFactory))
            .createMediaSource(audioItem)

        return MergingMediaSource(videoSource, audioSource)
    }

    private fun loadSkipSegmentsFor(trackId: String?) {
        segmentsFetchJob?.cancel()
        activeSegmentsTrackId = trackId
        activeSkipSegments = emptyList()
        skippedSegmentIds.clear()

        if (trackId.isNullOrBlank() || !PlayerRuntimeConfig.skipNonMusicEnabled) return
        segmentsFetchJob = serviceScope.launch {
            val segments = sponsorBlockClient.fetchSkipSegments(trackId, SponsorBlockParser.ALL_CATEGORIES)
            if (activeSegmentsTrackId == trackId) {
                activeSkipSegments = segments
            }
        }
    }

    private fun runFadeIn() {
        crossfadeJob?.cancel()
        crossfadeJob = serviceScope.launch {
            val totalFadeMs = PlayerRuntimeConfig.crossfadeDurationMs.coerceIn(1_000L, 10_000L)
            val steps = 20
            val stepDelay = (totalFadeMs / 2 / steps).coerceAtLeast(35L)
            for (i in 1..steps) {
                val t = i.toFloat() / steps.toFloat()
                player.volume = (t * t * (3f - 2f * t)).coerceIn(0.05f, 1f)
                delay(stepDelay)
            }
            player.volume = 1f
        }
    }

    private fun refreshCachedOutputDevice() {
        val am = audioManagerRef ?: return
        val outputs = runCatching { am.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull().orEmpty()
        val chosenDevice = outputs.firstOrNull {
            it.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == android.media.AudioDeviceInfo.TYPE_BLE_HEADSET ||
                it.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == android.media.AudioDeviceInfo.TYPE_USB_HEADSET
        } ?: outputs.firstOrNull { it.type == android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
        cachedDeviceType = when (chosenDevice?.type) {
            android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            android.media.AudioDeviceInfo.TYPE_BLE_HEADSET,
            android.media.AudioDeviceInfo.TYPE_BLE_SPEAKER,
            -> io.github.aethermusic.player.dsp.AudioOutputDeviceType.BLUETOOTH
            android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET,
            android.media.AudioDeviceInfo.TYPE_USB_HEADSET,
            android.media.AudioDeviceInfo.TYPE_USB_DEVICE,
            -> io.github.aethermusic.player.dsp.AudioOutputDeviceType.WIRED
            else -> io.github.aethermusic.player.dsp.AudioOutputDeviceType.SPEAKER
        }
        cachedDeviceName = chosenDevice?.productName?.toString()?.takeIf { it.isNotBlank() }
            ?: cachedDeviceType.label
    }

    private fun publishTelemetry() {
        val fmt = player.audioFormat
        val dsp = PlayerRuntimeConfig.dspProcessor

        val activeEffects = buildList {
            if (!dsp.originalBypass && dsp.sourcePermitsDsp) {
                if (dsp.spatialConfig.profile != io.github.aethermusic.player.dsp.SpatialAudioProfile.OFF) {
                    add(dsp.spatialConfig.profile.title)
                }
                if (dsp.tenBandEqConfig.enabled) add("10-Band EQ (${dsp.tenBandEqConfig.presetName})")
                if (dsp.lifelikeConfig.enabled && !dsp.lifelikeConfig.compareOriginalBypass) {
                    add("Lifelike Audio")
                }
                if (dsp.spatialConfig.loudnessNormalization) add("Loudness Norm")
            }
        }

        val mime = fmt?.sampleMimeType
        val codecLabel = when {
            mime == null -> "Unavailable"
            mime.contains("opus", ignoreCase = true) -> "Opus"
            mime.contains("mp4a", ignoreCase = true) -> "AAC-LC / M4A"
            mime.contains("flac", ignoreCase = true) -> "FLAC"
            mime.contains("alac", ignoreCase = true) -> "ALAC"
            mime.contains("vorbis", ignoreCase = true) -> "Vorbis"
            mime.contains("mpeg", ignoreCase = true) -> "MP3"
            else -> mime.substringAfter('/').uppercase()
        }
        val isLosslessActual = codecLabel == "FLAC" || codecLabel == "ALAC"
        val bitrateKbps = fmt?.bitrate?.takeIf { it > 0 }?.div(1000)
        val sr = fmt?.sampleRate?.takeIf { it > 0 }
        val ch = fmt?.channelCount?.takeIf { it > 0 }

        PlayerRuntimeConfig.telemetry.value = io.github.aethermusic.player.dsp.AudioPipelineTelemetry(
            sourceCodec = codecLabel,
            sourceBitrateKbps = bitrateKbps,
            sourceSampleRateHz = sr,
            outputSampleRateHz = sr,
            pcmBitDepth = dsp.lastPcmBitDepth,
            channelCount = ch,
            outputDeviceName = cachedDeviceName,
            outputDeviceType = cachedDeviceType,
            activeSourceLabel = PlayerRuntimeConfig.activeSourceLabel,
            activeEffects = activeEffects,
            processingLatencyUs = dsp.lastLatencyUs.takeIf { it > 0L },
            qualityFallbackNotice = PlayerRuntimeConfig.activeFallbackNotice,
            isOriginalBypass = dsp.originalBypass,
            isDspPermitted = dsp.sourcePermitsDsp,
            isLosslessActual = isLosslessActual,
            visualizerLevels = dsp.lastVisualizerLevels,
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onDestroy() {
        runCatching { audioManagerRef?.unregisterAudioDeviceCallback(audioDeviceCallback) }
        audioManagerRef = null
        PlayerRuntimeConfig.dspProcessor.visualizerActive = false
        modeSwitchJob?.cancel()
        segmentsFetchJob?.cancel()
        crossfadeJob?.cancel()
        serviceScope.cancel()
        PlayerRuntimeConfig.audioEffectsManager.release()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}
