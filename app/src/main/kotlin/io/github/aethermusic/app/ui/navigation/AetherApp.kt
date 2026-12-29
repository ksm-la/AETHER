package io.github.aethermusic.app.ui.navigation

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.aethermusic.app.data.backup.PlaylistBackupManager
import io.github.aethermusic.app.data.prefs.AccountSessionManager
import io.github.aethermusic.app.data.prefs.UserPreferences
import io.github.aethermusic.app.data.repository.AetherRepository
import io.github.aethermusic.app.data.repository.toPlayableTrack
import io.github.aethermusic.app.notifications.NotificationCheckEngine
import io.github.aethermusic.app.notifications.NotificationDeepLink
import io.github.aethermusic.app.ui.components.AboutDisclaimerBottomSheet
import io.github.aethermusic.app.ui.components.AccountSignInSheet
import io.github.aethermusic.app.ui.components.AddToPlaylistDialog
import io.github.aethermusic.app.ui.components.AetherGlassSnackbarHost
import io.github.aethermusic.app.ui.components.AetherIntelligenceSheet
import io.github.aethermusic.app.ui.components.AudioStudioBottomSheet
import io.github.aethermusic.app.ui.components.DisclaimerContext
import io.github.aethermusic.app.ui.components.DisclaimerGlassDialog
import io.github.aethermusic.app.ui.components.DownloadPickerBottomSheet
import io.github.aethermusic.app.ui.components.EqualizerBottomSheet
import io.github.aethermusic.app.ui.components.HistoryCenterSheet
import io.github.aethermusic.app.ui.components.NotificationCenterSheet
import io.github.aethermusic.app.ui.components.PrivateDownloadManagerSheet
import io.github.aethermusic.app.BuildConfig
import io.github.aethermusic.app.ui.components.AppUpdatesBottomSheet
import io.github.aethermusic.app.ui.components.SettingsBottomSheet
import io.github.aethermusic.app.ui.components.SupportPopupDialog
import io.github.aethermusic.app.ui.components.UpdateAvailableGlassDialog
import io.github.aethermusic.app.update.AppUpdateManager
import io.github.aethermusic.app.update.InstallLaunchResult
import io.github.aethermusic.app.update.SupportPopupPolicy
import io.github.aethermusic.app.update.UpdateStatus
import io.github.aethermusic.app.ui.glass.AetherDestination
import io.github.aethermusic.app.ui.glass.AmbientMeshBackground
import io.github.aethermusic.app.ui.glass.LiquidGlassMiniPlayer
import io.github.aethermusic.app.ui.glass.LiquidGlassNavBar
import io.github.aethermusic.app.ui.glass.LiquidGlassNavRail
import io.github.aethermusic.app.ui.glass.ModeSwitcherPill
import io.github.aethermusic.app.ui.glass.rememberAmbientPalette
import io.github.aethermusic.app.ui.screens.ArtistScreen
import io.github.aethermusic.app.ui.screens.ChannelScreen
import io.github.aethermusic.app.ui.screens.HomeScreen
import io.github.aethermusic.app.ui.screens.LibraryScreen
import io.github.aethermusic.app.ui.screens.NowPlayingSheet
import io.github.aethermusic.app.ui.screens.SearchScreen
import io.github.aethermusic.app.ui.screens.ShortsScreen
import io.github.aethermusic.app.ui.screens.VideoHomeScreen
import io.github.aethermusic.app.ui.screens.VideoSearchScreen
import io.github.aethermusic.app.viewmodel.AetherIntelligenceViewModel
import io.github.aethermusic.app.viewmodel.AetherStudioViewModel
import io.github.aethermusic.app.viewmodel.ArtistViewModel
import io.github.aethermusic.app.viewmodel.ChannelViewModel
import io.github.aethermusic.app.viewmodel.HomeViewModel
import io.github.aethermusic.app.viewmodel.LibraryViewModel
import io.github.aethermusic.app.viewmodel.NotificationsViewModel
import io.github.aethermusic.app.viewmodel.PlayerViewModel
import io.github.aethermusic.app.viewmodel.SearchViewModel
import io.github.aethermusic.innertube.model.AppContentMode
import io.github.aethermusic.innertube.model.MediaItemType
import io.github.aethermusic.intelligence.AetherIntelligenceEngine
import io.github.aethermusic.intelligence.QwenModelManager
import io.github.aethermusic.player.PlayableTrack
import io.github.aethermusic.player.PlaybackController
import io.github.aethermusic.player.PlaybackMediaMode
import io.github.aethermusic.player.downloader.PrivateOfflineDownloader
import io.github.aethermusic.player.dsp.PcmBitDepthPreference
import io.github.aethermusic.player.dsp.StreamingQualityMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun AetherApp(
    repository: AetherRepository,
    preferences: UserPreferences,
    accountSessionManager: AccountSessionManager,
    playbackController: PlaybackController,
    qwenModelManager: QwenModelManager,
    intelligenceEngine: AetherIntelligenceEngine,
    appUpdateManager: AppUpdateManager,
    deepLinkFlow: StateFlow<NotificationDeepLink?> = remember { MutableStateFlow(null) },
    onConsumeDeepLink: () -> Unit = {},
    onToggleFullscreenLandscape: (Boolean) -> Unit = {},
    onRequestPip: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val homeViewModel = remember { HomeViewModel(repository) }
    val searchViewModel = remember { SearchViewModel(repository) }
    val channelViewModel = remember { ChannelViewModel(repository) }
    val artistViewModel = remember { ArtistViewModel(repository) }
    val libraryViewModel = remember { LibraryViewModel(repository, preferences, playbackController) }
    val notificationsViewModel = remember { NotificationsViewModel(repository, preferences) }
    val studioViewModel = remember { AetherStudioViewModel(context, repository, preferences, playbackController) }
    val playerViewModel = remember { PlayerViewModel(repository, preferences, playbackController) }
    val intelligenceViewModel = remember {
        AetherIntelligenceViewModel(repository, preferences, playbackController, qwenModelManager, intelligenceEngine)
    }

    val musicHomeState by homeViewModel.musicState.collectAsStateWithLifecycle()
    val videoHomeState by homeViewModel.videoState.collectAsStateWithLifecycle()
    val musicSearchState by searchViewModel.musicState.collectAsStateWithLifecycle()
    val videoSearchState by searchViewModel.videoState.collectAsStateWithLifecycle()
    val channelState by channelViewModel.state.collectAsStateWithLifecycle()
    val artistState by artistViewModel.state.collectAsStateWithLifecycle()
    val libraryState by libraryViewModel.state.collectAsStateWithLifecycle()
    val notificationsState by notificationsViewModel.state.collectAsStateWithLifecycle()
    val spatialConfig by studioViewModel.spatialConfig.collectAsStateWithLifecycle()
    val tenBandEqConfig by studioViewModel.tenBandEqConfig.collectAsStateWithLifecycle()
    val lifelikeConfig by studioViewModel.lifelikeConfig.collectAsStateWithLifecycle()
    val telemetry by studioViewModel.telemetry.collectAsStateWithLifecycle()
    val shorts by studioViewModel.shorts.collectAsStateWithLifecycle()
    val shortsFeedLabel by studioViewModel.shortsFeedLabel.collectAsStateWithLifecycle()
    val isLoadingShorts by studioViewModel.isLoadingShorts.collectAsStateWithLifecycle()
    val isLoadingMoreShorts by studioViewModel.isLoadingMoreShorts.collectAsStateWithLifecycle()
    val hasMoreShorts by studioViewModel.hasMoreShorts.collectAsStateWithLifecycle()
    val shortsError by studioViewModel.shortsError.collectAsStateWithLifecycle()
    val shortComments by studioViewModel.shortComments.collectAsStateWithLifecycle()
    val isLoadingShortComments by studioViewModel.isLoadingShortComments.collectAsStateWithLifecycle()
    val shortsEnabled by studioViewModel.shortsEnabled.collectAsStateWithLifecycle()
    val personalizationEnabled by studioViewModel.personalizationEnabled.collectAsStateWithLifecycle()
    val preferredLanguages by studioViewModel.preferredLanguages.collectAsStateWithLifecycle()
    val musicHistory by studioViewModel.musicHistory.collectAsStateWithLifecycle()
    val videoHistory by studioViewModel.videoHistory.collectAsStateWithLifecycle()
    val shortsHistory by studioViewModel.shortsHistory.collectAsStateWithLifecycle()
    val historyPaused by studioViewModel.historyPaused.collectAsStateWithLifecycle()
    val isSyncingHistory by studioViewModel.isSyncingHistory.collectAsStateWithLifecycle()
    val historySyncMessage by studioViewModel.historySyncMessage.collectAsStateWithLifecycle()
    val historySyncError by studioViewModel.historySyncError.collectAsStateWithLifecycle()
    val dismissedShortIds by studioViewModel.dismissedShortIds.collectAsStateWithLifecycle()
    val showLessCreators by studioViewModel.showLessCreators.collectAsStateWithLifecycle()
    val wifiOnlyDownloads by studioViewModel.wifiOnlyDownloads.collectAsStateWithLifecycle()
    val wifiQualityRaw by studioViewModel.wifiQualityMode.collectAsStateWithLifecycle()
    val mobileQualityRaw by studioViewModel.mobileQualityMode.collectAsStateWithLifecycle()
    val pcmBitDepthRaw by studioViewModel.pcmBitDepthPref.collectAsStateWithLifecycle()
    val privateJobs by studioViewModel.privateJobs.collectAsStateWithLifecycle()
    val studioStatus by studioViewModel.statusMessage.collectAsStateWithLifecycle()
    val aiModelState by intelligenceViewModel.modelState.collectAsStateWithLifecycle()
    val aiRuntimeStatus by intelligenceViewModel.runtimeStatus.collectAsStateWithLifecycle()
    val aiTelemetry by intelligenceViewModel.telemetry.collectAsStateWithLifecycle()
    val aiAutoplayEnabled by intelligenceViewModel.aiAutoplayEnabled.collectAsStateWithLifecycle()
    val aiUseOfflineModel by intelligenceViewModel.aiUseOfflineModel.collectAsStateWithLifecycle()
    val aiPreferredGenres by intelligenceViewModel.preferredGenres.collectAsStateWithLifecycle()
    val aiMixes by intelligenceViewModel.mixes.collectAsStateWithLifecycle()
    val isBuildingAiMixes by intelligenceViewModel.isBuildingMixes.collectAsStateWithLifecycle()
    val aiNextSuggestion by intelligenceViewModel.nextSuggestion.collectAsStateWithLifecycle()
    val aiStatusMessage by intelligenceViewModel.statusMessage.collectAsStateWithLifecycle()
    val playbackState by playerViewModel.playbackState.collectAsStateWithLifecycle()
    val mediaController by playerViewModel.mediaController.collectAsStateWithLifecycle()
    val lyricsState by playerViewModel.lyricsState.collectAsStateWithLifecycle()
    val watchState by playerViewModel.watchState.collectAsStateWithLifecycle()
    val audioQuality by playerViewModel.audioQuality.collectAsStateWithLifecycle()
    val accountSession by accountSessionManager.session.collectAsStateWithLifecycle()
    val disclaimerAccepted by preferences.disclaimerAccepted.collectAsStateWithLifecycle(initialValue = null)
    val downloadDisclaimerAccepted by preferences.downloadDisclaimerAccepted.collectAsStateWithLifecycle(initialValue = null)
    val pendingDeepLink by deepLinkFlow.collectAsStateWithLifecycle()

    var hasNotificationPermission by remember {
        mutableStateOf(NotificationCheckEngine.hasSystemPermission(context))
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotificationPermission = granted
        scope.launch {
            snackbarHostState.showSnackbar(
                if (granted) "Notifications enabled for periodic release alerts"
                else "Notifications remain off — updates still appear in Inbox",
            )
        }
    }

    val ambientPalette = rememberAmbientPalette(playbackState.currentTrack?.artworkUrl)
    val likedIds = remember(libraryState.likedTracks) {
        libraryState.likedTracks.map { it.id }.toSet()
    }
    val subscribedIds = remember(libraryState.subscribedChannels) {
        libraryState.subscribedChannels.map { it.channelId }.toSet()
    }

    var contentMode by remember { mutableStateOf(AppContentMode.MUSIC) }
    var musicDestination by remember { mutableStateOf(AetherDestination.HOME) }
    var videoDestination by remember { mutableStateOf(AetherDestination.HOME) }
    val selectedDestination = if (contentMode == AppContentMode.MUSIC) musicDestination else videoDestination

    var showSplash by remember { mutableStateOf(true) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var scrollSettingsToSupport by remember { mutableStateOf(false) }
    var showUpdatesSheet by remember { mutableStateOf(false) }
    var showUpdateAvailableDialog by remember { mutableStateOf(false) }
    var supportDismissedThisSession by remember { mutableStateOf(false) }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var showIntelligenceSheet by remember { mutableStateOf(false) }
    var showAudioStudioSheet by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var historyInitialTab by remember { mutableStateOf(0) }
    var showPrivateDownloadsSheet by remember { mutableStateOf(false) }
    var showShortsOverlay by remember { mutableStateOf(false) }
    var showSignInSheet by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showAboutDisclaimerSheet by remember { mutableStateOf(false) }
    var pendingDownloadTrack by remember { mutableStateOf<PlayableTrack?>(null) }
    var downloadPickerTrack by remember { mutableStateOf<PlayableTrack?>(null) }
    var playlistDialogTrack by remember { mutableStateOf<PlayableTrack?>(null) }

    val updateState by appUpdateManager.state.collectAsStateWithLifecycle()
    val supportDontShowAgain by preferences.supportDontShowAgain.collectAsStateWithLifecycle(initialValue = null)
    val supportLastShownVersionCode by preferences.supportLastShownVersionCode.collectAsStateWithLifecycle(initialValue = null)
    val updateAutoCheckEnabled by preferences.updateAutoCheckEnabled.collectAsStateWithLifecycle(initialValue = true)
    val updateWifiOnly by preferences.updateWifiOnly.collectAsStateWithLifecycle(initialValue = true)
    val updateLastCheckedMs by preferences.updateLastCheckedMs.collectAsStateWithLifecycle(initialValue = 0L)
    val updateRepoSlug by preferences.updateRepoSlug.collectAsStateWithLifecycle(initialValue = BuildConfig.GITHUB_RELEASES_REPO)

    LaunchedEffect(updateAutoCheckEnabled, updateWifiOnly, updateRepoSlug) {
        appUpdateManager.configure(
            autoCheckEnabled = updateAutoCheckEnabled,
            wifiOnly = updateWifiOnly,
            repoSlug = updateRepoSlug,
        )
    }

    LaunchedEffect(updateLastCheckedMs) {
        appUpdateManager.setLastCheckedMs(updateLastCheckedMs)
    }

    // Battery-efficient throttled automatic GitHub Releases check (at most once every 6 hours)
    LaunchedEffect(showSplash, updateAutoCheckEnabled, updateRepoSlug) {
        if (!showSplash && updateAutoCheckEnabled) {
            appUpdateManager.checkForUpdates(
                isAutomatic = true,
                onPersistLastChecked = { ts -> scope.launch { preferences.setUpdateLastCheckedMs(ts) } },
                onUpdateAvailable = {
                    if (!showUpdatesSheet) {
                        showUpdateAvailableDialog = true
                    }
                },
            )
        }
    }

    val shouldShowSupportPopup = supportDontShowAgain != null &&
        supportLastShownVersionCode != null &&
        SupportPopupPolicy.shouldShow(
            currentVersionCode = BuildConfig.VERSION_CODE,
            lastShownVersionCode = supportLastShownVersionCode!!,
            dontShowAgain = supportDontShowAgain!!,
            disclaimerAccepted = disclaimerAccepted == true,
            isSplashVisible = showSplash,
            isPlaying = playbackState.isPlaying,
            alreadyDismissedThisSession = supportDismissedThisSession,
            isUpdatePromptVisible = showUpdateAvailableDialog || showUpdatesSheet,
        )

    val updateSubtitleLabel = when (updateState.status) {
        UpdateStatus.UPDATE_AVAILABLE -> "Update available: v${updateState.latestRelease?.versionName.orEmpty()}"
        UpdateStatus.READY_TO_INSTALL -> "Verified update ready: v${updateState.latestRelease?.versionName.orEmpty()}"
        UpdateStatus.DOWNLOADING -> "Downloading update (${(updateState.progress * 100).toInt()}%)"
        UpdateStatus.CHECKING -> "Checking GitHub Releases..."
        UpdateStatus.UP_TO_DATE -> "Up to date • v${updateState.installedVersionName}"
        else -> "v${updateState.installedVersionName} • Check GitHub Releases"
    }

    val aiStatusSummaryLabel = when {
        aiModelState.isInstalled && aiUseOfflineModel -> "Qwen2.5 Offline (${aiRuntimeStatus.label})"
        aiModelState.isInstalled -> "Standard Local (Qwen paused)"
        else -> "Standard Local"
    }

    val activeContentType = when {
        showShortsOverlay -> io.github.aethermusic.app.data.db.HistoryEntryEntity.CONTENT_TYPE_SHORT
        playbackState.mediaMode == PlaybackMediaMode.VIDEO -> io.github.aethermusic.app.data.db.HistoryEntryEntity.CONTENT_TYPE_VIDEO
        else -> io.github.aethermusic.app.data.db.HistoryEntryEntity.CONTENT_TYPE_MUSIC
    }

    LaunchedEffect(showAudioStudioSheet) {
        io.github.aethermusic.player.PlayerRuntimeConfig.telemetryUiActive = showAudioStudioSheet
    }

    LaunchedEffect(playbackState.currentTrack?.id, activeContentType) {
        val current = playbackState.currentTrack ?: return@LaunchedEffect
        studioViewModel.recordPlay(current, activeContentType, playbackState.positionMs)
        io.github.aethermusic.player.PlayerRuntimeConfig.activeSourceLabel = current.sourceLabel
        io.github.aethermusic.player.PlayerRuntimeConfig.dspProcessor.sourcePermitsDsp = current.isDspPermitted
    }

    // Periodically save playback progress (every 12s while playing, plus on pause) for Resume Playback
    LaunchedEffect(playbackState.currentTrack?.id, activeContentType, playbackState.isPlaying, historyPaused) {
        val current = playbackState.currentTrack ?: return@LaunchedEffect
        if (historyPaused) return@LaunchedEffect
        if (!playbackState.isPlaying) {
            if (playbackState.positionMs >= 2_000L) {
                studioViewModel.updateHistoryProgress(current.id, activeContentType, playbackState.positionMs, playbackState.durationMs.takeIf { it > 0L })
            }
            return@LaunchedEffect
        }
        while (true) {
            kotlinx.coroutines.delay(12_000L)
            val st = playerViewModel.playbackState.value
            val tr = st.currentTrack ?: break
            if (tr.id == current.id && st.positionMs >= 2_000L) {
                studioViewModel.updateHistoryProgress(tr.id, activeContentType, st.positionMs, st.durationMs.takeIf { it > 0L })
            }
        }
    }

    LaunchedEffect(studioStatus) {
        studioStatus?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            studioViewModel.clearStatus()
        }
    }

    LaunchedEffect(aiStatusMessage) {
        aiStatusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            intelligenceViewModel.clearStatus()
        }
    }

    // Rank next track locally (and append via Smart Autoplay when reaching the end of the Music queue)
    LaunchedEffect(
        playbackState.currentTrack?.id,
        playbackState.currentIndex,
        playbackState.queue.size,
        playbackState.mediaMode,
        aiAutoplayEnabled,
        showShortsOverlay,
    ) {
        val current = playbackState.currentTrack ?: return@LaunchedEffect
        if (current.isLocal || showShortsOverlay || playbackState.mediaMode != PlaybackMediaMode.AUDIO) {
            return@LaunchedEffect
        }
        val atEndOfQueue = playbackState.queue.isNotEmpty() && playbackState.currentIndex == playbackState.queue.lastIndex
        intelligenceViewModel.recommendNextForQueue(
            currentTrack = current,
            queue = playbackState.queue,
            forceAutoplayAppend = atEndOfQueue && aiAutoplayEnabled,
        )
    }

    // Open media when user taps a system notification
    LaunchedEffect(pendingDeepLink) {
        val link = pendingDeepLink ?: return@LaunchedEffect
        link.notificationId?.let { notificationsViewModel.markRead(it) }
        val track = PlayableTrack(
            id = link.mediaId,
            title = link.title,
            artist = link.channelName,
            artworkUrl = link.thumbnailUrl,
            isVideo = link.isVideo,
            channelId = link.channelId,
        )
        val mode = if (link.isVideo) PlaybackMediaMode.VIDEO else PlaybackMediaMode.AUDIO
        contentMode = if (link.isVideo) AppContentMode.VIDEO else AppContentMode.MUSIC
        playerViewModel.playSingle(track, mode)
        showNowPlaying = true
        onConsumeDeepLink()
    }

    // Opportunistic battery-friendly throttled check on app open (respects 15m throttle)
    LaunchedEffect(showSplash, accountSession) {
        if (!showSplash) {
            notificationsViewModel.checkNow(context, force = false)
        }
    }

    LaunchedEffect(notificationsState.statusMessage) {
        notificationsState.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            notificationsViewModel.clearStatus()
        }
    }

    fun setDestination(dest: AetherDestination) {
        if (contentMode == AppContentMode.MUSIC) {
            musicDestination = dest
        } else {
            videoDestination = dest
        }
    }

    fun requestDownload(track: PlayableTrack) {
        if (downloadDisclaimerAccepted == true) {
            downloadPickerTrack = track
        } else {
            pendingDownloadTrack = track
        }
    }

    // SAF one-tap JSON backup export/import launchers (`aether_backup.json`)
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val jsonText = libraryViewModel.buildBackupJson()
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(jsonText.toByteArray(Charsets.UTF_8))
                }
                snackbarHostState.showSnackbar("Backup exported (${PlaylistBackupManager.DEFAULT_FILENAME})")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.bufferedReader(Charsets.UTF_8).readText()
                }
                if (!raw.isNullOrBlank()) {
                    libraryViewModel.restoreBackupJson(raw)
                }
            }
        }
    }

    LaunchedEffect(libraryState.statusMessage) {
        libraryState.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            libraryViewModel.clearStatus()
        }
    }

    LaunchedEffect(playbackState.skippedNotice) {
        playbackState.skippedNotice?.let { notice ->
            snackbarHostState.showSnackbar(notice)
            playerViewModel.clearSkippedNotice()
        }
    }

    // First-launch mandatory frosted-glass legal disclaimer (wait for splash & DataStore load)
    if (!showSplash && disclaimerAccepted == false) {
        DisclaimerGlassDialog(
            context = DisclaimerContext.FIRST_LAUNCH,
            accentColor = ambientPalette.accent,
            onAgree = {
                scope.launch {
                    preferences.setDisclaimerAccepted(true)
                }
            },
        )
    } else {
        // One-time notice before the user's first "Download to Device" action
        pendingDownloadTrack?.let { target ->
            DisclaimerGlassDialog(
                context = DisclaimerContext.DOWNLOAD_TO_DEVICE,
                accentColor = ambientPalette.accent,
                targetTrackTitle = target.title,
                onAgree = {
                    pendingDownloadTrack = null
                    downloadPickerTrack = target
                    scope.launch {
                        preferences.setDownloadDisclaimerAccepted(true)
                    }
                },
                onCancel = { pendingDownloadTrack = null },
            )
        }
    }

    downloadPickerTrack?.let { target ->
        DownloadPickerBottomSheet(
            track = target,
            accentColor = ambientPalette.accent,
            onDismiss = { downloadPickerTrack = null },
            onStartDownload = { mediaType, quality ->
                libraryViewModel.downloadToMediaStore(context, target, mediaType, quality)
            },
        )
    }

    if (showSettingsSheet) {
        SettingsBottomSheet(
            accountSession = accountSession,
            crossfadeDurationSec = playbackState.crossfadeDurationSec,
            skipNonMusicEnabled = playbackState.skipNonMusicEnabled,
            audioQuality = audioQuality,
            globalNotificationMode = notificationsState.globalMode,
            unreadNotificationCount = notificationsState.unreadCount,
            shortsEnabled = shortsEnabled,
            personalizationEnabled = personalizationEnabled,
            intelligenceSubtitle = aiStatusSummaryLabel,
            updateSubtitle = updateSubtitleLabel,
            scrollToSupport = scrollSettingsToSupport,
            accentColor = ambientPalette.accent,
            onDismiss = {
                scrollSettingsToSupport = false
                showSettingsSheet = false
            },
            onOpenSignIn = {
                showSettingsSheet = false
                showSignInSheet = true
            },
            onSignOut = {
                accountSessionManager.clearSession()
                repository.innerTube.setAuth(null)
                showSettingsSheet = false
                libraryViewModel.showMessage("Signed out")
                homeViewModel.refreshMusic()
                homeViewModel.refreshVideo()
            },
            onSyncSubscriptions = {
                showSettingsSheet = false
                libraryViewModel.syncSubscriptions()
            },
            onCrossfadeChange = playerViewModel::setCrossfadeDurationSec,
            onSkipNonMusicChange = playerViewModel::setSkipNonMusicEnabled,
            onAudioQualityChange = playerViewModel::setAudioQuality,
            onGlobalNotificationModeChange = notificationsViewModel::setGlobalMode,
            onOpenNotifications = {
                showSettingsSheet = false
                hasNotificationPermission = NotificationCheckEngine.hasSystemPermission(context)
                showNotificationsSheet = true
            },
            onOpenIntelligence = {
                showSettingsSheet = false
                showIntelligenceSheet = true
            },
            onOpenAudioStudio = {
                showSettingsSheet = false
                showAudioStudioSheet = true
            },
            onOpenHistory = {
                showSettingsSheet = false
                historyInitialTab = if (contentMode == AppContentMode.VIDEO) 1 else 0
                showHistorySheet = true
            },
            onOpenPrivateDownloads = {
                showSettingsSheet = false
                showPrivateDownloadsSheet = true
            },
            onShortsEnabledChange = { en ->
                studioViewModel.setShortsEnabled(en)
                if (!en) showShortsOverlay = false
            },
            onPersonalizationEnabledChange = studioViewModel::setPersonalizationEnabled,
            onOpenEqualizer = {
                showSettingsSheet = false
                showAudioStudioSheet = true
            },
            onExportBackup = {
                showSettingsSheet = false
                exportLauncher.launch(PlaylistBackupManager.DEFAULT_FILENAME)
            },
            onImportBackup = {
                showSettingsSheet = false
                importLauncher.launch(arrayOf("application/json", "*/*"))
            },
            onOpenUpdates = {
                showSettingsSheet = false
                showUpdatesSheet = true
            },
            onStarOnGitHub = {
                runCatching {
                    val repoUrl = "https://github.com/${updateState.repoSlug.ifBlank { BuildConfig.GITHUB_RELEASES_REPO }}"
                    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(repoUrl))
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                }.onFailure {
                    scope.launch { snackbarHostState.showSnackbar("Unable to open GitHub in browser.") }
                }
            },
            onShareApp = {
                runCatching {
                    val repoUrl = "https://github.com/${updateState.repoSlug.ifBlank { BuildConfig.GITHUB_RELEASES_REPO }}"
                    val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(
                            android.content.Intent.EXTRA_TEXT,
                            "Check out AETHER — an open-source Android music & video player with Liquid Glass UI, offline AI, and zero ads: $repoUrl",
                        )
                    }
                    context.startActivity(android.content.Intent.createChooser(sendIntent, "Share AETHER"))
                }.onFailure {
                    scope.launch { snackbarHostState.showSnackbar("Unable to open share sheet.") }
                }
            },
            onOpenAboutDisclaimer = {
                showSettingsSheet = false
                showAboutDisclaimerSheet = true
            },
        )
    }

    if (showUpdatesSheet) {
        AppUpdatesBottomSheet(
            state = updateState,
            accentColor = ambientPalette.accent,
            onCheckNow = {
                appUpdateManager.checkForUpdates(
                    isAutomatic = false,
                    onPersistLastChecked = { ts -> scope.launch { preferences.setUpdateLastCheckedMs(ts) } },
                )
            },
            onStartOrResumeDownload = appUpdateManager::startOrResumeDownload,
            onPauseDownload = appUpdateManager::pauseDownload,
            onRetryDownload = appUpdateManager::retryDownload,
            onCancelDownload = appUpdateManager::cancelDownload,
            onInstallUpdate = {
                when (appUpdateManager.installVerifiedApk(context)) {
                    InstallLaunchResult.LAUNCHED_SYSTEM_INSTALLER -> {
                        scope.launch { snackbarHostState.showSnackbar("Opening Android installer confirmation...") }
                    }
                    InstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION -> {
                        appUpdateManager.openInstallUnknownAppsSettings(context)
                        scope.launch { snackbarHostState.showSnackbar("Allow \"Install unknown apps\" for Aether, then tap Install Update again.") }
                    }
                    InstallLaunchResult.MISSING_OR_INVALID_APK -> {
                        scope.launch { snackbarHostState.showSnackbar("APK verification failed — please re-download.") }
                    }
                    InstallLaunchResult.LAUNCH_ERROR -> {
                        scope.launch { snackbarHostState.showSnackbar("Unable to launch Android package installer.") }
                    }
                }
            },
            onToggleAutoCheck = { en ->
                scope.launch { preferences.setUpdateAutoCheckEnabled(en) }
            },
            onToggleWifiOnly = { wifi ->
                scope.launch { preferences.setUpdateWifiOnly(wifi) }
            },
            onSaveRepoSlug = { slug ->
                scope.launch {
                    preferences.setUpdateRepoSlug(slug)
                    snackbarHostState.showSnackbar("Release source updated to $slug")
                }
            },
            onDismiss = { showUpdatesSheet = false },
        )
    }

    if (showUpdateAvailableDialog && updateState.latestRelease != null && !showUpdatesSheet) {
        UpdateAvailableGlassDialog(
            installedVersionName = updateState.installedVersionName,
            release = updateState.latestRelease!!,
            accentColor = ambientPalette.accent,
            onUpdateNow = {
                showUpdateAvailableDialog = false
                showUpdatesSheet = true
                if (updateState.status == UpdateStatus.UPDATE_AVAILABLE || updateState.status == UpdateStatus.PAUSED) {
                    appUpdateManager.startOrResumeDownload()
                }
            },
            onLater = {
                showUpdateAvailableDialog = false
            },
        )
    }

    if (shouldShowSupportPopup) {
        SupportPopupDialog(
            isPostUpdate = (supportLastShownVersionCode ?: -1) > 0,
            installedVersionName = BuildConfig.VERSION_NAME,
            accentColor = ambientPalette.accent,
            onStarOnGitHub = {
                supportDismissedThisSession = true
                scope.launch {
                    preferences.setSupportLastShownVersionCode(BuildConfig.VERSION_CODE)
                }
                runCatching {
                    val repoUrl = "https://github.com/${updateState.repoSlug.ifBlank { BuildConfig.GITHUB_RELEASES_REPO }}"
                    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(repoUrl))
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                }.onFailure {
                    scope.launch { snackbarHostState.showSnackbar("Unable to open GitHub in browser.") }
                }
            },
            onShareApp = {
                supportDismissedThisSession = true
                scope.launch {
                    preferences.setSupportLastShownVersionCode(BuildConfig.VERSION_CODE)
                }
                runCatching {
                    val repoUrl = "https://github.com/${updateState.repoSlug.ifBlank { BuildConfig.GITHUB_RELEASES_REPO }}"
                    val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(
                            android.content.Intent.EXTRA_TEXT,
                            "Check out AETHER — an open-source Android music & video player with Liquid Glass UI, offline AI, and zero ads: $repoUrl",
                        )
                    }
                    context.startActivity(android.content.Intent.createChooser(sendIntent, "Share AETHER"))
                }.onFailure {
                    scope.launch { snackbarHostState.showSnackbar("Unable to open share sheet.") }
                }
            },
            onMaybeLater = {
                supportDismissedThisSession = true
                scope.launch {
                    preferences.setSupportLastShownVersionCode(BuildConfig.VERSION_CODE)
                }
            },
            onDontShowAgain = {
                supportDismissedThisSession = true
                scope.launch {
                    preferences.setSupportDontShowAgain(true)
                    preferences.setSupportLastShownVersionCode(BuildConfig.VERSION_CODE)
                }
            },
        )
    }

    if (showIntelligenceSheet) {
        AetherIntelligenceSheet(
            modelState = aiModelState,
            telemetry = aiTelemetry,
            storageUsedBytes = intelligenceViewModel.storageUsedBytes(),
            aiAutoplayEnabled = aiAutoplayEnabled,
            aiUseOfflineModel = aiUseOfflineModel,
            preferredGenres = aiPreferredGenres,
            mixes = aiMixes,
            isBuildingMixes = isBuildingAiMixes,
            nextSuggestion = aiNextSuggestion,
            accentColor = ambientPalette.accent,
            onRefreshRam = intelligenceViewModel::refreshRamTelemetry,
            onDownloadOrResume = intelligenceViewModel::downloadOrResumeModel,
            onPauseDownload = intelligenceViewModel::pauseModelDownload,
            onCancelDownload = intelligenceViewModel::cancelModelDownload,
            onDeleteModel = intelligenceViewModel::deleteModel,
            onLoadModelNow = intelligenceViewModel::loadModelNow,
            onUnloadModelNow = intelligenceViewModel::unloadModelNow,
            onRunSelfTest = intelligenceViewModel::runSelfTestInference,
            onToggleWifiOnly = intelligenceViewModel::setAiWifiOnly,
            onToggleAutoplay = intelligenceViewModel::setAiAutoplay,
            onToggleUseOfflineModel = intelligenceViewModel::setAiUseOfflineModel,
            onToggleGenre = intelligenceViewModel::toggleGenre,
            onRefreshMixes = intelligenceViewModel::refreshPersonalizedMixes,
            onPlayMix = { mix ->
                showIntelligenceSheet = false
                val playable = mix.tracks.filter { it.isPlayable }.map { it.toPlayableTrack() }
                if (playable.isNotEmpty()) {
                    contentMode = AppContentMode.MUSIC
                    playerViewModel.playQueue(playable, 0, PlaybackMediaMode.AUDIO)
                }
            },
            onPlaySuggestedNext = { track ->
                showIntelligenceSheet = false
                contentMode = AppContentMode.MUSIC
                playerViewModel.playSingle(track.toPlayableTrack(), PlaybackMediaMode.AUDIO)
            },
            onQueueSuggestedNext = intelligenceViewModel::queueSuggestedNext,
            onDismiss = { showIntelligenceSheet = false },
        )
    }

    if (showAudioStudioSheet) {
        val wifiMode = StreamingQualityMode.entries.firstOrNull { it.name == wifiQualityRaw }
            ?: StreamingQualityMode.ADAPTIVE_LIFELIKE
        val mobileMode = StreamingQualityMode.entries.firstOrNull { it.name == mobileQualityRaw }
            ?: StreamingQualityMode.MEDIUM
        val pcmPref = PcmBitDepthPreference.entries.firstOrNull { it.name == pcmBitDepthRaw }
            ?: PcmBitDepthPreference.AUTO
        AudioStudioBottomSheet(
            spatialConfig = spatialConfig,
            tenBandEqConfig = tenBandEqConfig,
            lifelikeConfig = lifelikeConfig,
            telemetry = telemetry,
            wifiQualityMode = wifiMode,
            mobileQualityMode = mobileMode,
            pcmBitDepthPref = pcmPref,
            activeDeviceType = telemetry.outputDeviceType,
            accentColor = ambientPalette.accent,
            onSpatialConfigChange = studioViewModel::updateSpatial,
            onSelectDeviceProfile = studioViewModel::saveDeviceProfile,
            onTenBandEqChange = studioViewModel::updateTenBandEq,
            onLifelikeConfigChange = studioViewModel::updateLifelike,
            onOriginalBypassChange = studioViewModel::setOriginalBypass,
            onWifiQualityChange = studioViewModel::setWifiQuality,
            onMobileQualityChange = studioViewModel::setMobileQuality,
            onPcmBitDepthChange = studioViewModel::setPcmBitDepth,
            onReconnectAudio = studioViewModel::reconnectAudio,
            onDismiss = { showAudioStudioSheet = false },
        )
    }

    if (showHistorySheet) {
        HistoryCenterSheet(
            musicHistory = musicHistory,
            videoHistory = videoHistory,
            shortsHistory = shortsHistory,
            isSignedIn = accountSession != null,
            isPaused = historyPaused,
            isSyncing = isSyncingHistory,
            syncStatusMessage = historySyncMessage,
            syncErrorMessage = historySyncError,
            initialTab = historyInitialTab,
            onTogglePause = studioViewModel::setHistoryPaused,
            onSyncAllHistory = studioViewModel::syncAllAccountHistory,
            onDeleteItem = studioViewModel::deleteHistoryEntry,
            onClearTab = studioViewModel::clearHistory,
            onOpenEntry = { entry ->
                showHistorySheet = false
                val isShort = entry.contentType == io.github.aethermusic.app.data.db.HistoryEntryEntity.CONTENT_TYPE_SHORT
                val isVideoOrShort = entry.isVideo || entry.contentType != io.github.aethermusic.app.data.db.HistoryEntryEntity.CONTENT_TYPE_MUSIC
                val track = PlayableTrack(
                    id = entry.mediaId,
                    title = entry.title,
                    artist = entry.artist,
                    durationMs = entry.durationMs,
                    artworkUrl = entry.artworkUrl,
                    isVideo = isVideoOrShort,
                    channelId = entry.channelId,
                    sourceId = entry.sourceId,
                    sourceLabel = entry.sourceLabel,
                )
                if (isShort && shortsEnabled) {
                    val shortItem = io.github.aethermusic.innertube.model.MediaTrack(
                        id = entry.mediaId,
                        title = entry.title,
                        artist = entry.artist,
                        artworkUrl = entry.artworkUrl,
                        durationMs = entry.durationMs,
                        type = MediaItemType.VIDEO,
                        channelId = entry.channelId,
                        isShort = true,
                    )
                    studioViewModel.shorts.value = (listOf(shortItem) + studioViewModel.shorts.value).distinctBy { it.id }
                    contentMode = AppContentMode.VIDEO
                    playerViewModel.playQueue(
                        studioViewModel.shorts.value.map { it.toPlayableTrack() },
                        0,
                        PlaybackMediaMode.VIDEO,
                    )
                    showNowPlaying = false
                    showShortsOverlay = true
                } else {
                    val mode = if (isVideoOrShort) PlaybackMediaMode.VIDEO else PlaybackMediaMode.AUDIO
                    contentMode = if (isVideoOrShort) AppContentMode.VIDEO else AppContentMode.MUSIC
                    playerViewModel.playSingle(track, mode)
                    if (entry.positionMs > 2_000L) playerViewModel.seekTo(entry.positionMs)
                    showShortsOverlay = false
                    showNowPlaying = true
                }
            },
            onDismiss = { showHistorySheet = false },
        )
    }

    if (showPrivateDownloadsSheet) {
        PrivateDownloadManagerSheet(
            activeJobs = privateJobs.values.toList(),
            completedItems = libraryState.downloadedMedia,
            totalPrivateStorageBytes = studioViewModel.totalPrivateStorageBytes(),
            wifiOnly = wifiOnlyDownloads,
            onToggleWifiOnly = studioViewModel::setWifiOnlyDownloads,
            onPauseJob = { PrivateOfflineDownloader.pause(it) },
            onResumeJob = { PrivateOfflineDownloader.resume(context, it) },
            onRetryJob = { PrivateOfflineDownloader.retry(context, it) },
            onCancelJob = { PrivateOfflineDownloader.cancelAndDeletePartial(context, it) },
            onPlayCompleted = { entity ->
                showPrivateDownloadsSheet = false
                val track = entity.toPlayableTrack()
                val mode = if (entity.mediaType == "VIDEO") PlaybackMediaMode.VIDEO else PlaybackMediaMode.AUDIO
                playerViewModel.playSingle(track, mode)
                if (mode == PlaybackMediaMode.VIDEO) showNowPlaying = true
            },
            onDeleteCompleted = { libraryViewModel.deleteDownloadedMedia(context, it) },
            onDeleteAllCompleted = studioViewModel::deleteAllDownloads,
            onDismiss = { showPrivateDownloadsSheet = false },
        )
    }

    if (showNotificationsSheet) {
        NotificationCenterSheet(
            notifications = notificationsState.items,
            unreadCount = notificationsState.unreadCount,
            isChecking = notificationsState.isChecking,
            hasNotificationPermission = hasNotificationPermission,
            onRequestPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onCheckNow = { notificationsViewModel.checkNow(context, force = true) },
            onMarkRead = notificationsViewModel::markRead,
            onMarkAllRead = notificationsViewModel::markAllRead,
            onClearAll = notificationsViewModel::clearAll,
            onOpenItem = { item ->
                notificationsViewModel.markRead(item.id)
                showNotificationsSheet = false
                val track = PlayableTrack(
                    id = item.mediaId,
                    title = item.title,
                    artist = item.channelName,
                    artworkUrl = item.thumbnailUrl,
                    isVideo = item.isVideo,
                    channelId = item.channelId,
                )
                val mode = if (item.isVideo) PlaybackMediaMode.VIDEO else PlaybackMediaMode.AUDIO
                contentMode = if (item.isVideo) AppContentMode.VIDEO else AppContentMode.MUSIC
                playerViewModel.playSingle(track, mode)
                showNowPlaying = true
            },
            onDismiss = { showNotificationsSheet = false },
        )
    }

    if (showAboutDisclaimerSheet) {
        AboutDisclaimerBottomSheet(
            disclaimerAccepted = disclaimerAccepted == true,
            downloadDisclaimerAccepted = downloadDisclaimerAccepted == true,
            accentColor = ambientPalette.accent,
            onDismiss = { showAboutDisclaimerSheet = false },
        )
    }

    if (showEqualizerSheet) {
        EqualizerBottomSheet(
            state = playbackState.audioEffects,
            accentColor = ambientPalette.accent,
            onDismiss = { showEqualizerSheet = false },
            onToggleEnabled = playerViewModel::setEqEnabled,
            onSelectPreset = playerViewModel::selectEqPreset,
            onBandChange = playerViewModel::setEqBandLevel,
            onBassBoostChange = playerViewModel::setBassBoostStrength,
        )
    }

    playlistDialogTrack?.let { targetTrack ->
        AddToPlaylistDialog(
            track = targetTrack,
            playlists = libraryState.playlists,
            onDismiss = { playlistDialogTrack = null },
            onCreateNew = { newName ->
                scope.launch {
                    val created = repository.createPlaylist(newName)
                    repository.addTrackToPlaylist(created.id, targetTrack)
                    snackbarHostState.showSnackbar("Added to \"$newName\"")
                }
            },
            onSelectPlaylist = { playlist ->
                libraryViewModel.addTrackToPlaylist(
                    playlist.playlist.id,
                    playlist.playlist.name,
                    targetTrack,
                )
            },
        )
    }

    val bottomPadding = PaddingValues(bottom = if (playbackState.currentTrack != null) 186.dp else 104.dp)

    val canHandleBack = showSignInSheet ||
        showUpdatesSheet ||
        showUpdateAvailableDialog ||
        showIntelligenceSheet ||
        showAudioStudioSheet ||
        showHistorySheet ||
        showPrivateDownloadsSheet ||
        showNotificationsSheet ||
        showAboutDisclaimerSheet ||
        showEqualizerSheet ||
        showSettingsSheet ||
        showShortsOverlay ||
        showNowPlaying ||
        artistState.artistId != null ||
        channelState.channelId != null ||
        selectedDestination != AetherDestination.HOME ||
        contentMode != AppContentMode.MUSIC

    BackHandler(enabled = canHandleBack) {
        when {
            showSignInSheet -> showSignInSheet = false
            showUpdatesSheet -> showUpdatesSheet = false
            showUpdateAvailableDialog -> showUpdateAvailableDialog = false
            showIntelligenceSheet -> showIntelligenceSheet = false
            showAudioStudioSheet -> showAudioStudioSheet = false
            showHistorySheet -> showHistorySheet = false
            showPrivateDownloadsSheet -> showPrivateDownloadsSheet = false
            showNotificationsSheet -> showNotificationsSheet = false
            showAboutDisclaimerSheet -> showAboutDisclaimerSheet = false
            showEqualizerSheet -> showEqualizerSheet = false
            showSettingsSheet -> {
                scrollSettingsToSupport = false
                showSettingsSheet = false
            }
            showShortsOverlay -> {
                playerViewModel.pause()
                showShortsOverlay = false
            }
            showNowPlaying && playbackState.isFullscreen -> onToggleFullscreenLandscape(false)
            showNowPlaying -> showNowPlaying = false
            artistState.artistId != null -> artistViewModel.close()
            channelState.channelId != null -> channelViewModel.close()
            selectedDestination != AetherDestination.HOME -> setDestination(AetherDestination.HOME)
            contentMode != AppContentMode.MUSIC -> contentMode = AppContentMode.MUSIC
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Subtle ambient mesh across the whole app behind Liquid Glass chrome (paused when occluded/fullscreen/PiP)
        AmbientMeshBackground(
            palette = ambientPalette,
            intensity = 0.28f,
            animate = !showNowPlaying && !showShortsOverlay && !playbackState.isFullscreen && !playbackState.isInPip,
        )

        Scaffold(
            containerColor = Color.Transparent,
        ) { _ ->
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    selectedDestination == AetherDestination.LIBRARY -> LibraryScreen(
                        state = libraryState,
                        activeTrackId = playbackState.currentTrack?.id,
                        accentColor = ambientPalette.accent,
                        isSignedIn = accountSession != null,
                        contentBottomPadding = bottomPadding,
                        unreadNotificationCount = notificationsState.unreadCount,
                        onOpenNotifications = {
                            hasNotificationPermission = NotificationCheckEngine.hasSystemPermission(context)
                            showNotificationsSheet = true
                        },
                        onOpenHistory = {
                            historyInitialTab = if (contentMode == AppContentMode.VIDEO) 1 else 0
                            showHistorySheet = true
                        },
                        onPlayQueue = { tracks, idx ->
                            playerViewModel.playQueue(tracks, idx, PlaybackMediaMode.AUDIO)
                        },
                        onPlayDownloaded = { entity ->
                            val track = entity.toPlayableTrack()
                            val mode = if (entity.mediaType == "VIDEO") PlaybackMediaMode.VIDEO else PlaybackMediaMode.AUDIO
                            playerViewModel.playSingle(track, mode)
                            if (mode == PlaybackMediaMode.VIDEO) showNowPlaying = true
                        },
                        onPlayVideoFeed = { clicked, all ->
                            val playable = all.map { it.toPlayableTrack() }
                            val idx = playable.indexOfFirst { it.id == clicked.id }.coerceAtLeast(0)
                            playerViewModel.playQueue(playable, idx, PlaybackMediaMode.VIDEO)
                            showNowPlaying = true
                        },
                        onOpenChannelId = { chId ->
                            contentMode = AppContentMode.VIDEO
                            channelViewModel.openChannel(chId)
                        },
                        onDownloadVideo = { requestDownload(it.toPlayableTrack()) },
                        onOpenSubscribed = { sub ->
                            if (sub.isArtist) {
                                artistViewModel.openArtist(sub.channelId)
                            } else {
                                contentMode = AppContentMode.VIDEO
                                channelViewModel.openChannel(sub.channelId)
                            }
                        },
                        onUnsubscribe = libraryViewModel::unsubscribe,
                        onSyncSubscriptions = { libraryViewModel.syncSubscriptions(showToast = true) },
                        onRemoveLiked = libraryViewModel::removeLiked,
                        onCreatePlaylist = libraryViewModel::createPlaylist,
                        onRenamePlaylist = libraryViewModel::renamePlaylist,
                        onDeletePlaylist = libraryViewModel::deletePlaylist,
                        onRemoveTrackFromPlaylist = libraryViewModel::removeTrackFromPlaylist,
                        onRemoveOffline = libraryViewModel::removeOffline,
                        onDeleteDownloaded = { libraryViewModel.deleteDownloadedMedia(context, it) },
                        onExportBackup = { exportLauncher.launch(PlaylistBackupManager.DEFAULT_FILENAME) },
                        onImportBackup = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        onOpenSettings = { showSettingsSheet = true },
                    )

                    contentMode == AppContentMode.MUSIC && selectedDestination == AetherDestination.HOME -> HomeScreen(
                        state = musicHomeState,
                        accentColor = ambientPalette.accent,
                        contentBottomPadding = bottomPadding,
                        unreadNotificationCount = notificationsState.unreadCount,
                        intelligenceStatusLabel = aiStatusSummaryLabel,
                        onRefresh = { homeViewModel.refreshMusic(playbackState.currentTrack?.id) },
                        onOpenIntelligence = { showIntelligenceSheet = true },
                        onOpenNotifications = {
                            hasNotificationPermission = NotificationCheckEngine.hasSystemPermission(context)
                            showNotificationsSheet = true
                        },
                        onOpenHistory = {
                            historyInitialTab = 0
                            showHistorySheet = true
                        },
                        onOpenSettings = { showSettingsSheet = true },
                        onItemClick = { clicked, shelfItems ->
                            when {
                                clicked.isPlayable -> {
                                    val playable = shelfItems.filter { it.isPlayable }.map { it.toPlayableTrack() }
                                    val idx = playable.indexOfFirst { it.id == clicked.id }.coerceAtLeast(0)
                                    playerViewModel.playQueue(playable, idx, PlaybackMediaMode.AUDIO)
                                }
                                clicked.type == MediaItemType.ARTIST -> {
                                    artistViewModel.openArtist(clicked.browseId ?: clicked.id)
                                }
                                else -> {
                                    musicDestination = AetherDestination.SEARCH
                                    searchViewModel.submitMusicSearch(clicked.title)
                                }
                            }
                        },
                    )

                    contentMode == AppContentMode.MUSIC && selectedDestination == AetherDestination.SEARCH -> SearchScreen(
                        state = musicSearchState,
                        likedIds = likedIds,
                        cachedIds = playbackState.cachedTrackIds,
                        activeTrackId = playbackState.currentTrack?.id,
                        accentColor = ambientPalette.accent,
                        contentBottomPadding = bottomPadding,
                        onQueryChange = searchViewModel::onMusicQueryChange,
                        onSubmitSearch = searchViewModel::submitMusicSearch,
                        onClearQuery = searchViewModel::clearMusicQuery,
                        onSelectFilter = searchViewModel::selectMusicFilter,
                        onDeleteHistory = searchViewModel::deleteHistoryItem,
                        onClearHistory = searchViewModel::clearHistory,
                        onTrackClick = { clicked, all ->
                            when {
                                clicked.isPlayable -> {
                                    val playable = all.filter { it.isPlayable }.map { it.toPlayableTrack() }
                                    val idx = playable.indexOfFirst { it.id == clicked.id }.coerceAtLeast(0)
                                    playerViewModel.playQueue(playable, idx, PlaybackMediaMode.AUDIO)
                                }
                                clicked.type == MediaItemType.ARTIST || clicked.type == MediaItemType.CHANNEL -> {
                                    artistViewModel.openArtist(clicked.browseId ?: clicked.id)
                                }
                                else -> {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Select a song under Songs to start playback.")
                                    }
                                }
                            }
                        },
                        onAddToQueue = { playerViewModel.addToQueue(it.toPlayableTrack()) },
                        onToggleLike = { libraryViewModel.toggleLike(it.toPlayableTrack()) },
                        onAddToPlaylist = { playlistDialogTrack = it.toPlayableTrack() },
                        onToggleOffline = { track -> requestDownload(track.toPlayableTrack()) },
                    )

                    contentMode == AppContentMode.VIDEO && selectedDestination == AetherDestination.HOME -> VideoHomeScreen(
                        state = videoHomeState,
                        accentColor = ambientPalette.accent,
                        contentBottomPadding = bottomPadding,
                        unreadNotificationCount = notificationsState.unreadCount,
                        onRefresh = { homeViewModel.refreshVideo(playbackState.currentTrack?.id) },
                        onOpenNotifications = {
                            hasNotificationPermission = NotificationCheckEngine.hasSystemPermission(context)
                            showNotificationsSheet = true
                        },
                        onOpenHistory = {
                            historyInitialTab = 1
                            showHistorySheet = true
                        },
                        onOpenSettings = { showSettingsSheet = true },
                        onVideoClick = { clicked, all ->
                            val playable = all.map { it.toPlayableTrack() }
                            val idx = playable.indexOfFirst { it.id == clicked.id }.coerceAtLeast(0)
                            playerViewModel.playQueue(playable, idx, PlaybackMediaMode.VIDEO)
                            showNowPlaying = true
                        },
                        onChannelClick = { channelViewModel.openChannel(it) },
                        onDownloadClick = { requestDownload(it.toPlayableTrack()) },
                    )

                    else -> VideoSearchScreen(
                        state = videoSearchState,
                        accentColor = ambientPalette.accent,
                        contentBottomPadding = bottomPadding,
                        onQueryChange = searchViewModel::onVideoQueryChange,
                        onSubmitSearch = searchViewModel::submitVideoSearch,
                        onClearQuery = searchViewModel::clearVideoQuery,
                        onDeleteHistory = searchViewModel::deleteHistoryItem,
                        onClearHistory = searchViewModel::clearHistory,
                        onVideoClick = { clicked, all ->
                            val playable = all.map { it.toPlayableTrack() }
                            val idx = playable.indexOfFirst { it.id == clicked.id }.coerceAtLeast(0)
                            playerViewModel.playQueue(playable, idx, PlaybackMediaMode.VIDEO)
                            showNowPlaying = true
                        },
                        onChannelClick = { channelViewModel.openChannel(it) },
                        onDownloadClick = { requestDownload(it.toPlayableTrack()) },
                    )
                }

                // Channel overlay screen (Video mode)
                AnimatedVisibility(
                    visible = channelState.channelId != null,
                    enter = slideInVertically { it / 2 } + fadeIn(),
                    exit = slideOutVertically { it / 2 } + fadeOut(),
                ) {
                    ChannelScreen(
                        state = channelState,
                        accentColor = ambientPalette.accent,
                        contentBottomPadding = bottomPadding,
                        onBack = channelViewModel::close,
                        onToggleSubscribe = channelViewModel::toggleSubscribe,
                        onSetNotificationMode = channelViewModel::setNotificationMode,
                        onSelectTab = channelViewModel::selectTab,
                        onLoadMore = channelViewModel::loadMore,
                        onVideoClick = { clicked, all ->
                            val playable = all.map { it.toPlayableTrack() }
                            val idx = playable.indexOfFirst { it.id == clicked.id }.coerceAtLeast(0)
                            playerViewModel.playQueue(playable, idx, PlaybackMediaMode.VIDEO)
                            showNowPlaying = true
                        },
                        onDownloadClick = { requestDownload(it.toPlayableTrack()) },
                        onPlaylistClick = { pl ->
                            channelViewModel.close()
                            contentMode = AppContentMode.VIDEO
                            videoDestination = AetherDestination.SEARCH
                            searchViewModel.submitVideoSearch(pl.title)
                        },
                    )
                }

                // Artist overlay screen (Music mode — Top Songs, All Songs, Albums, Singles, Subscribe)
                AnimatedVisibility(
                    visible = artistState.artistId != null,
                    enter = slideInVertically { it / 2 } + fadeIn(),
                    exit = slideOutVertically { it / 2 } + fadeOut(),
                ) {
                    ArtistScreen(
                        state = artistState,
                        likedIds = likedIds,
                        cachedIds = playbackState.cachedTrackIds,
                        activeTrackId = playbackState.currentTrack?.id,
                        accentColor = ambientPalette.accent,
                        contentBottomPadding = bottomPadding,
                        onBack = artistViewModel::close,
                        onToggleSubscribe = artistViewModel::toggleSubscribe,
                        onSetNotificationMode = artistViewModel::setNotificationMode,
                        onEnsureAllSongsLoaded = artistViewModel::ensureAllSongsLoaded,
                        onLoadMoreSongs = artistViewModel::loadMoreSongs,
                        onPlayTracks = { tracks, idx, shuffle ->
                            val list = if (shuffle) tracks.shuffled() else tracks
                            val playable = list.filter { it.isPlayable }.map { it.toPlayableTrack() }
                            if (playable.isNotEmpty()) {
                                playerViewModel.playQueue(playable, idx.coerceIn(0, playable.lastIndex), PlaybackMediaMode.AUDIO)
                            }
                        },
                        onAddToQueue = { playerViewModel.addToQueue(it.toPlayableTrack()) },
                        onToggleLike = { libraryViewModel.toggleLike(it.toPlayableTrack()) },
                        onAddToPlaylist = { playlistDialogTrack = it.toPlayableTrack() },
                        onDownloadClick = { requestDownload(it.toPlayableTrack()) },
                        onArtistClick = { artistViewModel.openArtist(it) },
                        onAlbumOrReleaseClick = { release ->
                            artistViewModel.close()
                            contentMode = AppContentMode.MUSIC
                            musicDestination = AetherDestination.SEARCH
                            searchViewModel.submitMusicSearch("${release.title} ${artistState.page?.name.orEmpty()}".trim())
                        },
                    )
                }

                // Top floating Liquid Glass `Music` | `Video` pill switcher + Shorts button (Video mode)
                if (channelState.channelId == null && artistState.artistId == null && !showNowPlaying && !showShortsOverlay && !playbackState.isInPip) {
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = 10.dp),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ModeSwitcherPill(
                            selectedMode = contentMode,
                            accentColor = ambientPalette.accent,
                            onSelect = { newMode ->
                                contentMode = newMode
                                if (newMode == AppContentMode.VIDEO) {
                                    homeViewModel.ensureVideoLoaded()
                                }
                            },
                        )
                        if (contentMode == AppContentMode.VIDEO && shortsEnabled) {
                            io.github.aethermusic.app.ui.glass.LiquidGlassCard(
                                shape = androidx.compose.foundation.shape.CircleShape,
                                tint = io.github.aethermusic.app.ui.theme.AetherColors.AccentGold.copy(alpha = 0.85f),
                                onClick = {
                                    studioViewModel.loadShorts()
                                    showShortsOverlay = true
                                },
                            ) {
                                androidx.compose.material3.Text(
                                    text = "Shorts",
                                    style = androidx.compose.material3.MaterialTheme.typography.labelLarge.copy(
                                        color = Color(0xFF1A1407),
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                    ),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }

                // Responsive tablet NavigationRail (>= 600dp) vs phone bottom navigation bar
                val isTabletLayout = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
                if (!playbackState.isInPip && isTabletLayout && !showShortsOverlay) {
                    LiquidGlassNavRail(
                        selected = selectedDestination,
                        onSelect = ::setDestination,
                        accentColor = ambientPalette.accent,
                        modifier = Modifier.align(Alignment.CenterStart),
                    )
                }

                // Floating Liquid Glass mini-player + navigation pill (phone shows both; tablet shows mini-player)
                if (!playbackState.isInPip && !showShortsOverlay) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(
                                start = if (isTabletLayout) 96.dp else 14.dp,
                                end = 14.dp,
                                top = 12.dp,
                                bottom = 12.dp,
                            ),
                    ) {
                        AnimatedVisibility(
                            visible = playbackState.currentTrack != null,
                            enter = slideInVertically { it } + fadeIn(),
                            exit = slideOutVertically { it } + fadeOut(),
                        ) {
                            Column {
                                LiquidGlassMiniPlayer(
                                    state = playbackState,
                                    accentColor = ambientPalette.accent,
                                    onExpand = { showNowPlaying = true },
                                    onTogglePlayPause = playerViewModel::togglePlayPause,
                                    onSkipNext = playerViewModel::skipNext,
                                )
                                if (!isTabletLayout) Spacer(Modifier.height(10.dp))
                            }
                        }

                        if (!isTabletLayout) {
                            LiquidGlassNavBar(
                                selected = selectedDestination,
                                onSelect = ::setDestination,
                                accentColor = ambientPalette.accent,
                            )
                        }
                    }
                }

                // Fullscreen vertical Shorts overlay
                AnimatedVisibility(
                    visible = showShortsOverlay && shortsEnabled,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    ShortsScreen(
                        shorts = shorts,
                        isLoading = isLoadingShorts,
                        isLoadingMore = isLoadingMoreShorts,
                        hasMore = hasMoreShorts,
                        errorMessage = shortsError,
                        feedLabel = shortsFeedLabel,
                        personalizationEnabled = personalizationEnabled,
                        historyPaused = historyPaused,
                        preferredLanguages = preferredLanguages,
                        hiddenFeedbackCount = dismissedShortIds.size + showLessCreators.size,
                        mediaController = mediaController,
                        activeTrackId = playbackState.currentTrack?.id,
                        isPlaying = playbackState.isPlaying,
                        isBuffering = playbackState.isBuffering,
                        isSwitchingMode = playbackState.isSwitchingMode,
                        positionMs = playbackState.positionMs,
                        durationMs = playbackState.durationMs,
                        playbackError = playbackState.errorMessage,
                        comments = shortComments,
                        isLoadingComments = isLoadingShortComments,
                        likedIds = likedIds,
                        subscribedIds = subscribedIds,
                        accentColor = io.github.aethermusic.app.ui.theme.AetherColors.AccentGold,
                        onClose = {
                            playerViewModel.pause()
                            showShortsOverlay = false
                        },
                        onRefresh = studioViewModel::loadShorts,
                        onLoadMore = studioViewModel::loadMoreShorts,
                        onActivateShort = { short, all ->
                            val playable = all.map { it.toPlayableTrack() }
                            val idx = playable.indexOfFirst { it.id == short.id }.coerceAtLeast(0)
                            playerViewModel.playQueue(playable, idx, PlaybackMediaMode.VIDEO)
                        },
                        onRetryShort = playerViewModel::retryCurrentTrack,
                        onTogglePlayPause = playerViewModel::togglePlayPause,
                        onPausePlayback = playerViewModel::pause,
                        onToggleLike = { libraryViewModel.toggleLike(it.toPlayableTrack()) },
                        onLoadComments = studioViewModel::loadCommentsForShort,
                        onToggleSubscribe = { short ->
                            val cid = short.channelId ?: return@ShortsScreen
                            scope.launch {
                                repository.toggleSubscription(
                                    channelId = cid,
                                    name = short.artist.ifBlank { "Creator" },
                                    avatarUrl = short.channelAvatarUrl,
                                )
                            }
                        },
                        onOpenChannel = { cid ->
                            showShortsOverlay = false
                            contentMode = AppContentMode.VIDEO
                            channelViewModel.openChannel(cid)
                        },
                        onOpenShortsHistory = {
                            historyInitialTab = 2
                            showHistorySheet = true
                        },
                        onTogglePersonalization = studioViewModel::setPersonalizationEnabled,
                        onToggleHistoryPaused = studioViewModel::setHistoryPaused,
                        onToggleLanguage = studioViewModel::togglePreferredLanguage,
                        onNotInterested = studioViewModel::markShortNotInterested,
                        onShowLess = studioViewModel::showLessFromCreator,
                        onResetFeedback = studioViewModel::resetShortsFeedback,
                        onDisableShorts = {
                            studioViewModel.setShortsEnabled(false)
                            showShortsOverlay = false
                        },
                    )
                }
            }
        }

        // Full-screen Now Playing / Watch modal sheet
        AnimatedVisibility(
            visible = showNowPlaying && playbackState.currentTrack != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        ) {
            NowPlayingSheet(
                state = playbackState,
                lyricsState = lyricsState,
                watchState = watchState,
                mediaController = mediaController,
                palette = ambientPalette,
                isLiked = playbackState.currentTrack?.id in likedIds,
                isChannelSubscribed = watchState.channelId != null && watchState.channelId in subscribedIds,
                onDismiss = {
                    if (playbackState.isFullscreen) {
                        onToggleFullscreenLandscape(false)
                    }
                    showNowPlaying = false
                },
                onTogglePlayPause = playerViewModel::togglePlayPause,
                onSeekTo = playerViewModel::seekTo,
                onSkipNext = playerViewModel::skipNext,
                onSkipPrevious = playerViewModel::skipPrevious,
                onToggleShuffle = playerViewModel::toggleShuffle,
                onCycleRepeat = playerViewModel::cycleRepeatMode,
                onToggleLike = libraryViewModel::toggleLike,
                onAddToPlaylist = { playlistDialogTrack = it },
                onToggleOffline = { track -> requestDownload(track) },
                onOpenEqualizer = { showAudioStudioSheet = true },
                onSelectSleepTimer = playerViewModel::setSleepTimer,
                onQueueItemClick = playerViewModel::skipToIndex,
                onMoveQueueItem = playerViewModel::moveQueueItem,
                onRemoveQueueItem = playerViewModel::removeFromQueue,
                onSwitchMediaMode = playerViewModel::switchMediaMode,
                onSelectVideoQuality = playerViewModel::setVideoQuality,
                onSelectAudioLanguage = playerViewModel::setAudioLanguage,
                onSelectPlaybackSpeed = playerViewModel::setPlaybackSpeed,
                onToggleOffScreenPlay = {
                    playerViewModel.setOffScreenPlayEnabled(!playbackState.offScreenPlayEnabled)
                },
                onToggleFullscreen = {
                    onToggleFullscreenLandscape(!playbackState.isFullscreen)
                },
                onEnterPip = onRequestPip,
                onOpenChannel = { channelId ->
                    if (playbackState.isFullscreen) onToggleFullscreenLandscape(false)
                    showNowPlaying = false
                    contentMode = AppContentMode.VIDEO
                    channelViewModel.openChannel(channelId)
                },
                onToggleChannelSubscribe = playerViewModel::toggleWatchChannelSubscribe,
                onOpenArtist = { artistName, artistId ->
                    if (playbackState.isFullscreen) onToggleFullscreenLandscape(false)
                    showNowPlaying = false
                    if (!artistId.isNullOrBlank()) {
                        artistViewModel.openArtist(artistId)
                    } else {
                        artistViewModel.openArtistByName(artistName) {
                            scope.launch {
                                snackbarHostState.showSnackbar("Unable to find artist page for \"$artistName\"")
                            }
                        }
                    }
                },
                onRecommendedTrackClick = { clicked, all ->
                    val playable = all.filter { it.isPlayable }.map { it.toPlayableTrack() }
                    val idx = playable.indexOfFirst { it.id == clicked.id }.coerceAtLeast(0)
                    playerViewModel.playQueue(playable, idx, PlaybackMediaMode.AUDIO)
                },
                onAddRecommendedToQueue = { playerViewModel.addToQueue(it.toPlayableTrack()) },
                onRelatedVideoClick = { clicked, all ->
                    val playable = all.map { it.toPlayableTrack() }
                    val idx = playable.indexOfFirst { it.id == clicked.id }.coerceAtLeast(0)
                    playerViewModel.playQueue(playable, idx, PlaybackMediaMode.VIDEO)
                },
                onDownloadMedia = { requestDownload(it.toPlayableTrack()) },
                onOpenComments = playerViewModel::ensureCommentsLoaded,
                onRetryRelated = playerViewModel::retryWatchDetails,
                onRetry = playerViewModel::retryCurrentTrack,
                onDismissError = playerViewModel::clearError,
                aiNextSuggestionLabel = aiNextSuggestion?.engineUsed?.label,
                aiNextSuggestionTitle = aiNextSuggestion?.track?.title,
                onQueueAiSuggestion = intelligenceViewModel::queueSuggestedNext,
                onOpenIntelligence = { showIntelligenceSheet = true },
            )
        }

        // Full-screen Account Sign-In WebView modal
        AnimatedVisibility(
            visible = showSignInSheet,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        ) {
            AccountSignInSheet(
                accentColor = ambientPalette.accent,
                onSignedIn = { auth ->
                    accountSessionManager.saveSession(auth)
                    repository.innerTube.setAuth(auth)
                    showSignInSheet = false
                    libraryViewModel.showMessage("Signed in — syncing subscriptions & feed...")
                    libraryViewModel.syncSubscriptions()
                    homeViewModel.refreshMusic()
                    homeViewModel.refreshVideo()
                },
                onDismiss = { showSignInSheet = false },
            )
        }

        // High-contrast adaptive Liquid Glass snackbar host docked near the top so playback controls stay unobstructed
        val modePillVisible = channelState.channelId == null &&
            artistState.artistId == null &&
            !showNowPlaying &&
            !playbackState.isInPip
        AetherGlassSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = if (modePillVisible) 64.dp else 14.dp,
                ),
        )

        if (showSplash) {
            io.github.aethermusic.app.ui.components.AetherLogoSplash(
                onFinished = { showSplash = false },
            )
        }
    }
}
