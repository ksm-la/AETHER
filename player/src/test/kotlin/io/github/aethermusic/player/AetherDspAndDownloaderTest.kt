package io.github.aethermusic.player

import io.github.aethermusic.player.downloader.PrivateOfflineDownloader
import io.github.aethermusic.player.dsp.AetherDspAudioProcessor
import io.github.aethermusic.player.dsp.BiquadFilter
import io.github.aethermusic.player.dsp.SpatialAudioProfile
import io.github.aethermusic.player.dsp.StreamingQualityMode
import io.github.aethermusic.player.dsp.TenBandEqConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

class AetherDspAndDownloaderTest {

    @Test
    fun spatialProfilesAndTenBandEqCoverAllRequiredOptions() {
        assertEquals(9, SpatialAudioProfile.entries.size)
        assertTrue(SpatialAudioProfile.entries.any { it == SpatialAudioProfile.OFF })
        assertTrue(SpatialAudioProfile.entries.any { it == SpatialAudioProfile.ATMOSPHERE })
        assertTrue(SpatialAudioProfile.entries.any { it == SpatialAudioProfile.RESONANCE })
        assertTrue(SpatialAudioProfile.entries.any { it == SpatialAudioProfile.PRECISION })
        assertTrue(SpatialAudioProfile.entries.any { it == SpatialAudioProfile.IMPACT })
        assertTrue(SpatialAudioProfile.entries.any { it == SpatialAudioProfile.WARMTH })
        assertTrue(SpatialAudioProfile.entries.any { it == SpatialAudioProfile.REFERENCE })
        assertTrue(SpatialAudioProfile.entries.any { it == SpatialAudioProfile.HRTF })
        assertTrue(SpatialAudioProfile.entries.any { it == SpatialAudioProfile.CUSTOM })

        assertEquals(10, TenBandEqConfig.FREQUENCIES_HZ.size)
        assertEquals(10, TenBandEqConfig.LABELS.size)
        TenBandEqConfig.PRESETS.values.forEach { assertEquals(10, it.size) }

        assertEquals(5, StreamingQualityMode.entries.size)
    }

    @Test
    fun biquadPeakingBoostIncreasesTargetFrequencyEnergy() {
        val sr = 48_000.0
        val freq = 1_000.0
        val boost = BiquadFilter().apply { configurePeaking(sr, freq, 1.4, 6.0) }
        val flat = BiquadFilter().apply { configurePeaking(sr, freq, 1.4, 0.0) }

        var boostEnergy = 0.0
        var flatEnergy = 0.0
        for (i in 0 until 2_000) {
            val s = 0.25 * sin(2.0 * Math.PI * freq * i / sr)
            val b = boost.process(s)
            val f = flat.process(s)
            if (i >= 500) {
                boostEnergy += b * b
                flatEnergy += f * f
            }
        }
        assertTrue("Expected +6dB peaking filter to boost 1kHz energy", boostEnergy > flatEnergy * 2.5)
    }

    @Test
    fun softLimiterPreventsClippingAboveCeiling() {
        assertEquals(0.5, AetherDspAudioProcessor.softLimit(0.5), 0.0001)
        val hot = AetherDspAudioProcessor.softLimit(4.0)
        assertTrue(abs(hot) <= 1.0)
        assertTrue(hot > 0.90)
        val negHot = AetherDspAudioProcessor.softLimit(-4.0)
        assertTrue(abs(negHot) <= 1.0)
        assertTrue(negHot < -0.90)
    }

    @Test
    fun parseTotalBytesHandlesContentRangeAndFallback() {
        assertEquals(10240L, PrivateOfflineDownloader.parseTotalBytes("bytes 512-1023/10240", 512L, 512L, 0L))
        assertEquals(2048L, PrivateOfflineDownloader.parseTotalBytes(null, 1024L, 1024L, 0L))
        assertEquals(8000L, PrivateOfflineDownloader.parseTotalBytes(null, -1L, 0L, 8000L))
    }
}
