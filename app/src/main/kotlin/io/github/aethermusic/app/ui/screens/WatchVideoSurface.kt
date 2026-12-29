package io.github.aethermusic.app.ui.screens

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import io.github.aethermusic.app.ui.components.PlaybackSpeedBottomSheet
import io.github.aethermusic.app.ui.components.formatMillis
import io.github.aethermusic.app.ui.glass.LiquidGlassCard
import io.github.aethermusic.app.ui.theme.AetherColors
import io.github.aethermusic.app.viewmodel.WatchDetailsState
import io.github.aethermusic.innertube.model.CommentItem
import io.github.aethermusic.innertube.model.MediaTrack
import io.github.aethermusic.player.PlaybackController
import io.github.aethermusic.player.PlaybackUiState
import io.github.aethermusic.player.VideoResolutionOption
import kotlin.math.abs
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerSurface(
    mediaController: MediaController?,
    state: PlaybackUiState,
    accentColor: Color,
    isFullscreen: Boolean,
    isInPip: Boolean,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSelectQuality: (VideoResolutionOption) -> Unit,
    onSelectAudioLanguage: (String?) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onToggleOffScreenPlay: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    var controlsVisible by remember { mutableStateOf(true) }
    var showQualityMenu by remember { mutableStateOf(false) }
    var showLanguageMenu by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var isHoldBoosting2x by remember { mutableStateOf(false) }
    val latestSpeed by rememberUpdatedState(state.playbackSpeed)
    val latestSelectSpeed by rememberUpdatedState(onSelectSpeed)
    val latestIsInPip by rememberUpdatedState(isInPip)

    val durationMs = state.durationMs.coerceAtLeast(1L)
    val sliderFraction = if (dragging) dragFraction else (state.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    val canSkipNext = state.currentIndex in 0 until state.queue.lastIndex
    val canSkipPrev = state.currentIndex > 0 || state.positionMs > 3_000L

    Box(
        modifier = modifier
            .then(
                if (isFullscreen || isInPip) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(20.dp))
                },
            )
            .background(Color.Black)
            .clickable(
                enabled = !isInPip,
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = { controlsVisible = !controlsVisible },
            ),
    ) {
        if (mediaController != null) {
            AndroidView(
                factory = { ctx ->
                    (android.view.LayoutInflater.from(ctx)
                        .inflate(io.github.aethermusic.app.R.layout.view_video_player, null, false) as PlayerView)
                        .apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            keepScreenOn = true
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
                    view.keepScreenOn = state.isPlaying
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (state.isBuffering || state.isSwitchingMode) {
            CircularProgressIndicator(
                color = accentColor,
                modifier = Modifier.size(34.dp).align(Alignment.Center),
            )
        }

        // Glowing top-center indicator during press-and-hold 2x boost
        AnimatedVisibility(
            visible = isHoldBoosting2x && !isInPip,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(accentColor.copy(alpha = 0.90f))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "2x",
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = Color(0xFF06131C),
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.FastForward,
                    contentDescription = null,
                    tint = Color(0xFF06131C),
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        // Zero overlay chrome in Picture-in-Picture mode
        AnimatedVisibility(
            visible = controlsVisible && !isHoldBoosting2x && !isInPip,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.50f),
                                Color.Black.copy(alpha = 0.16f),
                                Color.Black.copy(alpha = 0.70f),
                            ),
                        ),
                    ),
            ) {
                // Top-left Off-Screen Play toggle pill + Audio Language picker
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (state.offScreenPlayEnabled) accentColor.copy(alpha = 0.28f)
                                else Color.Black.copy(alpha = 0.45f),
                            )
                            .clickable(onClick = onToggleOffScreenPlay)
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Headphones,
                            contentDescription = "Off-screen play",
                            tint = if (state.offScreenPlayEnabled) accentColor else Color.White,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (state.offScreenPlayEnabled) "Bg On" else "Bg Off",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (state.offScreenPlayEnabled) accentColor else Color.White,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }

                    val activeLang = state.availableAudioLanguages.firstOrNull {
                        it.id == state.selectedAudioLanguageId
                    } ?: state.availableAudioLanguages.firstOrNull { it.isDefault }
                    val langLabel = activeLang?.shortBadge ?: "Lang"
                    Box {
                        OverlayChip(
                            label = langLabel,
                            icon = Icons.Rounded.Translate,
                            onClick = { showLanguageMenu = true },
                        )
                        DropdownMenu(
                            expanded = showLanguageMenu,
                            onDismissRequest = { showLanguageMenu = false },
                            containerColor = Color(0xFF1A1F2E),
                        ) {
                            if (state.availableAudioLanguages.size <= 1) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = activeLang?.displayName ?: "Original audio only",
                                            color = AetherColors.TextSecondary,
                                        )
                                    },
                                    onClick = { showLanguageMenu = false },
                                )
                            } else {
                                state.availableAudioLanguages.forEach { lang ->
                                    val isSelected = lang.id == activeLang?.id
                                    val suffix = when {
                                        lang.isDefault -> " • Original"
                                        lang.isAutoDubbed -> " • Auto-dub"
                                        else -> ""
                                    }
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "${lang.displayName}$suffix",
                                                color = if (isSelected) accentColor else AetherColors.TextPrimary,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        },
                                        onClick = {
                                            showLanguageMenu = false
                                            onSelectAudioLanguage(lang.id)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // Top-right glass controls: Quality, Quick 2x, Speed, PiP
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        OverlayChip(
                            label = if (state.videoQuality == VideoResolutionOption.AUTO && state.activeVideoHeight != null) {
                                "${state.activeVideoHeight}p"
                            } else {
                                state.videoQuality.label
                            },
                            icon = Icons.Rounded.Tune,
                            onClick = { showQualityMenu = true },
                        )
                        DropdownMenu(
                            expanded = showQualityMenu,
                            onDismissRequest = { showQualityMenu = false },
                            containerColor = Color(0xFF1A1F2E),
                        ) {
                            VideoResolutionOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = option.label,
                                            color = if (option == state.videoQuality) accentColor else AetherColors.TextPrimary,
                                        )
                                    },
                                    onClick = {
                                        showQualityMenu = false
                                        onSelectQuality(option)
                                    },
                                )
                            }
                        }
                    }

                    // One-tap 2x speed lock toggle (strictly matches 2.0×)
                    val is2x = abs(state.playbackSpeed - 2.0f) < 0.01f
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (is2x) accentColor.copy(alpha = 0.88f) else Color.Black.copy(alpha = 0.50f))
                            .clickable { onSelectSpeed(if (is2x) 1.0f else 2.0f) }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "2x",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (is2x) Color(0xFF06131C) else Color.White,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }

                    OverlayChip(
                        label = PlaybackController.formatSpeed(state.playbackSpeed),
                        icon = Icons.Rounded.Speed,
                        onClick = { showSpeedMenu = true },
                    )
                    if (showSpeedMenu) {
                        PlaybackSpeedBottomSheet(
                            currentSpeed = state.playbackSpeed,
                            onSelectSpeed = onSelectSpeed,
                            onDismiss = { showSpeedMenu = false },
                        )
                    }

                    IconButton(
                        onClick = onEnterPip,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f)),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PictureInPictureAlt,
                            contentDescription = "Picture in picture",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                // Centered Previous / Play-Pause / Next controls
                if (!state.isBuffering && !state.isSwitchingMode) {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onSkipPrevious,
                            enabled = canSkipPrev,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.46f)),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = "Previous",
                                tint = if (canSkipPrev) Color.White else Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(26.dp),
                            )
                        }

                        IconButton(
                            onClick = onTogglePlayPause,
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.56f)),
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (state.isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(34.dp),
                            )
                        }

                        IconButton(
                            onClick = onSkipNext,
                            enabled = canSkipNext,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.46f)),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Next",
                                tint = if (canSkipNext) Color.White else Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                }

                // Bottom seek bar & fullscreen toggle
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatMillis((sliderFraction * durationMs).toLong()),
                        style = MaterialTheme.typography.labelSmall.copy(color = Color.White),
                    )
                    Slider(
                        value = sliderFraction,
                        onValueChange = {
                            dragging = true
                            dragFraction = it
                        },
                        onValueChangeFinished = {
                            dragging = false
                            onSeekTo((dragFraction * durationMs).toLong())
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = accentColor,
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                        ),
                        modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                    )
                    Text(
                        text = formatMillis(state.durationMs),
                        style = MaterialTheme.typography.labelSmall.copy(color = Color.White),
                    )
                    IconButton(
                        onClick = onToggleFullscreen,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                            contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color.Black.copy(alpha = 0.50f))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}

@Composable
fun WatchDetailsPanel(
    watchState: WatchDetailsState,
    trackTitle: String,
    trackArtist: String,
    accentColor: Color,
    isChannelSubscribed: Boolean = false,
    onToggleSubscribe: () -> Unit = {},
    onOpenChannel: (String) -> Unit,
    onRelatedClick: (MediaTrack, List<MediaTrack>) -> Unit,
    onDownloadClick: (MediaTrack) -> Unit,
    onOpenComments: () -> Unit,
    onRetryRelated: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Related, 1 = Comments

    Column(modifier = modifier.fillMaxSize()) {
        Spacer(Modifier.height(10.dp))
        Text(
            text = trackTitle,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!watchState.viewCountText.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = watchState.viewCountText,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        // Clickable channel strip + Subscribe button
        Spacer(Modifier.height(8.dp))
        LiquidGlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            tint = Color.White.copy(alpha = 0.06f),
            onClick = { watchState.channelId?.let(onOpenChannel) },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!watchState.channelAvatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = watchState.channelAvatarUrl,
                            contentDescription = watchState.channelName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = watchState.channelName ?: trackArtist,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!watchState.subscriberCountText.isNullOrBlank()) {
                        Text(
                            text = watchState.subscriberCountText,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                if (!watchState.channelId.isNullOrBlank()) {
                    val subTint by animateColorAsState(
                        if (isChannelSubscribed) Color.White.copy(alpha = 0.14f) else accentColor.copy(alpha = 0.88f),
                        label = "watch_sub_tint",
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(subTint)
                            .clickable(onClick = onToggleSubscribe)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = if (isChannelSubscribed) "Subscribed" else "Subscribe",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (isChannelSubscribed) accentColor else Color(0xFF06131C),
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Related | Comments pill tabs
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Related (${watchState.relatedVideos.size})", "Comments").forEachIndexed { idx, label ->
                val selected = selectedTab == idx
                val tint by animateColorAsState(
                    if (selected) accentColor.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f),
                    label = "watch_tab_$idx",
                )
                LiquidGlassCard(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    tint = tint,
                    onClick = {
                        selectedTab = idx
                        if (idx == 1) onOpenComments()
                    },
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = if (selected) accentColor else AetherColors.TextSecondary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        modifier = Modifier.align(Alignment.Center).padding(vertical = 8.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        if (selectedTab == 0) {
            when {
                watchState.isLoadingWatch && watchState.relatedVideos.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = accentColor, modifier = Modifier.size(26.dp))
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Loading related videos...",
                                style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary),
                            )
                        }
                    }
                }

                watchState.watchError != null && watchState.relatedVideos.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        LiquidGlassCard(
                            shape = RoundedCornerShape(18.dp),
                            tint = Color.White.copy(alpha = 0.06f),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "Couldn't load related videos",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = watchState.watchError,
                                    style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(10.dp))
                                androidx.compose.material3.FilledTonalButton(
                                    onClick = onRetryRelated,
                                    colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                                        containerColor = accentColor.copy(alpha = 0.24f),
                                        contentColor = accentColor,
                                    ),
                                ) {
                                    Text("Retry", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                watchState.relatedVideos.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "No related videos found",
                                style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary),
                            )
                            Spacer(Modifier.height(8.dp))
                            androidx.compose.material3.TextButton(onClick = onRetryRelated) {
                                Text("Refresh", color = accentColor, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(watchState.relatedVideos, key = { it.id }) { related ->
                            RelatedVideoRow(
                                video = related,
                                onClick = { onRelatedClick(related, watchState.relatedVideos) },
                                onDownload = { onDownloadClick(related) },
                            )
                        }
                    }
                }
            }
        } else {
            when {
                watchState.isLoadingComments -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = accentColor, modifier = Modifier.size(26.dp))
                    }
                }

                watchState.comments.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (watchState.commentsLoaded) "No comments available" else "Tap Comments to load",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(watchState.comments, key = { it.id }) { comment ->
                            CommentRow(comment = comment, accentColor = accentColor)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RelatedVideoRow(
    video: MediaTrack,
    onClick: () -> Unit,
    onDownload: () -> Unit,
) {
    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        tint = Color.White.copy(alpha = 0.05f),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(120.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                if (!video.artworkUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = video.artworkUrl,
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = AetherColors.TextSecondary,
                        modifier = Modifier.size(24.dp),
                    )
                }
                video.durationText?.takeIf { it.isNotBlank() }?.let { dur ->
                    Text(
                        text = dur,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.82f))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = video.artist.ifBlank { "Creator" },
                    style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val stats = listOfNotNull(
                    video.viewCountText?.takeIf { it.isNotBlank() },
                    video.publishedTimeText?.takeIf { it.isNotBlank() },
                ).joinToString(" • ")
                if (stats.isNotBlank()) {
                    Text(
                        text = stats,
                        style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.TextMuted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onDownload, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Rounded.DownloadForOffline,
                    contentDescription = "Download to Device",
                    tint = AetherColors.TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun CommentRow(
    comment: CommentItem,
    accentColor: Color,
) {
    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        tint = Color.White.copy(alpha = 0.05f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.14f)),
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
                    Icon(Icons.Rounded.Person, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = comment.author,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    comment.publishedTimeText?.takeIf { it.isNotBlank() }?.let { published ->
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = published,
                            style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.TextMuted),
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = comment.text,
                    style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextPrimary),
                )
                val likes = comment.likeCountText?.takeIf { it.isNotBlank() }
                val replies = comment.replyCountText?.takeIf { it.isNotBlank() }
                if (likes != null || replies != null) {
                    Spacer(Modifier.height(5.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (likes != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.ThumbUp, contentDescription = null, tint = AetherColors.TextMuted, modifier = Modifier.size(12.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(likes, style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.TextMuted))
                            }
                        }
                        if (replies != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, tint = AetherColors.TextMuted, modifier = Modifier.size(12.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(replies, style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.TextMuted))
                            }
                        }
                    }
                }
            }
        }
    }
}
