package io.github.aethermusic.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.aethermusic.app.ui.glass.LiquidGlassCard
import io.github.aethermusic.app.ui.theme.AetherColors
import io.github.aethermusic.innertube.model.VideoQuality
import io.github.aethermusic.player.PlayableTrack
import io.github.aethermusic.player.downloader.DownloadMediaType

/**
 * Liquid Glass download format picker saving directly to MediaStore:
 * - Audio (`M4A` -> `Music/Aether/`)
 * - Video (`MP4` -> `Movies/Aether/`)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadPickerBottomSheet(
    track: PlayableTrack,
    accentColor: Color,
    onDismiss: () -> Unit,
    onStartDownload: (DownloadMediaType, VideoQuality) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedType by remember {
        mutableStateOf(if (track.isVideo) DownloadMediaType.VIDEO else DownloadMediaType.AUDIO)
    }
    var selectedQuality by remember { mutableStateOf(VideoQuality.P1080) }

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
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Download to Device", style = MaterialTheme.typography.titleLarge)
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyMedium.copy(color = AetherColors.TextSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            // Format choices
            DownloadTypeCard(
                title = "Audio (M4A)",
                subtitle = "Saves directly to Music/Aether/",
                icon = Icons.Rounded.AudioFile,
                selected = selectedType == DownloadMediaType.AUDIO,
                accentColor = accentColor,
                onClick = { selectedType = DownloadMediaType.AUDIO },
            )

            DownloadTypeCard(
                title = "Video (MP4)",
                subtitle = "Muxed via native MediaMuxer -> Movies/Aether/",
                icon = Icons.Rounded.VideoFile,
                selected = selectedType == DownloadMediaType.VIDEO,
                accentColor = accentColor,
                onClick = { selectedType = DownloadMediaType.VIDEO },
            )

            if (selectedType == DownloadMediaType.VIDEO) {
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    tint = Color(0xFF141824).copy(alpha = 0.65f),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Video Quality", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                VideoQuality.P1080,
                                VideoQuality.P720,
                                VideoQuality.P480,
                                VideoQuality.P360,
                            ).forEach { q ->
                                val isSel = q == selectedQuality
                                val tint by animateColorAsState(
                                    if (isSel) accentColor.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
                                    label = "dl_q_${q.name}",
                                )
                                LiquidGlassCard(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    tint = tint,
                                    onClick = { selectedQuality = q },
                                ) {
                                    Text(
                                        text = q.label,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            color = if (isSel) accentColor else AetherColors.TextPrimary,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .padding(vertical = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = null,
                    tint = AetherColors.TextMuted,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Destination: ${selectedType.relativeFolder}/",
                    style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextMuted),
                )
            }

            Button(
                onClick = {
                    onStartDownload(selectedType, selectedQuality)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = Color(0xFF06131C),
                ),
            ) {
                Text(
                    text = "Download ${selectedType.label}",
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = Color(0xFF06131C),
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }
    }
}

@Composable
private fun DownloadTypeCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
) {
    val tint by animateColorAsState(
        if (selected) accentColor.copy(alpha = 0.22f) else Color(0xFF141824).copy(alpha = 0.65f),
        label = "dl_type_$title",
    )
    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        tint = tint,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accentColor else AetherColors.TextSecondary,
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = if (selected) accentColor else AetherColors.TextPrimary,
                    ),
                )
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
