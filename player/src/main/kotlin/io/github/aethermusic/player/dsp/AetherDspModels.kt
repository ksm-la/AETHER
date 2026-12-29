package io.github.aethermusic.player.dsp

import kotlin.math.abs

enum class SpatialAudioProfile(
    val title: String,
    val subtitle: String,
    val width: Float,          // 0f..2f (1f = normal stereo)
    val virtualSurround: Float,// 0f..1f (virtual 7.1 crossfeed + reflections)
    val roomSize: Float,       // 0f..1f
    val depth: Float,          // 0f..1f
    val bassDb: Float,         // -6f..+6f
    val midDb: Float,          // -6f..+6f
    val trebleDb: Float,       // -6f..+6f
    val intensity: Float,      // 0f..1f
) {
    OFF("Off", "Original stereo without spatial processing", 1.0f, 0.0f, 0.0f, 0.0f, 0f, 0f, 0f, 0.0f),
    ATMOSPHERE("AETHER Atmosphere", "Wide, airy soundstage for films, live tracks & music", 1.48f, 0.52f, 0.48f, 0.45f, 1.0f, 0.0f, 2.0f, 0.78f),
    RESONANCE("AETHER Resonance", "Wider stage, simulated height & deeper room acoustics", 1.65f, 0.72f, 0.78f, 0.72f, 1.5f, -0.5f, 1.5f, 0.85f),
    PRECISION("AETHER Precision", "Neutral, accurate sound for podcasts & acoustic music", 1.05f, 0.14f, 0.12f, 0.12f, 0.0f, 1.2f, 0.8f, 0.65f),
    IMPACT("AETHER Impact", "Enhanced bass & treble for hip-hop, EDM & action", 1.38f, 0.40f, 0.32f, 0.35f, 4.0f, -0.8f, 3.2f, 0.85f),
    WARMTH("AETHER Warmth", "Warm, intimate sound with softer treble for vocals & jazz", 1.18f, 0.28f, 0.34f, 0.30f, 2.2f, 1.4f, -1.6f, 0.72f),
    REFERENCE("AETHER Reference", "Balanced frequency response with clear mids & dialogue", 1.10f, 0.18f, 0.16f, 0.18f, 0.4f, 1.8f, 0.6f, 0.70f),
    HRTF("AETHER HRTF", "Binaural spatial processing for headphones", 1.42f, 0.68f, 0.46f, 0.60f, 0.8f, 0.4f, 1.0f, 0.88f),
    CUSTOM("Custom", "Tune width, surround, room, depth, bass, treble & intensity", 1.30f, 0.45f, 0.40f, 0.40f, 1.0f, 0.0f, 1.0f, 0.75f),
}

enum class HrtfProfile(val label: String, val itdSamplesScale: Float, val headShadowCutoffHz: Float) {
    NEUTRAL("Balanced Studio", 1.0f, 6_500f),
    INTIMATE("Close / Intimate", 0.65f, 8_000f),
    WIDE_STAGE("Wide / Cinema", 1.35f, 5_600f),
    DEEP_FIELD("Deep Hall", 1.65f, 4_800f),
}

enum class AudioOutputDeviceType(val label: String) {
    SPEAKER("Phone Speaker"),
    WIRED("Wired Headphones"),
    BLUETOOTH("Bluetooth Audio"),
}

enum class PcmBitDepthPreference(val label: String) {
    AUTO("Auto"),
    PCM_16("PCM 16-bit"),
    PCM_24("PCM 24-bit"),
    PCM_FLOAT("PCM Float"),
}

enum class StreamingQualityMode(
    val label: String,
    val description: String,
    val approxBitrateLabel: String,
) {
    ADAPTIVE_LIFELIKE(
        label = "Adaptive + Lifelike",
        description = "Auto-selects the best authorized stream with real-time clarity DSP",
        approxBitrateLabel = "Auto",
    ),
    LOW(
        label = "Low",
        description = "Data saver (~70 kbps Opus where available)",
        approxBitrateLabel = "~70 kbps",
    ),
    MEDIUM(
        label = "Medium",
        description = "Balanced streaming (~130 kbps Opus where available)",
        approxBitrateLabel = "~130 kbps",
    ),
    HIGH(
        label = "High",
        description = "Up to 256 kbps or higher where authorized",
        approxBitrateLabel = "256 kbps+",
    ),
    LOSSLESS(
        label = "Lossless",
        description = "Genuine lossless only when source provides it",
        approxBitrateLabel = "Source lossless",
    ),
}

data class SpatialConfig(
    val profile: SpatialAudioProfile = SpatialAudioProfile.OFF,
    val hrtfProfile: HrtfProfile = HrtfProfile.NEUTRAL,
    val virtual71Enabled: Boolean = true,
    val loudnessNormalization: Boolean = false,
    val customWidth: Float = 1.30f,
    val customSurround: Float = 0.45f,
    val customRoomSize: Float = 0.40f,
    val customDepth: Float = 0.40f,
    val customBassDb: Float = 1.0f,
    val customTrebleDb: Float = 1.0f,
    val customIntensity: Float = 0.75f,
) {
    val activeWidth: Float get() = if (profile == SpatialAudioProfile.CUSTOM) customWidth else profile.width
    val activeSurround: Float get() = if (profile == SpatialAudioProfile.CUSTOM) customSurround else profile.virtualSurround
    val activeRoomSize: Float get() = if (profile == SpatialAudioProfile.CUSTOM) customRoomSize else profile.roomSize
    val activeDepth: Float get() = if (profile == SpatialAudioProfile.CUSTOM) customDepth else profile.depth
    val activeBassDb: Float get() = if (profile == SpatialAudioProfile.CUSTOM) customBassDb else profile.bassDb
    val activeMidDb: Float get() = profile.midDb
    val activeTrebleDb: Float get() = if (profile == SpatialAudioProfile.CUSTOM) customTrebleDb else profile.trebleDb
    val activeIntensity: Float get() = if (profile == SpatialAudioProfile.CUSTOM) customIntensity else profile.intensity
}

data class TenBandEqConfig(
    val enabled: Boolean = false,
    val gainsDb: List<Float> = List(10) { 0f },
    val presetName: String = "Flat",
) {
    companion object {
        val FREQUENCIES_HZ = listOf(31, 62, 125, 250, 500, 1_000, 2_000, 4_000, 8_000, 16_000)
        val LABELS = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

        val PRESETS: Map<String, List<Float>> = linkedMapOf(
            "Flat" to listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
            "Bass Boost" to listOf(5.5f, 4.8f, 3.6f, 1.8f, 0f, 0f, 0f, 0.5f, 1.0f, 1.2f),
            "Vocal" to listOf(-1.5f, -1.0f, -0.5f, 0.8f, 2.2f, 3.2f, 3.0f, 1.8f, 0.4f, -0.6f),
            "Treble" to listOf(-0.5f, 0f, 0f, 0f, 0.5f, 1.0f, 2.2f, 3.6f, 4.6f, 5.2f),
            "Warm" to listOf(2.8f, 2.2f, 1.6f, 0.8f, 0.4f, 0f, -0.6f, -1.2f, -1.8f, -2.4f),
            "Acoustic" to listOf(2.0f, 1.4f, 0.6f, 0f, 0.8f, 1.4f, 2.2f, 2.4f, 1.8f, 1.2f),
        )
    }
}

data class LifelikeAudioConfig(
    val enabled: Boolean = false,
    val intensity: Float = 0.65f,           // 0f..1f
    val compareOriginalBypass: Boolean = false, // A/B toggle
    val highFreqEnhancement: Boolean = true,
    val vocalClarity: Boolean = true,
    val transientEnhancement: Boolean = true,
    val adaptiveBass: Boolean = true,
    val dynamicRangeManagement: Boolean = true,
)

data class AudioPipelineTelemetry(
    val sourceCodec: String = "Unavailable",
    val sourceBitrateKbps: Int? = null,
    val sourceSampleRateHz: Int? = null,
    val outputSampleRateHz: Int? = null,
    val pcmBitDepth: String = "Unavailable",
    val channelCount: Int? = null,
    val outputDeviceName: String = "Unavailable",
    val outputDeviceType: AudioOutputDeviceType = AudioOutputDeviceType.SPEAKER,
    val activeSourceLabel: String = "YouTube Music",
    val activeEffects: List<String> = emptyList(),
    val processingLatencyUs: Long? = null,
    val qualityFallbackNotice: String? = null,
    val isOriginalBypass: Boolean = false,
    val isDspPermitted: Boolean = true,
    val isLosslessActual: Boolean = false,
    val visualizerLevels: List<Float> = List(8) { 0f },
)

/**
 * Pure Kotlin biquad filter usable on JVM for unit tests and inside the real-time Media3 DSP chain.
 */
class BiquadFilter {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0

    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    fun reset() {
        x1 = 0.0; x2 = 0.0; y1 = 0.0; y2 = 0.0
    }

    fun configurePeaking(sampleRate: Double, freqHz: Double, q: Double, gainDb: Double) {
        if (abs(gainDb) < 0.05 || freqHz <= 10.0 || freqHz >= sampleRate * 0.48) {
            b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0
            return
        }
        val a = Math.pow(10.0, gainDb / 40.0)
        val w0 = 2.0 * Math.PI * freqHz / sampleRate
        val sinW = kotlin.math.sin(w0)
        val cosW = kotlin.math.cos(w0)
        val alpha = sinW / (2.0 * q)
        val a0 = 1.0 + alpha / a
        b0 = (1.0 + alpha * a) / a0
        b1 = (-2.0 * cosW) / a0
        b2 = (1.0 - alpha * a) / a0
        a1 = (-2.0 * cosW) / a0
        a2 = (1.0 - alpha / a) / a0
    }

    fun configureLowShelf(sampleRate: Double, freqHz: Double, gainDb: Double) {
        if (abs(gainDb) < 0.05) {
            b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0
            return
        }
        val a = Math.pow(10.0, gainDb / 40.0)
        val w0 = 2.0 * Math.PI * freqHz / sampleRate
        val cosW = kotlin.math.cos(w0)
        val sinW = kotlin.math.sin(w0)
        val alpha = sinW / 2.0 * kotlin.math.sqrt(2.0)
        val twoSqrtAAlpha = 2.0 * kotlin.math.sqrt(a) * alpha
        val a0 = (a + 1) + (a - 1) * cosW + twoSqrtAAlpha
        b0 = (a * ((a + 1) - (a - 1) * cosW + twoSqrtAAlpha)) / a0
        b1 = (2 * a * ((a - 1) - (a + 1) * cosW)) / a0
        b2 = (a * ((a + 1) - (a - 1) * cosW - twoSqrtAAlpha)) / a0
        a1 = (-2 * ((a - 1) + (a + 1) * cosW)) / a0
        a2 = ((a + 1) + (a - 1) * cosW - twoSqrtAAlpha) / a0
    }

    fun configureHighShelf(sampleRate: Double, freqHz: Double, gainDb: Double) {
        if (abs(gainDb) < 0.05) {
            b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0
            return
        }
        val a = Math.pow(10.0, gainDb / 40.0)
        val w0 = 2.0 * Math.PI * freqHz / sampleRate
        val cosW = kotlin.math.cos(w0)
        val sinW = kotlin.math.sin(w0)
        val alpha = sinW / 2.0 * kotlin.math.sqrt(2.0)
        val twoSqrtAAlpha = 2.0 * kotlin.math.sqrt(a) * alpha
        val a0 = (a + 1) - (a - 1) * cosW + twoSqrtAAlpha
        b0 = (a * ((a + 1) + (a - 1) * cosW + twoSqrtAAlpha)) / a0
        b1 = (-2 * a * ((a - 1) + (a + 1) * cosW)) / a0
        b2 = (a * ((a + 1) + (a - 1) * cosW - twoSqrtAAlpha)) / a0
        a1 = (2 * ((a - 1) - (a + 1) * cosW)) / a0
        a2 = ((a + 1) - (a - 1) * cosW - twoSqrtAAlpha) / a0
    }

    fun configureLowPass(sampleRate: Double, cutoffHz: Double, q: Double = 0.707) {
        val clamped = cutoffHz.coerceIn(80.0, sampleRate * 0.45)
        val w0 = 2.0 * Math.PI * clamped / sampleRate
        val cosW = kotlin.math.cos(w0)
        val sinW = kotlin.math.sin(w0)
        val alpha = sinW / (2.0 * q)
        val a0 = 1.0 + alpha
        b0 = ((1.0 - cosW) * 0.5) / a0
        b1 = (1.0 - cosW) / a0
        b2 = ((1.0 - cosW) * 0.5) / a0
        a1 = (-2.0 * cosW) / a0
        a2 = (1.0 - alpha) / a0
    }

    fun process(sample: Double): Double {
        val out = b0 * sample + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1
        x1 = sample
        y2 = y1
        y1 = out
        return out
    }
}
