package io.github.aethermusic.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.aethermusic.app.data.repository.PlaylistWithTracks
import io.github.aethermusic.app.ui.theme.AetherColors
import io.github.aethermusic.player.PlayableTrack

@Composable
fun ArtworkBox(
    artworkUrl: String?,
    contentDescription: String?,
    size: Dp,
    cornerRadius: Dp = 14.dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(Color.White.copy(alpha = 0.08f)),
        contentAlignment = Alignment.Center,
    ) {
        if (!artworkUrl.isNullOrBlank()) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = AetherColors.TextSecondary.copy(alpha = 0.7f),
                modifier = Modifier.size(size * 0.42f),
            )
        }
    }
}

@Composable
fun TrackRow(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    durationText: String? = null,
    isActive: Boolean = false,
    isLiked: Boolean = false,
    isCached: Boolean = false,
    accentColor: Color = AetherColors.AccentIce,
    onClick: () -> Unit,
    onAddToQueue: (() -> Unit)? = null,
    onToggleLike: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onToggleOffline: (() -> Unit)? = null,
    removeLabel: String? = null,
    onRemove: (() -> Unit)? = null,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtworkBox(
            artworkUrl = artworkUrl,
            contentDescription = title,
            size = 52.dp,
            cornerRadius = 11.dp,
        )

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    color = if (isActive) accentColor else AetherColors.TextPrimary,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isCached) {
                    Icon(
                        imageVector = Icons.Rounded.DownloadDone,
                        contentDescription = "Saved offline",
                        tint = accentColor,
                        modifier = Modifier
                            .size(13.dp)
                            .padding(end = 3.dp),
                    )
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!durationText.isNullOrBlank()) {
                    Text(
                        text = "  •  $durationText",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = AetherColors.TextMuted,
                        ),
                    )
                }
            }
        }

        val hasMenu = onAddToQueue != null || onToggleLike != null ||
            onAddToPlaylist != null || onToggleOffline != null || onRemove != null
        if (hasMenu) {
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Track options",
                        tint = AetherColors.TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = Color(0xFF1A1F2E),
                ) {
                    onAddToQueue?.let { action ->
                        DropdownMenuItem(
                            text = { Text("Add to queue") },
                            leadingIcon = { Icon(Icons.Rounded.QueueMusic, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                action()
                            },
                        )
                    }
                    onToggleLike?.let { action ->
                        DropdownMenuItem(
                            text = { Text(if (isLiked) "Remove from Liked" else "Like song") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = null,
                                    tint = if (isLiked) accentColor else AetherColors.TextPrimary,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                action()
                            },
                        )
                    }
                    onAddToPlaylist?.let { action ->
                        DropdownMenuItem(
                            text = { Text("Add to playlist") },
                            leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                action()
                            },
                        )
                    }
                    onToggleOffline?.let { action ->
                        DropdownMenuItem(
                            text = { Text(if (isCached) "Remove offline copy" else "Download to Device") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isCached) Icons.Rounded.DownloadDone else Icons.Rounded.DownloadForOffline,
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                action()
                            },
                        )
                    }
                    onRemove?.let { action ->
                        DropdownMenuItem(
                            text = { Text(removeLabel ?: "Remove", color = AetherColors.Danger) },
                            onClick = {
                                menuExpanded = false
                                action()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CreatePlaylistDialog(
    title: String = "New Playlist",
    initialName: String = "",
    confirmLabel: String = "Create",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF161B28),
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("Playlist name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onConfirm(name.trim()) },
            ) {
                Text(confirmLabel, color = AetherColors.AccentIce)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun AddToPlaylistDialog(
    track: PlayableTrack,
    playlists: List<PlaylistWithTracks>,
    onDismiss: () -> Unit,
    onCreateNew: (String) -> Unit,
    onSelectPlaylist: (PlaylistWithTracks) -> Unit,
) {
    var showCreate by remember { mutableStateOf(false) }

    if (showCreate) {
        CreatePlaylistDialog(
            onDismiss = { showCreate = false },
            onConfirm = { newName ->
                onCreateNew(newName)
                showCreate = false
                onDismiss()
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF161B28),
        title = { Text("Add to playlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showCreate = true }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = AetherColors.AccentIce,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Create new playlist", style = MaterialTheme.typography.titleSmall)
                }
                playlists.forEach { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onSelectPlaylist(entry)
                                onDismiss()
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QueueMusic,
                            contentDescription = null,
                            tint = AetherColors.TextSecondary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(entry.playlist.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${entry.tracks.size} tracks",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

fun formatMillis(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%d:%02d".format(mins, secs)
}

fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "%.0f KB".format(kb)
    val mb = kb / 1024.0
    return "%.1f MB".format(mb)
}
