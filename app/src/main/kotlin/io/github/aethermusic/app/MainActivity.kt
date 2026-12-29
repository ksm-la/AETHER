package io.github.aethermusic.app

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import io.github.aethermusic.app.notifications.NotificationCheckEngine
import io.github.aethermusic.app.notifications.NotificationDeepLink
import io.github.aethermusic.app.ui.navigation.AetherApp
import io.github.aethermusic.app.ui.theme.AetherTheme
import io.github.aethermusic.player.PlaybackMediaMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val playbackController
        get() = (application as AetherApplication).playbackController

    private val pendingDeepLink = MutableStateFlow<NotificationDeepLink?>(null)

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PIP_PREVIOUS -> playbackController.skipPrevious()
                ACTION_PIP_PLAY_PAUSE -> playbackController.togglePlayPause()
                ACTION_PIP_NEXT -> playbackController.skipNext()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        handleDeepLinkIntent(intent)

        val filter = IntentFilter().apply {
            addAction(ACTION_PIP_PREVIOUS)
            addAction(ACTION_PIP_PLAY_PAUSE)
            addAction(ACTION_PIP_NEXT)
        }
        ContextCompat.registerReceiver(
            this,
            pipActionReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        // Keep PiP Play/Pause icon synchronized with live playback state across notifications, lock screen, and PiP.
        lifecycleScope.launch {
            playbackController.state
                .map { it.isPlaying }
                .distinctUntilChanged()
                .collect { isPlaying ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isInPictureInPictureMode) {
                        runCatching { setPictureInPictureParams(buildPipParams(isPlaying)) }
                    }
                }
        }

        val app = application as AetherApplication
        setContent {
            AetherTheme {
                AetherApp(
                    repository = app.repository,
                    preferences = app.preferences,
                    accountSessionManager = app.accountSessionManager,
                    playbackController = app.playbackController,
                    qwenModelManager = app.qwenModelManager,
                    intelligenceEngine = app.intelligenceEngine,
                    appUpdateManager = app.appUpdateManager,
                    deepLinkFlow = pendingDeepLink,
                    onConsumeDeepLink = { pendingDeepLink.value = null },
                    onToggleFullscreenLandscape = ::applyFullscreenMode,
                    onRequestPip = ::enterVideoPip,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        val parsed = NotificationCheckEngine.extractDeepLink(intent) ?: return
        pendingDeepLink.value = parsed
        NotificationCheckEngine.clearDeepLinkExtras(intent)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipActionReceiver) }
        super.onDestroy()
    }

    override fun onStart() {
        super.onStart()
        // Re-enable video decoding when returning to foreground in Video mode.
        if (playbackController.state.value.mediaMode == PlaybackMediaMode.VIDEO) {
            playbackController.setVideoDecodingEnabled(true)
        }
    }

    override fun onStop() {
        super.onStop()
        val st = playbackController.state.value
        if (!isInPictureInPictureMode && st.mediaMode == PlaybackMediaMode.VIDEO) {
            if (st.offScreenPlayEnabled) {
                // Keep audio running smoothly off-screen while dropping video decoding for battery savings.
                playbackController.setVideoDecodingEnabled(false)
            } else {
                if (st.isPlaying) {
                    playbackController.togglePlayPause()
                }
                playbackController.setVideoDecodingEnabled(false)
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val st = playbackController.state.value
        if (st.mediaMode == PlaybackMediaMode.VIDEO && st.isPlaying && !isInPictureInPictureMode) {
            if (!st.offScreenPlayEnabled) {
                enterVideoPip()
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        playbackController.setInPip(isInPictureInPictureMode)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isInPictureInPictureMode) {
            runCatching { setPictureInPictureParams(buildPipParams(playbackController.state.value.isPlaying)) }
        }
        if (!isInPictureInPictureMode && !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
            playbackController.setVideoDecodingEnabled(false)
        }
    }

    private fun enterVideoPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                enterPictureInPictureMode(buildPipParams(playbackController.state.value.isPlaying))
            }
        }
    }

    private fun buildPipParams(isPlaying: Boolean): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setActions(buildPipActions(isPlaying))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun buildPipActions(isPlaying: Boolean): List<RemoteAction> {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        val prevPending = PendingIntent.getBroadcast(
            this,
            REQUEST_PIP_PREV,
            Intent(ACTION_PIP_PREVIOUS).setPackage(packageName),
            flags,
        )
        val playPausePending = PendingIntent.getBroadcast(
            this,
            REQUEST_PIP_PLAY_PAUSE,
            Intent(ACTION_PIP_PLAY_PAUSE).setPackage(packageName),
            flags,
        )
        val nextPending = PendingIntent.getBroadcast(
            this,
            REQUEST_PIP_NEXT,
            Intent(ACTION_PIP_NEXT).setPackage(packageName),
            flags,
        )

        val playPauseIcon = if (isPlaying) {
            android.R.drawable.ic_media_pause
        } else {
            android.R.drawable.ic_media_play
        }
        val playPauseTitle = if (isPlaying) "Pause" else "Play"

        return listOf(
            RemoteAction(
                Icon.createWithResource(this, android.R.drawable.ic_media_previous),
                "Previous",
                "Previous track",
                prevPending,
            ),
            RemoteAction(
                Icon.createWithResource(this, playPauseIcon),
                playPauseTitle,
                playPauseTitle,
                playPausePending,
            ),
            RemoteAction(
                Icon.createWithResource(this, android.R.drawable.ic_media_next),
                "Next",
                "Next track",
                nextPending,
            ),
        )
    }

    private fun applyFullscreenMode(fullscreen: Boolean) {
        playbackController.setFullscreen(fullscreen)
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        if (fullscreen) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insetsController.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            insetsController.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    companion object {
        const val ACTION_PIP_PREVIOUS = "io.github.aethermusic.app.PIP_PREVIOUS"
        const val ACTION_PIP_PLAY_PAUSE = "io.github.aethermusic.app.PIP_PLAY_PAUSE"
        const val ACTION_PIP_NEXT = "io.github.aethermusic.app.PIP_NEXT"
        private const val REQUEST_PIP_PREV = 1001
        private const val REQUEST_PIP_PLAY_PAUSE = 1002
        private const val REQUEST_PIP_NEXT = 1003
    }
}
