package io.github.aethermusic.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.aethermusic.app.ui.components.ArtworkBox
import io.github.aethermusic.app.ui.components.SleepTimerBottomSheet
import io.github.aethermusic.app.ui.components.formatMillis
import kotlinx.coroutines.launch
import kotlin.math.abs
import io.github.aethermusic.app.ui.glass.AmbientMeshBackground
import io.github.aethermusic.app.ui.glass.AmbientPalette
import io.github.aethermusic.app.ui.glass.LiquidGlassCard
import io.github.aethermusic.app.ui.glass.StreamModeTogglePill
import io.github.aethermusic.app.ui.theme.AetherColors
import io.github.aethermusic.app.viewmodel.NowPlayingLyricsState
import io.github.aethermusic.app.viewmodel.WatchDetailsState
import io.github.aethermusic.innertube.model.MediaTrack
import io.github.aethermusic.lyrics.model.LyricLine
import io.github.aethermusic.player.PlayableTrack
import io.github.aethermusic.player.PlaybackMediaMode
import io.github.aethermusic.player.PlaybackRepeatMode
import io.github.aethermusic.player.PlaybackUiState
import io.github.aethermusic.player.SleepTimerOption
import io.github.aethermusic.player.VideoResolutionOption
import androidx.media3.session.MediaController

private enum class NowPlayingMode {
    ARTWORK,
    LYRICS,
    RECOMMENDED,
    QUEUE,
}

@Composable
fun NowPlayingSheet(
    state: PlaybackUiState,
    lyricsState: NowPlayingLyricsState,
    watchState: WatchDetailsState,
    mediaController: MediaController?,
    palette: AmbientPalette,
    isLiked: Boolean,
    isChannelSubscribed: Boolean = false,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: (PlayableTrack) -> Unit,
    onAddToPlaylist: (PlayableTrack) -> Unit,
    onToggleOffline: (PlayableTrack) -> Unit,
    onOpenEqualizer: () -> Unit,
    onSelectSleepTimer: (SleepTimerOption) -> Unit,
    onQueueItemClick: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onSwitchMediaMode: (PlaybackMediaMode) -> Unit,
    onSelectVideoQuality: (VideoResolutionOption) -> Unit,
    onSelectAudioLanguage: (String?) -> Unit,
    onSelectPlaybackSpeed: (Float) -> Unit,
    onToggleOffScreenPlay: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenChannel: (String) -> Unit,
    onToggleChannelSubscribe: () -> Unit = {},
    onOpenArtist: (String, String?) -> Unit = { _, _ -> },
    onRecommendedTrackClick: (MediaTrack, List<MediaTrack>) -> Unit = { _, _ -> },
    onAddRecommendedToQueue: (MediaTrack) -> Unit = {},
    onRelatedVideoClick: (MediaTrack, List<MediaTrack>) -> Unit,
    onDownloadMedia: (MediaTrack) -> Unit,
    onOpenComments: () -> Unit,
    onRetryRelated: () -> Unit = {},
    onRetry: () -> Unit = {},
    onDismissError: () -> Unit = {},
    aiNextSuggestionLabel: String? = null,
    aiNextSuggestionTitle: String? = null,
    onQueueAiSuggestion: () -> Unit = {},
    onOpenIntelligence: () -> Unit = {},
) {
    val track = state.currentTrack ?: return
    var mode by remember { mutableStateOf(NowPlayingMode.ARTWORK) }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var showSleepSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }

    val isVideoMode = state.mediaMode == PlaybackMediaMode.VIDEO
    val isCached = track.id in state.cachedTrackIds
    val durationMs = state.durationMs.coerceAtLeast(1L)
    val sliderValue = if (dragging) dragFraction else (state.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

    // Fullscreen landscape or Picture-in-Picture edge-to-edge video surface
    if (isVideoMode && (state.isFullscreen || state.isInPip)) {
        VideoPlayerSurface(
            mediaController = mediaController,
            state = state,
            accentColor = palette.accent,
            isFullscreen = state.isFullscreen,
            isInPip = state.isInPip,
            onTogglePlayPause = onTogglePlayPause,
            onSkipPrevious = onSkipPrevious,
            onSkipNext = onSkipNext,
            onSeekTo = onSeekTo,
            onSelectQuality = onSelectVideoQuality,
            onSelectAudioLanguage = onSelectAudioLanguage,
            onSelectSpeed = onSelectPlaybackSpeed,
            onToggleOffScreenPlay = onToggleOffScreenPlay,
            onToggleFullscreen = onToggleFullscreen,
            onEnterPip = onEnterPip,
            modifier = Modifier.fillMaxSize(),
        )
        return
    }

    if (showSleepSheet) {
        SleepTimerBottomSheet(
            current = state.sleepTimerOption,
            remainingMs = state.sleepTimerRemainingMs,
            accentColor = palette.accent,
            onDismiss = { showSleepSheet = false },
            onSelect = {
                onSelectSleepTimer(it)
                showSleepSheet = false
            },
        )
    }

    if (showSpeedSheet) {
        io.github.aethermusic.app.ui.components.PlaybackSpeedBottomSheet(
            currentSpeed = state.playbackSpeed,
            onSelectSpeed = onSelectPlaybackSpeed,
            onDismiss = { showSpeedSheet = false },
        )
    }

    val sheetScope = rememberCoroutineScope()
    val dragOffsetY = remember { Animatable(0f) }
    val minimizeThresholdPx = 220f

    LaunchedEffect(track.id) {
        dragOffsetY.snapTo(0f)
    }

    val dragProgress = (dragOffsetY.value / 700f).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = dragOffsetY.value
                val s = 1f - (dragProgress * 0.06f)
                scaleX = s
                scaleY = s
                alpha = 1f - (dragProgress * 0.25f)
            },
    ) {
        // Dynamic Palette breathing mesh background (paused when fullscreen/PiP/background)
        AmbientMeshBackground(
            palette = palette,
            intensity = 0.72f,
            animate = !state.isFullscreen && !state.isInPip,
        )

        val swipeDownModifier = Modifier.pointerInput(Unit) {
            detectVerticalDragGestures(
                onVerticalDrag = { _, dragAmount ->
                    val next = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                    sheetScope.launch { dragOffsetY.snapTo(next) }
                },
                onDragEnd = {
                    sheetScope.launch {
                        if (dragOffsetY.value > minimizeThresholdPx) {
                            dragOffsetY.animateTo(
                                targetValue = 900f,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            )
                            onDismiss()
                            dragOffsetY.snapTo(0f)
                        } else {
                            dragOffsetY.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                            )
                        }
                    }
                },
                onDragCancel = {
                    sheetScope.launch {
                        dragOffsetY.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                        )
                    }
                },
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            // Sleek frosted drag handle + top bar with swipe-down-to-minimize
            Column(modifier = Modifier.fillMaxWidth().then(swipeDownModifier)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.30f)),
                    )
                }

                // Top bar with embedded Audio | Video seamless switcher pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Minimize player",
                            tint = AetherColors.TextPrimary,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        StreamModeTogglePill(
                            selectedMode = state.mediaMode,
                            accentColor = palette.accent,
                            onSelect = onSwitchMediaMode,
                        )
                    }
                    IconButton(onClick = { onAddToPlaylist(track) }) {
                        Icon(
                            imageVector = Icons.Rounded.PlaylistAdd,
                            contentDescription = "Add to playlist",
                            tint = AetherColors.TextPrimary,
                        )
                    }
                }
            }

            if (!isVideoMode) {
                // Glass mode selector pills (Audio mode)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ModePill(
                        label = "Art",
                        icon = Icons.Rounded.GraphicEq,
                        selected = mode == NowPlayingMode.ARTWORK,
                        accent = palette.accent,
                        onClick = { mode = NowPlayingMode.ARTWORK },
                    )
                    Spacer(Modifier.width(8.dp))
                    ModePill(
                        label = "Lyrics",
                        icon = Icons.Rounded.Lyrics,
                        selected = mode == NowPlayingMode.LYRICS,
                        accent = palette.accent,
                        onClick = { mode = NowPlayingMode.LYRICS },
                    )
                    Spacer(Modifier.width(6.dp))
                    ModePill(
                        label = "Recs",
                        icon = Icons.Rounded.AutoAwesome,
                        selected = mode == NowPlayingMode.RECOMMENDED,
                        accent = palette.accent,
                        onClick = { mode = NowPlayingMode.RECOMMENDED },
                    )
                    Spacer(Modifier.width(6.dp))
                    ModePill(
                        label = "Queue",
                        icon = Icons.Rounded.QueueMusic,
                        selected = mode == NowPlayingMode.QUEUE,
                        accent = palette.accent,
                        onClick = { mode = NowPlayingMode.QUEUE },
                    )
                }
            } else {
                Spacer(Modifier.height(10.dp))
            }

            state.errorMessage?.let { errorText ->
                LiquidGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    shape = RoundedCornerShape(16.dp),
                    tint = AetherColors.Danger.copy(alpha = 0.20f),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = errorText,
                            style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFFFD6DA)),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onRetry) {
                            Text("Retry", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = onDismissError, modifier = Modifier.size(30.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss error",
                                tint = AetherColors.TextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            if (isVideoMode) {
                VideoPlayerSurface(
                    mediaController = mediaController,
                    state = state,
                    accentColor = palette.accent,
                    isFullscreen = false,
                    isInPip = false,
                    onTogglePlayPause = onTogglePlayPause,
                    onSkipPrevious = onSkipPrevious,
                    onSkipNext = onSkipNext,
                    onSeekTo = onSeekTo,
                    onSelectQuality = onSelectVideoQuality,
                    onSelectAudioLanguage = onSelectAudioLanguage,
                    onSelectSpeed = onSelectPlaybackSpeed,
                    onToggleOffScreenPlay = onToggleOffScreenPlay,
                    onToggleFullscreen = onToggleFullscreen,
                    onEnterPip = onEnterPip,
                    modifier = swipeDownModifier,
                )
                WatchDetailsPanel(
                    watchState = watchState,
                    trackTitle = track.title,
                    trackArtist = track.artist,
                    accentColor = palette.accent,
                    isChannelSubscribed = isChannelSubscribed,
                    onToggleSubscribe = onToggleChannelSubscribe,
                    onOpenChannel = onOpenChannel,
                    onRelatedClick = onRelatedVideoClick,
                    onDownloadClick = onDownloadMedia,
                    onOpenComments = onOpenComments,
                    onRetryRelated = onRetryRelated,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            } else {
                // Center dynamic content (Audio mode)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                AnimatedContent(
                    targetState = mode,
                    label = "now_playing_mode",
                ) { activeMode ->
                    when (activeMode) {
                        NowPlayingMode.ARTWORK -> {
                            InteractiveArtworkCard(
                                artworkUrl = track.artworkUrl,
                                title = track.title,
                                accentColor = palette.accent,
                                primaryColor = palette.primary,
                                isLiked = isLiked,
                                onSwipeNext = onSkipNext,
                                onSwipePrevious = onSkipPrevious,
                                onDoubleTapLike = { onToggleLike(track) },
                            )
                        }

                        NowPlayingMode.LYRICS -> {
                            SyncedKaraokeLyricsView(
                                state = lyricsState,
                                positionMs = state.positionMs,
                                accentColor = palette.accent,
                                onSeek = onSeekTo,
                            )
                        }

                        NowPlayingMode.RECOMMENDED -> {
                            if (watchState.isLoadingRecommendations && watchState.recommendedTracks.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = palette.accent, strokeWidth = 2.5.dp)
                                }
                            } else if (watchState.recommendedTracks.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "No recommendations available right now",
                                        style = MaterialTheme.typography.bodyMedium.copy(color = AetherColors.TextSecondary),
                                    )
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (!aiNextSuggestionTitle.isNullOrBlank()) {
                                        item(key = "ai_next_pick") {
                                            LiquidGlassCard(
                                                shape = RoundedCornerShape(16.dp),
                                                tint = AetherColors.AccentGold.copy(alpha = 0.16f),
                                                blurEnabled = false,
                                                onClick = onOpenIntelligence,
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "AETHER Intelligence • ${aiNextSuggestionLabel ?: "Local"}",
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                color = AetherColors.AccentGoldBright,
                                                            ),
                                                        )
                                                        Text(
                                                            text = "Up next: $aiNextSuggestionTitle",
                                                            style = MaterialTheme.typography.titleSmall,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                    IconButton(
                                                        onClick = onQueueAiSuggestion,
                                                        modifier = Modifier.size(34.dp),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Add,
                                                            contentDescription = "Queue AI pick",
                                                            tint = AetherColors.AccentGoldBright,
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    itemsIndexed(
                                        watchState.recommendedTracks,
                                        key = { idx, t -> "rec_${t.id}_$idx" },
                                    ) { _, item ->
                                        LiquidGlassCard(
                                            shape = RoundedCornerShape(16.dp),
                                            tint = Color(0xFF141824).copy(alpha = 0.50f),
                                            onClick = {
                                                onRecommendedTrackClick(item, watchState.recommendedTracks)
                                            },
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                ArtworkBox(
                                                    artworkUrl = item.artworkUrl,
                                                    contentDescription = item.title,
                                                    size = 44.dp,
                                                    cornerRadius = 10.dp,
                                                )
                                                Spacer(Modifier.width(10.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        item.title,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        item.artist,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { onAddRecommendedToQueue(item) },
                                                    modifier = Modifier.size(34.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Add,
                                                        contentDescription = "Add to queue",
                                                        tint = palette.accent,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        NowPlayingMode.QUEUE -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                itemsIndexed(state.queue, key = { idx, t -> "${t.id}_$idx" }) { idx, item ->
                                    val isCurrent = idx == state.currentIndex
                                    LiquidGlassCard(
                                        shape = RoundedCornerShape(16.dp),
                                        tint = if (isCurrent) palette.accent.copy(alpha = 0.20f) else Color(0xFF141824).copy(alpha = 0.48f),
                                        onClick = { onQueueItemClick(idx) },
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            ArtworkBox(
                                                artworkUrl = item.artworkUrl,
                                                contentDescription = item.title,
                                                size = 42.dp,
                                                cornerRadius = 10.dp,
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    item.title,
                                                    style = MaterialTheme.typography.titleSmall.copy(
                                                        color = if (isCurrent) palette.accent else AetherColors.TextPrimary,
                                                    ),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    item.artist,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            IconButton(
                                                enabled = idx > 0,
                                                onClick = { onMoveQueueItem(idx, idx - 1) },
                                                modifier = Modifier.size(32.dp),
                                            ) {
                                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(
                                                enabled = idx < state.queue.lastIndex,
                                                onClick = { onMoveQueueItem(idx, idx + 1) },
                                                modifier = Modifier.size(32.dp),
                                            ) {
                                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(
                                                onClick = { onRemoveQueueItem(idx) },
                                                modifier = Modifier.size(32.dp),
                                            ) {
                                                Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Track info + like (artist name opens full Artist page)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artist.ifBlank { "Unknown artist" },
                        style = MaterialTheme.typography.bodyMedium.copy(color = palette.accent.copy(alpha = 0.92f)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(enabled = track.artist.isNotBlank()) {
                                onOpenArtist(track.artist, track.channelId)
                            }
                            .padding(vertical = 2.dp),
                    )
                }
                IconButton(onClick = { onToggleLike(track) }) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isLiked) "Unlike" else "Like",
                        tint = if (isLiked) palette.accent else AetherColors.TextPrimary,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            // Seek bar
            Slider(
                value = sliderValue,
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
                    activeTrackColor = palette.accent,
                    inactiveTrackColor = Color.White.copy(alpha = 0.18f),
                ),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    formatMillis((sliderValue * durationMs).toLong()),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    formatMillis(state.durationMs),
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Spacer(Modifier.height(10.dp))

            // Primary transport controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onToggleShuffle) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (state.shuffleEnabled) palette.accent else AetherColors.TextSecondary,
                    )
                }
                IconButton(onClick = onSkipPrevious, modifier = Modifier.size(52.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        tint = AetherColors.TextPrimary,
                        modifier = Modifier.size(36.dp),
                    )
                }
                LiquidGlassCard(
                    modifier = Modifier.size(72.dp),
                    shape = CircleShape,
                    tint = palette.accent.copy(alpha = 0.90f),
                    onClick = onTogglePlayPause,
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (state.isBuffering) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(26.dp),
                                color = Color(0xFF06131C),
                                strokeWidth = 2.8.dp,
                            )
                        } else {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (state.isPlaying) "Pause" else "Play",
                                tint = Color(0xFF06131C),
                                modifier = Modifier.size(38.dp),
                            )
                        }
                    }
                }
                IconButton(onClick = onSkipNext, modifier = Modifier.size(52.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = AetherColors.TextPrimary,
                        modifier = Modifier.size(36.dp),
                    )
                }
                IconButton(onClick = onCycleRepeat) {
                    Icon(
                        imageVector = if (state.repeatMode == PlaybackRepeatMode.ONE) {
                            Icons.Rounded.RepeatOne
                        } else {
                            Icons.Rounded.Repeat
                        },
                        contentDescription = "Repeat mode",
                        tint = if (state.repeatMode != PlaybackRepeatMode.OFF) palette.accent else AetherColors.TextSecondary,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Secondary frosted utility pills: Speed, Sleep timer, EQ, Language, Offline save
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                ModePill(
                    label = io.github.aethermusic.player.PlaybackController.formatSpeed(state.playbackSpeed),
                    icon = androidx.compose.material.icons.Icons.Rounded.Speed,
                    selected = kotlin.math.abs(state.playbackSpeed - 1.0f) >= 0.01f,
                    accent = palette.accent,
                    onClick = { showSpeedSheet = true },
                )
                val sleepLabel = state.sleepTimerRemainingMs?.let {
                    "Sleep ${formatMillis(it)}"
                } ?: if (state.sleepTimerOption == SleepTimerOption.END_OF_TRACK) {
                    "End of track"
                } else {
                    "Sleep"
                }
                ModePill(
                    label = sleepLabel,
                    icon = Icons.Rounded.Bedtime,
                    selected = state.sleepTimerOption != SleepTimerOption.OFF,
                    accent = palette.accent,
                    onClick = { showSleepSheet = true },
                )
                ModePill(
                    label = if (state.audioEffects.enabled) "EQ On" else "EQ",
                    icon = Icons.Rounded.Equalizer,
                    selected = state.audioEffects.enabled,
                    accent = palette.accent,
                    onClick = onOpenEqualizer,
                )
                if (state.availableAudioLanguages.size > 1) {
                    var showAudioLangMenu by remember { mutableStateOf(false) }
                    val activeLang = state.availableAudioLanguages.firstOrNull {
                        it.id == state.selectedAudioLanguageId
                    } ?: state.availableAudioLanguages.firstOrNull { it.isDefault }
                    Box {
                        ModePill(
                            label = activeLang?.shortBadge ?: "Lang",
                            icon = androidx.compose.material.icons.Icons.Rounded.Translate,
                            selected = activeLang?.isDefault == false,
                            accent = palette.accent,
                            onClick = { showAudioLangMenu = true },
                        )
                        androidx.compose.material3.DropdownMenu(
                            expanded = showAudioLangMenu,
                            onDismissRequest = { showAudioLangMenu = false },
                            containerColor = Color(0xFF1A1F2E),
                        ) {
                            state.availableAudioLanguages.forEach { lang ->
                                val isSel = lang.id == activeLang?.id
                                val suffix = when {
                                    lang.isDefault -> " • Original"
                                    lang.isAutoDubbed -> " • Auto-dub"
                                    else -> ""
                                }
                                androidx.compose.material3.DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "${lang.displayName}$suffix",
                                            color = if (isSel) palette.accent else AetherColors.TextPrimary,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    },
                                    onClick = {
                                        showAudioLangMenu = false
                                        onSelectAudioLanguage(lang.id)
                                    },
                                )
                            }
                        }
                    }
                }
                ModePill(
                    label = if (isCached) "Offline" else "Download",
                    icon = if (isCached) Icons.Rounded.DownloadDone else Icons.Rounded.DownloadForOffline,
                    selected = isCached,
                    accent = palette.accent,
                    onClick = { onToggleOffline(track) },
                )
            }
            }
        }
    }
}

@Composable
private fun ModePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val tint by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.08f),
        label = "pill_$label",
    )
    LiquidGlassCard(
        shape = RoundedCornerShape(18.dp),
        tint = tint,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else AetherColors.TextSecondary,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = if (selected) accent else AetherColors.TextPrimary,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SyncedKaraokeLyricsView(
    state: NowPlayingLyricsState,
    positionMs: Long,
    accentColor: Color,
    onSeek: (Long) -> Unit,
) {
    val listState = rememberLazyListState()
    val doc = state.document

    if (state.isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = accentColor, strokeWidth = 2.5.dp)
        }
        return
    }

    if (doc == null || doc.isEmpty) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "No lyrics available for this track",
                style = MaterialTheme.typography.titleMedium.copy(color = AetherColors.TextSecondary),
            )
        }
        return
    }

    if (!doc.isSynced) {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                Text(
                    text = doc.plainText.orEmpty(),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 19.sp,
                        lineHeight = 32.sp,
                        color = AetherColors.TextPrimary.copy(alpha = 0.88f),
                    ),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 20.dp),
                )
            }
        }
        return
    }

    val activeIndex = doc.lines.indexOfLast { line ->
        line.startTimeMs != null && line.startTimeMs!! <= positionMs
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0) {
            listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(doc.lines) { idx, line ->
            val isActive = idx == activeIndex
            val lineGlow = if (isActive) {
                Shadow(
                    color = accentColor.copy(alpha = 0.85f),
                    offset = Offset.Zero,
                    blurRadius = 22f,
                )
            } else {
                null
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = line.startTimeMs != null) {
                        line.startTimeMs?.let(onSeek)
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                if (isActive && line.hasWordSync) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        line.words.forEach { word ->
                            val wordLit = positionMs >= word.startTimeMs
                            val wordColor by animateColorAsState(
                                targetValue = if (wordLit) Color.White else Color.White.copy(alpha = 0.42f),
                                animationSpec = tween(160),
                                label = "word_lit",
                            )
                            Text(
                                text = word.text,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    color = wordColor,
                                    fontWeight = FontWeight.ExtraBold,
                                    shadow = if (wordLit) lineGlow else null,
                                ),
                            )
                        }
                    }
                } else {
                    Text(
                        text = line.text.ifBlank { "♪" },
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = if (isActive) 22.sp else 18.sp,
                            lineHeight = 29.sp,
                            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (isActive) Color.White else Color.White.copy(alpha = 0.36f),
                            shadow = lineGlow,
                        ),
                    )
                }
            }
        }
        doc.attribution?.let { source ->
            item {
                Text(
                    text = "Source: $source",
                    style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextMuted),
                    modifier = Modifier.padding(top = 12.dp, bottom = 24.dp),
                )
            }
        }
    }
}

@Composable
private fun InteractiveArtworkCard(
    artworkUrl: String?,
    title: String,
    accentColor: Color,
    primaryColor: Color,
    isLiked: Boolean,
    onSwipeNext: () -> Unit,
    onSwipePrevious: () -> Unit,
    onDoubleTapLike: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    val heartScale = remember { Animatable(0.35f) }
    val heartAlpha = remember { Animatable(0f) }
    val ringScale = remember { Animatable(0.5f) }
    var burstToken by remember { mutableIntStateOf(0) }
    var burstLikedState by remember { mutableStateOf(isLiked) }

    LaunchedEffect(burstToken) {
        if (burstToken == 0) return@LaunchedEffect
        heartScale.snapTo(0.35f)
        heartAlpha.snapTo(0f)
        ringScale.snapTo(0.45f)
        launch {
            heartAlpha.animateTo(0.96f, animationSpec = tween(140))
            heartAlpha.animateTo(0f, animationSpec = tween(420, delayMillis = 120))
        }
        launch {
            heartScale.animateTo(
                1.22f,
                animationSpec = spring(
                    dampingRatio = 0.52f,
                    stiffness = Spring.StiffnessMedium,
                ),
            )
            heartScale.animateTo(1.42f, animationSpec = tween(220))
        }
        launch {
            ringScale.animateTo(1.9f, animationSpec = tween(640))
        }
    }

    val dragProgress = (abs(offsetX.value) / 280f).coerceIn(0f, 1f)
    val swipeThreshold = 150f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    translationX = offsetX.value
                    rotationZ = offsetX.value / 42f
                    val s = 1f - (dragProgress * 0.04f)
                    scaleX = s
                    scaleY = s
                    alpha = 1f - (dragProgress * 0.20f)
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                val current = offsetX.value
                                when {
                                    current < -swipeThreshold -> {
                                        onSwipeNext()
                                        offsetX.snapTo(120f)
                                    }
                                    current > swipeThreshold -> {
                                        onSwipePrevious()
                                        offsetX.snapTo(-120f)
                                    }
                                }
                                offsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = 0.68f,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                )
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                offsetX.animateTo(
                                    0f,
                                    spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                                )
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch {
                                offsetX.snapTo((offsetX.value + dragAmount).coerceIn(-360f, 360f))
                            }
                        },
                    )
                }
                .pointerInput(isLiked) {
                    detectTapGestures(
                        onDoubleTap = {
                            burstLikedState = !isLiked
                            onDoubleTapLike()
                            burstToken++
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            ArtworkBox(
                artworkUrl = artworkUrl,
                contentDescription = title,
                size = 330.dp,
                cornerRadius = 28.dp,
                modifier = Modifier
                    .aspectRatio(1f)
                    .shadow(
                        elevation = 28.dp,
                        shape = RoundedCornerShape(28.dp),
                        ambientColor = accentColor,
                        spotColor = primaryColor,
                    ),
            )

            // Animated glowing glass heart burst on double-tap
            if (heartAlpha.value > 0.01f) {
                Box(
                    modifier = Modifier
                        .size(110.dp)
                        .graphicsLayer {
                            scaleX = ringScale.value
                            scaleY = ringScale.value
                            alpha = heartAlpha.value * 0.55f
                        }
                        .background(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = 0.65f),
                                    Color.White.copy(alpha = 0.25f),
                                    Color.Transparent,
                                ),
                            ),
                            shape = CircleShape,
                        ),
                )
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .graphicsLayer {
                            scaleX = heartScale.value
                            scaleY = heartScale.value
                            alpha = heartAlpha.value
                        }
                        .background(
                            color = Color.White.copy(alpha = 0.22f),
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (burstLikedState) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = null,
                        tint = if (burstLikedState) accentColor else Color.White,
                        modifier = Modifier.size(54.dp),
                    )
                }
            }
        }
    }
}
