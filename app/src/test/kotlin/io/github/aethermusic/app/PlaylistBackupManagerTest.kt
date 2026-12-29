package io.github.aethermusic.app

import io.github.aethermusic.app.data.backup.PlaylistBackupManager
import io.github.aethermusic.app.data.db.LikedTrackEntity
import io.github.aethermusic.app.data.db.PlaylistEntity
import io.github.aethermusic.app.data.db.PlaylistTrackEntity
import io.github.aethermusic.app.data.prefs.PreferencesSnapshot
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistBackupManagerTest {

    @Test
    fun `v2 full backup exports and imports liked songs, playlists, and preferences`() {
        val liked = listOf(
            LikedTrackEntity(
                id = "lk_1",
                title = "Icebound",
                artist = "Vesper",
                album = "Glass",
                durationMs = 198_000L,
            ),
        )
        val playlists = listOf(
            PlaylistEntity(id = "pl_1", name = "Late Glass", createdAtMs = 1700000000000L),
        )
        val tracks = mapOf(
            "pl_1" to listOf(
                PlaylistTrackEntity(
                    playlistId = "pl_1",
                    trackId = "trk_99",
                    title = "Aurora Drift",
                    artist = "Solace",
                    durationMs = 215_000L,
                    position = 0,
                ),
            ),
        )
        val prefs = PreferencesSnapshot(
            crossfadeDurationSec = 6,
            skipNonMusicEnabled = true,
            audioQuality = "HIGH",
            eqEnabled = true,
            eqPreset = "BASS_BOOST",
            eqBandLevelsMb = listOf(900, 600, 0, -100, 200),
            bassBoostStrength = 700,
        )

        val json = PlaylistBackupManager.exportToJson(
            playlists = playlists,
            tracksByPlaylist = tracks,
            likedTracks = liked,
            preferences = prefs,
        )
        val restored = PlaylistBackupManager.importFromJson(json)

        assertEquals(2, restored.schemaVersion)
        assertEquals(1, restored.likedTracks.size)
        assertEquals("Icebound", restored.likedTracks[0].title)
        assertEquals(1, restored.playlists.size)
        assertEquals("Late Glass", restored.playlists[0].name)
        assertEquals("Aurora Drift", restored.playlists[0].tracks[0].title)
        assertNotNull(restored.preferences)
        assertEquals(6, restored.preferences?.crossfadeDurationSec)
        assertTrue(restored.preferences?.skipNonMusicEnabled == true)
        assertEquals("BASS_BOOST", restored.preferences?.eqPreset)
        assertEquals(700, restored.preferences?.bassBoostStrength)
        assertEquals(listOf(900, 600, 0, -100, 200), restored.preferences?.eqBandLevelsMb)
    }

    @Test
    fun `imports legacy v1 playlist-only backup seamlessly`() {
        val v1Json = """
            {
              "schemaVersion": 1,
              "exportedAtMs": 1700000000000,
              "playlists": [
                {
                  "id": "old_1",
                  "name": "Archive",
                  "createdAtMs": 1700000000000,
                  "tracks": [
                    { "id": "t1", "title": "Quiet Sky", "artist": "Milo" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val restored = PlaylistBackupManager.importFromJson(v1Json)
        assertEquals(1, restored.schemaVersion)
        assertTrue(restored.likedTracks.isEmpty())
        assertNull(restored.preferences)
        assertEquals(1, restored.playlists.size)
        assertEquals("Archive", restored.playlists[0].name)
        assertEquals("Quiet Sky", restored.playlists[0].tracks[0].title)
    }

    @Test(expected = SerializationException::class)
    fun `throws on invalid json backup`() {
        PlaylistBackupManager.importFromJson("{invalid")
    }
}
