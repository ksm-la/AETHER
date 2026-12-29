package io.github.aethermusic.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.aethermusic.app.ui.glass.LiquidGlassCard
import io.github.aethermusic.app.ui.theme.AetherColors
import io.github.aethermusic.app.update.AppUpdateState
import io.github.aethermusic.app.update.GitHubReleaseParser
import io.github.aethermusic.app.update.ReleaseInfo
import io.github.aethermusic.app.update.UpdateStatus
import java.text.DateFormat
import java.util.Date

/**
 * Liquid Glass notification popup shown when a newer stable GitHub Release is available.
 * Voluntary only — includes Update Now and Later.
 */
@Composable
fun UpdateAvailableGlassDialog(
    installedVersionName: String,
    release: ReleaseInfo,
    accentColor: Color,
    onUpdateNow: () -> Unit,
    onLater: () -> Unit,
) {
    Dialog(
        onDismissRequest = onLater,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true),
    ) {
        LiquidGlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            tint = Color(0xFF101522).copy(alpha = 0.94f),
            blurEnabled = false,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(23.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Update Available",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = "v$installedVersionName → v${release.versionName}" +
                                if (release.apkSizeBytes > 0L) " • ${formatBytes(release.apkSizeBytes)}" else "",
                            style = MaterialTheme.typography.labelSmall.copy(color = accentColor),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.05f))
                        .padding(12.dp),
                ) {
                    Text(
                        text = release.releaseNotes,
                        style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary),
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Text(
                    text = "Your playlists, downloads, history, settings & AI model are preserved.",
                    style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.TextMuted),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onLater,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Later")
                    }
                    FilledTonalButton(
                        onClick = onUpdateNow,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = accentColor.copy(alpha = 0.26f),
                            contentColor = accentColor,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Update Now", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * Full Liquid Glass App Updates manager bottom sheet with release notes, APK size,
 * download progress/speed/ETA, pause/resume/retry/cancel, signature/SHA-256 verification status,
 * standard Android installer confirmation, auto-check & Wi-Fi-only toggles, and repo slug config.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppUpdatesBottomSheet(
    state: AppUpdateState,
    accentColor: Color,
    onCheckNow: () -> Unit,
    onStartOrResumeDownload: () -> Unit,
    onPauseDownload: () -> Unit,
    onRetryDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallUpdate: () -> Unit,
    onToggleAutoCheck: (Boolean) -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit,
    onSaveRepoSlug: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editingRepo by remember { mutableStateOf(false) }
    var repoDraft by remember(state.repoSlug) { mutableStateOf(state.repoSlug) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0E121D),
        contentColor = AetherColors.TextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(26.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("App Updates", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Installed: v${state.installedVersionName} (build ${state.installedVersionCode})",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = AetherColors.TextSecondary)
                }
            }

            // Data safety notice
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                tint = accentColor.copy(alpha = 0.11f),
                blurEnabled = false,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Updates are strictly optional, verified against AETHER's signing certificate before install, and preserve all music, playlists, history, settings & AI models.",
                        style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary),
                    )
                }
            }

            // Version & Release Status Card
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = Color(0xFF141824).copy(alpha = 0.72f),
                blurEnabled = false,
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val release = state.latestRelease
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (state.status) {
                                    UpdateStatus.CHECKING -> "Checking GitHub Releases..."
                                    UpdateStatus.UP_TO_DATE -> "You're up to date"
                                    UpdateStatus.UPDATE_AVAILABLE -> "Latest: v${release?.versionName.orEmpty()}"
                                    UpdateStatus.DOWNLOADING -> "Downloading v${release?.versionName.orEmpty()}..."
                                    UpdateStatus.PAUSED -> "Download paused"
                                    UpdateStatus.VERIFYING -> "Verifying APK integrity & signature..."
                                    UpdateStatus.READY_TO_INSTALL -> "Ready to install v${release?.versionName.orEmpty()}"
                                    UpdateStatus.FAILED -> "Update error"
                                    UpdateStatus.IDLE -> "Ready to check for updates"
                                },
                                style = MaterialTheme.typography.titleSmall,
                            )
                            val metaLine = when {
                                release != null -> {
                                    val sizeLabel = if (release.apkSizeBytes > 0L) formatBytes(release.apkSizeBytes) else "Unknown size"
                                    "Installed v${state.installedVersionName} • Latest v${release.versionName} • $sizeLabel"
                                }
                                state.lastCheckedMs > 0L ->
                                    "Last checked ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(state.lastCheckedMs))}"
                                else -> "GitHub Releases • Stable channel only"
                            }
                            Text(
                                text = metaLine,
                                style = MaterialTheme.typography.labelSmall.copy(color = accentColor),
                            )
                        }
                        if (state.status == UpdateStatus.CHECKING || state.status == UpdateStatus.VERIFYING) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = accentColor,
                            )
                        } else if (state.status == UpdateStatus.UP_TO_DATE) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF7CE8A6))
                        }
                    }

                    // Release notes preview
                    if (release != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.05f))
                                .padding(12.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Release Notes",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = AetherColors.TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                                Text(
                                    text = release.releaseNotes,
                                    style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary),
                                )
                            }
                        }
                    }

                    // Progress bar during download or paused
                    if (state.status == UpdateStatus.DOWNLOADING || state.status == UpdateStatus.PAUSED) {
                        val speed = if (state.bytesPerSecond > 0L) " • ${formatBytes(state.bytesPerSecond)}/s" else ""
                        val eta = state.etaSeconds?.takeIf { it > 0L }?.let { " • ETA ${it}s" }.orEmpty()
                        val totalText = if (state.totalBytes > 0L) " / ${formatBytes(state.totalBytes)}" else ""
                        Text(
                            text = "${formatBytes(state.bytesDownloaded)}$totalText$speed$eta",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        LinearProgressIndicator(
                            progress = { state.progress },
                            color = accentColor,
                            trackColor = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                        )
                    }

                    // Verification badge
                    state.verificationSummary?.let { summary ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF7CE8A6).copy(alpha = 0.13f))
                                .border(1.dp, Color(0xFF7CE8A6).copy(alpha = 0.38f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = Color(0xFF7CE8A6), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(summary, style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFF7CE8A6)))
                        }
                    }

                    // Error banner
                    state.errorMessage?.let { err ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(AetherColors.Danger.copy(alpha = 0.14f))
                                .border(1.dp, AetherColors.Danger.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = AetherColors.Danger, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(err, style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.Danger))
                        }
                    }

                    // Action buttons
                    when (state.status) {
                        UpdateStatus.IDLE, UpdateStatus.UP_TO_DATE -> {
                            FilledTonalButton(
                                onClick = onCheckNow,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = accentColor.copy(alpha = 0.25f),
                                    contentColor = accentColor,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Check for Updates", fontWeight = FontWeight.Bold)
                            }
                        }

                        UpdateStatus.CHECKING, UpdateStatus.VERIFYING -> {
                            OutlinedButton(
                                onClick = {},
                                enabled = false,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (state.status == UpdateStatus.CHECKING) "Checking..." else "Verifying APK...")
                            }
                        }

                        UpdateStatus.UPDATE_AVAILABLE -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                FilledTonalButton(
                                    onClick = onStartOrResumeDownload,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = accentColor.copy(alpha = 0.25f),
                                        contentColor = accentColor,
                                    ),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Download APK", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(onClick = onCheckNow) {
                                    Text("Recheck")
                                }
                            }
                        }

                        UpdateStatus.DOWNLOADING -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                FilledTonalButton(
                                    onClick = onPauseDownload,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Pause")
                                }
                                OutlinedButton(onClick = onCancelDownload) {
                                    Text("Cancel")
                                }
                            }
                        }

                        UpdateStatus.PAUSED -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                FilledTonalButton(
                                    onClick = onStartOrResumeDownload,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = accentColor.copy(alpha = 0.25f),
                                        contentColor = accentColor,
                                    ),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Resume", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(onClick = onCancelDownload) {
                                    Text("Cancel")
                                }
                            }
                        }

                        UpdateStatus.READY_TO_INSTALL -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                FilledTonalButton(
                                    onClick = onInstallUpdate,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = accentColor.copy(alpha = 0.28f),
                                        contentColor = accentColor,
                                    ),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Install Update", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(onClick = onCancelDownload) {
                                    Text("Delete")
                                }
                            }
                        }

                        UpdateStatus.FAILED -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                if (state.latestRelease != null) {
                                    FilledTonalButton(
                                        onClick = onRetryDownload,
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = accentColor.copy(alpha = 0.25f),
                                            contentColor = accentColor,
                                        ),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("Retry", fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(onClick = onCancelDownload) {
                                        Text("Cancel")
                                    }
                                } else {
                                    FilledTonalButton(
                                        onClick = onCheckNow,
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = accentColor.copy(alpha = 0.25f),
                                            contentColor = accentColor,
                                        ),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text("Retry Check", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Update Preferences Card
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = Color(0xFF141824).copy(alpha = 0.72f),
                blurEnabled = false,
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Automatic Update Checks", style = MaterialTheme.typography.titleSmall)
                            Text("Checks GitHub Releases at most every 6 hours", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = state.autoCheckEnabled,
                            onCheckedChange = onToggleAutoCheck,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF1A1407),
                                checkedTrackColor = accentColor,
                            ),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Wi-Fi Only Downloads", style = MaterialTheme.typography.titleSmall)
                            Text("Avoid mobile data when downloading APK updates", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = state.wifiOnly,
                            onCheckedChange = onToggleWifiOnly,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF1A1407),
                                checkedTrackColor = accentColor,
                            ),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    if (!editingRepo) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Release Source", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    text = "github.com/${state.repoSlug}",
                                    style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextMuted),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            OutlinedButton(onClick = { editingRepo = true }) {
                                Text("Edit")
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = repoDraft,
                            onValueChange = { repoDraft = it },
                            label = { Text("GitHub owner/repo") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    repoDraft = state.repoSlug
                                    editingRepo = false
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Cancel")
                            }
                            FilledTonalButton(
                                onClick = {
                                    if (GitHubReleaseParser.isValidRepoSlug(repoDraft)) {
                                        onSaveRepoSlug(repoDraft.trim())
                                        editingRepo = false
                                    }
                                },
                                enabled = GitHubReleaseParser.isValidRepoSlug(repoDraft),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Save")
                            }
                        }
                    }
                }
            }
        }
    }
}
