package io.github.aethermusic.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import io.github.aethermusic.player.AudioEffectsState
import io.github.aethermusic.player.EqPreset
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EqualizerBottomSheet(
    state: AudioEffectsState,
    accentColor: Color,
    onDismiss: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqPreset) -> Unit,
    onBandChange: (Int, Int) -> Unit,
    onBassBoostChange: (Int) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Equalizer & Bass",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = if (state.isSupported) {
                            "5-band hardware audio engine"
                        } else {
                            "Start playback to attach audio effects"
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(
                    checked = state.enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF06131C),
                        checkedTrackColor = accentColor,
                    ),
                )
            }

            Spacer(Modifier.height(16.dp))

            // Preset pills
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EqPreset.entries.forEach { preset ->
                    val selected = state.preset == preset
                    val tint by animateColorAsState(
                        if (selected) accentColor.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
                        label = "eq_preset_${preset.name}",
                    )
                    LiquidGlassCard(
                        shape = RoundedCornerShape(18.dp),
                        tint = tint,
                        onClick = { onSelectPreset(preset) },
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = if (selected) accentColor else AetherColors.TextPrimary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // 5-band sliders inside frosted glass card
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                tint = Color(0xFF141824).copy(alpha = 0.65f),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    state.bands.forEach { band ->
                        val fraction = if (band.maxLevelMb > band.minLevelMb) {
                            (band.levelMb - band.minLevelMb).toFloat() /
                                (band.maxLevelMb - band.minLevelMb).toFloat()
                        } else {
                            0.5f
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = band.label,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.fillMaxWidth(0.18f),
                            )
                            Slider(
                                value = fraction.coerceIn(0f, 1f),
                                enabled = state.enabled,
                                onValueChange = { value ->
                                    val targetMb = (band.minLevelMb + value * (band.maxLevelMb - band.minLevelMb)).roundToInt()
                                    onBandChange(band.index, targetMb)
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = accentColor,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.14f),
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "%+.1f dB".format(band.levelDb),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (state.enabled) AetherColors.TextPrimary else AetherColors.TextMuted,
                                ),
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Bass Boost slider
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = Color(0xFF141824).copy(alpha = 0.65f),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Bass Boost", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${(state.bassBoostStrength / 10f).roundToInt()}%",
                            style = MaterialTheme.typography.labelLarge.copy(color = accentColor),
                        )
                    }
                    Slider(
                        value = state.bassBoostStrength / 1000f,
                        enabled = state.enabled,
                        onValueChange = { onBassBoostChange((it * 1000f).roundToInt()) },
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = accentColor,
                            inactiveTrackColor = Color.White.copy(alpha = 0.14f),
                        ),
                    )
                }
            }
        }
    }
}
