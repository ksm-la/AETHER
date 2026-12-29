package io.github.aethermusic.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackSpeedTest {

    @Test
    fun allSixteenPresetsPresentAndOrdered() {
        val expected = listOf(
            0.25f, 0.5f, 0.75f, 1.0f,
            1.25f, 1.5f, 1.75f, 2.0f,
            2.25f, 2.5f, 2.75f, 3.0f,
            3.25f, 3.5f, 3.75f, 4.0f,
        )
        assertEquals(16, PlaybackController.SPEED_PRESETS.size)
        assertEquals(expected, PlaybackController.SPEED_PRESETS)
    }

    @Test
    fun snapClampsAndQuantizesToFiveHundredths() {
        assertEquals(0.25f, PlaybackController.snapPlaybackSpeed(0.10f), 0.0001f)
        assertEquals(0.25f, PlaybackController.snapPlaybackSpeed(-3.0f), 0.0001f)
        assertEquals(4.0f, PlaybackController.snapPlaybackSpeed(9.5f), 0.0001f)
        assertEquals(1.35f, PlaybackController.snapPlaybackSpeed(1.34f), 0.0001f)
        assertEquals(1.30f, PlaybackController.snapPlaybackSpeed(1.32f), 0.0001f)
        assertEquals(2.75f, PlaybackController.snapPlaybackSpeed(2.76f), 0.0001f)
        assertEquals(3.05f, PlaybackController.snapPlaybackSpeed(3.05f), 0.0001f)
        PlaybackController.SPEED_PRESETS.forEach { preset ->
            assertEquals(preset, PlaybackController.snapPlaybackSpeed(preset), 0.0001f)
        }
    }

    @Test
    fun formatSpeedProducesCleanLabels() {
        assertEquals("0.25×", PlaybackController.formatSpeed(0.25f))
        assertEquals("0.5×", PlaybackController.formatSpeed(0.5f))
        assertEquals("1×", PlaybackController.formatSpeed(1.0f))
        assertEquals("1.05×", PlaybackController.formatSpeed(1.05f))
        assertEquals("1.25×", PlaybackController.formatSpeed(1.25f))
        assertEquals("2×", PlaybackController.formatSpeed(2.0f))
        assertEquals("3.75×", PlaybackController.formatSpeed(3.75f))
        assertEquals("4×", PlaybackController.formatSpeed(4.0f))
        assertTrue(PlaybackController.MIN_PLAYBACK_SPEED == 0.25f)
        assertTrue(PlaybackController.MAX_PLAYBACK_SPEED == 4.0f)
        assertTrue(PlaybackController.SPEED_STEP == 0.05f)
    }
}
