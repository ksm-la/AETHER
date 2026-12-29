package io.github.aethermusic.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.aethermusic.app.notifications.NotificationPreference
import io.github.aethermusic.app.ui.components.ArtworkBox
import io.github.aethermusic.app.ui.components.NotificationBellMenuButton
import io.github.aethermusic.app.ui.glass.LiquidGlassCard
import io.github.aethermusic.app.ui.theme.AetherColors
import io.github.aethermusic.app.viewmodel.ChannelUiState
import io.github.aethermusic.innertube.model.ChannelTab
import io.github.aethermusic.innertube.model.MediaTrack

/**
 * Full-screen Liquid Glass Channel page displaying banner, avatar, handle,
 * subscriber & video counts, Subscribe toggle, expandable description,
 * switchable channel tabs (Home/Videos/Shorts/Live/Playlists), and pagination.
 */
@Composable
fun ChannelScreen(
    state: ChannelUiState,
    accentColor: Color,
    contentBottomPadding: PaddingValues,
    onBack: () -> Unit,
    onToggleSubscribe: () -> Unit,
    onSetNotificationMode: (NotificationPreference) -> Unit = {},
    onSelectTab: (ChannelTab) -> Unit,
    onLoadMore: () -> Unit,
    onVideoClick: (MediaTrack, List<MediaTrack>) -> Unit,
    onDownloadClick: (MediaTrack) -> Unit,
    onPlaylistClick: (MediaTrack) -> Unit = {},
) {
    var expandDescription by remember(state.channelId) { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070A12)),
    ) {
        when {
            state.isLoading && state.page == null -> {
                Column(
                    modifier = Modifier.fillMaxSize().statusBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Text("Channel", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.weight(1f))
                    CircularProgressIndicator(color = accentColor)
                    Spacer(Modifier.weight(1f))
                }
            }

            state.errorMessage != null && state.page == null -> {
                Column(
                    modifier = Modifier.fillMaxSize().statusBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Text("Channel", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodyMedium.copy(color = AetherColors.Danger),
                        modifier = Modifier.padding(24.dp),
                    )
                    Spacer(Modifier.weight(1f))
                }
            }

            state.page != null -> {
                val page = state.page
                val showPlaylistsOnly = state.activeTabTitle?.equals("Playlists", ignoreCase = true) == true
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = contentBottomPadding.calculateBottomPadding()),
                ) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(2.6f),
                        ) {
                            if (!page.bannerUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = page.bannerUrl,
                                    contentDescription = "${page.name} banner",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.linearGradient(
                                                listOf(accentColor.copy(alpha = 0.25f), Color(0xFF0E1320)),
                                            ),
                                        ),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent, Color(0xFF070A12)),
                                        ),
                                    ),
                            )
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .statusBarsPadding()
                                    .padding(8.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.42f)),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = Color.White,
                                )
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.1f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (!page.avatarUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = page.avatarUrl,
                                        contentDescription = page.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(Icons.Rounded.Person, contentDescription = null, tint = accentColor)
                                }
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = page.name,
                                    style = MaterialTheme.typography.headlineSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val meta = listOfNotNull(
                                    page.handle,
                                    page.subscriberCountText,
                                    page.videoCountText,
                                ).joinToString(" • ")
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodySmall.copy(color = accentColor),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            val subTint by animateColorAsState(
                                if (state.isSubscribed) Color.White.copy(alpha = 0.14f) else accentColor.copy(alpha = 0.88f),
                                label = "ch_sub_tint",
                            )
                            LiquidGlassCard(
                                shape = RoundedCornerShape(999.dp),
                                tint = subTint,
                                onClick = onToggleSubscribe,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (state.isSubscribed) {
                                        Icon(
                                            imageVector = Icons.Rounded.NotificationsActive,
                                            contentDescription = null,
                                            tint = accentColor,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = if (state.isSubscribed) "Subscribed" else "Subscribe",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            color = if (state.isSubscribed) accentColor else Color(0xFF06131C),
                                            fontWeight = FontWeight.Bold,
                                        ),
                                    )
                                }
                            }
                        }

                        if (state.isSubscribed) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp)
                                    .padding(bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Alerts:",
                                    style = MaterialTheme.typography.labelMedium.copy(color = AetherColors.TextSecondary),
                                )
                                NotificationBellMenuButton(
                                    currentMode = state.notificationMode,
                                    onSelectMode = onSetNotificationMode,
                                )
                            }
                        }

                        page.description?.takeIf { it.isNotBlank() }?.let { desc ->
                            LiquidGlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(16.dp),
                                tint = Color(0xFF141824).copy(alpha = 0.55f),
                                onClick = { expandDescription = !expandDescription },
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = desc,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = if (expandDescription) Int.MAX_VALUE else 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (expandDescription) "Show less" else "More",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = accentColor,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                            }
                        }

                        // Switchable Channel Tabs (Home, Videos, Shorts, Live, Playlists)
                        if (page.tabs.isNotEmpty()) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(page.tabs, key = { it.title }) { tab ->
                                    val isSelected = if (state.activeTabTitle != null) {
                                        tab.title.equals(state.activeTabTitle, ignoreCase = true)
                                    } else {
                                        tab.selected
                                    }
                                    val tint by animateColorAsState(
                                        if (isSelected) accentColor.copy(alpha = 0.26f) else Color(0xFF141824).copy(alpha = 0.58f),
                                        label = "ch_tab_${tab.title}",
                                    )
                                    LiquidGlassCard(
                                        shape = RoundedCornerShape(18.dp),
                                        tint = tint,
                                        onClick = { onSelectTab(tab) },
                                    ) {
                                        Text(
                                            text = tab.title,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                color = if (isSelected) accentColor else AetherColors.TextSecondary,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            ),
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "Videos (${page.videos.size})",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                            )
                        }
                    }

                    if (state.isLoadingTab) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(color = accentColor, strokeWidth = 2.5.dp)
                            }
                        }
                    } else if (showPlaylistsOnly || (state.videos.isEmpty() && state.playlists.isNotEmpty())) {
                        items(state.playlists, key = { "pl_${it.id}" }) { pl ->
                            LiquidGlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(16.dp),
                                tint = Color(0xFF141824).copy(alpha = 0.58f),
                                onClick = { onPlaylistClick(pl) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ArtworkBox(
                                        artworkUrl = pl.artworkUrl,
                                        contentDescription = pl.title,
                                        size = 64.dp,
                                        cornerRadius = 10.dp,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(pl.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                                        Text(pl.artist, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Icon(Icons.Rounded.PlaylistPlay, contentDescription = null, tint = accentColor)
                                }
                            }
                        }
                    } else {
                        items(state.videos, key = { it.id }) { video ->
                            VideoFeedCard(
                                video = video,
                                accentColor = accentColor,
                                onClick = { onVideoClick(video, state.videos) },
                                onChannelClick = {},
                                onDownloadClick = { onDownloadClick(video) },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            )
                        }
                        if (state.continuation != null) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (state.isLoadingMore) {
                                        CircularProgressIndicator(color = accentColor, modifier = Modifier.size(24.dp))
                                    } else {
                                        FilledTonalButton(
                                            onClick = onLoadMore,
                                            colors = ButtonDefaults.filledTonalButtonColors(
                                                containerColor = accentColor.copy(alpha = 0.22f),
                                                contentColor = accentColor,
                                            ),
                                        ) {
                                            Text("Load more")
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
