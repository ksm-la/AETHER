package io.github.aethermusic.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.aethermusic.app.ui.glass.LiquidGlassCard
import io.github.aethermusic.app.ui.theme.AetherColors
import io.github.aethermusic.app.viewmodel.AetherIntelligenceViewModel
import io.github.aethermusic.app.viewmodel.AiNextSuggestion
import io.github.aethermusic.app.viewmodel.PersonalizedMix
import io.github.aethermusic.innertube.model.MediaTrack
import io.github.aethermusic.intelligence.IntelligenceTelemetry
import io.github.aethermusic.intelligence.ModelDownloadStatus
import io.github.aethermusic.intelligence.ModelRuntimeStatus
import io.github.aethermusic.intelligence.QwenModelManager
import io.github.aethermusic.intelligence.QwenModelState
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AetherIntelligenceSheet(
    modelState: QwenModelState,
    telemetry: IntelligenceTelemetry,
    storageUsedBytes: Long,
    aiAutoplayEnabled: Boolean,
    aiUseOfflineModel: Boolean,
    preferredGenres: Set<String>,
    mixes: List<PersonalizedMix>,
    isBuildingMixes: Boolean,
    nextSuggestion: AiNextSuggestion?,
    accentColor: Color = AetherColors.AccentGold,
    onRefreshRam: () -> Unit = {},
    onDownloadOrResume: () -> Unit,
    onPauseDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDeleteModel: () -> Unit,
    onLoadModelNow: () -> Unit,
    onUnloadModelNow: () -> Unit,
    onRunSelfTest: () -> Unit = {},
    onToggleWifiOnly: (Boolean) -> Unit,
    onToggleAutoplay: (Boolean) -> Unit,
    onToggleUseOfflineModel: (Boolean) -> Unit,
    onToggleGenre: (String) -> Unit,
    onRefreshMixes: () -> Unit,
    onPlayMix: (PersonalizedMix) -> Unit,
    onPlaySuggestedNext: (MediaTrack) -> Unit,
    onQueueSuggestedNext: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val runtimeStatus = telemetry.status

    LaunchedEffect(Unit) {
        onRefreshRam()
    }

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
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = AetherColors.AccentGoldBright,
                    modifier = Modifier.size(26.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AETHER Intelligence",
                        style = MaterialTheme.typography.titleLarge.copy(color = AetherColors.AccentGoldBright),
                    )
                    Text(
                        text = "On-device Qwen2.5-0.5B (llama.cpp) • Zero servers",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = AetherColors.TextSecondary)
                }
            }

            // Local privacy badge
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                tint = AetherColors.AccentGold.copy(alpha = 0.11f),
                blurEnabled = false,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = AetherColors.AccentGold,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Personalization stays strictly on your phone. When the model is not downloaded, fast standard local ranking is used automatically.",
                        style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary),
                    )
                }
            }

            // Model Manager Card
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = Color(0xFF141824).copy(alpha = 0.72f),
                blurEnabled = false,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(QwenModelManager.MODEL_NAME, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Storage: ${formatBytes(storageUsedBytes)}",
                                style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.TextSecondary),
                            )
                        }
                        RuntimeStatusBadge(status = runtimeStatus)
                    }

                    val progressLabel = when (modelState.status) {
                        ModelDownloadStatus.NOT_INSTALLED ->
                            "Download ~${formatBytes(modelState.totalBytes)} to enable genuine offline AI ranking"
                        ModelDownloadStatus.DOWNLOADING -> {
                            val speed = if (modelState.bytesPerSecond > 0L) {
                                " • ${formatBytes(modelState.bytesPerSecond)}/s"
                            } else ""
                            val eta = modelState.etaSeconds?.takeIf { it > 0L }?.let {
                                " • ETA ${it}s"
                            }.orEmpty()
                            "${formatBytes(modelState.bytesDownloaded)} / ${formatBytes(modelState.totalBytes)}$speed$eta"
                        }
                        ModelDownloadStatus.PAUSED ->
                            "Paused at ${formatBytes(modelState.bytesDownloaded)} / ${formatBytes(modelState.totalBytes)}"
                        ModelDownloadStatus.COMPLETED ->
                            "Installed offline (${formatBytes(modelState.totalBytes)}) • Auto-unloads after 60s idle"
                        ModelDownloadStatus.FAILED ->
                            modelState.errorMessage ?: "Download interrupted — tap Resume to continue"
                    }

                    Text(
                        text = progressLabel,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = if (modelState.status == ModelDownloadStatus.FAILED) {
                                AetherColors.Danger
                            } else {
                                AetherColors.TextSecondary
                            },
                        ),
                    )

                    if (modelState.status == ModelDownloadStatus.DOWNLOADING || modelState.status == ModelDownloadStatus.PAUSED) {
                        LinearProgressIndicator(
                            progress = { modelState.progress },
                            color = AetherColors.AccentGold,
                            trackColor = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                        )
                    }

                    // Model loading progress bar (live from llama.cpp progress_callback)
                    if (runtimeStatus == ModelRuntimeStatus.LOADING) {
                        val loadPct = (telemetry.loadProgress * 100f).roundToInt().coerceIn(0, 100)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Loading model weights...",
                                    style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.AccentGoldBright),
                                )
                                Text(
                                    text = "$loadPct%",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = AetherColors.AccentGoldBright,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                            LinearProgressIndicator(
                                progress = { telemetry.loadProgress.coerceIn(0f, 1f) },
                                color = AetherColors.AccentGoldBright,
                                trackColor = Color.White.copy(alpha = 0.12f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                            )
                        }
                    }

                    // Download / Manual Load & Unload buttons
                    when (modelState.status) {
                        ModelDownloadStatus.NOT_INSTALLED -> {
                            FilledTonalButton(
                                onClick = onDownloadOrResume,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = AetherColors.AccentGold.copy(alpha = 0.25f),
                                    contentColor = AetherColors.AccentGoldBright,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Download Model", fontWeight = FontWeight.Bold)
                            }
                        }

                        ModelDownloadStatus.DOWNLOADING -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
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

                        ModelDownloadStatus.PAUSED, ModelDownloadStatus.FAILED -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = onDownloadOrResume,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = AetherColors.AccentGold.copy(alpha = 0.25f),
                                        contentColor = AetherColors.AccentGoldBright,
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

                        ModelDownloadStatus.COMPLETED -> {
                            val canLoad = runtimeStatus == ModelRuntimeStatus.UNLOADED ||
                                runtimeStatus == ModelRuntimeStatus.ERROR
                            val canUnload = runtimeStatus == ModelRuntimeStatus.READY ||
                                runtimeStatus == ModelRuntimeStatus.LOADING ||
                                runtimeStatus == ModelRuntimeStatus.GENERATING

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = onLoadModelNow,
                                    enabled = canLoad,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = AetherColors.AccentGold.copy(alpha = 0.25f),
                                        contentColor = AetherColors.AccentGoldBright,
                                    ),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Load Model", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = onUnloadModelNow,
                                    enabled = canUnload,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(if (runtimeStatus == ModelRuntimeStatus.LOADING) "Cancel Load" else "Unload Model")
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = onRunSelfTest,
                                    enabled = runtimeStatus != ModelRuntimeStatus.LOADING &&
                                        runtimeStatus != ModelRuntimeStatus.GENERATING,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Verify Qwen")
                                }
                                OutlinedButton(
                                    onClick = onDeleteModel,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AetherColors.Danger),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Delete")
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Wi-Fi only download", style = MaterialTheme.typography.bodyMedium)
                            Text("Avoid using mobile data for ~469 MB file", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = modelState.wifiOnly,
                            onCheckedChange = onToggleWifiOnly,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF1A1407),
                                checkedTrackColor = AetherColors.AccentGold,
                            ),
                        )
                    }
                }
            }

            // Real-Time Runtime Telemetry Card
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = Color(0xFF141824).copy(alpha = 0.72f),
                blurEnabled = false,
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Runtime Telemetry", style = MaterialTheme.typography.titleSmall)
                        telemetry.idleUnloadSecondsRemaining?.let { sec ->
                            Text(
                                text = "Auto-unload in ${sec}s",
                                style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.AccentGold),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TelemetryTile(
                            label = "Load Progress",
                            value = when (runtimeStatus) {
                                ModelRuntimeStatus.READY, ModelRuntimeStatus.GENERATING -> "100%"
                                ModelRuntimeStatus.LOADING -> "${(telemetry.loadProgress * 100f).roundToInt().coerceIn(0, 100)}%"
                                else -> "0%"
                            },
                            sub = telemetry.loadTimeMs?.let { "${"%.2f".format(it / 1000f)}s" } ?: "Not loaded",
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryTile(
                            label = "Inference Speed",
                            value = telemetry.inferenceTokensPerSec?.takeIf { it > 0f }
                                ?.let { "${"%.1f".format(it)} tok/s" } ?: "—",
                            sub = if (telemetry.generatedTokens > 0) "${telemetry.generatedTokens} tok out" else "Awaiting run",
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TelemetryTile(
                            label = "RAM Usage",
                            value = if (telemetry.processRamBytes > 0L) formatBytes(telemetry.processRamBytes) else "—",
                            sub = if (telemetry.modelRamBytes > 0L) {
                                "+${formatBytes(telemetry.modelRamBytes)} model"
                            } else {
                                "Model: 0 B"
                            },
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryTile(
                            label = "Generation Time",
                            value = telemetry.generationTimeMs?.let {
                                if (it >= 1000L) "${"%.2f".format(it / 1000f)} s" else "${it} ms"
                            } ?: "—",
                            sub = if (telemetry.promptTokens > 0) {
                                "${telemetry.promptTokens}p → ${telemetry.generatedTokens}g"
                            } else {
                                "Awaiting run"
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (!telemetry.lastRawOutput.isNullOrBlank()) {
                        Text(
                            text = "Last Qwen output (${telemetry.lastInferenceEngine?.label ?: "Qwen2.5 Offline"}): ${telemetry.lastRawOutput}",
                            style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFF7CE8A6)),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    val errorText = telemetry.lastError ?: telemetry.lastFallbackReason
                    if (!errorText.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(AetherColors.Danger.copy(alpha = 0.14f))
                                .border(1.dp, AetherColors.Danger.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = AetherColors.Danger,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = errorText,
                                style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.Danger),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // AI Controls Card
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
                            Text("Smart Autoplay", style = MaterialTheme.typography.titleSmall)
                            Text("Automatically queue the top ranked next track", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = aiAutoplayEnabled,
                            onCheckedChange = onToggleAutoplay,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF1A1407),
                                checkedTrackColor = AetherColors.AccentGold,
                            ),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Use Offline Qwen2.5 Model", style = MaterialTheme.typography.titleSmall)
                            Text("2 CPU threads, background priority, 512 context", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = aiUseOfflineModel,
                            onCheckedChange = onToggleUseOfflineModel,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF1A1407),
                                checkedTrackColor = AetherColors.AccentGold,
                            ),
                        )
                    }
                }
            }

            // Next track AI suggestion
            nextSuggestion?.let { suggestion ->
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    tint = AetherColors.AccentGold.copy(alpha = 0.14f),
                    blurEnabled = false,
                    onClick = { onPlaySuggestedNext(suggestion.track) },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ArtworkBox(
                            artworkUrl = suggestion.track.artworkUrl,
                            contentDescription = suggestion.track.title,
                            size = 48.dp,
                            cornerRadius = 12.dp,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Next Pick • ${suggestion.engineUsed.label}${if (suggestion.fromCache) " (cached)" else ""}",
                                style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.AccentGoldBright),
                            )
                            Text(
                                text = suggestion.track.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = suggestion.track.artist,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        FilledTonalButton(onClick = onQueueSuggestedNext) {
                            Text("Queue")
                        }
                    }
                }
            }

            // Preferred Genres Chips
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = Color(0xFF141824).copy(alpha = 0.72f),
                blurEnabled = false,
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Taste Genres", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AetherIntelligenceViewModel.AVAILABLE_GENRES.forEach { genre ->
                            val selected = genre in preferredGenres
                            FilterChip(
                                selected = selected,
                                onClick = { onToggleGenre(genre) },
                                label = { Text(genre) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AetherColors.AccentGold.copy(alpha = 0.28f),
                                    selectedLabelColor = AetherColors.AccentGoldBright,
                                ),
                            )
                        }
                    }
                }
            }

            // Personalized Mixes
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Personalized Mixes", style = MaterialTheme.typography.titleMedium)
                FilledTonalButton(
                    onClick = onRefreshMixes,
                    enabled = !isBuildingMixes,
                ) {
                    if (isBuildingMixes) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = AetherColors.AccentGoldBright,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Ranking...")
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (mixes.isEmpty()) "Generate" else "Refresh")
                    }
                }
            }

            if (mixes.isEmpty() && !isBuildingMixes) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Tap Generate to rank personalized mixes from your local history, likes & genres.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else {
                mixes.forEach { mix ->
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        tint = Color(0xFF141824).copy(alpha = 0.72f),
                        blurEnabled = false,
                        onClick = { onPlayMix(mix) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ArtworkBox(
                                artworkUrl = mix.tracks.firstOrNull()?.artworkUrl,
                                contentDescription = mix.title,
                                size = 50.dp,
                                cornerRadius = 12.dp,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mix.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${mix.tracks.size} tracks • ${mix.engineUsed.label}",
                                    style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.AccentGold),
                                )
                                Text(
                                    text = mix.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play mix",
                                tint = AetherColors.AccentGoldBright,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RuntimeStatusBadge(status: ModelRuntimeStatus) {
    val badgeColor = when (status) {
        ModelRuntimeStatus.NOT_READY -> AetherColors.TextMuted
        ModelRuntimeStatus.UNLOADED -> AetherColors.TextSecondary
        ModelRuntimeStatus.LOADING -> AetherColors.AccentGoldBright
        ModelRuntimeStatus.READY -> Color(0xFF7CE8A6)
        ModelRuntimeStatus.GENERATING -> Color(0xFF72C6FF)
        ModelRuntimeStatus.ERROR -> AetherColors.Danger
    }
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(badgeColor.copy(alpha = 0.16f))
            .border(1.dp, badgeColor.copy(alpha = 0.45f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(badgeColor),
        )
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = badgeColor,
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}

@Composable
private fun TelemetryTile(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.TextMuted),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(
                color = AetherColors.TextPrimary,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = sub,
            style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.TextSecondary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

