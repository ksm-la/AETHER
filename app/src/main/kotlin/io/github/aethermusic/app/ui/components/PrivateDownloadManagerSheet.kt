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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.aethermusic.app.data.db.DownloadedMediaEntity
import io.github.aethermusic.app.ui.glass.LiquidGlassCard
import io.github.aethermusic.app.ui.theme.AetherColors
import io.github.aethermusic.player.downloader.PrivateDownloadJobState
import io.github.aethermusic.player.downloader.PrivateDownloadStatus

/**
 * Dedicated in-app private Download Manager showing active jobs (progress, speed, ETA,
 * pause/resume/retry/cancel), Wi-Fi-only switch, total app-private storage usage,
 * and individual/bulk deletion controls.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivateDownloadManagerSheet(
    activeJobs: List<PrivateDownloadJobState>,
    completedItems: List<DownloadedMediaEntity>,
    totalPrivateStorageBytes: Long,
    wifiOnly: Boolean,
    onToggleWifiOnly: (Boolean) -> Unit,
    onPauseJob: (String) -> Unit,
    onResumeJob: (String) -> Unit,
    onRetryJob: (String) -> Unit,
    onCancelJob: (String) -> Unit,
    onPlayCompleted: (DownloadedMediaEntity) -> Unit,
    onDeleteCompleted: (DownloadedMediaEntity) -> Unit,
    onDeleteAllCompleted: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val gold = AetherColors.AccentGold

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
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text("Private Downloads", style = MaterialTheme.typography.titleLarge)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = gold, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "App-private storage • ${formatBytes(totalPrivateStorageBytes)} used",
                            style = MaterialTheme.typography.bodySmall.copy(color = gold),
                        )
                    }
                }
                if (completedItems.isNotEmpty()) {
                    TextButton(onClick = onDeleteAllCompleted) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = AetherColors.Danger, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Delete All", color = AetherColors.Danger)
                    }
                }
            }

            LiquidGlassCard(shape = RoundedCornerShape(16.dp), tint = Color.White.copy(alpha = 0.05f)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Wifi, contentDescription = null, tint = gold, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Wi-Fi-only downloads", style = MaterialTheme.typography.titleSmall)
                        Text("Saved privately inside Aether (hidden from Gallery/Files)", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = wifiOnly,
                        onCheckedChange = onToggleWifiOnly,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF1A1407), checkedTrackColor = gold),
                    )
                }
            }

            if (activeJobs.isEmpty() && completedItems.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("No private offline downloads yet", color = AetherColors.TextSecondary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                ) {
                    if (activeJobs.isNotEmpty()) {
                        item {
                            Text("Active Queue (${activeJobs.size})", style = MaterialTheme.typography.labelLarge.copy(color = gold))
                        }
                        items(activeJobs, key = { it.key }) { job ->
                            LiquidGlassCard(shape = RoundedCornerShape(14.dp), tint = gold.copy(alpha = 0.10f)) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(job.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            val speedLabel = if (job.speedBytesPerSec > 0L) "${formatBytes(job.speedBytesPerSec)}/s" else job.status.name.lowercase().replaceFirstChar(Char::uppercase)
                                            val etaLabel = job.etaSeconds?.takeIf { it > 0L }?.let { " • ETA ${it}s" }.orEmpty()
                                            Text(
                                                text = "${job.qualityLabel} • ${formatBytes(job.bytesDownloaded)} / ${if (job.totalBytes > 0L) formatBytes(job.totalBytes) else "?"} • $speedLabel$etaLabel",
                                                style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.TextSecondary),
                                            )
                                            job.errorMessage?.let {
                                                Text(it, style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.Danger), maxLines = 1)
                                            }
                                        }
                                        when (job.status) {
                                            PrivateDownloadStatus.DOWNLOADING, PrivateDownloadStatus.QUEUED -> {
                                                IconButton(onClick = { onPauseJob(job.key) }, modifier = Modifier.size(32.dp)) {
                                                    Icon(Icons.Rounded.Pause, contentDescription = "Pause", tint = gold)
                                                }
                                            }
                                            PrivateDownloadStatus.PAUSED -> {
                                                IconButton(onClick = { onResumeJob(job.key) }, modifier = Modifier.size(32.dp)) {
                                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume", tint = gold)
                                                }
                                            }
                                            PrivateDownloadStatus.FAILED -> {
                                                IconButton(onClick = { onRetryJob(job.key) }, modifier = Modifier.size(32.dp)) {
                                                    Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = gold)
                                                }
                                            }
                                            else -> {}
                                        }
                                        IconButton(onClick = { onCancelJob(job.key) }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = AetherColors.TextSecondary)
                                        }
                                    }
                                    LinearProgressIndicator(
                                        progress = { job.progress },
                                        color = gold,
                                        trackColor = Color.White.copy(alpha = 0.14f),
                                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                                    )
                                }
                            }
                        }
                    }

                    if (completedItems.isNotEmpty()) {
                        item {
                            Text("Saved Offline (${completedItems.size})", style = MaterialTheme.typography.labelLarge.copy(color = gold))
                        }
                        items(completedItems, key = { it.key }) { item ->
                            LiquidGlassCard(
                                shape = RoundedCornerShape(14.dp),
                                tint = Color.White.copy(alpha = 0.05f),
                                onClick = { onPlayCompleted(item) },
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (item.isPrivate) gold.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.12f))
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Text(
                                            text = if (item.isPrivate) "Private" else "Legacy",
                                            style = MaterialTheme.typography.labelSmall.copy(color = gold),
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "${item.formatLabel} • ${formatBytes(item.sizeBytes)}",
                                            style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.TextSecondary),
                                        )
                                    }
                                    IconButton(onClick = { onDeleteCompleted(item) }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = AetherColors.TextSecondary)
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
