package io.github.aethermusic.app.ui.screens

import android.content.Intent
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ThumbDownOffAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import io.github.aethermusic.app.R
import io.github.aethermusic.app.shorts.ShortsLanguageOption
import io.github.aethermusic.app.ui.glass.LiquidGlassCard
import io.github.aethermusic.app.ui.theme.AetherColors
import io.github.aethermusic.innertube.model.CommentItem
import io.github.aethermusic.innertube.model.MediaTrack
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Dedicated fullscreen vertical YouTube Shorts player using Media3 [PlayerView] with portrait
 * `RESIZE_MODE_ZOOM`, smooth swipe-up/down navigation, automatic pause/detach of inactive pages,
 * double-tap to Like heart burst, in-player frosted Comments sheet, pagination, error/retry
 * states (never substitutes regular videos), and Shorts-specific Like / Comment / Share / Subscribe /
 * Not Interested / Show Less controls.
 */
@OptIn(UnstableApi::class)
@Composable
@androidx.compose.foundation.ExperimentalFoundationApi
@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
fun ShortsScreen(
    shorts: List<MediaTrack>,
    isLoading: Boolean,
    isLoadingMore: Boolean = false,
    hasMore: Boolean = false,
    errorMessage: String?,
    feedLabel: String = "For You",
    personalizationEnabled: Boolean = true,
    historyPaused: Boolean = false,
    preferredLanguages: Set<String> = emptySet(),
    hiddenFeedbackCount: Int = 0,
    mediaController: MediaController? = null,
    activeTrackId: String?,
    isPlaying: Boolean,
    isBuffering: Boolean = false,
    isSwitchingMode: Boolean = false,
    positionMs: Long = 0L,
    durationMs: Long = 0L,
    playbackError: String? = null,
    comments: List<CommentItem> = emptyList(),
    isLoadingComments: Boolean = false,
    likedIds: Set<String>,
    subscribedIds: Set<String>,
    accentColor: Color = AetherColors.AccentGold,
    onClose: () -> Unit = {},
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit = {},
    onActivateShort: (MediaTrack, List<MediaTrack>) -> Unit,
    onRetryShort: () -> Unit = {},
    onTogglePlayPause: () -> Unit,
    onPausePlayback: () -> Unit = {},
    onToggleLike: (MediaTrack) -> Unit,
    onLoadComments: (MediaTrack) -> Unit = {},
    onToggleSubscribe: (MediaTrack) -> Unit,
    onOpenChannel: (String) -> Unit,
    onOpenShortsHistory: () -> Unit = {},
    onTogglePersonalization: (Boolean) -> Unit = {},
    onToggleHistoryPaused: (Boolean) -> Unit = {},
    onToggleLanguage: (String) -> Unit = {},
    onNotInterested: (MediaTrack) -> Unit = {},
    onShowLess: (MediaTrack) -> Unit = {},
    onResetFeedback: () -> Unit = {},
    onDisableShorts: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showPrefsSheet by remember { mutableStateOf(false) }
    var activeCommentsShort by remember { mutableStateOf<MediaTrack?>(null) }
    var showPlayPausePulse by remember { mutableStateOf(false) }
    var renderedFirstFrameId by remember { mutableStateOf<String?>(null) }

    // Pause Shorts automatically when leaving the Shorts player overlay.
    DisposableEffect(Unit) {
        onDispose {
            onPausePlayback()
        }
    }

    // Track actual video first-frame rendering so poster fades cleanly into live portrait video.
    DisposableEffect(mediaController, activeTrackId) {
        val mc = mediaController
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                renderedFirstFrameId = activeTrackId
            }

            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                if (mediaItem?.mediaId != renderedFirstFrameId) {
                    renderedFirstFrameId = null
                }
            }
        }
        mc?.addListener(listener)
        onDispose { mc?.removeListener(listener) }
    }

    // In-Shorts frosted Comments sheet (keeps playback in the vertical Shorts player).
    activeCommentsShort?.let { target ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { activeCommentsShort = null },
            sheetState = sheetState,
            containerColor = Color(0xFF10131E),
            contentColor = AetherColors.TextPrimary,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Comments",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    TextButton(onClick = { activeCommentsShort = null }) {
                        Text("Close", color = accentColor)
                    }
                }
                Text(
                    text = target.title,
                    style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                when {
                    isLoadingComments -> {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(220.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = accentColor, modifier = Modifier.size(28.dp))
                        }
                    }

                    comments.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(180.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("No comments available for this Short", color = AetherColors.TextSecondary)
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().height(340.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 12.dp),
                        ) {
                            items(comments, key = { it.id }) { comment ->
                                LiquidGlassCard(
                                    shape = RoundedCornerShape(14.dp),
                                    tint = Color.White.copy(alpha = 0.05f),
                                    blurEnabled = false,
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(accentColor.copy(alpha = 0.22f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (!comment.authorAvatarUrl.isNullOrBlank()) {
                                                AsyncImage(
                                                    model = comment.authorAvatarUrl,
                                                    contentDescription = comment.author,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            } else {
                                                Icon(
                                                    Icons.Rounded.Person,
                                                    contentDescription = null,
                                                    tint = accentColor,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    text = comment.author,
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                comment.publishedTimeText?.let {
                                                    Text(it, style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.TextMuted))
                                                }
                                            }
                                            Spacer(Modifier.height(2.dp))
                                            Text(comment.text, style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextPrimary))
                                            comment.likeCountText?.takeIf { it.isNotBlank() }?.let { likes ->
                                                Spacer(Modifier.height(4.dp))
                                                Text("♥ $likes", style = MaterialTheme.typography.labelSmall.copy(color = accentColor))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPrefsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showPrefsSheet = false },
            sheetState = sheetState,
            containerColor = AetherColors.GoldSurface,
            contentColor = AetherColors.TextPrimary,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Shorts Preferences", style = MaterialTheme.typography.titleLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Personalized Recommendations", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Uses Shorts history, watch history, subscriptions, liked videos & languages",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Switch(
                        checked = personalizationEnabled,
                        onCheckedChange = onTogglePersonalization,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF1A1407), checkedTrackColor = accentColor),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Pause History", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Stops saving new Music, Video & Shorts history entries",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Switch(
                        checked = historyPaused,
                        onCheckedChange = onToggleHistoryPaused,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF1A1407), checkedTrackColor = accentColor),
                    )
                }
                Text("Preferred Languages", style = MaterialTheme.typography.titleSmall.copy(color = accentColor))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ShortsLanguageOption.ALL_OPTIONS.forEach { opt ->
                        val selected = opt.code in preferredLanguages
                        LiquidGlassCard(
                            shape = CircleShape,
                            tint = if (selected) accentColor.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.08f),
                            blurEnabled = false,
                            onClick = { onToggleLanguage(opt.code) },
                        ) {
                            Text(
                                text = opt.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (selected) Color(0xFF1A1407) else AetherColors.TextPrimary,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
                if (hiddenFeedbackCount > 0) {
                    TextButton(
                        onClick = {
                            showPrefsSheet = false
                            onResetFeedback()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Reset $hiddenFeedbackCount hidden/Show Less filters", color = AetherColors.TextSecondary)
                    }
                }
                FilledTonalButton(
                    onClick = {
                        showPrefsSheet = false
                        onRefresh()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Apply & Refresh Shorts")
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        when {
            isLoading && shorts.isEmpty() -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(color = accentColor)
                    Spacer(Modifier.height(12.dp))
                    Text("Loading Shorts...", style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary))
                }
            }

            errorMessage != null && shorts.isEmpty() -> {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = AetherColors.AccentGold, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("Couldn't load Shorts", style = MaterialTheme.typography.titleMedium.copy(color = Color.White))
                    Spacer(Modifier.height(6.dp))
                    Text(errorMessage, style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary))
                    Spacer(Modifier.height(14.dp))
                    FilledTonalButton(
                        onClick = onRefresh,
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = accentColor, contentColor = Color(0xFF1A1407)),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Retry", fontWeight = FontWeight.Bold)
                    }
                }
            }

            shorts.isEmpty() -> {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("No genuine Shorts returned right now", style = MaterialTheme.typography.titleMedium.copy(color = Color.White))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Aether won't substitute regular videos here. Try refreshing or adjusting your language preferences.",
                        style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary),
                    )
                    Spacer(Modifier.height(14.dp))
                    FilledTonalButton(
                        onClick = onRefresh,
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = accentColor, contentColor = Color(0xFF1A1407)),
                    ) {
                        Text("Load Shorts", fontWeight = FontWeight.Bold)
                    }
                }
            }

            else -> {
                val pagerState = rememberPagerState(pageCount = { shorts.size })

                // Activate the settled Short and pause/switch cleanly away from the previous one.
                LaunchedEffect(pagerState.settledPage, shorts.size) {
                    val idx = pagerState.settledPage.coerceIn(0, shorts.lastIndex)
                    val current = shorts.getOrNull(idx) ?: return@LaunchedEffect
                    if (current.id != activeTrackId) {
                        renderedFirstFrameId = null
                        onActivateShort(current, shorts)
                    }
                    // Smooth pagination when nearing the end of the Shorts feed
                    if (hasMore && !isLoadingMore && idx >= shorts.size - 3) {
                        onLoadMore()
                    }
                }

                // Auto-hide play/pause pulse icon after tapping
                LaunchedEffect(showPlayPausePulse) {
                    if (showPlayPausePulse) {
                        delay(650L)
                        showPlayPausePulse = false
                    }
                }

                VerticalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 0,
                    key = { idx -> shorts.getOrNull(idx)?.id ?: "short_$idx" },
                ) { page ->
                    val short = shorts[page]
                    val isSettledActive = page == pagerState.settledPage
                    val isCurrent = short.id == activeTrackId && isSettledActive
                    val isLiked = short.id in likedIds
                    val isSub = short.channelId != null && short.channelId in subscribedIds
                    val videoReady = isCurrent && renderedFirstFrameId == short.id
                    val posterAlpha by animateFloatAsState(
                        targetValue = if (videoReady) 0f else 1f,
                        animationSpec = tween(220),
                        label = "short_poster_fade",
                    )

                    val heartScale = remember(short.id) { Animatable(0f) }
                    val heartAlpha = remember(short.id) { Animatable(0f) }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                            .pointerInput(short.id, isCurrent) {
                                detectTapGestures(
                                    onTap = {
                                        if (isCurrent) {
                                            onTogglePlayPause()
                                            showPlayPausePulse = true
                                        }
                                    },
                                    onDoubleTap = {
                                        if (!isLiked) onToggleLike(short)
                                        scope.launch {
                                            heartScale.snapTo(0.4f)
                                            heartAlpha.snapTo(1f)
                                            heartScale.animateTo(
                                                1.25f,
                                                spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
                                            )
                                            delay(260L)
                                            heartAlpha.animateTo(0f, tween(280))
                                        }
                                    },
                                )
                            },
                    ) {
                        // 1. Dedicated portrait PlayerView bound ONLY to the active settled Short page
                        if (isCurrent && mediaController != null) {
                            AndroidView(
                                factory = { ctx ->
                                    (LayoutInflater.from(ctx)
                                        .inflate(R.layout.view_shorts_player, null, false) as PlayerView)
                                        .apply {
                                            useController = false
                                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                            layoutParams = FrameLayout.LayoutParams(
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                            )
                                            player = mediaController
                                        }
                                },
                                update = { view ->
                                    if (view.player !== mediaController) {
                                        view.player = mediaController
                                    }
                                    view.keepScreenOn = isPlaying
                                },
                                onRelease = { view ->
                                    view.player = null
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        // 2. Portrait poster thumbnail fading out smoothly once the first video frame renders
                        if (posterAlpha > 0.01f && !short.artworkUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = short.artworkUrl,
                                contentDescription = short.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .alpha(posterAlpha),
                            )
                        }

                        // 3. Subtle top & bottom gradient scrims for crisp readable chrome
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Black.copy(alpha = 0.52f),
                                        0.20f to Color.Transparent,
                                        0.68f to Color.Transparent,
                                        1f to Color.Black.copy(alpha = 0.85f),
                                    ),
                                ),
                        )

                        // 4. Buffering / playback error overlay
                        if (isCurrent && !playbackError.isNullOrBlank()) {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color.Black.copy(alpha = 0.72f))
                                    .padding(horizontal = 20.dp, vertical = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = accentColor, modifier = Modifier.size(30.dp))
                                Spacer(Modifier.height(6.dp))
                                Text("Playback error", style = MaterialTheme.typography.titleSmall.copy(color = Color.White))
                                Text(
                                    text = playbackError,
                                    style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.TextSecondary),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(10.dp))
                                FilledTonalButton(
                                    onClick = onRetryShort,
                                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = accentColor, contentColor = Color(0xFF1A1407)),
                                ) {
                                    Text("Retry", fontWeight = FontWeight.Bold)
                                }
                            }
                        } else if (isCurrent && (isBuffering || isSwitchingMode)) {
                            CircularProgressIndicator(
                                color = accentColor,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(38.dp).align(Alignment.Center),
                            )
                        }

                        // 5. Center Play/Pause indicator (visible while paused or briefly after tapping)
                        AnimatedVisibility(
                            visible = isCurrent && playbackError.isNullOrBlank() && ((!isPlaying && !isBuffering && !isSwitchingMode) || showPlayPausePulse),
                            enter = fadeIn(tween(120)),
                            exit = fadeOut(tween(200)),
                            modifier = Modifier.align(Alignment.Center),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(66.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.45f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(38.dp),
                                )
                            }
                        }

                        // 6. Double-tap glowing gold heart burst
                        if (heartAlpha.value > 0.01f) {
                            Icon(
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = AetherColors.AccentGoldBright,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(96.dp)
                                    .graphicsLayer {
                                        scaleX = heartScale.value
                                        scaleY = heartScale.value
                                        alpha = heartAlpha.value
                                    },
                            )
                        }

                        // 7. Right-side Shorts action rail (Like, Comment, Share, More/Not Interested/Show Less)
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .padding(end = 12.dp, bottom = 52.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            IconButton(
                                onClick = { onToggleLike(short) },
                                modifier = Modifier.size(46.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.48f)),
                            ) {
                                Icon(
                                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = "Like",
                                    tint = if (isLiked) AetherColors.AccentGoldBright else Color.White,
                                )
                            }
                            IconButton(
                                onClick = {
                                    activeCommentsShort = short
                                    onLoadComments(short)
                                },
                                modifier = Modifier.size(46.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.48f)),
                            ) {
                                Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = "Comments", tint = Color.White)
                            }
                            IconButton(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "${short.title} — https://youtube.com/shorts/${short.id}")
                                    }
                                    runCatching { context.startActivity(Intent.createChooser(shareIntent, "Share Short")) }
                                },
                                modifier = Modifier.size(46.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.48f)),
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share", tint = Color.White)
                            }
                            var moreExpanded by remember(short.id) { mutableStateOf(false) }
                            Box {
                                IconButton(
                                    onClick = { moreExpanded = true },
                                    modifier = Modifier.size(46.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.48f)),
                                ) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "More options", tint = Color.White)
                                }
                                DropdownMenu(
                                    expanded = moreExpanded,
                                    onDismissRequest = { moreExpanded = false },
                                    containerColor = Color(0xFF171B28),
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Not interested", color = AetherColors.TextPrimary) },
                                        leadingIcon = { Icon(Icons.Rounded.ThumbDownOffAlt, contentDescription = null, tint = AetherColors.AccentGold) },
                                        onClick = {
                                            moreExpanded = false
                                            onNotInterested(short)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Show less from ${short.artist.ifBlank { "creator" }}", color = AetherColors.TextPrimary) },
                                        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null, tint = AetherColors.TextSecondary) },
                                        onClick = {
                                            moreExpanded = false
                                            onShowLess(short)
                                        },
                                    )
                                }
                            }
                        }

                        // 8. Bottom creator, subscribe, title & views overlay
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .navigationBarsPadding()
                                .fillMaxWidth(0.79f)
                                .padding(start = 16.dp, bottom = 36.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable(enabled = !short.channelId.isNullOrBlank()) {
                                            short.channelId?.let(onOpenChannel)
                                        },
                                ) {
                                    Box(
                                        modifier = Modifier.size(34.dp).clip(CircleShape).background(accentColor.copy(alpha = 0.25f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (!short.channelAvatarUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = short.channelAvatarUrl,
                                                contentDescription = short.artist,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Icon(Icons.Rounded.Person, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = short.artist.ifBlank { "Shorts Creator" },
                                        style = MaterialTheme.typography.titleSmall.copy(color = Color.White),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (isSub) Color.White.copy(alpha = 0.22f) else accentColor)
                                        .clickable { onToggleSubscribe(short) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (isSub) {
                                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                            Spacer(Modifier.width(3.dp))
                                        }
                                        Text(
                                            text = if (isSub) "Subscribed" else "Subscribe",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = if (isSub) Color.White else Color(0xFF1A1407),
                                                fontWeight = FontWeight.Bold,
                                            ),
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = short.title,
                                style = MaterialTheme.typography.titleMedium.copy(color = Color.White),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                short.viewCountText?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall.copy(color = Color.White.copy(alpha = 0.78f)))
                                }
                                short.publishedTimeText?.let {
                                    Text("• $it", style = MaterialTheme.typography.bodySmall.copy(color = Color.White.copy(alpha = 0.65f)))
                                }
                            }
                        }

                        // 9. Thin playback progress bar at bottom edge of the active Short
                        if (isCurrent && durationMs > 0L) {
                            LinearProgressIndicator(
                                progress = { (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) },
                                color = accentColor,
                                trackColor = Color.White.copy(alpha = 0.18f),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .fillMaxWidth()
                                    .height(2.5.dp),
                            )
                        }
                    }
                }

                // Pagination loading chip
                if (isLoadingMore) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 12.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.68f))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CircularProgressIndicator(color = accentColor, strokeWidth = 2.dp, modifier = Modifier.size(12.dp))
                            Text("Loading more Shorts...", style = MaterialTheme.typography.labelSmall.copy(color = Color.White))
                        }
                    }
                }
            }
        }

        // Top Shorts header bar with Back button, feed badge, History, Preferences, Refresh & Hide
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close Shorts", tint = Color.White)
                }
                Column {
                    Text(
                        text = "Shorts",
                        style = MaterialTheme.typography.titleLarge.copy(color = Color.White, fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = feedLabel,
                        style = MaterialTheme.typography.labelSmall.copy(color = accentColor),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenShortsHistory) {
                    Icon(Icons.Rounded.History, contentDescription = "Shorts history", tint = Color.White)
                }
                IconButton(onClick = { showPrefsSheet = true }) {
                    Icon(Icons.Rounded.Tune, contentDescription = "Shorts preferences", tint = Color.White)
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Shorts", tint = Color.White)
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.48f))
                        .clickable(onClick = onDisableShorts)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text("Hide", style = MaterialTheme.typography.labelSmall.copy(color = Color.White))
                }
            }
        }
    }
}
