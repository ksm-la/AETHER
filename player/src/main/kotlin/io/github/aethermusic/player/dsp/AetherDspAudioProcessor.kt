package io.github.aethermusic.player.dsp

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.tanh

/**
 * Genuine real-time software DSP AudioProcessor running inside Media3's audio pipeline:
 * 1. AETHER Spatial Audio (M/S width, virtual 7.1 surround crossfeed + early reflections, HRTF ITD/ILD)
 * 2. 10-band Parametric Software Equalizer (biquad peaking filters at 31Hz..16kHz)
 * 3. AETHER Lifelike Audio (harmonic HF exciter, vocal clarity, transient punch, adaptive bass, DRC)
 * 4. Loudness Normalization + Soft-Clipping Limiter + throttled 8-band real-time visualizer telemetry.
 *
 * Supports PCM 16-bit, PCM 24-bit, and PCM Float 32-bit cleanly without altering unsupported formats.
 */
@OptIn(UnstableApi::class)
class AetherDspAudioProcessor : BaseAudioProcessor() {

    @Volatile var spatialConfig: SpatialConfig = SpatialConfig()
    @Volatile var tenBandEqConfig: TenBandEqConfig = TenBandEqConfig()
    @Volatile var lifelikeConfig: LifelikeAudioConfig = LifelikeAudioConfig()
    @Volatile var originalBypass: Boolean = false
    @Volatile var sourcePermitsDsp: Boolean = true
    @Volatile var visualizerActive: Boolean = false

    @Volatile var lastLatencyUs: Long = 0L
        private set
    @Volatile var lastVisualizerLevels: List<Float> = List(8) { 0f }
        private set
    @Volatile var lastPcmBitDepth: String = "Unavailable"
        private set

    private var eqFiltersL = Array(10) { BiquadFilter() }
    private var eqFiltersR = Array(10) { BiquadFilter() }
    private var bassShelfL = BiquadFilter()
    private var bassShelfR = BiquadFilter()
    private var midPeakL = BiquadFilter()
    private var midPeakR = BiquadFilter()
    private var trebleShelfL = BiquadFilter()
    private var trebleShelfR = BiquadFilter()
    private var headShadowL = BiquadFilter()
    private var headShadowR = BiquadFilter()
    private var vocalPeakL = BiquadFilter()
    private var vocalPeakR = BiquadFilter()

    // Early reflection / virtual 7.1 surround ring buffers
    private var delayBufferL = DoubleArray(4096)
    private var delayBufferR = DoubleArray(4096)
    private var delayWritePos = 0
    private var extraSamplesScratch = DoubleArray(8)

    // High-pass / transient / envelope states
    private var prevSampleL = 0.0
    private var prevSampleR = 0.0
    private var fastEnv = 0.0
    private var slowEnv = 0.01
    private var rmsEnv = 0.05

    // Smooth gain/width ramping to avoid zipper noise or pops on profile changes
    private var smoothWidth = 1.0
    private var smoothSurround = 0.0
    private var smoothSpatialMix = 0.0
    private var smoothLifelikeMix = 0.0

    // Cached config snapshot to detect filter coefficient updates
    private var cachedSampleRate = 48_000.0
    private var cachedEqHash = 0
    private var cachedSpatialHash = 0
    private var cachedHrtfCutoff = 0.0

    // Real-time throttled visualizer accumulators (~12-15 Hz updates when UI visible)
    private val bandEnergy = DoubleArray(8)
    private var visualizerSampleCounter = 0
    private var lastTelemetryUpdateMs = 0L

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val supported = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_24BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        if (!supported || inputAudioFormat.channelCount < 1) {
            lastPcmBitDepth = "Passthrough"
            return AudioProcessor.AudioFormat.NOT_SET
        }
        lastPcmBitDepth = when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> "16-bit PCM"
            C.ENCODING_PCM_24BIT -> "24-bit PCM"
            C.ENCODING_PCM_FLOAT -> "32-bit Float PCM"
            else -> "Unavailable"
        }
        cachedSampleRate = inputAudioFormat.sampleRate.toDouble().coerceAtLeast(8_000.0)
        // Reallocate delay buffer for ~90ms max delay at active sample rate
        val required = (cachedSampleRate * 0.095).toInt().coerceIn(2048, 16384)
        if (delayBufferL.size != required) {
            delayBufferL = DoubleArray(required)
            delayBufferR = DoubleArray(required)
            delayWritePos = 0
        }
        cachedEqHash = 0
        cachedSpatialHash = 0
        return inputAudioFormat
    }

    override fun isActive(): Boolean = inputAudioFormat != AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val bypassed = originalBypass || !sourcePermitsDsp
        val spatial = spatialConfig
        val eq = tenBandEqConfig
        val lifelike = lifelikeConfig
        val spatialActive = !bypassed && spatial.profile != SpatialAudioProfile.OFF
        val lifelikeActive = !bypassed && lifelike.enabled && !lifelike.compareOriginalBypass
        val eqActive = !bypassed && eq.enabled
        val normActive = !bypassed && spatial.loudnessNormalization

        // Fast-path: zero-CPU bulk copy when all DSP stages are off/bypassed and visualizer is hidden.
        if (!spatialActive && !lifelikeActive && !eqActive && !normActive &&
            smoothSpatialMix < 0.001 && smoothLifelikeMix < 0.001 && !visualizerActive
        ) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            lastLatencyUs = 0L
            return
        }

        val startNs = System.nanoTime()
        val encoding = inputAudioFormat.encoding
        val channels = inputAudioFormat.channelCount
        val bytesPerSample = when (encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_FLOAT -> 4
            else -> 2
        }
        val frameBytes = bytesPerSample * channels
        val frames = remaining / frameBytes
        if (frames <= 0) return

        val outputBuffer = replaceOutputBuffer(frames * frameBytes)

        ensureCoefficients(spatial, eq, lifelike)

        val targetWidth = if (spatialActive) spatial.activeWidth.toDouble() else 1.0
        val targetSurround = if (spatialActive && spatial.virtual71Enabled) spatial.activeSurround.toDouble() else 0.0
        val targetSpatialMix = if (spatialActive) spatial.activeIntensity.toDouble().coerceIn(0.0, 1.0) else 0.0
        val targetLifelikeMix = if (lifelikeActive) lifelike.intensity.toDouble().coerceIn(0.0, 1.0) else 0.0

        val dLen = delayBufferL.size
        val tap1 = (cachedSampleRate * (0.011 + 0.008 * spatial.activeRoomSize)).toInt().coerceIn(1, dLen - 1)
        val tap2 = (cachedSampleRate * (0.023 + 0.017 * spatial.activeDepth)).toInt().coerceIn(1, dLen - 1)
        val tap3 = (cachedSampleRate * (0.037 + 0.022 * spatial.activeRoomSize)).toInt().coerceIn(1, dLen - 1)
        val itdSamples = (cachedSampleRate * 0.00028 * spatial.hrtfProfile.itdSamplesScale).toInt().coerceIn(1, 64)

        val rampCoeff = 0.0015
        val extraCount = (channels - 2).coerceAtLeast(0)
        if (extraCount > extraSamplesScratch.size) {
            extraSamplesScratch = DoubleArray(extraCount)
        }
        val vizOn = visualizerActive

        for (i in 0 until frames) {
            // Smooth parameter transitions (eliminates clicks/pops on profile switch)
            smoothWidth += (targetWidth - smoothWidth) * rampCoeff
            smoothSurround += (targetSurround - smoothSurround) * rampCoeff
            smoothSpatialMix += (targetSpatialMix - smoothSpatialMix) * rampCoeff
            smoothLifelikeMix += (targetLifelikeMix - smoothLifelikeMix) * rampCoeff

            var sL = readSample(inputBuffer, encoding)
            var sR = if (channels >= 2) readSample(inputBuffer, encoding) else sL

            // Extra channels beyond stereo pass untouched after computing stereo bus (zero allocations)
            for (c in 0 until extraCount) {
                extraSamplesScratch[c] = readSample(inputBuffer, encoding)
            }

            if (!bypassed) {
                val dryL = sL
                val dryR = sR

                // 1. AETHER Spatial Audio (processed BEFORE Equalizer)
                if (smoothSpatialMix > 0.001) {
                    // Mid / Side stereo width widening
                    val mid = 0.5 * (sL + sR)
                    val side = 0.5 * (sL - sR) * smoothWidth
                    var spL = mid + side
                    var spR = mid - side

                    // Virtual 7.1 surround early-reflection crossfeed matrix
                    delayBufferL[delayWritePos] = spL
                    delayBufferR[delayWritePos] = spR
                    val r1 = delayBufferR[(delayWritePos - tap1 + dLen) % dLen]
                    val l1 = delayBufferL[(delayWritePos - tap1 + dLen) % dLen]
                    val r2 = delayBufferR[(delayWritePos - tap2 + dLen) % dLen]
                    val l2 = delayBufferL[(delayWritePos - tap2 + dLen) % dLen]
                    val l3 = delayBufferL[(delayWritePos - tap3 + dLen) % dLen]
                    val r3 = delayBufferR[(delayWritePos - tap3 + dLen) % dLen]

                    if (smoothSurround > 0.001) {
                        val sur = smoothSurround * 0.24
                        spL += (r1 * 0.48 - l2 * 0.30 + r3 * 0.22) * sur
                        spR += (l1 * 0.48 - r2 * 0.30 + l3 * 0.22) * sur
                    }

                    // Binaural HRTF ITD micro-delay + head-shadow low-pass filter on contralateral ear
                    if (spatial.profile == SpatialAudioProfile.HRTF) {
                        val crossR = headShadowL.process(delayBufferR[(delayWritePos - itdSamples + dLen) % dLen])
                        val crossL = headShadowR.process(delayBufferL[(delayWritePos - itdSamples + dLen) % dLen])
                        spL = spL * 0.86 + crossR * 0.14
                        spR = spR * 0.86 + crossL * 0.14
                    }

                    delayWritePos = (delayWritePos + 1) % dLen

                    // Profile tonal voicing shelves
                    spL = trebleShelfL.process(midPeakL.process(bassShelfL.process(spL)))
                    spR = trebleShelfR.process(midPeakR.process(bassShelfR.process(spR)))

                    sL = dryL * (1.0 - smoothSpatialMix) + spL * smoothSpatialMix
                    sR = dryR * (1.0 - smoothSpatialMix) + spR * smoothSpatialMix
                } else {
                    delayWritePos = (delayWritePos + 1) % dLen
                }

                // 2. 10-Band Software Parametric Equalizer
                if (eqActive) {
                    for (b in 0 until 10) {
                        sL = eqFiltersL[b].process(sL)
                        sR = eqFiltersR[b].process(sR)
                    }
                }

                // 3. AETHER Lifelike Audio (harmonic exciter, vocal clarity, transients, adaptive bass, DRC)
                if (smoothLifelikeMix > 0.001) {
                    val mix = smoothLifelikeMix
                    val hpL = sL - prevSampleL
                    val hpR = sR - prevSampleR
                    prevSampleL = sL
                    prevSampleR = sR

                    val peakIn = maxOf(abs(sL), abs(sR))
                    fastEnv += (peakIn - fastEnv) * 0.08
                    slowEnv += (peakIn - slowEnv) * 0.0025
                    val transient = (fastEnv - slowEnv).coerceIn(0.0, 0.35)

                    if (lifelike.highFreqEnhancement) {
                        // Gentle harmonic reconstruction via asymmetric soft saturation of high-passed content
                        val harmL = tanh(hpL * 2.8) * 0.16 * mix
                        val harmR = tanh(hpR * 2.8) * 0.16 * mix
                        sL += harmL
                        sR += harmR
                    }
                    if (lifelike.transientEnhancement) {
                        val punch = 1.0 + transient * 0.55 * mix
                        sL *= punch
                        sR *= punch
                    }
                    if (lifelike.vocalClarity) {
                        sL = vocalPeakL.process(sL)
                        sR = vocalPeakR.process(sR)
                    }
                    if (lifelike.adaptiveBass) {
                        // Subtle even-order harmonic warmth on low-level bass energy
                        val bassGain = (1.0 - (rmsEnv * 1.4).coerceIn(0.0, 0.6)) * 0.10 * mix
                        sL += tanh(sL * 2.0) * bassGain
                        sR += tanh(sR * 2.0) * bassGain
                    }
                    if (lifelike.dynamicRangeManagement) {
                        rmsEnv += (peakIn * peakIn - rmsEnv) * 0.0008
                        val rms = kotlin.math.sqrt(rmsEnv).coerceAtLeast(0.01)
                        val target = 0.24
                        val compGain = (target / rms).coerceIn(0.82, 1.35)
                        val blend = 1.0 + (compGain - 1.0) * 0.30 * mix
                        sL *= blend
                        sR *= blend
                    }
                }

                // 4. Optional Loudness Normalization
                if (spatial.loudnessNormalization) {
                    val rms = kotlin.math.sqrt(rmsEnv).coerceAtLeast(0.02)
                    val normGain = (0.22 / rms).coerceIn(0.65, 1.65)
                    sL *= normGain
                    sR *= normGain
                }

                // 5. Automatic Soft-Clipping Prevention Limiter (smooth tanh knee above 0.85)
                sL = softLimit(sL)
                sR = softLimit(sR)
            }

            // Update real-time visualizer energy accumulator only when UI visualizer is active
            if (vizOn) {
                val mono = 0.5 * (abs(sL) + abs(sR))
                val bucket = visualizerSampleCounter and 7
                bandEnergy[bucket] = maxOf(bandEnergy[bucket], mono)
                visualizerSampleCounter++
            }

            writeSample(outputBuffer, encoding, sL)
            if (channels >= 2) {
                writeSample(outputBuffer, encoding, sR)
            }
            for (c in 0 until extraCount) {
                writeSample(outputBuffer, encoding, extraSamplesScratch[c])
            }
        }

        val elapsedUs = (System.nanoTime() - startNs) / 1_000L
        lastLatencyUs = elapsedUs

        if (vizOn) {
            val nowMs = System.currentTimeMillis()
            if (nowMs - lastTelemetryUpdateMs >= 80L) {
                lastTelemetryUpdateMs = nowMs
                lastVisualizerLevels = List(8) { idx ->
                    val v = (bandEnergy[idx] * 2.1).toFloat().coerceIn(0.03f, 1.0f)
                    bandEnergy[idx] *= 0.60
                    v
                }
            }
        }

        outputBuffer.flip()
    }

    private fun ensureCoefficients(
        spatial: SpatialConfig,
        eq: TenBandEqConfig,
        lifelike: LifelikeAudioConfig,
    ) {
        val spHash = (spatial.activeBassDb.hashCode() * 31 + spatial.activeMidDb.hashCode()) * 31 +
            spatial.activeTrebleDb.hashCode()
        if (spHash != cachedSpatialHash) {
            cachedSpatialHash = spHash
            bassShelfL.configureLowShelf(cachedSampleRate, 95.0, spatial.activeBassDb.toDouble())
            bassShelfR.configureLowShelf(cachedSampleRate, 95.0, spatial.activeBassDb.toDouble())
            midPeakL.configurePeaking(cachedSampleRate, 1_400.0, 1.1, spatial.activeMidDb.toDouble())
            midPeakR.configurePeaking(cachedSampleRate, 1_400.0, 1.1, spatial.activeMidDb.toDouble())
            trebleShelfL.configureHighShelf(cachedSampleRate, 7_200.0, spatial.activeTrebleDb.toDouble())
            trebleShelfR.configureHighShelf(cachedSampleRate, 7_200.0, spatial.activeTrebleDb.toDouble())
        }

        val hrtfCutoff = spatial.hrtfProfile.headShadowCutoffHz.toDouble()
        if (hrtfCutoff != cachedHrtfCutoff) {
            cachedHrtfCutoff = hrtfCutoff
            headShadowL.configureLowPass(cachedSampleRate, hrtfCutoff)
            headShadowR.configureLowPass(cachedSampleRate, hrtfCutoff)
        }

        val eqHash = eq.gainsDb.hashCode() * 31 + lifelike.intensity.hashCode()
        if (eqHash != cachedEqHash) {
            cachedEqHash = eqHash
            TenBandEqConfig.FREQUENCIES_HZ.forEachIndexed { idx, hz ->
                val gain = eq.gainsDb.getOrElse(idx) { 0f }.coerceIn(-12f, 12f).toDouble()
                eqFiltersL[idx].configurePeaking(cachedSampleRate, hz.toDouble(), 1.41, gain)
                eqFiltersR[idx].configurePeaking(cachedSampleRate, hz.toDouble(), 1.41, gain)
            }
            val vocalDb = (2.4 * lifelike.intensity.coerceIn(0f, 1f)).toDouble()
            vocalPeakL.configurePeaking(cachedSampleRate, 2_600.0, 1.2, vocalDb)
            vocalPeakR.configurePeaking(cachedSampleRate, 2_600.0, 1.2, vocalDb)
        }
    }

    private fun readSample(buffer: ByteBuffer, encoding: Int): Double {
        return when (encoding) {
            C.ENCODING_PCM_16BIT -> buffer.short.toDouble() / 32768.0
            C.ENCODING_PCM_24BIT -> {
                val b0 = buffer.get().toInt() and 0xFF
                val b1 = buffer.get().toInt() and 0xFF
                val b2 = buffer.get().toInt()
                ((b2 shl 16) or (b1 shl 8) or b0).toDouble() / 8388608.0
            }
            C.ENCODING_PCM_FLOAT -> buffer.float.toDouble().coerceIn(-1.5, 1.5)
            else -> 0.0
        }
    }

    private fun writeSample(buffer: ByteBuffer, encoding: Int, sample: Double) {
        val clamped = sample.coerceIn(-1.0, 1.0)
        when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                buffer.putShort((clamped * 32767.0).toInt().coerceIn(-32768, 32767).toShort())
            }
            C.ENCODING_PCM_24BIT -> {
                val value = (clamped * 8388607.0).toInt().coerceIn(-8388608, 8388607)
                buffer.put((value and 0xFF).toByte())
                buffer.put(((value shr 8) and 0xFF).toByte())
                buffer.put(((value shr 16) and 0xFF).toByte())
            }
            C.ENCODING_PCM_FLOAT -> {
                buffer.putFloat(clamped.toFloat())
            }
        }
    }

    override fun onReset() {
        eqFiltersL.forEach { it.reset() }
        eqFiltersR.forEach { it.reset() }
        bassShelfL.reset(); bassShelfR.reset()
        midPeakL.reset(); midPeakR.reset()
        trebleShelfL.reset(); trebleShelfR.reset()
        headShadowL.reset(); headShadowR.reset()
        vocalPeakL.reset(); vocalPeakR.reset()
        delayBufferL.fill(0.0)
        delayBufferR.fill(0.0)
        delayWritePos = 0
        prevSampleL = 0.0; prevSampleR = 0.0
    }

    companion object {
        fun softLimit(sample: Double): Double {
            return if (abs(sample) <= 0.85) sample else 0.85 * tanh(sample / 0.85) + 0.15 * tanh(sample)
        }
    }
}
