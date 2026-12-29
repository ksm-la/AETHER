package io.github.aethermusic.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.aethermusic.app.ui.components.HeaderNotificationBellButton
import io.github.aethermusic.app.ui.glass.LiquidGlassCard
import io.github.aethermusic.app.ui.theme.AetherColors
import io.github.aethermusic.app.viewmodel.HomeUiState
import io.github.aethermusic.app.viewmodel.SearchUiState
import io.github.aethermusic.innertube.model.MediaTrack

@Composable
fun VideoHomeScreen(
    state: HomeUiState,
    accentColor: Color,
    contentBottomPadding: PaddingValues,
    topHeaderPaddingDp: Int = 62,
    unreadNotificationCount: Int = 0,
    onRefresh: () -> Unit,
    onOpenNotifications: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onVideoClick: (MediaTrack, List<MediaTrack>) -> Unit,
    onChannelClick: (String) -> Unit,
    onDownloadClick: (MediaTrack) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            top = topHeaderPaddingDp.dp,
            bottom = contentBottomPadding.calculateBottomPadding(),
        ),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Aether Video", style = MaterialTheme.typography.headlineMedium)
                    Text("Watch & switch seamlessly to Audio", style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = onOpenHistory) {
                    Icon(Icons.Rounded.History, contentDescription = "History", tint = AetherColors.TextSecondary)
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = AetherColors.TextSecondary)
                }
                HeaderNotificationBellButton(
                    unreadCount = unreadNotificationCount,
                    onClick = onOpenNotifications,
                )
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = AetherColors.TextSecondary)
                }
            }
        }

        when {
            state.isLoading && state.shelves.isEmpty() -> {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 80.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = accentColor)
                    }
                }
            }

            state.errorMessage != null && state.shelves.isEmpty() -> {
                item {
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(state.errorMessage, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(10.dp))
                            FilledTonalButton(onClick = onRefresh) { Text("Retry") }
                        }
                    }
                }
            }

            else -> {
                state.shelves.forEach { shelf ->
                    item(key = "hdr_${shelf.id}") {
                        Text(
                            text = shelf.title,
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        )
                    }
                    items(shelf.items, key = { "${shelf.id}_${it.id}" }) { video ->
                        VideoFeedCard(
                            video = video,
                            accentColor = accentColor,
                            onClick = { onVideoClick(video, shelf.items) },
                            onChannelClick = { video.channelId?.let(onChannelClick) },
                            onDownloadClick = { onDownloadClick(video) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VideoSearchScreen(
    state: SearchUiState,
    accentColor: Color,
    contentBottomPadding: PaddingValues,
    topHeaderPaddingDp: Int = 62,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: (String?) -> Unit,
    onClearQuery: () -> Unit,
    onDeleteHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onVideoClick: (MediaTrack, List<MediaTrack>) -> Unit,
    onChannelClick: (String) -> Unit,
    onDownloadClick: (MediaTrack) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = topHeaderPaddingDp.dp),
    ) {
        OutlinedTextField(
            value = state.query,
            onValueChange = onQueryChange,
            placeholder = { Text("Search videos...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = accentColor) },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = onClearQuery) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = accentColor,
                unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                focusedContainerColor = Color(0xFF121622).copy(alpha = 0.72f),
                unfocusedContainerColor = Color(0xFF121622).copy(alpha = 0.56f),
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmitSearch(null) }),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )

        when {
            state.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = accentColor)
                }
            }

            state.errorMessage != null -> {
                Text(
                    text = state.errorMessage,
                    style = MaterialTheme.typography.bodyMedium.copy(color = AetherColors.Danger),
                    modifier = Modifier.padding(20.dp),
                )
            }

            state.query.isBlank() -> {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = contentBottomPadding.calculateBottomPadding()),
                ) {
                    if (state.history.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Recent searches", style = MaterialTheme.typography.titleSmall)
                                TextButton(onClick = onClearHistory) { Text("Clear") }
                            }
                        }
                        items(state.history, key = { it }) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSubmitSearch(item) }
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.History, contentDescription = null, tint = AetherColors.TextMuted)
                                Spacer(Modifier.width(12.dp))
                                Text(item, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                IconButton(onClick = { onDeleteHistory(item) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    } else {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(48.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("Search videos by topic or creator", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(
                        top = 6.dp,
                        bottom = contentBottomPadding.calculateBottomPadding(),
                    ),
                ) {
                    items(state.results, key = { it.id }) { video ->
                        VideoFeedCard(
                            video = video,
                            accentColor = accentColor,
                            onClick = { onVideoClick(video, state.results) },
                            onChannelClick = { video.channelId?.let(onChannelClick) },
                            onDownloadClick = { onDownloadClick(video) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VideoFeedCard(
    video: MediaTrack,
    accentColor: Color,
    onClick: () -> Unit,
    onChannelClick: () -> Unit,
    onDownloadClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LiquidGlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        tint = Color(0xFF141824).copy(alpha = 0.62f),
        onClick = onClick,
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.White.copy(alpha = 0.06f)),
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
                        modifier = Modifier.size(44.dp).align(Alignment.Center),
                    )
                }
                video.durationText?.takeIf { it.isNotBlank() }?.let { dur ->
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.78f))
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = dur,
                            style = MaterialTheme.typography.labelSmall.copy(color = Color.White),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable(enabled = !video.channelId.isNullOrBlank(), onClick = onChannelClick),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!video.channelAvatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = video.channelAvatarUrl,
                            contentDescription = video.artist,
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
                        text = video.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    val meta = listOfNotNull(
                        video.artist.takeIf { it.isNotBlank() },
                        video.viewCountText,
                        video.publishedTimeText,
                    ).joinToString(" • ")
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(onClick = onDownloadClick) {
                    Icon(
                        imageVector = Icons.Rounded.DownloadForOffline,
                        contentDescription = "Download to Device",
                        tint = AetherColors.TextSecondary,
                    )
                }
            }
        }
    }
}
