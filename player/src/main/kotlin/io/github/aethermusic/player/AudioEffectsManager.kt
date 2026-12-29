package io.github.aethermusic.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt

enum class EqPreset(val label: String) {
    FLAT("Flat"),
    BASS_BOOST("Bass Boost"),
    VOCAL("Vocal"),
    TREBLE("Treble"),
    CUSTOM("Custom"),
}

data class EqBand(
    val index: Int,
    val centerFreqHz: Int,
    val minLevelMb: Int,
    val maxLevelMb: Int,
    val levelMb: Int,
) {
    val label: String
        get() = if (centerFreqHz >= 1000) {
            val khz = centerFreqHz / 1000.0
            if (khz % 1.0 == 0.0) "${khz.toInt()} kHz" else "%.1f kHz".format(khz)
        } else {
            "$centerFreqHz Hz"
        }

    val levelDb: Float
        get() = levelMb / 100f
}

data class AudioEffectsState(
    val isSupported: Boolean = false,
    val enabled: Boolean = false,
    val preset: EqPreset = EqPreset.FLAT,
    val bands: List<EqBand> = defaultBands(),
    val bassBoostStrength: Int = 0, // 0..1000
) {
    companion object {
        fun defaultBands(): List<EqBand> {
            val freqs = listOf(60, 230, 910, 3600, 14000)
            return freqs.mapIndexed { idx, hz ->
                EqBand(
                    index = idx,
                    centerFreqHz = hz,
                    minLevelMb = -1500,
                    maxLevelMb = 1500,
                    levelMb = 0,
                )
            }
        }
    }
}

/**
 * Wraps Android native [Equalizer] and [BassBoost] audio effects bound to ExoPlayer's
 * active audioSessionId. Gracefully degrades on devices where effects are unavailable.
 */
class AudioEffectsManager {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var attachedSessionId: Int = 0

    private val _state = MutableStateFlow(AudioEffectsState())
    val state: StateFlow<AudioEffectsState> = _state.asStateFlow()

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == attachedSessionId) return
        release()
        attachedSessionId = audioSessionId

        val current = _state.value
        val eq = runCatching { Equalizer(0, audioSessionId) }.getOrNull()
        val bb = runCatching { BassBoost(0, audioSessionId) }.getOrNull()

        if (eq == null) {
            bb?.release()
            _state.update { it.copy(isSupported = false) }
            return
        }

        equalizer = eq
        bassBoost = bb

        val range = runCatching { eq.bandLevelRange }.getOrNull() ?: shortArrayOf(-1500, 1500)
        val minMb = range[0].toInt()
        val maxMb = range[1].toInt()
        val deviceBandCount = runCatching { eq.numberOfBands.toInt() }.getOrDefault(0).coerceAtLeast(0)
        val count = minOf(5, deviceBandCount)

        val bands = if (count > 0) {
            (0 until count).map { idx ->
                val centerHz = runCatching { eq.getCenterFreq(idx.toShort()) / 1000 }.getOrDefault(
                    AudioEffectsState.defaultBands().getOrNull(idx)?.centerFreqHz ?: 1000,
                )
                val targetLevel = current.bands.getOrNull(idx)?.levelMb?.coerceIn(minMb, maxMb) ?: 0
                EqBand(
                    index = idx,
                    centerFreqHz = centerHz,
                    minLevelMb = minMb,
                    maxLevelMb = maxMb,
                    levelMb = targetLevel,
                )
            }
        } else {
            AudioEffectsState.defaultBands()
        }

        _state.update {
            it.copy(
                isSupported = true,
                bands = bands,
            )
        }
        applyAllToHardware()
    }

    fun applyConfig(
        enabled: Boolean,
        preset: EqPreset,
        bandLevelsMb: List<Int>,
        bassBoostStrength: Int,
    ) {
        val currentBands = _state.value.bands
        val updatedBands = currentBands.mapIndexed { idx, band ->
            val level = bandLevelsMb.getOrNull(idx)?.coerceIn(band.minLevelMb, band.maxLevelMb)
                ?: band.levelMb
            band.copy(levelMb = level)
        }
        _state.update {
            it.copy(
                enabled = enabled,
                preset = preset,
                bands = updatedBands,
                bassBoostStrength = bassBoostStrength.coerceIn(0, 1000),
            )
        }
        applyAllToHardware()
    }

    fun setEnabled(enabled: Boolean) {
        _state.update { it.copy(enabled = enabled) }
        applyAllToHardware()
    }

    fun selectPreset(preset: EqPreset) {
        val bands = _state.value.bands
        val updatedBands = if (preset == EqPreset.CUSTOM) {
            bands
        } else {
            val weights = presetWeights(preset)
            bands.mapIndexed { idx, band ->
                val weight = weights.getOrElse(idx) { 0f }
                val targetMb = (weight * band.maxLevelMb).roundToInt()
                    .coerceIn(band.minLevelMb, band.maxLevelMb)
                band.copy(levelMb = targetMb)
            }
        }
        val bass = when (preset) {
            EqPreset.FLAT -> 0
            EqPreset.BASS_BOOST -> 750
            EqPreset.VOCAL -> 150
            EqPreset.TREBLE -> 200
            EqPreset.CUSTOM -> _state.value.bassBoostStrength
        }
        _state.update {
            it.copy(
                preset = preset,
                bands = updatedBands,
                bassBoostStrength = bass,
            )
        }
        applyAllToHardware()
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val updatedBands = _state.value.bands.map { band ->
            if (band.index == bandIndex) {
                band.copy(levelMb = levelMb.coerceIn(band.minLevelMb, band.maxLevelMb))
            } else {
                band
            }
        }
        _state.update { it.copy(preset = EqPreset.CUSTOM, bands = updatedBands) }
        applyAllToHardware()
    }

    fun setBassBoostStrength(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        _state.update { it.copy(bassBoostStrength = clamped) }
        runCatching {
            bassBoost?.let { bb ->
                bb.enabled = _state.value.enabled && clamped > 0
                if (bb.strengthSupported) {
                    bb.setStrength(clamped.toShort())
                }
            }
        }
    }

    private fun applyAllToHardware() {
        val st = _state.value
        runCatching {
            equalizer?.let { eq ->
                eq.enabled = st.enabled
                st.bands.forEach { band ->
                    eq.setBandLevel(band.index.toShort(), band.levelMb.toShort())
                }
            }
        }
        runCatching {
            bassBoost?.let { bb ->
                bb.enabled = st.enabled && st.bassBoostStrength > 0
                if (bb.strengthSupported) {
                    bb.setStrength(st.bassBoostStrength.toShort())
                }
            }
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
        attachedSessionId = 0
    }

    companion object {
        fun presetWeights(preset: EqPreset): List<Float> = when (preset) {
            EqPreset.FLAT -> listOf(0f, 0f, 0f, 0f, 0f)
            EqPreset.BASS_BOOST -> listOf(0.75f, 0.50f, 0.05f, -0.05f, 0.15f)
            EqPreset.VOCAL -> listOf(-0.20f, 0.10f, 0.55f, 0.45f, 0.05f)
            EqPreset.TREBLE -> listOf(-0.05f, 0.0f, 0.15f, 0.50f, 0.72f)
            EqPreset.CUSTOM -> listOf(0f, 0f, 0f, 0f, 0f)
        }
    }
}
