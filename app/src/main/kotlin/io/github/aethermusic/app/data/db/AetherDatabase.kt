package io.github.aethermusic.app.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "liked_tracks")
data class LikedTrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long? = null,
    val durationText: String? = null,
    val artworkUrl: String? = null,
    val likedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("playlistId")],
)
data class PlaylistTrackEntity(
    val playlistId: String,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long? = null,
    val durationText: String? = null,
    val artworkUrl: String? = null,
    val position: Int = 0,
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val searchedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "cached_tracks")
data class CachedTrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long? = null,
    val durationText: String? = null,
    val artworkUrl: String? = null,
    val cachedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "downloaded_media")
data class DownloadedMediaEntity(
    @PrimaryKey val key: String, // "${trackId}_${mediaType}"
    val trackId: String,
    val title: String,
    val artist: String,
    val durationMs: Long? = null,
    val artworkUrl: String? = null,
    val mediaType: String, // "AUDIO" or "VIDEO"
    val formatLabel: String, // e.g., "M4A", "MP4 • 1080p"
    val fileName: String,
    val relativePath: String, // "aether_offline/" (app-private) or legacy "Music/Aether/"
    val contentUri: String,
    val sizeBytes: Long = 0L,
    val downloadedAtMs: Long = System.currentTimeMillis(),
    val isPrivate: Boolean = true,
    val filePath: String? = null,
    val expiresAtMs: Long? = null,
    val sourceId: String = "youtube_music",
)

@Entity(tableName = "history_entries")
data class HistoryEntryEntity(
    @PrimaryKey val id: String, // "${contentType.lowercase()}_${mediaId}" prevents duplicates
    val mediaId: String,
    val title: String,
    val artist: String,
    val artworkUrl: String? = null,
    val channelId: String? = null,
    val durationMs: Long? = null,
    val positionMs: Long = 0L,
    val isVideo: Boolean = false,
    val contentType: String = CONTENT_TYPE_MUSIC, // "MUSIC", "VIDEO", or "SHORT"
    val sourceId: String = "youtube_music",
    val sourceLabel: String = "YouTube Music",
    val isAccountSynced: Boolean = false,
    val lastPlayedAtMs: Long = System.currentTimeMillis(),
) {
    companion object {
        const val CONTENT_TYPE_MUSIC = "MUSIC"
        const val CONTENT_TYPE_VIDEO = "VIDEO"
        const val CONTENT_TYPE_SHORT = "SHORT"

        fun keyFor(contentType: String, mediaId: String): String =
            "${contentType.lowercase()}_${mediaId.trim()}"
    }
}

@Entity(tableName = "subscribed_channels")
data class SubscribedChannelEntity(
    @PrimaryKey val channelId: String,
    val name: String,
    val handle: String? = null,
    val avatarUrl: String? = null,
    val subscriberCountText: String? = null,
    val isArtist: Boolean = false,
    val notificationMode: String = "PERSONALIZED", // ALL, PERSONALIZED, NONE
    val subscribedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "notifications")
data class NotificationItemEntity(
    @PrimaryKey val id: String, // "${mediaType}_${mediaId}" guarantees zero duplicates
    val mediaId: String,
    val title: String,
    val channelName: String,
    val channelId: String? = null,
    val thumbnailUrl: String? = null,
    val publishedTimeText: String? = null,
    val sourceLabel: String = "New video", // "New video" or "New release"
    val isVideo: Boolean = true,
    val isRead: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Dao
interface LikedTrackDao {
    @Query("SELECT * FROM liked_tracks ORDER BY likedAtMs DESC")
    fun observeAll(): Flow<List<LikedTrackEntity>>

    @Query("SELECT * FROM liked_tracks ORDER BY likedAtMs DESC")
    suspend fun getAll(): List<LikedTrackEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM liked_tracks WHERE id = :id)")
    fun observeIsLiked(id: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: LikedTrackEntity)

    @Query("DELETE FROM liked_tracks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT EXISTS(SELECT 1 FROM liked_tracks WHERE id = :id)")
    suspend fun exists(id: String): Boolean
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY createdAtMs DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists ORDER BY createdAtMs DESC")
    suspend fun getAllPlaylists(): List<PlaylistEntity>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    fun observeTracksForPlaylist(playlistId: String): Flow<List<PlaylistTrackEntity>>

    @Query("SELECT * FROM playlist_tracks ORDER BY playlistId, position ASC")
    fun observeAllPlaylistTracks(): Flow<List<PlaylistTrackEntity>>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getTracksForPlaylist(playlistId: String): List<PlaylistTrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Query("UPDATE playlists SET name = :name WHERE id = :id")
    suspend fun renamePlaylist(id: String, name: String)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrack(track: PlaylistTrackEntity)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrack(playlistId: String, trackId: String)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun nextPosition(playlistId: String): Int
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY searchedAtMs DESC LIMIT 12")
    fun observeRecent(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun delete(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clear()
}

@Dao
interface CachedTrackDao {
    @Query("SELECT * FROM cached_tracks ORDER BY cachedAtMs DESC")
    fun observeAll(): Flow<List<CachedTrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: CachedTrackEntity)

    @Query("DELETE FROM cached_tracks WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface DownloadedMediaDao {
    @Query("SELECT * FROM downloaded_media ORDER BY downloadedAtMs DESC")
    fun observeAll(): Flow<List<DownloadedMediaEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DownloadedMediaEntity)

    @Query("DELETE FROM downloaded_media WHERE `key` = :key")
    suspend fun deleteByKey(key: String)

    @Query("DELETE FROM downloaded_media")
    suspend fun clearAll()
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history_entries WHERE contentType = :contentType ORDER BY lastPlayedAtMs DESC LIMIT 300")
    fun observeByContentType(contentType: String): Flow<List<HistoryEntryEntity>>

    @Query("SELECT * FROM history_entries WHERE contentType = :contentType ORDER BY lastPlayedAtMs DESC LIMIT :limit")
    suspend fun getRecentByContentType(contentType: String, limit: Int = 100): List<HistoryEntryEntity>

    @Query("SELECT * FROM history_entries ORDER BY lastPlayedAtMs DESC LIMIT :limit")
    suspend fun getAllRecent(limit: Int = 150): List<HistoryEntryEntity>

    @Query("SELECT * FROM history_entries WHERE isVideo = :isVideo ORDER BY lastPlayedAtMs DESC LIMIT 300")
    fun observeByType(isVideo: Boolean): Flow<List<HistoryEntryEntity>>

    @Query("SELECT * FROM history_entries WHERE isVideo = :isVideo ORDER BY lastPlayedAtMs DESC LIMIT 100")
    suspend fun getRecent(isVideo: Boolean): List<HistoryEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: HistoryEntryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(entries: List<HistoryEntryEntity>)

    @Query("UPDATE history_entries SET positionMs = :positionMs, durationMs = COALESCE(:durationMs, durationMs), lastPlayedAtMs = :timestampMs WHERE id = :id")
    suspend fun updateProgress(id: String, positionMs: Long, durationMs: Long?, timestampMs: Long)

    @Query("DELETE FROM history_entries WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM history_entries WHERE contentType = :contentType")
    suspend fun clearByContentType(contentType: String)

    @Query("DELETE FROM history_entries WHERE isVideo = :isVideo")
    suspend fun clearByType(isVideo: Boolean)

    @Query("DELETE FROM history_entries")
    suspend fun clearAll()
}

@Dao
interface SubscribedChannelDao {
    @Query("SELECT * FROM subscribed_channels ORDER BY subscribedAtMs DESC")
    fun observeAll(): Flow<List<SubscribedChannelEntity>>

    @Query("SELECT * FROM subscribed_channels ORDER BY subscribedAtMs DESC")
    suspend fun getAll(): List<SubscribedChannelEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM subscribed_channels WHERE channelId = :channelId)")
    fun observeIsSubscribed(channelId: String): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM subscribed_channels WHERE channelId = :channelId)")
    suspend fun isSubscribed(channelId: String): Boolean

    @Query("SELECT notificationMode FROM subscribed_channels WHERE channelId = :channelId")
    fun observeNotificationMode(channelId: String): Flow<String?>

    @Query("SELECT notificationMode FROM subscribed_channels WHERE channelId = :channelId")
    suspend fun getNotificationMode(channelId: String): String?

    @Query("UPDATE subscribed_channels SET notificationMode = :mode WHERE channelId = :channelId")
    suspend fun updateNotificationMode(channelId: String, mode: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SubscribedChannelEntity)

    @Query("DELETE FROM subscribed_channels WHERE channelId = :channelId")
    suspend fun deleteById(channelId: String)
}

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications ORDER BY createdAtMs DESC LIMIT 200")
    fun observeAll(): Flow<List<NotificationItemEntity>>

    @Query("SELECT COUNT(*) FROM notifications WHERE isRead = 0")
    fun observeUnreadCount(): Flow<Int>

    @Query("SELECT EXISTS(SELECT 1 FROM notifications WHERE id = :id)")
    suspend fun exists(id: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: NotificationItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(entities: List<NotificationItemEntity>): List<Long>

    @Query("UPDATE notifications SET isRead = 1 WHERE id = :id")
    suspend fun markRead(id: String)

    @Query("UPDATE notifications SET isRead = 1 WHERE isRead = 0")
    suspend fun markAllRead()

    @Query("DELETE FROM notifications")
    suspend fun clearAll()
}

@Database(
    entities = [
        LikedTrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        SearchHistoryEntity::class,
        CachedTrackEntity::class,
        DownloadedMediaEntity::class,
        HistoryEntryEntity::class,
        SubscribedChannelEntity::class,
        NotificationItemEntity::class,
    ],
    version = 6,
    exportSchema = false,
)
abstract class AetherDatabase : RoomDatabase() {
    abstract fun likedTrackDao(): LikedTrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun cachedTrackDao(): CachedTrackDao
    abstract fun downloadedMediaDao(): DownloadedMediaDao
    abstract fun historyDao(): HistoryDao
    abstract fun subscribedChannelDao(): SubscribedChannelDao
    abstract fun notificationDao(): NotificationDao

    companion object {
        @Volatile
        private var instance: AetherDatabase? = null

        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `downloaded_media` (
                        `key` TEXT NOT NULL,
                        `trackId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `durationMs` INTEGER,
                        `artworkUrl` TEXT,
                        `mediaType` TEXT NOT NULL,
                        `formatLabel` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `relativePath` TEXT NOT NULL,
                        `contentUri` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `downloadedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`key`)
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `subscribed_channels` (
                        `channelId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `handle` TEXT,
                        `avatarUrl` TEXT,
                        `subscriberCountText` TEXT,
                        `isArtist` INTEGER NOT NULL,
                        `subscribedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`channelId`)
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `subscribed_channels` ADD COLUMN `notificationMode` TEXT NOT NULL DEFAULT 'PERSONALIZED'",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `notifications` (
                        `id` TEXT NOT NULL,
                        `mediaId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `channelName` TEXT NOT NULL,
                        `channelId` TEXT,
                        `thumbnailUrl` TEXT,
                        `publishedTimeText` TEXT,
                        `sourceLabel` TEXT NOT NULL,
                        `isVideo` INTEGER NOT NULL,
                        `isRead` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `downloaded_media` ADD COLUMN `isPrivate` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `downloaded_media` ADD COLUMN `filePath` TEXT")
                db.execSQL("ALTER TABLE `downloaded_media` ADD COLUMN `expiresAtMs` INTEGER")
                db.execSQL("ALTER TABLE `downloaded_media` ADD COLUMN `sourceId` TEXT NOT NULL DEFAULT 'youtube_music'")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `history_entries` (
                        `id` TEXT NOT NULL,
                        `mediaId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `artworkUrl` TEXT,
                        `channelId` TEXT,
                        `durationMs` INTEGER,
                        `positionMs` INTEGER NOT NULL,
                        `isVideo` INTEGER NOT NULL,
                        `sourceId` TEXT NOT NULL,
                        `sourceLabel` TEXT NOT NULL,
                        `isAccountSynced` INTEGER NOT NULL,
                        `lastPlayedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `history_entries` ADD COLUMN `contentType` TEXT NOT NULL DEFAULT 'MUSIC'",
                )
                db.execSQL(
                    "UPDATE `history_entries` SET `contentType` = 'VIDEO' WHERE `isVideo` = 1",
                )
            }
        }

        fun getInstance(context: Context): AetherDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AetherDatabase::class.java,
                    "aether_library.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
