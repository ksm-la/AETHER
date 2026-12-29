package io.github.aethermusic.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.aethermusic.app.data.db.HistoryEntryEntity
import io.github.aethermusic.app.ui.glass.LiquidGlassCard
import io.github.aethermusic.app.ui.theme.AetherColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryCenterSheet(
    musicHistory: List<HistoryEntryEntity>,
    videoHistory: List<HistoryEntryEntity>,
    shortsHistory: List<HistoryEntryEntity>,
    isSignedIn: Boolean,
    isPaused: Boolean,
    isSyncing: Boolean,
    syncStatusMessage: String? = null,
    syncErrorMessage: String? = null,
    initialTab: Int = 0, // 0 = Music, 1 = Video, 2 = Shorts
    onTogglePause: (Boolean) -> Unit,
    onSyncAllHistory: () -> Unit,
    onDeleteItem: (String) -> Unit,
    onClearTab: (contentType: String?) -> Unit,
    onOpenEntry: (HistoryEntryEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    var originFilter by remember { mutableIntStateOf(0) } // 0 = All, 1 = Account, 2 = Local
    var query by remember { mutableStateOf("") }
    var confirmClearMode by remember { mutableStateOf<String?>(null) } // "TAB" or "ALL"
    val gold = AetherColors.AccentGold

    // Automatically refresh authorized YouTube & YouTube Music history when opened while signed in.
    LaunchedEffect(isSignedIn) {
        if (isSignedIn) {
            onSyncAllHistory()
        }
    }

    val currentContentType = when (selectedTab) {
        0 -> HistoryEntryEntity.CONTENT_TYPE_MUSIC
        1 -> HistoryEntryEntity.CONTENT_TYPE_VIDEO
        else -> HistoryEntryEntity.CONTENT_TYPE_SHORT
    }
    val currentTabLabel = when (selectedTab) {
        0 -> "Music"
        1 -> "Video"
        else -> "Shorts"
    }
    val sourceList = when (selectedTab) {
        0 -> musicHistory
        1 -> videoHistory
        else -> shortsHistory
    }
    val filtered = remember(sourceList, query, originFilter) {
        val q = query.trim().lowercase()
        sourceList.filter { entry ->
            val matchesOrigin = when (originFilter) {
                1 -> entry.isAccountSynced
                2 -> !entry.isAccountSynced
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                entry.title.lowercase().contains(q) ||
                entry.artist.lowercase().contains(q) ||
                entry.sourceLabel.lowercase().contains(q)
            matchesOrigin && matchesQuery
        }
    }
    val totalCount = musicHistory.size + videoHistory.size + shortsHistory.size
    val accountCount = remember(sourceList) { sourceList.count { it.isAccountSynced } }
    val localCount = sourceList.size - accountCount

    confirmClearMode?.let { mode ->
        AlertDialog(
            onDismissRequest = { confirmClearMode = null },
            containerColor = Color(0xFF141824),
            title = {
                Text(
                    if (mode == "ALL") "Clear all history?" else "Clear $currentTabLabel history?",
                    color = AetherColors.TextPrimary,
                )
            },
            text = {
                Text(
                    if (mode == "ALL") {
                        "This removes all local Music, Video, and Shorts history entries on this device. Account history on YouTube is unaffected."
                    } else {
                        "This removes all cached $currentTabLabel history entries on this device."
                    },
                    color = AetherColors.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearTab(if (mode == "ALL") null else currentContentType)
                        confirmClearMode = null
                    },
                ) {
                    Text("Clear", color = AetherColors.Danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearMode = null }) {
                    Text("Cancel", color = AetherColors.TextSecondary)
                }
            },
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AetherColors.GoldSurface,
        contentColor = AetherColors.TextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = gold)
                    Spacer(Modifier.width(8.dp))
                    Text("History & Sync", style = MaterialTheme.typography.titleLarge)
                }
                if (isSignedIn) {
                    IconButton(onClick = onSyncAllHistory, enabled = !isSyncing) {
                        if (isSyncing) {
                            CircularProgressIndicator(Modifier.size(18.dp), color = gold, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Sync, contentDescription = "Sync account history", tint = gold)
                        }
                    }
                }
            }

            // In-sheet status / error feedback (never hidden behind ModalBottomSheet)
            when {
                isSyncing -> {
                    LiquidGlassCard(shape = RoundedCornerShape(12.dp), tint = gold.copy(alpha = 0.14f), blurEnabled = false) {
                        Text(
                            text = "Syncing YouTube watch history, Shorts & YouTube Music listening history...",
                            style = MaterialTheme.typography.labelSmall.copy(color = gold),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
                !syncErrorMessage.isNullOrBlank() -> {
                    LiquidGlassCard(shape = RoundedCornerShape(12.dp), tint = AetherColors.Danger.copy(alpha = 0.18f), blurEnabled = false) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = syncErrorMessage,
                                style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFFFB4B4)),
                                modifier = Modifier.weight(1f),
                            )
                            if (isSignedIn) {
                                TextButton(onClick = onSyncAllHistory) {
                                    Text("Retry", color = gold)
                                }
                            }
                        }
                    }
                }
                !syncStatusMessage.isNullOrBlank() -> {
                    LiquidGlassCard(shape = RoundedCornerShape(12.dp), tint = Color(0xFF1A2A22).copy(alpha = 0.85f), blurEnabled = false) {
                        Text(
                            text = syncStatusMessage,
                            style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFA7F3D0)),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
                !isSignedIn -> {
                    LiquidGlassCard(shape = RoundedCornerShape(12.dp), tint = Color.White.copy(alpha = 0.05f), blurEnabled = false) {
                        Text(
                            text = "Local device history active. Sign in via Settings to import YouTube watch history, Shorts, and YouTube Music listening history.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            }

            // Separate Music, Video, and Shorts tabs
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "Music (${musicHistory.size})",
                    "Video (${videoHistory.size})",
                    "Shorts (${shortsHistory.size})",
                ).forEachIndexed { idx, label ->
                    val sel = idx == selectedTab
                    LiquidGlassCard(
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                        tint = if (sel) gold.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.08f),
                        blurEnabled = false,
                        onClick = { selectedTab = idx },
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (sel) Color(0xFF1A1407) else AetherColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.Center).padding(horizontal = 6.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            // Origin filter chips: All vs Account vs Local
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "All (${sourceList.size})",
                    "Account ($accountCount)",
                    "Local ($localCount)",
                ).forEachIndexed { idx, label ->
                    val sel = idx == originFilter
                    LiquidGlassCard(
                        shape = CircleShape,
                        tint = if (sel) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.05f),
                        blurEnabled = false,
                        onClick = { originFilter = idx },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (idx == 1) Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = if (sel) gold else AetherColors.TextSecondary, modifier = Modifier.size(12.dp))
                            if (idx == 2) Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = if (sel) gold else AetherColors.TextSecondary, modifier = Modifier.size(12.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (sel) AetherColors.TextPrimary else AetherColors.TextSecondary,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                ),
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search $currentTabLabel history...") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = gold,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                    focusedTextColor = AetherColors.TextPrimary,
                    unfocusedTextColor = AetherColors.TextPrimary,
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            // Pause history + Clear tab / Clear all row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (isPaused) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = if (isPaused) AetherColors.Danger else gold,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Pause history", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = isPaused,
                        onCheckedChange = onTogglePause,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF1A1407), checkedTrackColor = gold),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (sourceList.isNotEmpty()) {
                        TextButton(onClick = { confirmClearMode = "TAB" }) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = AetherColors.TextSecondary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Clear", color = AetherColors.TextSecondary)
                        }
                    }
                    if (totalCount > sourceList.size) {
                        TextButton(onClick = { confirmClearMode = "ALL" }) {
                            Text("All", color = AetherColors.Danger)
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = when {
                            query.isNotBlank() -> "No matches in $currentTabLabel history"
                            originFilter == 1 && !isSignedIn -> "Sign in to load account history"
                            originFilter == 1 -> "No account-synced $currentTabLabel entries yet"
                            originFilter == 2 -> "No local $currentTabLabel entries yet"
                            else -> "No $currentTabLabel history entries yet"
                        },
                        color = AetherColors.TextSecondary,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 10.dp),
                ) {
                    items(filtered, key = { it.id }) { entry ->
                        LiquidGlassCard(
                            shape = RoundedCornerShape(14.dp),
                            tint = Color.White.copy(alpha = 0.05f),
                            blurEnabled = false,
                            onClick = { onOpenEntry(entry) },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.08f)),
                                ) {
                                    if (!entry.artworkUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = entry.artworkUrl,
                                            contentDescription = entry.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.matchParentSize(),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${entry.artist} • ${entry.sourceLabel}",
                                        style = MaterialTheme.typography.labelSmall.copy(color = gold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (entry.isAccountSynced) Icons.Rounded.CloudDone else Icons.Rounded.PhoneAndroid,
                                            contentDescription = null,
                                            tint = if (entry.isAccountSynced) Color(0xFF6EE7B7) else AetherColors.TextSecondary,
                                            modifier = Modifier.size(12.dp),
                                        )
                                        Text(
                                            text = if (entry.isAccountSynced) "Account history" else "Local history",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = if (entry.isAccountSynced) Color(0xFF6EE7B7) else AetherColors.TextSecondary,
                                            ),
                                        )
                                        if (entry.positionMs >= 2_000L) {
                                            Text(
                                                text = "• Resume ${formatMillis(entry.positionMs)}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = AetherColors.AccentGoldBright,
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                            )
                                        }
                                    }
                                    val dur = entry.durationMs ?: 0L
                                    if (dur > 0L && entry.positionMs > 1_000L) {
                                        Spacer(Modifier.height(4.dp))
                                        LinearProgressIndicator(
                                            progress = { (entry.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f) },
                                            color = gold,
                                            trackColor = Color.White.copy(alpha = 0.14f),
                                            modifier = Modifier.fillMaxWidth().height(2.dp).clip(CircleShape),
                                        )
                                    }
                                }
                                IconButton(onClick = { onDeleteItem(entry.id) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = AetherColors.TextSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
