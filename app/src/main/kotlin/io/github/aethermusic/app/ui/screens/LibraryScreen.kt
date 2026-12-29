package io.github.aethermusic.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.aethermusic.app.data.db.DownloadedMediaEntity
import io.github.aethermusic.app.data.db.SubscribedChannelEntity
import io.github.aethermusic.app.data.repository.toPlayableTrack
import io.github.aethermusic.app.ui.components.ArtworkBox
import io.github.aethermusic.app.ui.components.CreatePlaylistDialog
import io.github.aethermusic.app.ui.components.HeaderNotificationBellButton
import io.github.aethermusic.app.ui.components.TrackRow
import io.github.aethermusic.app.ui.components.formatBytes
import io.github.aethermusic.app.ui.glass.LiquidGlassCard
import io.github.aethermusic.app.ui.theme.AetherColors
import io.github.aethermusic.app.viewmodel.LibraryUiState
import io.github.aethermusic.innertube.model.MediaTrack
import io.github.aethermusic.player.PlayableTrack
import io.github.aethermusic.player.PlaybackMediaMode
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.LinearProgressIndicator

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    activeTrackId: String?,
    accentColor: Color,
    isSignedIn: Boolean = false,
    contentBottomPadding: PaddingValues,
    topHeaderPaddingDp: Int = 62,
    unreadNotificationCount: Int = 0,
    onOpenNotifications: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onPlayQueue: (List<PlayableTrack>, Int) -> Unit,
    onPlayDownloaded: (DownloadedMediaEntity) -> Unit = {},
    onPlayVideoFeed: (MediaTrack, List<MediaTrack>) -> Unit = { _, _ -> },
    onOpenChannelId: (String) -> Unit = {},
    onDownloadVideo: (MediaTrack) -> Unit = {},
    onOpenSubscribed: (SubscribedChannelEntity) -> Unit = {},
    onUnsubscribe: (String) -> Unit = {},
    onSyncSubscriptions: () -> Unit = {},
    onRemoveLiked: (String) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (String, String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onRemoveTrackFromPlaylist: (String, String) -> Unit,
    onRemoveOffline: (String) -> Unit,
    onDeleteDownloaded: (DownloadedMediaEntity) -> Unit = {},
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onOpenSettings: () -> Unit = {},
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var downloadFilterTab by remember { mutableIntStateOf(0) } // 0 = Audio, 1 = Video
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTargetId by remember { mutableStateOf<String?>(null) }
    var renameInitialName by remember { mutableStateOf("") }
    var openedPlaylistId by remember { mutableStateOf<String?>(null) }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                onCreatePlaylist(name)
                showCreateDialog = false
            },
        )
    }

    renameTargetId?.let { id ->
        CreatePlaylistDialog(
            title = "Rename Playlist",
            initialName = renameInitialName,
            confirmLabel = "Save",
            onDismiss = { renameTargetId = null },
            onConfirm = { newName ->
                onRenamePlaylist(id, newName)
                renameTargetId = null
            },
        )
    }

    val openedPlaylist = state.playlists.firstOrNull { it.playlist.id == openedPlaylistId }
    if (openedPlaylist != null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { openedPlaylistId = null }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(openedPlaylist.playlist.name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${openedPlaylist.tracks.size} tracks",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (openedPlaylist.tracks.isNotEmpty()) {
                    FilledTonalButton(
                        onClick = {
                            onPlayQueue(openedPlaylist.tracks.map { it.toPlayableTrack() }, 0)
                        },
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Play")
                    }
                }
            }
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 8.dp,
                    end = 8.dp,
                    bottom = contentBottomPadding.calculateBottomPadding(),
                ),
            ) {
                itemsIndexed(openedPlaylist.tracks, key = { _, t -> t.trackId }) { idx, entity ->
                    TrackRow(
                        title = entity.title,
                        subtitle = entity.artist,
                        artworkUrl = entity.artworkUrl,
                        durationText = entity.durationText,
                        isActive = entity.trackId == activeTrackId,
                        accentColor = accentColor,
                        onClick = {
                            onPlayQueue(openedPlaylist.tracks.map { it.toPlayableTrack() }, idx)
                        },
                        removeLabel = "Remove from playlist",
                        onRemove = {
                            onRemoveTrackFromPlaylist(openedPlaylist.playlist.id, entity.trackId)
                        },
                    )
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = topHeaderPaddingDp.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Library",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onExportBackup) {
                Icon(
                    imageVector = Icons.Rounded.FileUpload,
                    contentDescription = "Export backup JSON",
                    tint = AetherColors.TextSecondary,
                )
            }
            IconButton(onClick = onImportBackup) {
                Icon(
                    imageVector = Icons.Rounded.FileDownload,
                    contentDescription = "Import backup JSON",
                    tint = AetherColors.TextSecondary,
                )
            }
            IconButton(onClick = onOpenHistory) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = "History",
                    tint = AetherColors.TextSecondary,
                )
            }
            HeaderNotificationBellButton(
                unreadCount = unreadNotificationCount,
                onClick = onOpenNotifications,
            )
            IconButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    tint = AetherColors.TextSecondary,
                )
            }
            IconButton(onClick = { showCreateDialog = true }) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Create playlist",
                    tint = accentColor,
                )
            }
        }

        // Glass segmented tab bar
        val totalDownloads = state.downloadedMedia.size + state.cachedTracks.size
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                "Liked",
                "Playlists",
                "Subs (${state.subscribedChannels.size})",
                "Downloads",
            ).forEachIndexed { idx, label ->
                val selected = idx == selectedTab
                val tint by animateColorAsState(
                    if (selected) accentColor.copy(alpha = 0.24f) else Color(0xFF141824).copy(alpha = 0.54f),
                    label = "lib_tab_$idx",
                )
                LiquidGlassCard(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    tint = tint,
                    onClick = { selectedTab = idx },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (selected) accentColor else AetherColors.TextSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        when (selectedTab) {
            0 -> {
                if (state.likedTracks.isEmpty()) {
                    EmptyLibraryCard("No liked songs yet", "Tap the heart on any track to keep it here.")
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 8.dp,
                            end = 8.dp,
                            bottom = contentBottomPadding.calculateBottomPadding(),
                        ),
                    ) {
                        itemsIndexed(state.likedTracks, key = { _, t -> t.id }) { idx, entity ->
                            TrackRow(
                                title = entity.title,
                                subtitle = entity.artist,
                                artworkUrl = entity.artworkUrl,
                                durationText = entity.durationText,
                                isActive = entity.id == activeTrackId,
                                isLiked = true,
                                accentColor = accentColor,
                                onClick = {
                                    onPlayQueue(state.likedTracks.map { it.toPlayableTrack() }, idx)
                                },
                                removeLabel = "Remove from Liked",
                                onRemove = { onRemoveLiked(entity.id) },
                            )
                        }
                    }
                }
            }

            1 -> {
                if (state.playlists.isEmpty()) {
                    EmptyLibraryCard(
                        "No playlists yet",
                        "Create custom playlists or import a JSON backup.",
                        actionLabel = "Create playlist",
                        onAction = { showCreateDialog = true },
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            bottom = contentBottomPadding.calculateBottomPadding(),
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(state.playlists, key = { it.playlist.id }) { entry ->
                            LiquidGlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                onClick = { openedPlaylistId = entry.playlist.id },
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ArtworkBox(
                                        artworkUrl = entry.tracks.firstOrNull()?.artworkUrl,
                                        contentDescription = entry.playlist.name,
                                        size = 54.dp,
                                        cornerRadius = 12.dp,
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.playlist.name, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${entry.tracks.size} tracks",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            renameInitialName = entry.playlist.name
                                            renameTargetId = entry.playlist.id
                                        },
                                    ) {
                                        Icon(
                                            Icons.Rounded.Edit,
                                            contentDescription = "Rename",
                                            tint = AetherColors.TextSecondary,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                    IconButton(onClick = { onDeletePlaylist(entry.playlist.id) }) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete",
                                            tint = AetherColors.Danger,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                LaunchedEffect(isSignedIn) {
                    if (isSignedIn &&
                        state.subscriptionFeedVideos.isEmpty() &&
                        !state.isLoadingSubscriptions &&
                        state.subscriptionsError == null
                    ) {
                        onSyncSubscriptions()
                    }
                }
                Column(modifier = Modifier.fillMaxSize()) {
                    if (isSignedIn) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Subscriptions",
                                style = MaterialTheme.typography.titleSmall.copy(color = AetherColors.TextSecondary),
                            )
                            FilledTonalButton(
                                enabled = !state.isLoadingSubscriptions,
                                onClick = onSyncSubscriptions,
                            ) {
                                if (state.isLoadingSubscriptions) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = accentColor,
                                    )
                                } else {
                                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(if (state.isLoadingSubscriptions) "Syncing..." else "Sync")
                            }
                        }
                    }

                    when {
                        state.isLoadingSubscriptions &&
                            state.subscribedChannels.isEmpty() &&
                            state.subscriptionFeedVideos.isEmpty() -> {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 64.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(color = accentColor, strokeWidth = 2.5.dp)
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = "Loading subscribed channels & latest videos...",
                                        style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary),
                                    )
                                }
                            }
                        }

                        state.subscriptionsError != null &&
                            state.subscribedChannels.isEmpty() &&
                            state.subscriptionFeedVideos.isEmpty() -> {
                            EmptyLibraryCard(
                                "Couldn't load subscriptions",
                                state.subscriptionsError,
                                actionLabel = "Retry",
                                onAction = onSyncSubscriptions,
                            )
                        }

                        state.subscribedChannels.isEmpty() && state.subscriptionFeedVideos.isEmpty() -> {
                            EmptyLibraryCard(
                                "No subscriptions yet",
                                if (isSignedIn) {
                                    "Subscribe to channels or artists, or tap Sync to refresh."
                                } else {
                                    "Open any channel or artist and tap Subscribe, or sign in via Settings to sync."
                                },
                                actionLabel = if (isSignedIn) "Sync from account" else null,
                                onAction = if (isSignedIn) onSyncSubscriptions else null,
                            )
                        }

                        else -> {
                            LazyColumn(
                                contentPadding = PaddingValues(
                                    bottom = contentBottomPadding.calculateBottomPadding(),
                                ),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                state.subscriptionsError?.let { errMsg ->
                                    item(key = "sub_err_banner") {
                                        LiquidGlassCard(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(14.dp),
                                            tint = AetherColors.Danger.copy(alpha = 0.14f),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = errMsg,
                                                    style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextPrimary),
                                                    modifier = Modifier.weight(1f),
                                                    maxLines = 2,
                                                )
                                                TextButton(onClick = onSyncSubscriptions) {
                                                    Text("Retry", color = accentColor, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }

                                if (state.subscribedChannels.isNotEmpty()) {
                                    item(key = "sub_channels_header") {
                                        Text(
                                            text = "Channels (${state.subscribedChannels.size})",
                                            style = MaterialTheme.typography.titleMedium,
                                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                                        )
                                    }
                                    item(key = "sub_channels_row") {
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            items(state.subscribedChannels, key = { it.channelId }) { sub ->
                                                LiquidGlassCard(
                                                    modifier = Modifier.width(104.dp),
                                                    shape = RoundedCornerShape(16.dp),
                                                    onClick = { onOpenSubscribed(sub) },
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(10.dp),
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                    ) {
                                                        ArtworkBox(
                                                            artworkUrl = sub.avatarUrl,
                                                            contentDescription = sub.name,
                                                            size = 54.dp,
                                                            cornerRadius = 27.dp,
                                                        )
                                                        Spacer(Modifier.height(6.dp))
                                                        Text(
                                                            text = sub.name,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            maxLines = 1,
                                                        )
                                                        Text(
                                                            text = if (sub.isArtist) "Artist" else "Channel",
                                                            style = MaterialTheme.typography.labelSmall.copy(color = accentColor),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                if (state.subscriptionFeedVideos.isNotEmpty()) {
                                    item(key = "sub_videos_header") {
                                        Text(
                                            text = "Latest Videos",
                                            style = MaterialTheme.typography.titleMedium,
                                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 2.dp),
                                        )
                                    }
                                    items(state.subscriptionFeedVideos, key = { "subvid_${it.id}" }) { video ->
                                        VideoFeedCard(
                                            video = video,
                                            accentColor = accentColor,
                                            onClick = { onPlayVideoFeed(video, state.subscriptionFeedVideos) },
                                            onChannelClick = { video.channelId?.let(onOpenChannelId) },
                                            onDownloadClick = { onDownloadVideo(video) },
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                val audioFiles = state.downloadedMedia.filter { it.mediaType == "AUDIO" }
                val videoFiles = state.downloadedMedia.filter { it.mediaType == "VIDEO" }
                val audioCount = audioFiles.size + state.cachedTracks.size
                val videoCount = videoFiles.size

                Column(modifier = Modifier.fillMaxSize()) {
                    // Sub-tabs: Audio | Video
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            "Audio ($audioCount)",
                            "Video ($videoCount)",
                        ).forEachIndexed { idx, label ->
                            val selected = downloadFilterTab == idx
                            val chipTint by animateColorAsState(
                                if (selected) accentColor.copy(alpha = 0.24f) else Color(0xFF141824).copy(alpha = 0.48f),
                                label = "dl_subtab_$idx",
                            )
                            LiquidGlassCard(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                tint = chipTint,
                                onClick = { downloadFilterTab = idx },
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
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

                    // Active MediaStore download progress items
                    val activeTasks = state.activeDownloads.values.filter {
                        if (downloadFilterTab == 0) it.mediaType.name == "AUDIO" else it.mediaType.name == "VIDEO"
                    }
                    activeTasks.forEach { task ->
                        LiquidGlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(16.dp),
                            tint = accentColor.copy(alpha = 0.12f),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = task.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = task.error ?: "${(task.progress * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = if (task.error != null) AetherColors.Danger else accentColor,
                                        ),
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                if (task.isRunning) {
                                    LinearProgressIndicator(
                                        progress = { task.progress.coerceIn(0f, 1f) },
                                        color = accentColor,
                                        trackColor = Color.White.copy(alpha = 0.12f),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(task.statusText, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    if (downloadFilterTab == 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.DownloadDone,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Music/Aether/ • Stream cache: ${formatBytes(state.cacheSizeBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (audioFiles.isEmpty() && state.cachedTracks.isEmpty() && activeTasks.isEmpty()) {
                            EmptyLibraryCard(
                                "No audio downloads yet",
                                "Tap Download to Device on any track and choose Audio (M4A -> Music/Aether/).",
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(
                                    start = 8.dp,
                                    end = 8.dp,
                                    bottom = contentBottomPadding.calculateBottomPadding(),
                                ),
                            ) {
                                items(audioFiles, key = { it.key }) { entity ->
                                    TrackRow(
                                        title = entity.title,
                                        subtitle = "${entity.artist} • ${entity.formatLabel} • ${formatBytes(entity.sizeBytes)}",
                                        artworkUrl = entity.artworkUrl,
                                        isActive = entity.trackId == activeTrackId,
                                        isCached = true,
                                        accentColor = accentColor,
                                        onClick = { onPlayDownloaded(entity) },
                                        removeLabel = "Delete file",
                                        onRemove = { onDeleteDownloaded(entity) },
                                    )
                                }
                                itemsIndexed(state.cachedTracks, key = { _, t -> "cache_${t.id}" }) { idx, entity ->
                                    TrackRow(
                                        title = entity.title,
                                        subtitle = "${entity.artist} • Stream cache",
                                        artworkUrl = entity.artworkUrl,
                                        durationText = entity.durationText,
                                        isActive = entity.id == activeTrackId,
                                        isCached = true,
                                        accentColor = accentColor,
                                        onClick = {
                                            onPlayQueue(state.cachedTracks.map { it.toPlayableTrack() }, idx)
                                        },
                                        removeLabel = "Delete offline copy",
                                        onRemove = { onRemoveOffline(entity.id) },
                                    )
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.DownloadDone,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Movies/Aether/ • Native MP4",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (videoFiles.isEmpty() && activeTasks.isEmpty()) {
                            EmptyLibraryCard(
                                "No video downloads yet",
                                "Tap Download to Device on any video and choose Video (MP4 -> Movies/Aether/).",
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(
                                    start = 8.dp,
                                    end = 8.dp,
                                    bottom = contentBottomPadding.calculateBottomPadding(),
                                ),
                            ) {
                                items(videoFiles, key = { it.key }) { entity ->
                                    TrackRow(
                                        title = entity.title,
                                        subtitle = "${entity.artist} • ${entity.formatLabel} • ${formatBytes(entity.sizeBytes)}",
                                        artworkUrl = entity.artworkUrl,
                                        isActive = entity.trackId == activeTrackId,
                                        isCached = true,
                                        accentColor = accentColor,
                                        onClick = { onPlayDownloaded(entity) },
                                        removeLabel = "Delete file",
                                        onRemove = { onDeleteDownloaded(entity) },
                                    )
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
private fun EmptyLibraryCard(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        LiquidGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
                if (actionLabel != null && onAction != null) {
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = onAction) {
                        Text(actionLabel, color = AetherColors.AccentIce)
                    }
                }
            }
        }
    }
}
