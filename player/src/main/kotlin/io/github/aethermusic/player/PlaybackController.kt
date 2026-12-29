package io.github.aethermusic.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * UI-friendly StateFlow controller managing [MediaController], queue, sleep timer,
 * crossfade toggle, and offline cache actions.
 */
class PlaybackController(
    private val context: Context,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var pendingAction: ((MediaController) -> Unit)? = null
    private var sleepTimerJob: Job? = null
    private var positionTickerJob: Job? = null
    private var lastAutoRetriedTrackId: String? = null

    private val _mediaController = MutableStateFlow<MediaController?>(null)
    val mediaController: StateFlow<MediaController?> = _mediaController.asStateFlow()

    val telemetry: StateFlow<io.github.aethermusic.player.dsp.AudioPipelineTelemetry> =
        PlayerRuntimeConfig.telemetry

    fun setSpatialConfig(config: io.github.aethermusic.player.dsp.SpatialConfig) {
        PlayerRuntimeConfig.dspProcessor.spatialConfig = config
    }

    fun setTenBandEqConfig(config: io.github.aethermusic.player.dsp.TenBandEqConfig) {
        PlayerRuntimeConfig.dspProcessor.tenBandEqConfig = config
    }

    fun setLifelikeConfig(config: io.github.aethermusic.player.dsp.LifelikeAudioConfig) {
        PlayerRuntimeConfig.dspProcessor.lifelikeConfig = config
    }

    fun setOriginalBypass(bypass: Boolean) {
        PlayerRuntimeConfig.dspProcessor.originalBypass = bypass
    }

    fun reconnectAudioOutput() {
        withController { mc ->
            mc.sendCustomCommand(
                androidx.media3.session.SessionCommand(
                    AetherSessionCommands.ACTION_RECONNECT_AUDIO,
                    android.os.Bundle.EMPTY,
                ),
                android.os.Bundle.EMPTY,
            )
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        PlayerRuntimeConfig.onSegmentSkipped = { notice ->
            _state.update { it.copy(skippedNotice = notice) }
        }
        PlayerRuntimeConfig.onMediaModeChanged = { mode, height, heights, languages, selectedLangId ->
            _state.update {
                it.copy(
                    mediaMode = mode,
                    activeVideoHeight = height,
                    availableVideoHeights = heights,
                    availableAudioLanguages = languages,
                    selectedAudioLanguageId = selectedLangId,
                    isSwitchingMode = false,
                )
            }
        }
        PlayerRuntimeConfig.onModeSwitchError = { msg ->
            _state.update {
                it.copy(
                    isSwitchingMode = false,
                    errorMessage = msg,
                )
            }
        }
        scope.launch {
            PlayerRuntimeConfig.audioEffectsManager.state.collect { fx ->
                _state.update { it.copy(audioEffects = fx) }
            }
        }
        val token = SessionToken(appContext, ComponentName(appContext, AetherPlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }.onSuccess { mc ->
                    controller = mc
                    _mediaController.value = mc
                    attachListener(mc)
                    syncFromPlayer(mc)
                    startPositionTicker()
                    pendingAction?.invoke(mc)
                    pendingAction = null
                }
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    private fun withController(action: (MediaController) -> Unit) {
        val current = controller
        if (current != null) {
            action(current)
        } else {
            pendingAction = action
            connect()
        }
    }

    private fun attachListener(mc: MediaController) {
        mc.addListener(
            object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    _state.update {
                        it.copy(
                            isPlaying = isPlaying,
                            errorMessage = if (isPlaying) null else it.errorMessage,
                        )
                    }
                    if (isPlaying) {
                        lastAutoRetriedTrackId = null
                    }
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    _state.update {
                        it.copy(
                            isBuffering = playbackState == Player.STATE_BUFFERING,
                            durationMs = mc.duration.coerceAtLeast(0L),
                        )
                    }
                }

                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    val timer = _state.value.sleepTimerOption
                    if (timer == SleepTimerOption.END_OF_TRACK &&
                        reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
                    ) {
                        mc.pause()
                        setSleepTimer(SleepTimerOption.OFF)
                    }
                    syncFromPlayer(mc)
                }

                override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                    _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
                }

                override fun onRepeatModeChanged(repeatMode: Int) {
                    _state.update { it.copy(repeatMode = mapRepeatMode(repeatMode)) }
                }

                override fun onPlaybackParametersChanged(playbackParameters: androidx.media3.common.PlaybackParameters) {
                    _state.update { it.copy(playbackSpeed = playbackParameters.speed) }
                }

                override fun onPlayerError(error: PlaybackException) {
                    val trackId = mc.currentMediaItem?.mediaId
                    val isVideoMode = _state.value.mediaMode == PlaybackMediaMode.VIDEO
                    val isBadHttp = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
                    if (isBadHttp && trackId != null && !isVideoMode) {
                        val rotated = PlayerRuntimeConfig.rotateStreamClient?.invoke(trackId) ?: false
                        if (rotated) {
                            _state.update { it.copy(errorMessage = null, isBuffering = true) }
                            mc.prepare()
                            mc.play()
                            return
                        }
                        if (lastAutoRetriedTrackId != trackId) {
                            lastAutoRetriedTrackId = trackId
                            PlayerRuntimeConfig.invalidateStream?.invoke(trackId)
                            mc.prepare()
                            mc.play()
                            return
                        }
                    }
                    // In VIDEO mode, AetherPlaybackService.onPlayerError handles client rotation + MergingMediaSource rebuild.
                    if (isVideoMode && isBadHttp) {
                        _state.update { it.copy(errorMessage = null, isBuffering = true) }
                        return
                    }
                    val activeClient = trackId?.let { PlayerRuntimeConfig.activeStreamClient?.invoke(it) }
                    val rawDetail = error.cause?.cause?.message
                        ?: error.cause?.message
                        ?: error.message
                        ?: "Playback failed"
                    val detail = if (!activeClient.isNullOrBlank()) "$rawDetail [$activeClient]" else rawDetail
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            isBuffering = false,
                            isSwitchingMode = false,
                            errorMessage = detail,
                        )
                    }
                }
            },
        )
    }

    private fun syncFromPlayer(mc: MediaController) {
        val count = mc.mediaItemCount
        val queue = (0 until count).map { idx -> mc.getMediaItemAt(idx).toPlayableTrack() }
        val activeIndex = mc.currentMediaItemIndex.takeIf { it in queue.indices } ?: -1
        val realDuration = mc.duration.takeIf { it > 0L }
            ?: queue.getOrNull(activeIndex)?.durationMs?.takeIf { it > 0L }
            ?: 0L
        _state.update {
            it.copy(
                queue = queue,
                currentIndex = activeIndex,
                isPlaying = mc.isPlaying,
                isBuffering = mc.playbackState == Player.STATE_BUFFERING,
                positionMs = mc.currentPosition.coerceAtLeast(0L),
                bufferedPositionMs = mc.bufferedPosition.coerceAtLeast(0L),
                durationMs = realDuration,
                playbackSpeed = mc.playbackParameters.speed,
                shuffleEnabled = mc.shuffleModeEnabled,
                repeatMode = mapRepeatMode(mc.repeatMode),
            )
        }
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = scope.launch {
            while (isActive) {
                val mc = controller
                if (mc != null) {
                    val pos = mc.currentPosition.coerceAtLeast(0L)
                    val buf = mc.bufferedPosition.coerceAtLeast(0L)
                    val dur = mc.duration.takeIf { it > 0L }
                        ?: _state.value.currentTrack?.durationMs?.takeIf { it > 0L }
                        ?: 0L
                    val cur = _state.value
                    if (cur.positionMs != pos || cur.bufferedPositionMs != buf || cur.durationMs != dur) {
                        _state.update {
                            it.copy(
                                positionMs = pos,
                                bufferedPositionMs = buf,
                                durationMs = dur,
                            )
                        }
                    }
                    delay(if (mc.isPlaying) 500L else 1_500L)
                } else {
                    delay(1_500L)
                }
            }
        }
    }

    fun playQueue(
        tracks: List<PlayableTrack>,
        startIndex: Int = 0,
        startMode: PlaybackMediaMode = PlaybackMediaMode.AUDIO,
    ) {
        if (tracks.isEmpty()) return
        val safeIndex = startIndex.coerceIn(tracks.indices)
        PlayerRuntimeConfig.preferredMediaMode = startMode
        PlayerRuntimeConfig.preferredAudioLanguageId = null
        _state.update {
            it.copy(
                errorMessage = null,
                queue = tracks,
                currentIndex = safeIndex,
                mediaMode = startMode,
                playbackSpeed = 1.0f,
                durationMs = tracks[safeIndex].durationMs?.takeIf { d -> d > 0L } ?: 0L,
                availableAudioLanguages = emptyList(),
                selectedAudioLanguageId = null,
                isSwitchingMode = startMode == PlaybackMediaMode.VIDEO && !tracks[safeIndex].isLocal,
            )
        }
        withController { mc ->
            mc.setPlaybackSpeed(1.0f)
            mc.setMediaItems(tracks.map { it.toMediaItem() }, safeIndex, 0L)
            mc.prepare()
            mc.play()
            if (startMode == PlaybackMediaMode.VIDEO) {
                sendSwitchCommand(mc, PlaybackMediaMode.VIDEO, _state.value.videoQuality, audioLanguageId = null)
            }
        }
    }

    fun playSingle(track: PlayableTrack, startMode: PlaybackMediaMode = if (track.isVideo) PlaybackMediaMode.VIDEO else PlaybackMediaMode.AUDIO) {
        playQueue(listOf(track), 0, startMode)
    }

    fun switchMediaMode(mode: PlaybackMediaMode) {
        if (_state.value.currentTrack == null) return
        if (_state.value.mediaMode == mode && !_state.value.isSwitchingMode) return
        PlayerRuntimeConfig.preferredMediaMode = mode
        _state.update { it.copy(mediaMode = mode, isSwitchingMode = true, errorMessage = null) }
        withController { mc ->
            sendSwitchCommand(mc, mode, _state.value.videoQuality, audioLanguageId = _state.value.selectedAudioLanguageId)
        }
    }

    fun setVideoQuality(quality: VideoResolutionOption) {
        PlayerRuntimeConfig.preferredVideoQuality = quality
        _state.update { it.copy(videoQuality = quality) }
        if (_state.value.mediaMode == PlaybackMediaMode.VIDEO && _state.value.currentTrack != null) {
            _state.update { it.copy(isSwitchingMode = true) }
            withController { mc ->
                sendSwitchCommand(mc, PlaybackMediaMode.VIDEO, quality, audioLanguageId = _state.value.selectedAudioLanguageId)
            }
        }
    }

    fun setAudioLanguage(languageId: String?) {
        if (_state.value.currentTrack == null) return
        PlayerRuntimeConfig.preferredAudioLanguageId = languageId
        _state.update { it.copy(selectedAudioLanguageId = languageId, isSwitchingMode = true, errorMessage = null) }
        withController { mc ->
            sendSwitchCommand(
                mc = mc,
                mode = _state.value.mediaMode,
                quality = _state.value.videoQuality,
                audioLanguageId = languageId,
                forceRefresh = true,
            )
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = snapPlaybackSpeed(speed)
        _state.update { it.copy(playbackSpeed = clamped) }
        withController { mc ->
            mc.playbackParameters = androidx.media3.common.PlaybackParameters(clamped, 1.0f)
        }
    }

    companion object {
        const val MIN_PLAYBACK_SPEED = 0.25f
        const val MAX_PLAYBACK_SPEED = 4.0f
        const val SPEED_STEP = 0.05f

        val SPEED_PRESETS: List<Float> = listOf(
            0.25f, 0.5f, 0.75f, 1.0f,
            1.25f, 1.5f, 1.75f, 2.0f,
            2.25f, 2.5f, 2.75f, 3.0f,
            3.25f, 3.5f, 3.75f, 4.0f,
        )

        fun snapPlaybackSpeed(raw: Float): Float {
            val coerced = raw.coerceIn(MIN_PLAYBACK_SPEED, MAX_PLAYBACK_SPEED)
            val steps = kotlin.math.round(coerced / SPEED_STEP)
            return (steps * SPEED_STEP).coerceIn(MIN_PLAYBACK_SPEED, MAX_PLAYBACK_SPEED)
        }

        fun formatSpeed(speed: Float): String {
            val snapped = snapPlaybackSpeed(speed)
            val hundredths = kotlin.math.round(snapped * 100f).toInt()
            return when {
                hundredths % 100 == 0 -> "${hundredths / 100}×"
                hundredths % 10 == 0 -> "${hundredths / 100}.${(hundredths % 100) / 10}×"
                else -> "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')}×"
            }
        }
    }

    fun setVideoDecodingEnabled(enabled: Boolean) {
        _state.update { it.copy(videoDecodingEnabled = enabled) }
        withController { mc ->
            val args = android.os.Bundle().apply {
                putBoolean(AetherSessionCommands.EXTRA_ENABLED, enabled)
            }
            mc.sendCustomCommand(
                androidx.media3.session.SessionCommand(AetherSessionCommands.ACTION_SET_VIDEO_DECODING, android.os.Bundle.EMPTY),
                args,
            )
        }
    }

    fun setFullscreen(fullscreen: Boolean) {
        _state.update { it.copy(isFullscreen = fullscreen) }
    }

    fun setInPip(inPip: Boolean) {
        _state.update { it.copy(isInPip = inPip) }
    }

    fun setOffScreenPlayEnabled(enabled: Boolean) {
        PlayerRuntimeConfig.offScreenPlayEnabled = enabled
        _state.update { it.copy(offScreenPlayEnabled = enabled) }
    }

    private fun sendSwitchCommand(
        mc: MediaController,
        mode: PlaybackMediaMode,
        quality: VideoResolutionOption,
        audioLanguageId: String? = _state.value.selectedAudioLanguageId,
        forceRefresh: Boolean = false,
    ) {
        val args = android.os.Bundle().apply {
            putString(AetherSessionCommands.EXTRA_MEDIA_MODE, mode.name)
            putString(AetherSessionCommands.EXTRA_VIDEO_QUALITY, quality.name)
            if (!audioLanguageId.isNullOrBlank()) {
                putString(AetherSessionCommands.EXTRA_AUDIO_LANGUAGE_ID, audioLanguageId)
            }
            putBoolean(AetherSessionCommands.EXTRA_FORCE_REFRESH, forceRefresh)
        }
        mc.sendCustomCommand(
            androidx.media3.session.SessionCommand(AetherSessionCommands.ACTION_SWITCH_MEDIA_MODE, android.os.Bundle.EMPTY),
            args,
        )
    }

    fun addToQueue(track: PlayableTrack) {
        withController { mc ->
            mc.addMediaItem(track.toMediaItem())
            syncFromPlayer(mc)
        }
    }

    fun removeFromQueue(index: Int) {
        withController { mc ->
            if (index in 0 until mc.mediaItemCount) {
                mc.removeMediaItem(index)
                syncFromPlayer(mc)
            }
        }
    }

    fun moveQueueItem(from: Int, to: Int) {
        withController { mc ->
            if (from in 0 until mc.mediaItemCount && to in 0 until mc.mediaItemCount && from != to) {
                mc.moveMediaItem(from, to)
                syncFromPlayer(mc)
            }
        }
    }

    fun skipToIndex(index: Int) {
        withController { mc ->
            if (index in 0 until mc.mediaItemCount) {
                mc.seekTo(index, 0L)
                mc.play()
            }
        }
    }

    fun togglePlayPause() {
        withController { mc ->
            if (mc.isPlaying) mc.pause() else mc.play()
        }
    }

    fun pause() {
        withController { mc ->
            mc.pause()
        }
    }

    fun seekTo(positionMs: Long) {
        withController { mc ->
            mc.seekTo(positionMs.coerceAtLeast(0L))
            _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
        }
    }

    fun skipNext() = withController { it.seekToNextMediaItem() }

    fun skipPrevious() = withController { mc ->
        if (mc.currentPosition > 3_000L) mc.seekTo(0L) else mc.seekToPreviousMediaItem()
    }

    fun toggleShuffle() = withController { mc ->
        mc.shuffleModeEnabled = !mc.shuffleModeEnabled
    }

    fun cycleRepeatMode() = withController { mc ->
        val next = when (mc.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        mc.repeatMode = next
    }

    fun setCrossfadeDurationSec(seconds: Int) {
        val clamped = seconds.coerceIn(0, 10)
        PlayerRuntimeConfig.crossfadeDurationSec = clamped
        _state.update { it.copy(crossfadeDurationSec = clamped) }
    }

    fun setSkipNonMusicEnabled(enabled: Boolean) {
        PlayerRuntimeConfig.skipNonMusicEnabled = enabled
        _state.update { it.copy(skipNonMusicEnabled = enabled) }
    }

    fun setEqEnabled(enabled: Boolean) {
        PlayerRuntimeConfig.audioEffectsManager.setEnabled(enabled)
    }

    fun selectEqPreset(preset: EqPreset) {
        PlayerRuntimeConfig.audioEffectsManager.selectPreset(preset)
    }

    fun setEqBandLevel(bandIndex: Int, levelMb: Int) {
        PlayerRuntimeConfig.audioEffectsManager.setBandLevel(bandIndex, levelMb)
    }

    fun setBassBoostStrength(strength: Int) {
        PlayerRuntimeConfig.audioEffectsManager.setBassBoostStrength(strength)
    }

    fun applyAudioEffectsConfig(
        enabled: Boolean,
        preset: EqPreset,
        bandLevelsMb: List<Int>,
        bassBoostStrength: Int,
    ) {
        PlayerRuntimeConfig.audioEffectsManager.applyConfig(
            enabled = enabled,
            preset = preset,
            bandLevelsMb = bandLevelsMb,
            bassBoostStrength = bassBoostStrength,
        )
    }

    fun clearSkippedNotice() {
        _state.update { it.copy(skippedNotice = null) }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        sleepTimerJob?.cancel()
        controller?.volume = 1f
        val duration = option.durationMs
        if (duration == null) {
            _state.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepTimerRemainingMs = null) }
            return
        }
        if (option == SleepTimerOption.END_OF_TRACK) {
            _state.update { it.copy(sleepTimerOption = option, sleepTimerRemainingMs = null) }
            return
        }
        val startDurationMs: Long = duration
        _state.update { it.copy(sleepTimerOption = option, sleepTimerRemainingMs = startDurationMs) }
        sleepTimerJob = scope.launch {
            val fadeWindowMs = 5_000L
            var remainingMs: Long = startDurationMs
            while (remainingMs > fadeWindowMs && isActive) {
                delay(1_000L)
                remainingMs -= 1_000L
                _state.update { it.copy(sleepTimerRemainingMs = remainingMs.coerceAtLeast(0L)) }
            }
            // Gentle 5-second fade-out before pausing.
            val fadeSteps = 25
            val stepMs = fadeWindowMs / fadeSteps
            var step = fadeSteps
            while (step > 0 && isActive) {
                val vol = step.toFloat() / fadeSteps.toFloat()
                controller?.volume = vol
                remainingMs = (remainingMs - stepMs).coerceAtLeast(0L)
                _state.update { it.copy(sleepTimerRemainingMs = remainingMs) }
                delay(stepMs)
                step--
            }
            if (isActive) {
                controller?.let { mc ->
                    mc.pause()
                    mc.volume = 1f
                }
                _state.update { it.copy(sleepTimerOption = SleepTimerOption.OFF, sleepTimerRemainingMs = null) }
            }
        }
    }

    fun retryCurrentTrack() {
        val trackId = _state.value.currentTrack?.id ?: return
        lastAutoRetriedTrackId = null
        PlayerRuntimeConfig.resetStreamRotation?.invoke(trackId)
        PlayerRuntimeConfig.invalidateStream?.invoke(trackId)
        _state.update { it.copy(errorMessage = null, isBuffering = true) }
        withController { mc ->
            if (_state.value.mediaMode == PlaybackMediaMode.VIDEO) {
                sendSwitchCommand(mc, PlaybackMediaMode.VIDEO, _state.value.videoQuality, forceRefresh = true)
            } else {
                mc.prepare()
                mc.play()
            }
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun markCachedIds(ids: Set<String>) {
        _state.update { it.copy(cachedTrackIds = ids) }
    }

    fun downloadOffline(
        track: PlayableTrack,
        onComplete: (Boolean) -> Unit = {},
    ) {
        if (track.id in _state.value.downloadingTrackIds) return
        _state.update { it.copy(downloadingTrackIds = it.downloadingTrackIds + track.id) }
        scope.launch {
            val result = runCatching {
                AetherCache.downloadTrack(appContext, track)
            }
            _state.update { st ->
                st.copy(
                    downloadingTrackIds = st.downloadingTrackIds - track.id,
                    cachedTrackIds = if (result.isSuccess) st.cachedTrackIds + track.id else st.cachedTrackIds,
                    errorMessage = result.exceptionOrNull()?.message?.let { "Offline save failed: $it" },
                )
            }
            onComplete(result.isSuccess)
        }
    }

    fun removeOffline(trackId: String) {
        scope.launch(Dispatchers.IO) {
            runCatching { AetherCache.removeTrack(appContext, trackId) }
            _state.update { it.copy(cachedTrackIds = it.cachedTrackIds - trackId) }
        }
    }

    fun totalCacheSizeBytes(): Long = runCatching { AetherCache.totalCacheBytes(appContext) }.getOrDefault(0L)

    fun release() {
        sleepTimerJob?.cancel()
        positionTickerJob?.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
        _mediaController.value = null
        scope.cancel()
    }

    private fun PlayableTrack.toMediaItem(): MediaItem {
        val extras = android.os.Bundle().apply {
            putBoolean("is_video", isVideo)
            channelId?.let { putString("channel_id", it) }
            localUri?.let { putString("local_uri", it) }
            durationMs?.takeIf { it > 0L }?.let { putLong("duration_ms", it) }
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(artworkUrl?.let(Uri::parse))
            .apply {
                durationMs?.takeIf { it > 0L }?.let { setDurationMs(it) }
            }
            .setExtras(extras)
            .build()
        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(internalUri)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun MediaItem.toPlayableTrack(): PlayableTrack {
        val extras = mediaMetadata.extras
        val metaDuration = mediaMetadata.durationMs?.takeIf { it > 0L }
            ?: extras?.getLong("duration_ms", 0L)?.takeIf { it > 0L }
        return PlayableTrack(
            id = mediaId,
            title = mediaMetadata.title?.toString().orEmpty().ifBlank { "Untitled" },
            artist = mediaMetadata.artist?.toString().orEmpty(),
            album = mediaMetadata.albumTitle?.toString(),
            durationMs = metaDuration,
            artworkUrl = mediaMetadata.artworkUri?.toString(),
            isVideo = extras?.getBoolean("is_video", false) ?: false,
            channelId = extras?.getString("channel_id"),
            localUri = extras?.getString("local_uri"),
        )
    }

    private fun mapRepeatMode(mode: Int): PlaybackRepeatMode = when (mode) {
        Player.REPEAT_MODE_ALL -> PlaybackRepeatMode.ALL
        Player.REPEAT_MODE_ONE -> PlaybackRepeatMode.ONE
        else -> PlaybackRepeatMode.OFF
    }
}
