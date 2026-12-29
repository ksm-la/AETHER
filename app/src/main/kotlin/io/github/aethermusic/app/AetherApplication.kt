package io.github.aethermusic.app

import android.app.Application
import io.github.aethermusic.app.data.db.AetherDatabase
import io.github.aethermusic.app.data.prefs.AccountSessionManager
import io.github.aethermusic.app.data.prefs.UserPreferences
import io.github.aethermusic.app.data.repository.AetherRepository
import io.github.aethermusic.innertube.InnerTubeClient
import io.github.aethermusic.innertube.model.AudioQuality
import io.github.aethermusic.player.CachingStreamResolver
import io.github.aethermusic.player.PlaybackController
import io.github.aethermusic.player.PlayerRuntimeConfig
import io.github.aethermusic.player.ResolvedStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.allowRgb565

class AetherApplication : Application(), SingletonImageLoader.Factory {
    lateinit var innerTubeClient: InnerTubeClient
        private set
    lateinit var database: AetherDatabase
        private set
    lateinit var preferences: UserPreferences
        private set
    lateinit var accountSessionManager: AccountSessionManager
        private set
    lateinit var repository: AetherRepository
        private set
    lateinit var playbackController: PlaybackController
        private set
    lateinit var qwenModelManager: io.github.aethermusic.intelligence.QwenModelManager
        private set
    lateinit var intelligenceEngine: io.github.aethermusic.intelligence.AetherIntelligenceEngine
        private set
    lateinit var appUpdateManager: io.github.aethermusic.app.update.AppUpdateManager
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var currentQuality: AudioQuality = AudioQuality.HIGH

    override fun onCreate() {
        super.onCreate()
        innerTubeClient = InnerTubeClient()
        database = AetherDatabase.getInstance(this)
        preferences = UserPreferences(this)
        accountSessionManager = AccountSessionManager(this)
        innerTubeClient.setAuth(accountSessionManager.session.value)
        appScope.launch {
            accountSessionManager.session.collect { auth ->
                innerTubeClient.setAuth(auth)
            }
        }
        repository = AetherRepository(innerTubeClient, database)
        playbackController = PlaybackController(this)
        qwenModelManager = io.github.aethermusic.intelligence.QwenModelManager(this)
        intelligenceEngine = io.github.aethermusic.intelligence.AetherIntelligenceEngine(qwenModelManager)
        appUpdateManager = io.github.aethermusic.app.update.AppUpdateManager(this)

        val failedClients = java.util.concurrent.ConcurrentHashMap<String, MutableSet<String>>()
        val activeClients = java.util.concurrent.ConcurrentHashMap<String, String>()
        val maxRotations = 4

        val cachingResolver = CachingStreamResolver(
            delegate = { trackId ->
                val excluded = failedClients[trackId]?.toSet().orEmpty()
                val result = repository.resolveStream(trackId, currentQuality, excluded)
                if (result.clientName.isNotBlank()) {
                    activeClients[trackId] = result.clientName
                }
                ResolvedStream(
                    url = result.selectedFormat.url,
                    mimeType = result.selectedFormat.mimeType,
                    expiresInSeconds = result.expiresInSeconds,
                    headers = result.requestHeaders,
                    clientName = result.clientName,
                )
            },
        )
        PlayerRuntimeConfig.streamResolver = cachingResolver
        PlayerRuntimeConfig.mediaBundleResolver = io.github.aethermusic.player.MediaBundleResolver { trackId, videoQuality, audioLanguageId ->
            val targetQuality = when (videoQuality) {
                io.github.aethermusic.player.VideoResolutionOption.AUTO -> io.github.aethermusic.innertube.model.VideoQuality.P720
                io.github.aethermusic.player.VideoResolutionOption.P1080 -> io.github.aethermusic.innertube.model.VideoQuality.P1080
                io.github.aethermusic.player.VideoResolutionOption.P720 -> io.github.aethermusic.innertube.model.VideoQuality.P720
                io.github.aethermusic.player.VideoResolutionOption.P480 -> io.github.aethermusic.innertube.model.VideoQuality.P480
                io.github.aethermusic.player.VideoResolutionOption.P360 -> io.github.aethermusic.innertube.model.VideoQuality.P360
            }
            // When user explicitly picks a dubbed/alternate language, use adaptive MergingMediaSource
            // so the exact selected audioTrack stream plays instead of the HLS default audio.
            val preferHlsFirst = videoQuality == io.github.aethermusic.player.VideoResolutionOption.AUTO &&
                audioLanguageId.isNullOrBlank()
            val tried = failedClients[trackId]?.toMutableSet() ?: mutableSetOf()
            var lastBundle: io.github.aethermusic.player.ResolvedMediaBundle? = null
            var lastError: Throwable? = null

            for (attempt in 0 until 5) {
                val res = runCatching { repository.resolveStream(trackId, currentQuality, tried) }
                val result = res.getOrNull()
                if (result == null) {
                    lastError = res.exceptionOrNull()
                    break
                }
                if (result.clientName.isNotBlank()) {
                    activeClients[trackId] = result.clientName
                }
                val chosenAudio = if (result.availableFormats.isNotEmpty()) {
                    io.github.aethermusic.innertube.parser.PlayerParser.selectFormat(
                        formats = result.availableFormats,
                        quality = currentQuality,
                        preferredAudioTrackId = audioLanguageId,
                    )
                } else {
                    result.selectedFormat
                }
                val audioStream = ResolvedStream(
                    url = chosenAudio.url,
                    mimeType = chosenAudio.mimeType,
                    expiresInSeconds = result.expiresInSeconds,
                    headers = result.requestHeaders,
                    clientName = result.clientName,
                )
                val mappedLanguages = result.availableAudioTracks.map { opt ->
                    io.github.aethermusic.player.AudioLanguageOption(
                        id = opt.id,
                        languageCode = opt.languageCode,
                        displayName = opt.displayName,
                        isDefault = opt.isDefault,
                        isAutoDubbed = opt.isAutoDubbed,
                    )
                }
                val chosenVideo = io.github.aethermusic.innertube.parser.PlayerParser
                    .selectVideoFormat(result.videoFormats, targetQuality, preferAvcMp4 = true)
                    ?: io.github.aethermusic.innertube.parser.PlayerParser
                        .selectVideoFormat(result.muxedFormats, targetQuality, preferAvcMp4 = true)
                val videoTrack = when {
                    preferHlsFirst && !result.hlsManifestUrl.isNullOrBlank() ->
                        io.github.aethermusic.player.ResolvedVideoTrack(
                            url = result.hlsManifestUrl!!,
                            mimeType = "application/x-mpegURL",
                            height = 720,
                            isHls = true,
                            headers = result.requestHeaders,
                        )
                    chosenVideo != null -> io.github.aethermusic.player.ResolvedVideoTrack(
                        url = chosenVideo.url,
                        mimeType = chosenVideo.mimeType,
                        height = chosenVideo.height,
                        isMuxed = chosenVideo.isMuxed,
                        headers = result.requestHeaders,
                    )
                    !result.hlsManifestUrl.isNullOrBlank() -> io.github.aethermusic.player.ResolvedVideoTrack(
                        url = result.hlsManifestUrl!!,
                        mimeType = "application/x-mpegURL",
                        height = 720,
                        isHls = true,
                        headers = result.requestHeaders,
                    )
                    else -> null
                }
                val heights = (result.videoFormats + result.muxedFormats)
                    .map { it.height }
                    .filter { it in 240..1080 }
                    .distinct()
                    .sortedDescending()
                val bundle = io.github.aethermusic.player.ResolvedMediaBundle(
                    audio = audioStream,
                    video = videoTrack,
                    availableHeights = heights,
                    availableLanguages = mappedLanguages,
                    selectedLanguageId = chosenAudio.audioTrackId
                        ?: mappedLanguages.firstOrNull { it.isDefault }?.id,
                )
                lastBundle = bundle
                val matchesRequestedLang = audioLanguageId.isNullOrBlank() ||
                    chosenAudio.audioTrackId == audioLanguageId ||
                    mappedLanguages.any { it.id == audioLanguageId }
                if (videoTrack != null && matchesRequestedLang) {
                    return@MediaBundleResolver bundle
                }
                if (result.clientName.isNotBlank()) {
                    tried.add(result.clientName)
                } else {
                    break
                }
            }
            lastBundle ?: throw (lastError ?: IllegalStateException("Unable to resolve video stream for $trackId"))
        }
        PlayerRuntimeConfig.invalidateStream = { trackId -> cachingResolver.invalidate(trackId) }
        PlayerRuntimeConfig.activeStreamClient = { trackId -> activeClients[trackId] }
        PlayerRuntimeConfig.resetStreamRotation = { trackId ->
            failedClients.remove(trackId)
            activeClients.remove(trackId)
        }
        PlayerRuntimeConfig.rotateStreamClient = { trackId ->
            val failed = failedClients.getOrPut(trackId) {
                java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap())
            }
            val current = activeClients[trackId]
            if (!current.isNullOrBlank()) {
                failed.add(current)
            }
            if (failed.size <= maxRotations) {
                cachingResolver.invalidate(trackId)
                true
            } else {
                false
            }
        }

        appScope.launch {
            preferences.audioQuality.collect { quality ->
                currentQuality = quality
            }
        }
        appScope.launch {
            val snap = preferences.currentSnapshot()
            playbackController.setCrossfadeDurationSec(snap.crossfadeDurationSec)
            playbackController.setSkipNonMusicEnabled(snap.skipNonMusicEnabled)
            val preset = io.github.aethermusic.player.EqPreset.entries
                .firstOrNull { it.name == snap.eqPreset }
                ?: io.github.aethermusic.player.EqPreset.FLAT
            playbackController.applyAudioEffectsConfig(
                enabled = snap.eqEnabled,
                preset = preset,
                bandLevelsMb = snap.eqBandLevelsMb,
                bassBoostStrength = snap.bassBoostStrength,
            )
        }
        playbackController.connect()
        io.github.aethermusic.app.notifications.NotificationCheckEngine.ensureChannel(this)
        io.github.aethermusic.app.notifications.NotificationCheckEngine.schedulePeriodicChecks(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.12)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("aether_image_cache"))
                    .maxSizeBytes(64L * 1024L * 1024L)
                    .build()
            }
            .allowRgb565(true)
            .build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN || level >= TRIM_MEMORY_RUNNING_LOW) {
            intelligenceEngine.unloadModel()
        }
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            io.github.aethermusic.app.ui.glass.clearAmbientPaletteCache()
            SingletonImageLoader.get(this).memoryCache?.trimToSize(0)
        }
    }
}
