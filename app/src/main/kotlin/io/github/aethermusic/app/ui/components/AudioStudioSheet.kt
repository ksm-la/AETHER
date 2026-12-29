package io.github.aethermusic.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.SpatialAudio
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.aethermusic.app.ui.glass.LiquidGlassCard
import io.github.aethermusic.app.ui.theme.AetherColors
import io.github.aethermusic.player.dsp.AudioOutputDeviceType
import io.github.aethermusic.player.dsp.AudioPipelineTelemetry
import io.github.aethermusic.player.dsp.HrtfProfile
import io.github.aethermusic.player.dsp.LifelikeAudioConfig
import io.github.aethermusic.player.dsp.PcmBitDepthPreference
import io.github.aethermusic.player.dsp.SpatialAudioProfile
import io.github.aethermusic.player.dsp.SpatialConfig
import io.github.aethermusic.player.dsp.StreamingQualityMode
import io.github.aethermusic.player.dsp.TenBandEqConfig
import kotlin.math.roundToInt

/**
 * Premium black-and-gold Liquid Glass Audio Studio modal housing:
 * - AETHER Spatial Audio (9 profiles, HRTF, virtual 7.1, per-device mapping, custom sliders)
 * - 10-Band Software Parametric Equalizer (31Hz..16kHz + presets)
 * - AETHER Lifelike Audio (genuine harmonic/clarity/transient/DRC DSP + A/B compare)
 * - Audio Pipeline Telemetry (live real codec, bitrate, sample rate, PCM bit depth, device, reconnect)
 *   + Wi-Fi / Mobile streaming quality selectors.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioStudioBottomSheet(
    spatialConfig: SpatialConfig,
    tenBandEqConfig: TenBandEqConfig,
    lifelikeConfig: LifelikeAudioConfig,
    telemetry: AudioPipelineTelemetry,
    wifiQualityMode: StreamingQualityMode,
    mobileQualityMode: StreamingQualityMode,
    pcmBitDepthPref: PcmBitDepthPreference,
    activeDeviceType: AudioOutputDeviceType,
    accentColor: Color = AetherColors.AccentGold,
    onSpatialConfigChange: (SpatialConfig) -> Unit,
    onSelectDeviceProfile: (AudioOutputDeviceType, SpatialAudioProfile) -> Unit,
    onTenBandEqChange: (TenBandEqConfig) -> Unit,
    onLifelikeConfigChange: (LifelikeAudioConfig) -> Unit,
    onOriginalBypassChange: (Boolean) -> Unit,
    onWifiQualityChange: (StreamingQualityMode) -> Unit,
    onMobileQualityChange: (StreamingQualityMode) -> Unit,
    onPcmBitDepthChange: (PcmBitDepthPreference) -> Unit,
    onReconnectAudio: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) } // 0 Spatial, 1 10-Band EQ, 2 Lifelike, 3 Pipeline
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header + Live Real-Time 8-Band Visualizer
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("AETHER Audio Studio", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = if (telemetry.isDspPermitted) {
                            "${telemetry.outputDeviceName} • ${telemetry.pcmBitDepth}"
                        } else {
                            "DSP disabled — restricted DRM source"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(color = gold),
                    )
                }
                LiveAudioVisualizer(levels = telemetry.visualizerLevels, color = AetherColors.AccentGoldBright)
            }

            // Segmented studio tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("Spatial", "10-Band EQ", "Lifelike", "Pipeline").forEachIndexed { idx, label ->
                    val selected = idx == selectedTab
                    val tint by animateColorAsState(
                        if (selected) gold.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.08f),
                        label = "studio_tab_$idx",
                    )
                    LiquidGlassCard(
                        shape = CircleShape,
                        tint = tint,
                        onClick = { selectedTab = idx },
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = if (selected) Color(0xFF1A1407) else AetherColors.TextPrimary,
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                            ),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            if (!telemetry.isDspPermitted && selectedTab != 3) {
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    tint = AetherColors.Danger.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = "The active source (${telemetry.activeSourceLabel}) restricts access to decoded audio. AETHER Spatial Audio, 10-band EQ, and Lifelike Audio are automatically disabled rather than simulated.",
                        style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFFFE2E5)),
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            when (selectedTab) {
                0 -> SpatialAudioTab(
                    config = spatialConfig,
                    activeDeviceType = activeDeviceType,
                    gold = gold,
                    enabled = telemetry.isDspPermitted,
                    onChange = onSpatialConfigChange,
                    onSelectDeviceProfile = onSelectDeviceProfile,
                )
                1 -> TenBandEqTab(
                    config = tenBandEqConfig,
                    gold = gold,
                    enabled = telemetry.isDspPermitted,
                    onChange = onTenBandEqChange,
                )
                2 -> LifelikeAudioTab(
                    config = lifelikeConfig,
                    gold = gold,
                    enabled = telemetry.isDspPermitted,
                    onChange = onLifelikeConfigChange,
                )
                else -> PipelineAndQualityTab(
                    telemetry = telemetry,
                    wifiQuality = wifiQualityMode,
                    mobileQuality = mobileQualityMode,
                    pcmBitDepth = pcmBitDepthPref,
                    accent = accentColor,
                    gold = gold,
                    onOriginalBypassChange = onOriginalBypassChange,
                    onWifiQualityChange = onWifiQualityChange,
                    onMobileQualityChange = onMobileQualityChange,
                    onPcmBitDepthChange = onPcmBitDepthChange,
                    onReconnectAudio = onReconnectAudio,
                )
            }
        }
    }
}

@Composable
private fun LiveAudioVisualizer(levels: List<Float>, color: Color) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(28.dp),
    ) {
        levels.take(8).forEach { level ->
            val targetH by animateDpAsState((4f + level.coerceIn(0f, 1f) * 22f).dp, label = "viz_bar")
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(targetH)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        Brush.verticalGradient(listOf(color, color.copy(alpha = 0.35f))),
                    ),
            )
        }
    }
}

@Composable
private fun SpatialAudioTab(
    config: SpatialConfig,
    activeDeviceType: AudioOutputDeviceType,
    gold: Color,
    enabled: Boolean,
    onChange: (SpatialConfig) -> Unit,
    onSelectDeviceProfile: (AudioOutputDeviceType, SpatialAudioProfile) -> Unit,
) {
    // Active device profile header
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val devIcon = when (activeDeviceType) {
            AudioOutputDeviceType.BLUETOOTH -> Icons.Rounded.BluetoothAudio
            AudioOutputDeviceType.WIRED -> Icons.Rounded.Headphones
            AudioOutputDeviceType.SPEAKER -> Icons.Rounded.Speaker
        }
        Icon(devIcon, contentDescription = null, tint = gold, modifier = Modifier.size(18.dp))
        Text(
            text = "Saved for ${activeDeviceType.label}",
            style = MaterialTheme.typography.labelLarge.copy(color = gold),
        )
    }

    // 9 Spatial Audio profiles
    SpatialAudioProfile.entries.forEach { profile ->
        val selected = config.profile == profile
        val tint by animateColorAsState(
            if (selected) gold.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.05f),
            label = "sp_${profile.name}",
        )
        LiquidGlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            tint = tint,
            onClick = {
                if (enabled) {
                    onChange(config.copy(profile = profile))
                    onSelectDeviceProfile(activeDeviceType, profile)
                }
            },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = profileIcon(profile),
                    contentDescription = null,
                    tint = if (selected) AetherColors.AccentGoldBright else AetherColors.TextSecondary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = if (selected) AetherColors.AccentGoldBright else AetherColors.TextPrimary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        ),
                    )
                    Text(
                        text = profile.subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary),
                    )
                }
            }
        }
    }

    if (config.profile == SpatialAudioProfile.HRTF) {
        Text("HRTF Headphone Profile (local only)", style = MaterialTheme.typography.labelLarge.copy(color = gold))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HrtfProfile.entries.forEach { hrtf ->
                val sel = config.hrtfProfile == hrtf
                LiquidGlassCard(
                    shape = CircleShape,
                    tint = if (sel) gold.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.08f),
                    onClick = { if (enabled) onChange(config.copy(hrtfProfile = hrtf)) },
                ) {
                    Text(
                        text = hrtf.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = if (sel) Color(0xFF1A1407) else AetherColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }
    }

    // Virtual 7.1 + Loudness Normalization switches
    LiquidGlassCard(shape = RoundedCornerShape(16.dp), tint = Color.White.copy(alpha = 0.06f)) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            ToggleRow(
                title = "Virtual 7.1 Surround",
                subtitle = "Early-reflection crossfeed matrix",
                checked = config.virtual71Enabled,
                enabled = enabled,
                onToggle = { onChange(config.copy(virtual71Enabled = it)) },
            )
            ToggleRow(
                title = "Loudness Normalization",
                subtitle = "Gentle RMS levelling across tracks",
                checked = config.loudnessNormalization,
                enabled = enabled,
                onToggle = { onChange(config.copy(loudnessNormalization = it)) },
            )
        }
    }

    if (config.profile == SpatialAudioProfile.CUSTOM) {
        LiquidGlassCard(shape = RoundedCornerShape(18.dp), tint = Color.White.copy(alpha = 0.06f)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Custom Spatial Tuning", style = MaterialTheme.typography.titleSmall.copy(color = gold))
                LabeledSlider("Stereo Width", config.customWidth, 0.5f..2.0f, "${(config.customWidth * 100).roundToInt()}%", enabled) {
                    onChange(config.copy(customWidth = it))
                }
                LabeledSlider("Virtual Surround", config.customSurround, 0f..1f, "${(config.customSurround * 100).roundToInt()}%", enabled) {
                    onChange(config.copy(customSurround = it))
                }
                LabeledSlider("Room Size", config.customRoomSize, 0f..1f, "${(config.customRoomSize * 100).roundToInt()}%", enabled) {
                    onChange(config.copy(customRoomSize = it))
                }
                LabeledSlider("Depth", config.customDepth, 0f..1f, "${(config.customDepth * 100).roundToInt()}%", enabled) {
                    onChange(config.copy(customDepth = it))
                }
                LabeledSlider("Bass", config.customBassDb, -6f..6f, "${config.customBassDb.roundToInt()} dB", enabled) {
                    onChange(config.copy(customBassDb = it))
                }
                LabeledSlider("Treble", config.customTrebleDb, -6f..6f, "${config.customTrebleDb.roundToInt()} dB", enabled) {
                    onChange(config.copy(customTrebleDb = it))
                }
                LabeledSlider("Effect Intensity", config.customIntensity, 0f..1f, "${(config.customIntensity * 100).roundToInt()}%", enabled) {
                    onChange(config.copy(customIntensity = it))
                }
            }
        }
    }
}

@Composable
private fun TenBandEqTab(
    config: TenBandEqConfig,
    gold: Color,
    enabled: Boolean,
    onChange: (TenBandEqConfig) -> Unit,
) {
    LiquidGlassCard(shape = RoundedCornerShape(16.dp), tint = Color.White.copy(alpha = 0.06f)) {
        ToggleRow(
            title = "10-Band Software Parametric EQ",
            subtitle = "Runs in real-time PCM DSP (31 Hz – 16 kHz)",
            checked = config.enabled,
            enabled = enabled,
            onToggle = { onChange(config.copy(enabled = it)) },
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TenBandEqConfig.PRESETS.forEach { (name, gains) ->
            val sel = config.presetName == name
            LiquidGlassCard(
                shape = CircleShape,
                tint = if (sel) gold.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.08f),
                onClick = { if (enabled) onChange(config.copy(enabled = true, presetName = name, gainsDb = gains)) },
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = if (sel) Color(0xFF1A1407) else AetherColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
    }

    LiquidGlassCard(shape = RoundedCornerShape(18.dp), tint = Color.White.copy(alpha = 0.05f)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            TenBandEqConfig.LABELS.forEachIndexed { idx, label ->
                val gain = config.gainsDb.getOrElse(idx) { 0f }
                LabeledSlider(
                    label = "$label Hz",
                    value = gain,
                    range = -12f..12f,
                    valueText = "${if (gain >= 0) "+" else ""}${String.format("%.1f", gain)} dB",
                    enabled = enabled && config.enabled,
                    onValueChange = { newVal ->
                        val updated = config.gainsDb.toMutableList()
                        while (updated.size < 10) updated.add(0f)
                        updated[idx] = newVal
                        onChange(config.copy(gainsDb = updated, presetName = "Custom"))
                    },
                )
            }
        }
    }
}

@Composable
private fun LifelikeAudioTab(
    config: LifelikeAudioConfig,
    gold: Color,
    enabled: Boolean,
    onChange: (LifelikeAudioConfig) -> Unit,
) {
    LiquidGlassCard(shape = RoundedCornerShape(16.dp), tint = gold.copy(alpha = 0.14f)) {
        Text(
            text = "AETHER Lifelike Audio uses real-time DSP (harmonic excitation, transient punch, vocal clarity & dynamic range levelling) to improve perceived clarity. It cannot perfectly recover audio information removed by lossy compression.",
            style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextPrimary),
            modifier = Modifier.padding(12.dp),
        )
    }

    LiquidGlassCard(shape = RoundedCornerShape(16.dp), tint = Color.White.copy(alpha = 0.06f)) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            ToggleRow(
                title = "Enable Lifelike Audio",
                subtitle = "Works alongside Spatial Audio & 10-band EQ",
                checked = config.enabled,
                enabled = enabled,
                onToggle = { onChange(config.copy(enabled = it)) },
            )
            ToggleRow(
                title = "A/B Compare: Original Audio",
                subtitle = "Temporarily bypass enhancement to compare",
                checked = config.compareOriginalBypass,
                enabled = enabled && config.enabled,
                onToggle = { onChange(config.copy(compareOriginalBypass = it)) },
            )
        }
    }

    LiquidGlassCard(shape = RoundedCornerShape(16.dp), tint = Color.White.copy(alpha = 0.05f)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LabeledSlider(
                label = "Enhancement Intensity",
                value = config.intensity,
                range = 0f..1f,
                valueText = "${(config.intensity * 100).roundToInt()}%",
                enabled = enabled && config.enabled,
                onValueChange = { onChange(config.copy(intensity = it)) },
            )
            ToggleRow("High-Frequency Enhancement", "Harmonic air above 3.5 kHz", config.highFreqEnhancement, enabled && config.enabled) {
                onChange(config.copy(highFreqEnhancement = it))
            }
            ToggleRow("Vocal Clarity", "Focused presence around 2.6 kHz", config.vocalClarity, enabled && config.enabled) {
                onChange(config.copy(vocalClarity = it))
            }
            ToggleRow("Transient Enhancement", "Fast envelope attack restoration", config.transientEnhancement, enabled && config.enabled) {
                onChange(config.copy(transientEnhancement = it))
            }
            ToggleRow("Adaptive Bass Processing", "Warm low-level harmonic support", config.adaptiveBass, enabled && config.enabled) {
                onChange(config.copy(adaptiveBass = it))
            }
            ToggleRow("Dynamic Range Management", "Gentle RMS levelling + anti-clipping", config.dynamicRangeManagement, enabled && config.enabled) {
                onChange(config.copy(dynamicRangeManagement = it))
            }
        }
    }
}

@Composable
private fun PipelineAndQualityTab(
    telemetry: AudioPipelineTelemetry,
    wifiQuality: StreamingQualityMode,
    mobileQuality: StreamingQualityMode,
    pcmBitDepth: PcmBitDepthPreference,
    accent: Color,
    gold: Color,
    onOriginalBypassChange: (Boolean) -> Unit,
    onWifiQualityChange: (StreamingQualityMode) -> Unit,
    onMobileQualityChange: (StreamingQualityMode) -> Unit,
    onPcmBitDepthChange: (PcmBitDepthPreference) -> Unit,
    onReconnectAudio: () -> Unit,
) {
    // Live Telemetry card (strictly reports Unavailable instead of inventing specs!)
    LiquidGlassCard(shape = RoundedCornerShape(18.dp), tint = Color.White.copy(alpha = 0.06f)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Memory, contentDescription = null, tint = gold, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Live Audio Pipeline", style = MaterialTheme.typography.titleSmall.copy(color = gold))
            }
            TelemetryRow("Streaming Source", telemetry.activeSourceLabel)
            TelemetryRow(
                "Source Codec",
                if (telemetry.isLosslessActual) "${telemetry.sourceCodec} (Lossless)" else telemetry.sourceCodec,
            )
            TelemetryRow("Source Bitrate", telemetry.sourceBitrateKbps?.let { "$it kbps" } ?: "Unavailable")
            TelemetryRow("Source Sample Rate", telemetry.sourceSampleRateHz?.let { "$it Hz" } ?: "Unavailable")
            TelemetryRow("Output Sample Rate", telemetry.outputSampleRateHz?.let { "$it Hz" } ?: "Unavailable")
            TelemetryRow("PCM Bit Depth", telemetry.pcmBitDepth)
            TelemetryRow("Channel Config", telemetry.channelCount?.let { "$it ch" } ?: "Unavailable")
            TelemetryRow("Output Device", "${telemetry.outputDeviceName} (${telemetry.outputDeviceType.label})")
            TelemetryRow("Active Effects", telemetry.activeEffects.ifEmpty { listOf("None (Flat / Bypass)") }.joinToString(", "))
            TelemetryRow("DSP Block Latency", telemetry.processingLatencyUs?.let { "$it µs" } ?: "Unavailable")
            telemetry.qualityFallbackNotice?.let { notice ->
                Text(
                    text = "Quality fallback: $notice",
                    style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.AccentGoldBright),
                )
            }
        }
    }

    LiquidGlassCard(shape = RoundedCornerShape(16.dp), tint = Color.White.copy(alpha = 0.06f)) {
        ToggleRow(
            title = "Original Audio Bypass",
            subtitle = "Disable Spatial, 10-band EQ & Lifelike DSP cleanly",
            checked = telemetry.isOriginalBypass,
            enabled = true,
            onToggle = onOriginalBypassChange,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }

    QualitySelectorCard("Wi-Fi Streaming Quality", wifiQuality, gold, onWifiQualityChange)
    QualitySelectorCard("Mobile Data Streaming Quality", mobileQuality, gold, onMobileQualityChange)

    LiquidGlassCard(shape = RoundedCornerShape(16.dp), tint = Color.White.copy(alpha = 0.05f)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("PCM Processing Bit Depth", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PcmBitDepthPreference.entries.forEach { pref ->
                    val sel = pref == pcmBitDepth
                    LiquidGlassCard(
                        shape = CircleShape,
                        tint = if (sel) gold.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.08f),
                        onClick = { onPcmBitDepthChange(pref) },
                    ) {
                        Text(
                            text = pref.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (sel) Color(0xFF1A1407) else AetherColors.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }
    }

    FilledTonalButton(
        onClick = onReconnectAudio,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = gold.copy(alpha = 0.24f),
            contentColor = AetherColors.AccentGoldBright,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Reconnect Audio Output", fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun QualitySelectorCard(
    title: String,
    selected: StreamingQualityMode,
    gold: Color,
    onSelect: (StreamingQualityMode) -> Unit,
) {
    LiquidGlassCard(shape = RoundedCornerShape(16.dp), tint = Color.White.copy(alpha = 0.05f)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            StreamingQualityMode.entries.forEach { mode ->
                val isSel = mode == selected
                LiquidGlassCard(
                    shape = RoundedCornerShape(12.dp),
                    tint = if (isSel) gold.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.04f),
                    onClick = { onSelect(mode) },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = if (isSel) AetherColors.AccentGoldBright else AetherColors.TextPrimary,
                                ),
                            )
                            Text(mode.description, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(
                            text = mode.approxBitrateLabel,
                            style = MaterialTheme.typography.labelSmall.copy(color = gold),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                color = AetherColors.TextPrimary,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF1A1407),
                checkedTrackColor = AetherColors.AccentGold,
            ),
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(valueText, style = MaterialTheme.typography.labelMedium.copy(color = AetherColors.AccentGoldBright))
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            valueRange = range,
            enabled = enabled,
            onValueChange = onValueChange,
            colors = SliderDefaults.colors(
                thumbColor = AetherColors.AccentGoldBright,
                activeTrackColor = AetherColors.AccentGold,
                inactiveTrackColor = Color.White.copy(alpha = 0.14f),
            ),
        )
    }
}

private fun profileIcon(profile: SpatialAudioProfile): ImageVector = when (profile) {
    SpatialAudioProfile.OFF -> Icons.Rounded.VolumeOff
    SpatialAudioProfile.ATMOSPHERE -> Icons.Rounded.Air
    SpatialAudioProfile.RESONANCE -> Icons.Rounded.Waves
    SpatialAudioProfile.PRECISION -> Icons.Rounded.GraphicEq
    SpatialAudioProfile.IMPACT -> Icons.Rounded.SurroundSound
    SpatialAudioProfile.WARMTH -> Icons.Rounded.AutoAwesome
    SpatialAudioProfile.REFERENCE -> Icons.Rounded.Tune
    SpatialAudioProfile.HRTF -> Icons.Rounded.Hearing
    SpatialAudioProfile.CUSTOM -> Icons.Rounded.SpatialAudio
}
