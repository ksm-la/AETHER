package io.github.aethermusic.app.data.repository

import io.github.aethermusic.app.data.backup.AetherPlaylistBackup
import io.github.aethermusic.app.data.backup.PlaylistBackupManager
import io.github.aethermusic.app.data.db.AetherDatabase
import io.github.aethermusic.app.data.db.CachedTrackEntity
import io.github.aethermusic.app.data.db.DownloadedMediaEntity
import io.github.aethermusic.app.data.db.HistoryEntryEntity
import io.github.aethermusic.app.data.db.LikedTrackEntity
import io.github.aethermusic.app.data.db.NotificationItemEntity
import io.github.aethermusic.app.data.db.PlaylistEntity
import io.github.aethermusic.app.data.db.PlaylistTrackEntity
import io.github.aethermusic.app.data.db.SearchHistoryEntity
import io.github.aethermusic.app.data.db.SubscribedChannelEntity
import io.github.aethermusic.innertube.InnerTubeClient
import io.github.aethermusic.innertube.model.ArtistPage
import io.github.aethermusic.innertube.model.ArtistSongsPage
import io.github.aethermusic.innertube.model.AudioQuality
import io.github.aethermusic.innertube.model.ChannelPage
import io.github.aethermusic.innertube.model.ChannelVideosPage
import io.github.aethermusic.innertube.model.CommentsPage
import io.github.aethermusic.innertube.model.HomeShelf
import io.github.aethermusic.innertube.model.MediaTrack
import io.github.aethermusic.innertube.model.SearchFilter
import io.github.aethermusic.innertube.model.SearchResult
import io.github.aethermusic.innertube.model.VideoWatchResult
import io.github.aethermusic.lyrics.LyricsCoordinator
import io.github.aethermusic.lyrics.model.LyricLine
import io.github.aethermusic.lyrics.model.LyricsDocument
import io.github.aethermusic.lyrics.model.LyricsQuery
import io.github.aethermusic.lyrics.model.LyricsSource
import io.github.aethermusic.player.PlayableTrack
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.util.UUID

data class PlaylistWithTracks(
    val playlist: PlaylistEntity,
    val tracks: List<PlaylistTrackEntity>,
)

class AetherRepository(
    val innerTube: InnerTubeClient,
    private val database: AetherDatabase,
) {
    private val likedDao = database.likedTrackDao()
    private val playlistDao = database.playlistDao()
    private val historyDao = database.searchHistoryDao()
    private val cachedDao = database.cachedTrackDao()
    private val downloadedDao = database.downloadedMediaDao()
    private val playHistoryDao = database.historyDao()
    private val subscribedDao = database.subscribedChannelDao()
    private val notificationDao = database.notificationDao()

    val lyricsCoordinator = LyricsCoordinator(
        remoteSource = { trackId ->
            val next = innerTube.next(trackId)
            val browseId = next.lyricsBrowseId ?: return@LyricsCoordinator null
            val raw = innerTube.browseLyrics(browseId)
            if (raw.timedLines.isNotEmpty()) {
                LyricsDocument(
                    trackId = trackId,
                    source = LyricsSource.REMOTE_CATALOG,
                    attribution = raw.source,
                    lines = raw.timedLines.map {
                        LyricLine(it.text, it.startTimeMs, it.endTimeMs)
                    },
                    plainText = raw.plainText,
                )
            } else if (!raw.plainText.isNullOrBlank()) {
                LyricsDocument(
                    trackId = trackId,
                    source = LyricsSource.REMOTE_CATALOG,
                    attribution = raw.source,
                    plainText = raw.plainText,
                )
            } else {
                null
            }
        },
    )

    val likedTracks: Flow<List<LikedTrackEntity>> = likedDao.observeAll()
    val searchHistory: Flow<List<SearchHistoryEntity>> = historyDao.observeRecent()
    val cachedTracks: Flow<List<CachedTrackEntity>> = cachedDao.observeAll()
    val downloadedMedia: Flow<List<DownloadedMediaEntity>> = downloadedDao.observeAll()
    val musicHistory: Flow<List<HistoryEntryEntity>> =
        playHistoryDao.observeByContentType(HistoryEntryEntity.CONTENT_TYPE_MUSIC)
    val videoHistory: Flow<List<HistoryEntryEntity>> =
        playHistoryDao.observeByContentType(HistoryEntryEntity.CONTENT_TYPE_VIDEO)
    val shortsHistory: Flow<List<HistoryEntryEntity>> =
        playHistoryDao.observeByContentType(HistoryEntryEntity.CONTENT_TYPE_SHORT)
    val subscribedChannels: Flow<List<SubscribedChannelEntity>> = subscribedDao.observeAll()
    val notifications: Flow<List<NotificationItemEntity>> = notificationDao.observeAll()
    val unreadNotificationCount: Flow<Int> = notificationDao.observeUnreadCount()

    val playlistsWithTracks: Flow<List<PlaylistWithTracks>> = combine(
        playlistDao.observePlaylists(),
        playlistDao.observeAllPlaylistTracks(),
    ) { playlists, allTracks ->
        val grouped = allTracks.groupBy { it.playlistId }
        playlists.map { p -> PlaylistWithTracks(p, grouped[p.id].orEmpty()) }
    }

    suspend fun getHomeShelves(): List<HomeShelf> = innerTube.browseHome()

    suspend fun getVideoHomeShelves(): List<HomeShelf> = innerTube.browseVideoHome()

    suspend fun getShortsFeed(
        personalizationEnabled: Boolean = true,
        historyPaused: Boolean = false,
        preferredLanguages: Set<String> = emptySet(),
        dismissedShortIds: Set<String> = emptySet(),
        showLessCreators: Set<String> = emptySet(),
        showLessTopics: Set<String> = emptySet(),
    ): io.github.aethermusic.app.shorts.ShortsFeedResult {
        val shortsHist = if (!historyPaused && personalizationEnabled) {
            playHistoryDao.getRecentByContentType(HistoryEntryEntity.CONTENT_TYPE_SHORT, 50)
        } else emptyList()
        val videoHist = if (!historyPaused && personalizationEnabled) {
            playHistoryDao.getRecentByContentType(HistoryEntryEntity.CONTENT_TYPE_VIDEO, 40)
        } else emptyList()
        val subs = if (personalizationEnabled) subscribedDao.getAll() else emptyList()
        val liked = if (personalizationEnabled) likedDao.getAll() else emptyList()

        val profile = io.github.aethermusic.app.shorts.ShortsRecommendationEngine.buildProfile(
            personalizationEnabled = personalizationEnabled,
            historyPaused = historyPaused,
            shortsHistory = shortsHist,
            videoHistory = videoHist,
            subscriptions = subs,
            likedTracks = liked,
            preferredLanguageCodes = preferredLanguages,
            dismissedShortIds = dismissedShortIds,
            showLessCreators = showLessCreators,
            showLessTopics = showLessTopics,
        )
        val queries = io.github.aethermusic.app.shorts.ShortsRecommendationEngine.buildDiscoveryQueries(
            profile = profile,
            maxQueries = if (profile.isPersonalized) 4 else 1,
        )

        val candidates = mutableListOf<MediaTrack>()
        var nextToken: String? = null
        var primaryQuery = queries.firstOrNull() ?: "#shorts"
        // Pull genuine Shorts (`gridShelfViewModel` / `shortsLockupViewModel` / `reelItemRenderer`) for each query
        for ((idx, q) in queries.withIndex()) {
            val res = runCatching { innerTube.searchShortsWithContinuation(q) }.getOrNull()
            if (res != null && res.first.isNotEmpty()) {
                candidates.addAll(res.first.take(16))
                if (nextToken == null && !res.second.isNullOrBlank()) {
                    nextToken = res.second
                    primaryQuery = q
                } else if (idx == 0) {
                    primaryQuery = q
                }
            }
        }
        // Pull fresh Shorts directly from up to 2 favourite subscribed creators when personalized
        if (profile.isPersonalized && subs.isNotEmpty()) {
            val eligibleSubs = subs.filterNot {
                it.isArtist ||
                    it.channelId.lowercase() in profile.showLessCreators ||
                    it.name.trim().lowercase() in profile.showLessCreators
            }.take(2)
            for (sub in eligibleSubs) {
                val page = runCatching { innerTube.getChannel(sub.channelId) }.getOrNull()
                val chShorts = page?.videos.orEmpty().filter { it.isShort }
                candidates.addAll(chShorts.take(6))
            }
        }
        if (candidates.isEmpty()) {
            val fallback = runCatching { innerTube.searchShortsWithContinuation("#shorts") }.getOrNull()
            if (fallback != null) {
                candidates.addAll(fallback.first)
                nextToken = fallback.second
                primaryQuery = "#shorts"
            }
        }
        // Never substitute regular non-Short videos if Shorts fetching fails or returns empty.
        val ranked = io.github.aethermusic.app.shorts.ShortsRecommendationEngine
            .rankCandidates(candidates.filter { it.isShort }, profile)
            .take(40)

        val summary = when {
            !personalizationEnabled -> "General"
            profile.isPersonalized && historyPaused -> "For You (History Paused)"
            profile.isPersonalized -> "For You"
            else -> "General"
        }
        return io.github.aethermusic.app.shorts.ShortsFeedResult(
            items = ranked,
            isPersonalized = profile.isPersonalized,
            summaryLabel = summary,
            continuationToken = nextToken,
            activeQuery = primaryQuery,
        )
    }

    suspend fun loadMoreShorts(
        activeQuery: String,
        continuationToken: String,
        existingIds: Set<String>,
        dismissedShortIds: Set<String> = emptySet(),
        showLessCreators: Set<String> = emptySet(),
        showLessTopics: Set<String> = emptySet(),
    ): Pair<List<MediaTrack>, String?> {
        val (raw, nextToken) = innerTube.searchShortsWithContinuation(activeQuery, continuationToken)
        val filtered = raw
            .filter { it.isShort }
            .filterNot { it.id in existingIds || it.id in dismissedShortIds }
            .filterNot { track ->
                val artistKey = track.artist.trim().lowercase()
                val chKey = track.channelId?.trim()?.lowercase()
                artistKey in showLessCreators || (chKey != null && chKey in showLessCreators)
            }
            .distinctBy { it.id }
        val profile = io.github.aethermusic.app.shorts.ShortsSignalProfile(
            dismissedShortIds = dismissedShortIds,
            showLessCreators = showLessCreators,
            showLessTopics = showLessTopics,
            isPersonalized = false,
        )
        return io.github.aethermusic.app.shorts.ShortsRecommendationEngine.rankCandidates(filtered, profile) to nextToken
    }

    suspend fun getSubscriptionFeed(): List<HomeShelf> = innerTube.getSubscriptionFeed()

    suspend fun recordHistoryPlay(
        track: PlayableTrack,
        contentType: String,
        positionMs: Long = 0L,
    ) {
        val normalizedType = when (contentType.uppercase()) {
            HistoryEntryEntity.CONTENT_TYPE_SHORT -> HistoryEntryEntity.CONTENT_TYPE_SHORT
            HistoryEntryEntity.CONTENT_TYPE_VIDEO -> HistoryEntryEntity.CONTENT_TYPE_VIDEO
            else -> HistoryEntryEntity.CONTENT_TYPE_MUSIC
        }
        val isVideoFlag = normalizedType != HistoryEntryEntity.CONTENT_TYPE_MUSIC
        val key = HistoryEntryEntity.keyFor(normalizedType, track.id)
        val sourceLabel = if (isVideoFlag) "YouTube" else "YouTube Music"
        playHistoryDao.upsert(
            HistoryEntryEntity(
                id = key,
                mediaId = track.id,
                title = track.title,
                artist = track.artist,
                artworkUrl = track.artworkUrl,
                channelId = track.channelId,
                durationMs = track.durationMs,
                positionMs = positionMs.coerceAtLeast(0L),
                isVideo = isVideoFlag,
                contentType = normalizedType,
                sourceId = if (isVideoFlag) "youtube" else "youtube_music",
                sourceLabel = sourceLabel,
                isAccountSynced = false,
                lastPlayedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun updateHistoryProgress(
        mediaId: String,
        contentType: String,
        positionMs: Long,
        durationMs: Long?,
    ) {
        val key = HistoryEntryEntity.keyFor(contentType, mediaId)
        playHistoryDao.updateProgress(key, positionMs.coerceAtLeast(0L), durationMs, System.currentTimeMillis())
    }

    suspend fun syncAccountHistory(isMusic: Boolean): Int {
        if (!innerTube.isSignedIn) {
            throw IllegalStateException("Please sign in via Settings to sync account history.")
        }
        val items = innerTube.getAccountHistory(isMusic)
        val now = System.currentTimeMillis()
        val entities = items.mapIndexed { idx, track ->
            val contentType = when {
                isMusic -> HistoryEntryEntity.CONTENT_TYPE_MUSIC
                track.isShort || io.github.aethermusic.app.shorts.ShortsRecommendationEngine.isLikelyShort(track) ->
                    HistoryEntryEntity.CONTENT_TYPE_SHORT
                else -> HistoryEntryEntity.CONTENT_TYPE_VIDEO
            }
            val isVid = contentType != HistoryEntryEntity.CONTENT_TYPE_MUSIC
            HistoryEntryEntity(
                id = HistoryEntryEntity.keyFor(contentType, track.id),
                mediaId = track.id,
                title = track.title,
                artist = track.artist,
                artworkUrl = track.artworkUrl,
                channelId = track.channelId ?: track.artistId,
                durationMs = track.durationMs,
                positionMs = 0L,
                isVideo = isVid,
                contentType = contentType,
                sourceId = if (isVid) "youtube" else "youtube_music",
                sourceLabel = if (isVid) "YouTube" else "YouTube Music",
                isAccountSynced = true,
                lastPlayedAtMs = now - idx * 1000L,
            )
        }
        playHistoryDao.insertAllIgnore(entities)
        return entities.size
    }

    data class HistorySyncSummary(
        val musicSynced: Int,
        val videoAndShortsSynced: Int,
        val errorMessage: String? = null,
    )

    suspend fun syncAllAccountHistory(): HistorySyncSummary {
        if (!innerTube.isSignedIn) {
            return HistorySyncSummary(0, 0, errorMessage = "Sign in via Settings to sync YouTube & YouTube Music account history.")
        }
        val musicRes = runCatching { syncAccountHistory(isMusic = true) }
        val videoRes = runCatching { syncAccountHistory(isMusic = false) }
        val errors = buildList {
            musicRes.exceptionOrNull()?.message?.let { add("Music: $it") }
            videoRes.exceptionOrNull()?.message?.let { add("Video: $it") }
        }
        return HistorySyncSummary(
            musicSynced = musicRes.getOrDefault(0),
            videoAndShortsSynced = videoRes.getOrDefault(0),
            errorMessage = errors.takeIf { it.isNotEmpty() }?.joinToString(" • "),
        )
    }

    suspend fun deleteHistoryEntry(id: String) = playHistoryDao.deleteById(id)

    suspend fun clearHistory(contentType: String? = null) {
        if (contentType == null) playHistoryDao.clearAll()
        else playHistoryDao.clearByContentType(contentType)
    }

    suspend fun clearAllDownloadedMedia() = downloadedDao.clearAll()

    suspend fun getRecommendedMusic(seedTrackId: String): List<MediaTrack> {
        return innerTube.next(seedTrackId).tracks.filterNot { it.id == seedTrackId }
    }

    suspend fun getRecommendedVideos(seedVideoId: String): List<MediaTrack> {
        return innerTube.getVideoWatchData(seedVideoId).relatedVideos.filterNot { it.id == seedVideoId }
    }

    suspend fun search(query: String, filter: SearchFilter): SearchResult {
        val result = innerTube.search(query, filter)
        if (query.isNotBlank()) {
            historyDao.insert(SearchHistoryEntity(query = query.trim()))
        }
        return result
    }

    suspend fun searchVideos(query: String): List<MediaTrack> {
        val results = innerTube.searchVideos(query)
        if (query.isNotBlank()) {
            historyDao.insert(SearchHistoryEntity(query = query.trim()))
        }
        return results
    }

    suspend fun findArtistIdByName(name: String): String? {
        val clean = name.substringBefore(",").substringBefore("&").substringBefore(" feat").trim()
        if (clean.isBlank()) return null
        val res = runCatching { innerTube.search(clean, SearchFilter.ARTISTS) }.getOrNull() ?: return null
        return res.items.firstOrNull { !it.browseId.isNullOrBlank() }?.browseId
            ?: res.items.firstOrNull { it.id.startsWith("UC") }?.id
    }

    suspend fun getChannel(channelId: String, params: String? = null): ChannelPage =
        innerTube.getChannel(channelId, params)

    suspend fun getChannelContinuation(
        continuation: String,
        channelId: String,
        channelName: String,
        avatarUrl: String?,
    ): ChannelVideosPage = innerTube.getChannelContinuation(continuation, channelId, channelName, avatarUrl)

    suspend fun getArtist(artistId: String): ArtistPage = innerTube.getArtist(artistId)

    suspend fun getArtistAllSongs(
        browseId: String,
        params: String? = null,
        fallbackArtistId: String? = null,
        fallbackArtistName: String = "Artist",
    ): ArtistSongsPage = innerTube.getArtistAllSongs(browseId, params, fallbackArtistId, fallbackArtistName)

    suspend fun getArtistSongsContinuation(
        continuation: String,
        fallbackArtistId: String? = null,
        fallbackArtistName: String = "Artist",
    ): ArtistSongsPage = innerTube.getArtistSongsContinuation(continuation, fallbackArtistId, fallbackArtistName)

    fun observeIsSubscribed(channelId: String): Flow<Boolean> = subscribedDao.observeIsSubscribed(channelId)

    fun observeChannelNotificationMode(channelId: String): Flow<String?> =
        subscribedDao.observeNotificationMode(channelId)

    suspend fun setChannelNotificationMode(channelId: String, mode: String) {
        subscribedDao.updateNotificationMode(channelId, mode)
    }

    suspend fun getAllSubscribedChannels(): List<SubscribedChannelEntity> = subscribedDao.getAll()

    suspend fun insertNotificationsIgnore(items: List<NotificationItemEntity>): List<NotificationItemEntity> {
        if (items.isEmpty()) return emptyList()
        val rowIds = notificationDao.insertAllIgnore(items)
        return items.filterIndexed { index, _ -> rowIds.getOrNull(index) != null && rowIds[index] != -1L }
    }

    suspend fun markNotificationRead(id: String) = notificationDao.markRead(id)

    suspend fun markAllNotificationsRead() = notificationDao.markAllRead()

    suspend fun clearNotifications() = notificationDao.clearAll()

    suspend fun toggleSubscription(
        channelId: String,
        name: String,
        handle: String? = null,
        avatarUrl: String? = null,
        subscriberCountText: String? = null,
        isArtist: Boolean = false,
    ): Boolean {
        val currentlySubscribed = subscribedDao.isSubscribed(channelId)
        return if (currentlySubscribed) {
            subscribedDao.deleteById(channelId)
            runCatching { innerTube.unsubscribeChannel(channelId) }
            false
        } else {
            subscribedDao.insert(
                SubscribedChannelEntity(
                    channelId = channelId,
                    name = name,
                    handle = handle,
                    avatarUrl = avatarUrl,
                    subscriberCountText = subscriberCountText,
                    isArtist = isArtist,
                ),
            )
            runCatching { innerTube.subscribeChannel(channelId) }
            true
        }
    }

    suspend fun unsubscribe(channelId: String) {
        subscribedDao.deleteById(channelId)
        runCatching { innerTube.unsubscribeChannel(channelId) }
    }

    suspend fun syncSubscriptionsFromAccount(): Int {
        if (!innerTube.isSignedIn) return 0
        val existingModes = subscribedDao.getAll().associate { it.channelId to it.notificationMode }
        val remote = innerTube.getSubscribedChannels()
        remote.forEach { ch ->
            subscribedDao.insert(
                SubscribedChannelEntity(
                    channelId = ch.id,
                    name = ch.title,
                    avatarUrl = ch.channelAvatarUrl ?: ch.artworkUrl,
                    subscriberCountText = ch.artist.ifBlank { null },
                    isArtist = false,
                    notificationMode = existingModes[ch.id] ?: "PERSONALIZED",
                ),
            )
        }
        return remote.size
    }

    suspend fun getVideoWatchData(videoId: String): VideoWatchResult = innerTube.getVideoWatchData(videoId)

    suspend fun getVideoComments(continuation: String): CommentsPage = innerTube.getVideoComments(continuation)

    suspend fun getLyrics(track: PlayableTrack): LyricsDocument {
        return lyricsCoordinator.getLyrics(
            LyricsQuery(
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationMs = track.durationMs,
            ),
        )
    }

    suspend fun toggleLike(track: PlayableTrack) {
        if (likedDao.exists(track.id)) {
            likedDao.deleteById(track.id)
        } else {
            likedDao.insert(
                LikedTrackEntity(
                    id = track.id,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    durationMs = track.durationMs,
                    artworkUrl = track.artworkUrl,
                ),
            )
        }
    }

    suspend fun removeLiked(trackId: String) = likedDao.deleteById(trackId)

    suspend fun createPlaylist(name: String): PlaylistEntity {
        val entity = PlaylistEntity(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
        )
        playlistDao.upsertPlaylist(entity)
        return entity
    }

    suspend fun renamePlaylist(id: String, name: String) {
        playlistDao.renamePlaylist(id, name.trim())
    }

    suspend fun deletePlaylist(id: String) = playlistDao.deletePlaylist(id)

    suspend fun addTrackToPlaylist(playlistId: String, track: PlayableTrack) {
        val pos = playlistDao.nextPosition(playlistId)
        playlistDao.insertTrack(
            PlaylistTrackEntity(
                playlistId = playlistId,
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationMs = track.durationMs,
                artworkUrl = track.artworkUrl,
                position = pos,
            ),
        )
    }

    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        playlistDao.removeTrack(playlistId, trackId)
    }

    suspend fun removeSearchHistory(query: String) = historyDao.delete(query)

    suspend fun clearSearchHistory() = historyDao.clear()

    suspend fun saveCachedTrackMetadata(track: PlayableTrack) {
        cachedDao.insert(
            CachedTrackEntity(
                id = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationMs = track.durationMs,
                artworkUrl = track.artworkUrl,
            ),
        )
    }

    suspend fun removeCachedTrackMetadata(trackId: String) {
        cachedDao.deleteById(trackId)
    }

    suspend fun saveDownloadedMedia(entity: DownloadedMediaEntity) {
        downloadedDao.insert(entity)
    }

    suspend fun removeDownloadedMedia(key: String) {
        downloadedDao.deleteByKey(key)
    }

    suspend fun exportFullBackupJson(preferencesSnapshot: io.github.aethermusic.app.data.prefs.PreferencesSnapshot?): String {
        val playlists = playlistDao.getAllPlaylists()
        val liked = likedDao.getAll()
        val trackMap = playlists.associate { it.id to playlistDao.getTracksForPlaylist(it.id) }
        return PlaylistBackupManager.exportToJson(
            playlists = playlists,
            tracksByPlaylist = trackMap,
            likedTracks = liked,
            preferences = preferencesSnapshot,
        )
    }

    suspend fun importFullBackupJson(rawJson: String): AetherPlaylistBackup {
        val backup: AetherPlaylistBackup = PlaylistBackupManager.importFromJson(rawJson)
        backup.likedTracks.forEach { track ->
            likedDao.insert(
                LikedTrackEntity(
                    id = track.id,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    durationMs = track.durationMs,
                    durationText = track.durationText,
                    artworkUrl = track.artworkUrl,
                ),
            )
        }
        backup.playlists.forEach { playlist ->
            val targetId = playlist.id.ifBlank { UUID.randomUUID().toString() }
            playlistDao.upsertPlaylist(
                PlaylistEntity(
                    id = targetId,
                    name = playlist.name,
                    createdAtMs = playlist.createdAtMs,
                ),
            )
            playlist.tracks.forEachIndexed { index, track ->
                playlistDao.insertTrack(
                    PlaylistTrackEntity(
                        playlistId = targetId,
                        trackId = track.id,
                        title = track.title,
                        artist = track.artist,
                        album = track.album,
                        durationMs = track.durationMs,
                        durationText = track.durationText,
                        artworkUrl = track.artworkUrl,
                        position = index,
                    ),
                )
            }
        }
        return backup
    }

    suspend fun resolveStream(
        trackId: String,
        quality: AudioQuality,
        excludeClientNames: Set<String> = emptySet(),
    ) = innerTube.player(trackId, quality, excludeClientNames)
}

fun MediaTrack.toPlayableTrack(): PlayableTrack = PlayableTrack(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    artworkUrl = artworkUrl,
    isVideo = isVideo,
    channelId = channelId ?: artistId,
)

fun LikedTrackEntity.toPlayableTrack(): PlayableTrack = PlayableTrack(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    artworkUrl = artworkUrl,
)

fun PlaylistTrackEntity.toPlayableTrack(): PlayableTrack = PlayableTrack(
    id = trackId,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    artworkUrl = artworkUrl,
)

fun CachedTrackEntity.toPlayableTrack(): PlayableTrack = PlayableTrack(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    artworkUrl = artworkUrl,
)

fun DownloadedMediaEntity.toPlayableTrack(): PlayableTrack {
    val resolvedUri = if (isPrivate && !filePath.isNullOrBlank()) {
        val f = java.io.File(filePath)
        if (f.exists()) android.net.Uri.fromFile(f).toString() else contentUri
    } else {
        contentUri
    }
    return PlayableTrack(
        id = trackId,
        title = title,
        artist = artist,
        durationMs = durationMs,
        artworkUrl = artworkUrl,
        isVideo = mediaType == "VIDEO",
        localUri = resolvedUri,
        sourceId = "youtube_music",
        sourceLabel = if (mediaType == "VIDEO") "YouTube" else "YouTube Music",
        isDspPermitted = true,
    )
}
