package io.github.aethermusic.app.ui.components

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.aethermusic.app.ui.glass.LiquidGlassCard
import io.github.aethermusic.app.ui.theme.AetherColors
import io.github.aethermusic.player.PlaybackController
import kotlin.math.abs

/**
 * Black-and-gold Liquid Glass playback speed selector offering all 16 presets
 * (0.25×..4×) and a custom 0.25×–4.0× slider with 0.05× increments.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlaybackSpeedBottomSheet(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val snapped = PlaybackController.snapPlaybackSpeed(currentSpeed)
    val gold = AetherColors.AccentGold
    val isNormal = abs(snapped - 1.0f) < 0.01f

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Playback Speed", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = if (isNormal) "${PlaybackController.formatSpeed(snapped)} • Normal"
                        else "${PlaybackController.formatSpeed(snapped)} • Custom",
                        style = MaterialTheme.typography.labelLarge.copy(color = gold),
                    )
                }
                FilledTonalButton(
                    enabled = !isNormal,
                    onClick = { onSelectSpeed(1.0f) },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = gold.copy(alpha = 0.22f),
                        contentColor = AetherColors.AccentGoldBright,
                    ),
                ) {
                    Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("1× Normal")
                }
            }

            // Custom 0.25x..4.0x slider in 0.05x increments with nudge controls
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = Color(0xFF1D180F).copy(alpha = 0.72f),
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            enabled = snapped > PlaybackController.MIN_PLAYBACK_SPEED,
                            onClick = {
                                onSelectSpeed(
                                    PlaybackController.snapPlaybackSpeed(snapped - PlaybackController.SPEED_STEP),
                                )
                            },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Remove,
                                contentDescription = "Decrease speed by 0.05x",
                                tint = gold,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Slider(
                            value = snapped,
                            onValueChange = { onSelectSpeed(PlaybackController.snapPlaybackSpeed(it)) },
                            valueRange = PlaybackController.MIN_PLAYBACK_SPEED..PlaybackController.MAX_PLAYBACK_SPEED,
                            steps = 74, // (4.00 - 0.25) / 0.05 = 75 intervals => 74 steps
                            colors = SliderDefaults.colors(
                                thumbColor = AetherColors.AccentGoldBright,
                                activeTrackColor = gold,
                                inactiveTrackColor = Color.White.copy(alpha = 0.16f),
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            enabled = snapped < PlaybackController.MAX_PLAYBACK_SPEED,
                            onClick = {
                                onSelectSpeed(
                                    PlaybackController.snapPlaybackSpeed(snapped + PlaybackController.SPEED_STEP),
                                )
                            },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Increase speed by 0.05x",
                                tint = gold,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("0.25×", style = MaterialTheme.typography.labelSmall)
                        Text("0.05× steps", style = MaterialTheme.typography.labelSmall.copy(color = gold))
                        Text("4×", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Text(
                text = "Presets",
                style = MaterialTheme.typography.titleSmall.copy(color = AetherColors.TextSecondary),
            )

            // 16 presets in a clean 4-column grid flow
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = 4,
            ) {
                PlaybackController.SPEED_PRESETS.forEach { preset ->
                    val selected = abs(snapped - preset) < 0.01f
                    val tint by animateColorAsState(
                        if (selected) gold.copy(alpha = 0.90f) else Color.White.copy(alpha = 0.08f),
                        label = "spd_$preset",
                    )
                    LiquidGlassCard(
                        modifier = Modifier.weight(1f),
                        shape = CircleShape,
                        tint = tint,
                        onClick = { onSelectSpeed(preset) },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = PlaybackController.formatSpeed(preset),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = if (selected) Color(0xFF1A1407) else AetherColors.TextPrimary,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                ),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = gold,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Audio pitch is preserved automatically. New videos always default to 1×.",
                    style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary),
                )
            }
        }
    }
}
