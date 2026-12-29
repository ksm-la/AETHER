package io.github.aethermusic.app.data.backup

import io.github.aethermusic.app.data.db.LikedTrackEntity
import io.github.aethermusic.app.data.db.PlaylistEntity
import io.github.aethermusic.app.data.db.PlaylistTrackEntity
import io.github.aethermusic.app.data.prefs.PreferencesSnapshot
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BackupTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long? = null,
    val durationText: String? = null,
    val artworkUrl: String? = null,
)

@Serializable
data class BackupPlaylist(
    val id: String,
    val name: String,
    val createdAtMs: Long,
    val tracks: List<BackupTrack>,
)

/**
 * Unified backup schema (v2) storing Liked Songs, custom playlists, and app preferences
 * inside `aether_backup.json`. Backward-compatible with v1 playlist-only exports.
 */
@Serializable
data class AetherPlaylistBackup(
    val schemaVersion: Int = 2,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val likedTracks: List<BackupTrack> = emptyList(),
    val playlists: List<BackupPlaylist> = emptyList(),
    val preferences: PreferencesSnapshot? = null,
)

object PlaylistBackupManager {
    const val DEFAULT_FILENAME = "aether_backup.json"

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun exportToJson(
        playlists: List<PlaylistEntity>,
        tracksByPlaylist: Map<String, List<PlaylistTrackEntity>>,
        likedTracks: List<LikedTrackEntity> = emptyList(),
        preferences: PreferencesSnapshot? = null,
    ): String {
        val backup = AetherPlaylistBackup(
            schemaVersion = 2,
            likedTracks = likedTracks.map { track ->
                BackupTrack(
                    id = track.id,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    durationMs = track.durationMs,
                    durationText = track.durationText,
                    artworkUrl = track.artworkUrl,
                )
            },
            playlists = playlists.map { playlist ->
                BackupPlaylist(
                    id = playlist.id,
                    name = playlist.name,
                    createdAtMs = playlist.createdAtMs,
                    tracks = tracksByPlaylist[playlist.id].orEmpty().map { track ->
                        BackupTrack(
                            id = track.trackId,
                            title = track.title,
                            artist = track.artist,
                            album = track.album,
                            durationMs = track.durationMs,
                            durationText = track.durationText,
                            artworkUrl = track.artworkUrl,
                        )
                    },
                )
            },
            preferences = preferences,
        )
        return json.encodeToString(backup)
    }

    fun importFromJson(rawJson: String): AetherPlaylistBackup {
        return json.decodeFromString<AetherPlaylistBackup>(rawJson)
    }
}
