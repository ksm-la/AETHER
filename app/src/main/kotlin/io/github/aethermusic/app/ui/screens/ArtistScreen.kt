package io.github.aethermusic.app.ui.screens

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import io.github.aethermusic.app.ui.components.TrackRow
import io.github.aethermusic.app.ui.glass.LiquidGlassCard
import io.github.aethermusic.app.ui.theme.AetherColors
import io.github.aethermusic.app.viewmodel.ArtistUiState
import io.github.aethermusic.innertube.model.MediaTrack

/**
 * Full-screen Liquid Glass Artist page showing Top Songs, Albums, Singles, Related Artists,
 * Subscribe toggle, and a dedicated "All Songs" view with paginated continuation loading.
 */
@Composable
fun ArtistScreen(
    state: ArtistUiState,
    likedIds: Set<String>,
    cachedIds: Set<String>,
    activeTrackId: String?,
    accentColor: Color,
    contentBottomPadding: PaddingValues,
    onBack: () -> Unit,
    onToggleSubscribe: () -> Unit,
    onSetNotificationMode: (NotificationPreference) -> Unit = {},
    onEnsureAllSongsLoaded: () -> Unit,
    onLoadMoreSongs: () -> Unit,
    onPlayTracks: (List<MediaTrack>, Int, Boolean) -> Unit,
    onAddToQueue: (MediaTrack) -> Unit,
    onToggleLike: (MediaTrack) -> Unit,
    onAddToPlaylist: (MediaTrack) -> Unit,
    onDownloadClick: (MediaTrack) -> Unit,
    onArtistClick: (String) -> Unit,
    onAlbumOrReleaseClick: (MediaTrack) -> Unit,
) {
    var selectedTab by remember(state.artistId) { mutableIntStateOf(0) } // 0 = Overview, 1 = All Songs
    var expandBio by remember(state.artistId) { mutableStateOf(false) }

    LaunchedEffect(selectedTab, state.artistId) {
        if (selectedTab == 1) {
            onEnsureAllSongsLoaded()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070A12)),
    ) {
        when {
            state.isLoading -> {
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
                        Text("Artist", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.weight(1f))
                    CircularProgressIndicator(color = accentColor)
                    Spacer(Modifier.weight(1f))
                }
            }

            state.errorMessage != null -> {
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
                        Text("Artist", style = MaterialTheme.typography.titleMedium)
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
                val fullSongList = if (state.allSongs.isNotEmpty()) state.allSongs else page.topSongs

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = contentBottomPadding.calculateBottomPadding()),
                ) {
                    // Hero banner + Back button
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.9f),
                        ) {
                            val heroUrl = page.bannerUrl ?: page.avatarUrl
                            if (!heroUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = heroUrl,
                                    contentDescription = page.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.linearGradient(
                                                listOf(accentColor.copy(alpha = 0.28f), Color(0xFF0E1320)),
                                            ),
                                        ),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Black.copy(alpha = 0.45f),
                                                Color.Transparent,
                                                Color(0xFF070A12),
                                            ),
                                        ),
                                    ),
                            )
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .statusBarsPadding()
                                    .padding(8.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.45f)),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = Color.White,
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                            ) {
                                Text(
                                    text = page.name,
                                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                page.subscriberCountText?.takeIf { it.isNotBlank() }?.let { subs ->
                                    Text(
                                        text = subs,
                                        style = MaterialTheme.typography.bodySmall.copy(color = accentColor),
                                    )
                                }
                            }
                        }
                    }

                    // Action row: Play All, Shuffle, Subscribe
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilledTonalButton(
                                enabled = fullSongList.isNotEmpty(),
                                onClick = { onPlayTracks(fullSongList, 0, false) },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = accentColor.copy(alpha = 0.90f),
                                    contentColor = Color(0xFF06131C),
                                ),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Play", fontWeight = FontWeight.Bold)
                            }

                            FilledTonalButton(
                                enabled = fullSongList.isNotEmpty(),
                                onClick = { onPlayTracks(fullSongList, 0, true) },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = Color.White.copy(alpha = 0.12f),
                                    contentColor = Color.White,
                                ),
                            ) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Shuffle")
                            }

                            Spacer(Modifier.weight(1f))

                            val subTint by animateColorAsState(
                                if (state.isSubscribed) Color.White.copy(alpha = 0.16f) else accentColor.copy(alpha = 0.24f),
                                label = "artist_sub_tint",
                            )
                            LiquidGlassCard(
                                shape = RoundedCornerShape(999.dp),
                                tint = subTint,
                                onClick = onToggleSubscribe,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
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
                                            color = if (state.isSubscribed) accentColor else Color.White,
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
                                    .padding(bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Release alerts:",
                                    style = MaterialTheme.typography.labelMedium.copy(color = AetherColors.TextSecondary),
                                )
                                NotificationBellMenuButton(
                                    currentMode = state.notificationMode,
                                    onSelectMode = onSetNotificationMode,
                                )
                            }
                        }

                        // Overview | All Songs segmented pills
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(
                                "Overview",
                                "All Songs (${if (state.allSongs.isNotEmpty()) state.allSongs.size else page.topSongs.size}${if (state.songsContinuation != null) "+" else ""})",
                            ).forEachIndexed { idx, label ->
                                val selected = selectedTab == idx
                                LiquidGlassCard(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(16.dp),
                                    tint = if (selected) accentColor.copy(alpha = 0.24f) else Color(0xFF141824).copy(alpha = 0.56f),
                                    onClick = { selectedTab = idx },
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                color = if (selected) accentColor else AetherColors.TextSecondary,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (selectedTab == 0) {
                        // Top Songs preview + See All button
                        if (page.topSongs.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Top Songs", style = MaterialTheme.typography.titleLarge)
                                    TextButton(onClick = { selectedTab = 1 }) {
                                        Text("See all songs", color = accentColor)
                                    }
                                }
                            }
                            itemsIndexed(page.topSongs.take(6), key = { idx, t -> "top_${t.id}_$idx" }) { idx, song ->
                                TrackRow(
                                    title = song.title,
                                    subtitle = listOfNotNull(song.artist.ifBlank { null }, song.album).joinToString(" • "),
                                    artworkUrl = song.artworkUrl,
                                    durationText = song.durationText,
                                    isActive = song.id == activeTrackId,
                                    isLiked = song.id in likedIds,
                                    isCached = song.id in cachedIds,
                                    accentColor = accentColor,
                                    onClick = { onPlayTracks(page.topSongs, idx, false) },
                                    onAddToQueue = { onAddToQueue(song) },
                                    onToggleLike = { onToggleLike(song) },
                                    onAddToPlaylist = { onAddToPlaylist(song) },
                                    onToggleOffline = { onDownloadClick(song) },
                                )
                            }
                        }

                        if (page.albums.isNotEmpty()) {
                            item {
                                ArtistHorizontalCarousel(
                                    title = "Albums",
                                    items = page.albums,
                                    onItemClick = onAlbumOrReleaseClick,
                                )
                            }
                        }

                        if (page.singles.isNotEmpty()) {
                            item {
                                ArtistHorizontalCarousel(
                                    title = "Singles & EPs",
                                    items = page.singles,
                                    onItemClick = onAlbumOrReleaseClick,
                                )
                            }
                        }

                        if (page.relatedArtists.isNotEmpty()) {
                            item {
                                Column(modifier = Modifier.padding(top = 18.dp)) {
                                    Text(
                                        text = "Fans Also Like",
                                        style = MaterialTheme.typography.titleLarge,
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                                    )
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(page.relatedArtists, key = { it.id }) { rel ->
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .width(96.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { onArtistClick(rel.browseId ?: rel.id) }
                                                    .padding(6.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(72.dp)
                                                        .clip(CircleShape)
                                                        .background(Color.White.copy(alpha = 0.08f)),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    if (!rel.artworkUrl.isNullOrBlank()) {
                                                        AsyncImage(
                                                            model = rel.artworkUrl,
                                                            contentDescription = rel.title,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize(),
                                                        )
                                                    } else {
                                                        Icon(Icons.Rounded.Person, contentDescription = null, tint = accentColor)
                                                    }
                                                }
                                                Spacer(Modifier.height(6.dp))
                                                Text(
                                                    text = rel.title,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        page.description?.takeIf { it.isNotBlank() }?.let { bio ->
                            item {
                                LiquidGlassCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    shape = RoundedCornerShape(18.dp),
                                    tint = Color(0xFF141824).copy(alpha = 0.55f),
                                    onClick = { expandBio = !expandBio },
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Text("About", style = MaterialTheme.typography.titleSmall.copy(color = accentColor))
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = bio,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = if (expandBio) Int.MAX_VALUE else 4,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // All Songs tab with full pagination
                        if (state.isLoadingAllSongs && state.allSongs.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(color = accentColor, strokeWidth = 2.5.dp)
                                }
                            }
                        } else {
                            itemsIndexed(fullSongList, key = { idx, t -> "all_${t.id}_$idx" }) { idx, song ->
                                TrackRow(
                                    title = song.title,
                                    subtitle = listOfNotNull(song.artist.ifBlank { null }, song.album).joinToString(" • "),
                                    artworkUrl = song.artworkUrl,
                                    durationText = song.durationText,
                                    isActive = song.id == activeTrackId,
                                    isLiked = song.id in likedIds,
                                    isCached = song.id in cachedIds,
                                    accentColor = accentColor,
                                    onClick = { onPlayTracks(fullSongList, idx, false) },
                                    onAddToQueue = { onAddToQueue(song) },
                                    onToggleLike = { onToggleLike(song) },
                                    onAddToPlaylist = { onAddToPlaylist(song) },
                                    onToggleOffline = { onDownloadClick(song) },
                                )
                            }
                            if (state.songsContinuation != null) {
                                item {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (state.isLoadingAllSongs) {
                                            CircularProgressIndicator(color = accentColor, modifier = Modifier.size(24.dp))
                                        } else {
                                            FilledTonalButton(
                                                onClick = onLoadMoreSongs,
                                                colors = ButtonDefaults.filledTonalButtonColors(
                                                    containerColor = accentColor.copy(alpha = 0.22f),
                                                    contentColor = accentColor,
                                                ),
                                            ) {
                                                Text("Load more songs")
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
}

@Composable
private fun ArtistHorizontalCarousel(
    title: String,
    items: List<MediaTrack>,
    onItemClick: (MediaTrack) -> Unit,
) {
    Column(modifier = Modifier.padding(top = 18.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { it.id }) { item ->
                LiquidGlassCard(
                    modifier = Modifier.width(146.dp),
                    shape = RoundedCornerShape(18.dp),
                    tint = Color(0xFF141824).copy(alpha = 0.52f),
                    onClick = { onItemClick(item) },
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        ArtworkBox(
                            artworkUrl = item.artworkUrl,
                            contentDescription = item.title,
                            size = 126.dp,
                            cornerRadius = 12.dp,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = item.artist,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
