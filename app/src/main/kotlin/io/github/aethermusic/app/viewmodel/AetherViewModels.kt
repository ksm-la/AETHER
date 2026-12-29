package io.github.aethermusic.app.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.aethermusic.app.data.db.CachedTrackEntity
import io.github.aethermusic.app.data.db.DownloadedMediaEntity
import io.github.aethermusic.app.data.db.LikedTrackEntity
import io.github.aethermusic.app.data.db.SubscribedChannelEntity
import io.github.aethermusic.app.data.prefs.UserPreferences
import io.github.aethermusic.app.data.repository.AetherRepository
import io.github.aethermusic.app.data.repository.PlaylistWithTracks
import io.github.aethermusic.innertube.model.ArtistPage
import io.github.aethermusic.innertube.model.AudioQuality
import io.github.aethermusic.innertube.model.ChannelPage
import io.github.aethermusic.innertube.model.ChannelTab
import io.github.aethermusic.innertube.model.CommentItem
import io.github.aethermusic.innertube.model.HomeShelf
import io.github.aethermusic.innertube.model.MediaTrack
import io.github.aethermusic.innertube.model.SearchFilter
import io.github.aethermusic.innertube.model.VideoQuality
import io.github.aethermusic.innertube.parser.PlayerParser
import io.github.aethermusic.lyrics.model.LyricsDocument
import io.github.aethermusic.player.PlayableTrack
import io.github.aethermusic.player.PlaybackController
import io.github.aethermusic.player.PlaybackMediaMode
import io.github.aethermusic.player.PlaybackUiState
import io.github.aethermusic.player.SleepTimerOption
import io.github.aethermusic.player.VideoResolutionOption
import io.github.aethermusic.player.downloader.AetherMediaDownloader
import io.github.aethermusic.player.downloader.DownloadMediaType
import io.github.aethermusic.player.downloader.DownloadSpec
import io.github.aethermusic.player.downloader.DownloadTaskState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val shelves: List<HomeShelf> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
)

class HomeViewModel(
    private val repository: AetherRepository,
) : ViewModel() {
    private val _musicState = MutableStateFlow(HomeUiState())
    val musicState: StateFlow<HomeUiState> = _musicState.asStateFlow()

    private val _videoState = MutableStateFlow(HomeUiState(isLoading = false))
    val videoState: StateFlow<HomeUiState> = _videoState.asStateFlow()

    private var videoLoaded = false

    init {
        refreshMusic()
    }

    fun ensureVideoLoaded() {
        if (!videoLoaded && !_videoState.value.isLoading) {
            refreshVideo()
        }
    }

    fun refreshMusic(seedTrackId: String? = null) {
        viewModelScope.launch {
            _musicState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                val baseShelves = repository.getHomeShelves().toMutableList()
                val seed = seedTrackId
                    ?: repository.likedTracks.firstOrNull()?.firstOrNull()?.id
                    ?: baseShelves.firstOrNull()?.items?.firstOrNull { it.isPlayable }?.id
                if (!seed.isNullOrBlank()) {
                    val recs = runCatching { repository.getRecommendedMusic(seed) }.getOrDefault(emptyList())
                    if (recs.isNotEmpty()) {
                        baseShelves.add(
                            0,
                            HomeShelf(
                                id = "recommended_for_you_music",
                                title = "Recommended for you",
                                items = recs.take(16),
                            ),
                        )
                    }
                }
                baseShelves.toList()
            }
                .onSuccess { shelves ->
                    _musicState.update { it.copy(shelves = shelves, isLoading = false) }
                }
                .onFailure { error ->
                    _musicState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "Unable to load music shelves.",
                        )
                    }
                }
        }
    }

    fun refreshVideo(seedVideoId: String? = null) {
        viewModelScope.launch {
            _videoState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                val shelves = mutableListOf<HomeShelf>()
                // Include personalized Subscriptions feed when signed in
                val subFeed = runCatching { repository.getSubscriptionFeed() }.getOrDefault(emptyList())
                val subVideos = subFeed.flatMap { it.items }.distinctBy { it.id }.take(12)
                if (subVideos.isNotEmpty()) {
                    shelves += HomeShelf(
                        id = "video_subscriptions_feed",
                        title = "From Your Subscriptions",
                        items = subVideos,
                    )
                }
                val baseShelves = repository.getVideoHomeShelves()
                shelves += baseShelves

                val seed = seedVideoId
                    ?: baseShelves.firstOrNull()?.items?.firstOrNull()?.id
                if (!seed.isNullOrBlank()) {
                    val recs = runCatching { repository.getRecommendedVideos(seed) }.getOrDefault(emptyList())
                    if (recs.isNotEmpty() && shelves.none { it.id == "video_recommended_seeded" }) {
                        shelves.add(
                            index = if (subVideos.isNotEmpty()) 1 else 0,
                            element = HomeShelf(
                                id = "video_recommended_seeded",
                                title = "Recommended Videos For You",
                                items = recs.take(12),
                            ),
                        )
                    }
                }
                shelves.toList()
            }
                .onSuccess { shelves ->
                    videoLoaded = true
                    _videoState.update { it.copy(shelves = shelves, isLoading = false) }
                }
                .onFailure { error ->
                    _videoState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "Unable to load video feed.",
                        )
                    }
                }
        }
    }
}

data class SearchUiState(
    val query: String = "",
    val filter: SearchFilter = SearchFilter.SONGS,
    val results: List<MediaTrack> = emptyList(),
    val history: List<String> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

class SearchViewModel(
    private val repository: AetherRepository,
) : ViewModel() {
    private val _musicState = MutableStateFlow(SearchUiState())
    val musicState: StateFlow<SearchUiState> = _musicState.asStateFlow()

    private val _videoState = MutableStateFlow(SearchUiState())
    val videoState: StateFlow<SearchUiState> = _videoState.asStateFlow()

    private var musicDebounceJob: Job? = null
    private var videoDebounceJob: Job? = null

    init {
        viewModelScope.launch {
            repository.searchHistory.collect { entries ->
                val list = entries.map { it.query }
                _musicState.update { it.copy(history = list) }
                _videoState.update { it.copy(history = list) }
            }
        }
    }

    fun onMusicQueryChange(newQuery: String) {
        _musicState.update { it.copy(query = newQuery, errorMessage = null) }
        musicDebounceJob?.cancel()
        val trimmed = newQuery.trim()
        if (trimmed.isEmpty()) {
            _musicState.update { it.copy(results = emptyList(), isLoading = false, errorMessage = null) }
            return
        }
        musicDebounceJob = viewModelScope.launch {
            delay(400L)
            executeMusicSearch(trimmed, _musicState.value.filter)
        }
    }

    fun submitMusicSearch(overrideQuery: String? = null) {
        val q = (overrideQuery ?: _musicState.value.query).trim()
        if (overrideQuery != null) {
            _musicState.update { it.copy(query = overrideQuery) }
        }
        musicDebounceJob?.cancel()
        if (q.isEmpty()) return
        musicDebounceJob = viewModelScope.launch {
            executeMusicSearch(q, _musicState.value.filter)
        }
    }

    fun selectMusicFilter(filter: SearchFilter) {
        if (_musicState.value.filter == filter) return
        _musicState.update { it.copy(filter = filter) }
        val q = _musicState.value.query.trim()
        if (q.isNotEmpty()) {
            musicDebounceJob?.cancel()
            musicDebounceJob = viewModelScope.launch {
                executeMusicSearch(q, filter)
            }
        }
    }

    fun clearMusicQuery() {
        musicDebounceJob?.cancel()
        _musicState.update { it.copy(query = "", results = emptyList(), isLoading = false, errorMessage = null) }
    }

    fun onVideoQueryChange(newQuery: String) {
        _videoState.update { it.copy(query = newQuery, errorMessage = null) }
        videoDebounceJob?.cancel()
        val trimmed = newQuery.trim()
        if (trimmed.isEmpty()) {
            _videoState.update { it.copy(results = emptyList(), isLoading = false, errorMessage = null) }
            return
        }
        videoDebounceJob = viewModelScope.launch {
            delay(400L)
            executeVideoSearch(trimmed)
        }
    }

    fun submitVideoSearch(overrideQuery: String? = null) {
        val q = (overrideQuery ?: _videoState.value.query).trim()
        if (overrideQuery != null) {
            _videoState.update { it.copy(query = overrideQuery) }
        }
        videoDebounceJob?.cancel()
        if (q.isEmpty()) return
        videoDebounceJob = viewModelScope.launch {
            executeVideoSearch(q)
        }
    }

    fun clearVideoQuery() {
        videoDebounceJob?.cancel()
        _videoState.update { it.copy(query = "", results = emptyList(), isLoading = false, errorMessage = null) }
    }

    fun deleteHistoryItem(query: String) {
        viewModelScope.launch { repository.removeSearchHistory(query) }
    }

    fun clearHistory() {
        viewModelScope.launch { repository.clearSearchHistory() }
    }

    private suspend fun executeMusicSearch(query: String, filter: SearchFilter) {
        _musicState.update { it.copy(isLoading = true, errorMessage = null) }
        runCatching { repository.search(query, filter) }
            .onSuccess { res ->
                _musicState.update { it.copy(results = res.items, isLoading = false) }
            }
            .onFailure { error ->
                _musicState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = error.message ?: "Search request failed.",
                    )
                }
            }
    }

    private suspend fun executeVideoSearch(query: String) {
        _videoState.update { it.copy(isLoading = true, errorMessage = null) }
        runCatching { repository.searchVideos(query) }
            .onSuccess { items ->
                _videoState.update { it.copy(results = items, isLoading = false) }
            }
            .onFailure { error ->
                _videoState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = error.message ?: "Video search failed.",
                    )
                }
            }
    }
}

data class ChannelUiState(
    val channelId: String? = null,
    val page: ChannelPage? = null,
    val activeTabTitle: String? = null,
    val videos: List<MediaTrack> = emptyList(),
    val playlists: List<MediaTrack> = emptyList(),
    val continuation: String? = null,
    val isSubscribed: Boolean = false,
    val notificationMode: io.github.aethermusic.app.notifications.NotificationPreference =
        io.github.aethermusic.app.notifications.NotificationPreference.PERSONALIZED,
    val isLoading: Boolean = false,
    val isLoadingTab: Boolean = false,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
)

class ChannelViewModel(
    private val repository: AetherRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ChannelUiState())
    val state: StateFlow<ChannelUiState> = _state.asStateFlow()

    private var subscriptionJob: Job? = null
    private var notifModeJob: Job? = null

    fun openChannel(channelId: String) {
        subscriptionJob?.cancel()
        notifModeJob?.cancel()
        _state.value = ChannelUiState(channelId = channelId, isLoading = true)
        subscriptionJob = viewModelScope.launch {
            repository.observeIsSubscribed(channelId).collect { sub ->
                _state.update { if (it.channelId == channelId) it.copy(isSubscribed = sub) else it }
            }
        }
        notifModeJob = viewModelScope.launch {
            repository.observeChannelNotificationMode(channelId).collect { raw ->
                val mode = io.github.aethermusic.app.notifications.NotificationPreference.fromStored(raw)
                _state.update { if (it.channelId == channelId) it.copy(notificationMode = mode) else it }
            }
        }
        viewModelScope.launch {
            runCatching { repository.getChannel(channelId) }
                .onSuccess { page ->
                    val defaultTab = page.tabs.firstOrNull { it.selected }?.title
                        ?: page.tabs.firstOrNull()?.title
                    _state.update {
                        it.copy(
                            channelId = channelId,
                            page = page,
                            activeTabTitle = defaultTab,
                            videos = page.videos,
                            playlists = page.playlists,
                            continuation = page.continuation,
                            isSubscribed = it.isSubscribed || page.isSubscribed,
                            isLoading = false,
                            errorMessage = null,
                        )
                    }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            channelId = channelId,
                            isLoading = false,
                            errorMessage = error.message ?: "Unable to load channel.",
                        )
                    }
                }
        }
    }

    fun selectTab(tab: ChannelTab) {
        val currentId = _state.value.channelId ?: return
        if (_state.value.activeTabTitle.equals(tab.title, ignoreCase = true) && !_state.value.isLoadingTab) return
        _state.update { it.copy(activeTabTitle = tab.title, isLoadingTab = true) }
        viewModelScope.launch {
            runCatching { repository.getChannel(tab.browseId ?: currentId, tab.params) }
                .onSuccess { page ->
                    _state.update {
                        if (it.channelId == currentId) {
                            it.copy(
                                page = it.page?.copy(tabs = page.tabs.ifEmpty { it.page.tabs }) ?: page,
                                videos = page.videos,
                                playlists = page.playlists,
                                continuation = page.continuation,
                                isLoadingTab = false,
                            )
                        } else {
                            it
                        }
                    }
                }
                .onFailure {
                    _state.update { it.copy(isLoadingTab = false) }
                }
        }
    }

    fun loadMore() {
        val st = _state.value
        val token = st.continuation ?: return
        val id = st.channelId ?: return
        val page = st.page ?: return
        if (st.isLoadingMore) return
        _state.update { it.copy(isLoadingMore = true) }
        viewModelScope.launch {
            runCatching {
                repository.getChannelContinuation(token, id, page.name, page.avatarUrl)
            }.onSuccess { more ->
                _state.update { cur ->
                    if (cur.channelId != id) return@update cur
                    val mergedVideos = (cur.videos + more.videos).distinctBy { it.id }
                    val mergedPlaylists = (cur.playlists + more.playlists).distinctBy { it.id }
                    cur.copy(
                        videos = mergedVideos,
                        playlists = mergedPlaylists,
                        continuation = more.continuation,
                        isLoadingMore = false,
                    )
                }
            }.onFailure {
                _state.update { it.copy(isLoadingMore = false) }
            }
        }
    }

    fun toggleSubscribe() {
        val page = _state.value.page ?: return
        viewModelScope.launch {
            val subscribed = repository.toggleSubscription(
                channelId = page.channelId,
                name = page.name,
                handle = page.handle,
                avatarUrl = page.avatarUrl,
                subscriberCountText = page.subscriberCountText,
                isArtist = false,
            )
            _state.update { it.copy(isSubscribed = subscribed) }
        }
    }

    fun setNotificationMode(mode: io.github.aethermusic.app.notifications.NotificationPreference) {
        val id = _state.value.channelId ?: return
        _state.update { it.copy(notificationMode = mode) }
        viewModelScope.launch {
            repository.setChannelNotificationMode(id, mode.storedValue)
        }
    }

    fun close() {
        subscriptionJob?.cancel()
        notifModeJob?.cancel()
        _state.value = ChannelUiState()
    }
}

data class ArtistUiState(
    val artistId: String? = null,
    val page: ArtistPage? = null,
    val allSongs: List<MediaTrack> = emptyList(),
    val songsContinuation: String? = null,
    val allSongsLoadedOnce: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingAllSongs: Boolean = false,
    val isSubscribed: Boolean = false,
    val notificationMode: io.github.aethermusic.app.notifications.NotificationPreference =
        io.github.aethermusic.app.notifications.NotificationPreference.PERSONALIZED,
    val errorMessage: String? = null,
)

class ArtistViewModel(
    private val repository: AetherRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ArtistUiState())
    val state: StateFlow<ArtistUiState> = _state.asStateFlow()

    private var subscriptionJob: Job? = null
    private var notifModeJob: Job? = null

    fun openArtist(artistId: String) {
        subscriptionJob?.cancel()
        notifModeJob?.cancel()
        _state.value = ArtistUiState(artistId = artistId, isLoading = true)
        subscriptionJob = viewModelScope.launch {
            repository.observeIsSubscribed(artistId).collect { sub ->
                _state.update { if (it.artistId == artistId) it.copy(isSubscribed = sub) else it }
            }
        }
        notifModeJob = viewModelScope.launch {
            repository.observeChannelNotificationMode(artistId).collect { raw ->
                val mode = io.github.aethermusic.app.notifications.NotificationPreference.fromStored(raw)
                _state.update { if (it.artistId == artistId) it.copy(notificationMode = mode) else it }
            }
        }
        viewModelScope.launch {
            runCatching { repository.getArtist(artistId) }
                .onSuccess { page ->
                    _state.update {
                        it.copy(
                            artistId = artistId,
                            page = page,
                            allSongs = page.topSongs,
                            isSubscribed = it.isSubscribed || page.isSubscribed,
                            isLoading = false,
                            errorMessage = null,
                        )
                    }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            artistId = artistId,
                            isLoading = false,
                            errorMessage = error.message ?: "Unable to load artist.",
                        )
                    }
                }
        }
    }

    fun openArtistByName(name: String, onNotFound: () -> Unit = {}) {
        _state.value = ArtistUiState(artistId = "lookup:$name", isLoading = true)
        viewModelScope.launch {
            val foundId = repository.findArtistIdByName(name)
            if (!foundId.isNullOrBlank()) {
                openArtist(foundId)
            } else {
                _state.value = ArtistUiState()
                onNotFound()
            }
        }
    }

    fun ensureAllSongsLoaded() {
        val st = _state.value
        val page = st.page ?: return
        if (st.allSongsLoadedOnce || st.isLoadingAllSongs) return
        val browseId = page.allSongsBrowseId
        if (browseId.isNullOrBlank()) {
            _state.update { it.copy(allSongsLoadedOnce = true, allSongs = page.topSongs) }
            return
        }
        _state.update { it.copy(isLoadingAllSongs = true) }
        viewModelScope.launch {
            runCatching {
                repository.getArtistAllSongs(
                    browseId = browseId,
                    params = page.allSongsParams,
                    fallbackArtistId = page.artistId,
                    fallbackArtistName = page.name,
                )
            }.onSuccess { result ->
                _state.update { cur ->
                    if (cur.artistId != page.artistId) return@update cur
                    val combined = (result.tracks.ifEmpty { cur.allSongs } + page.topSongs).distinctBy { it.id }
                    cur.copy(
                        allSongs = combined,
                        songsContinuation = result.continuation,
                        allSongsLoadedOnce = true,
                        isLoadingAllSongs = false,
                    )
                }
            }.onFailure {
                _state.update { it.copy(allSongsLoadedOnce = true, isLoadingAllSongs = false) }
            }
        }
    }

    fun loadMoreSongs() {
        val st = _state.value
        val token = st.songsContinuation ?: return
        val page = st.page ?: return
        if (st.isLoadingAllSongs) return
        _state.update { it.copy(isLoadingAllSongs = true) }
        viewModelScope.launch {
            runCatching {
                repository.getArtistSongsContinuation(
                    continuation = token,
                    fallbackArtistId = page.artistId,
                    fallbackArtistName = page.name,
                )
            }.onSuccess { more ->
                _state.update { cur ->
                    if (cur.artistId != page.artistId) return@update cur
                    cur.copy(
                        allSongs = (cur.allSongs + more.tracks).distinctBy { it.id },
                        songsContinuation = more.continuation,
                        isLoadingAllSongs = false,
                    )
                }
            }.onFailure {
                _state.update { it.copy(isLoadingAllSongs = false) }
            }
        }
    }

    fun toggleSubscribe() {
        val page = _state.value.page ?: return
        viewModelScope.launch {
            val subscribed = repository.toggleSubscription(
                channelId = page.artistId,
                name = page.name,
                avatarUrl = page.avatarUrl ?: page.bannerUrl,
                subscriberCountText = page.subscriberCountText,
                isArtist = true,
            )
            _state.update { it.copy(isSubscribed = subscribed) }
        }
    }

    fun setNotificationMode(mode: io.github.aethermusic.app.notifications.NotificationPreference) {
        val id = _state.value.artistId ?: return
        _state.update { it.copy(notificationMode = mode) }
        viewModelScope.launch {
            repository.setChannelNotificationMode(id, mode.storedValue)
        }
    }

    fun close() {
        subscriptionJob?.cancel()
        notifModeJob?.cancel()
        _state.value = ArtistUiState()
    }
}

data class LibraryUiState(
    val likedTracks: List<LikedTrackEntity> = emptyList(),
    val playlists: List<PlaylistWithTracks> = emptyList(),
    val subscribedChannels: List<SubscribedChannelEntity> = emptyList(),
    val subscriptionFeedVideos: List<MediaTrack> = emptyList(),
    val isLoadingSubscriptions: Boolean = false,
    val subscriptionsError: String? = null,
    val cachedTracks: List<CachedTrackEntity> = emptyList(),
    val downloadedMedia: List<DownloadedMediaEntity> = emptyList(),
    val activeDownloads: Map<String, DownloadTaskState> = emptyMap(),
    val cacheSizeBytes: Long = 0L,
    val statusMessage: String? = null,
)

class LibraryViewModel(
    private val repository: AetherRepository,
    private val preferences: UserPreferences,
    private val playbackController: PlaybackController,
) : ViewModel() {
    private val _status = MutableStateFlow<String?>(null)
    private val _subFeed = MutableStateFlow<List<MediaTrack>>(emptyList())
    private val _subLoading = MutableStateFlow(false)
    private val _subError = MutableStateFlow<String?>(null)

    val state: StateFlow<LibraryUiState> = combine(
        repository.likedTracks,
        repository.playlistsWithTracks,
        repository.cachedTracks,
        combine(
            repository.downloadedMedia,
            repository.subscribedChannels,
            AetherMediaDownloader.tasks,
            _status,
        ) { downloads, subs, tasks, status -> arrayOf(downloads, subs, tasks, status) },
        combine(_subFeed, _subLoading, _subError) { feed, loading, err -> Triple(feed, loading, err) },
    ) { liked, playlists, cached, extra, subTriple ->
        @Suppress("UNCHECKED_CAST")
        val downloads = extra[0] as List<DownloadedMediaEntity>
        @Suppress("UNCHECKED_CAST")
        val subs = extra[1] as List<SubscribedChannelEntity>
        @Suppress("UNCHECKED_CAST")
        val tasks = extra[2] as Map<String, DownloadTaskState>
        val status = extra[3] as String?
        val (feed, subLoading, subError) = subTriple
        playbackController.markCachedIds(cached.map { it.id }.toSet())
        LibraryUiState(
            likedTracks = liked,
            playlists = playlists,
            subscribedChannels = subs,
            subscriptionFeedVideos = feed,
            isLoadingSubscriptions = subLoading,
            subscriptionsError = subError,
            cachedTracks = cached,
            downloadedMedia = downloads,
            activeDownloads = tasks,
            cacheSizeBytes = playbackController.totalCacheSizeBytes(),
            statusMessage = status,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), LibraryUiState())

    fun unsubscribe(channelId: String) {
        viewModelScope.launch {
            repository.unsubscribe(channelId)
            _status.value = "Unsubscribed"
        }
    }

    fun syncSubscriptions(showToast: Boolean = true) {
        if (_subLoading.value) return
        viewModelScope.launch {
            _subLoading.value = true
            _subError.value = null

            val channelsAttempt = runCatching { repository.syncSubscriptionsFromAccount() }
            val feedAttempt = runCatching {
                repository.getSubscriptionFeed()
                    .flatMap { it.items }
                    .distinctBy { it.id }
                    .take(30)
            }

            feedAttempt.onSuccess { videos ->
                _subFeed.value = videos
            }

            val err = when {
                channelsAttempt.isFailure && feedAttempt.isFailure ->
                    channelsAttempt.exceptionOrNull()?.message
                        ?: feedAttempt.exceptionOrNull()?.message
                        ?: "Unable to load subscriptions."
                channelsAttempt.isFailure -> channelsAttempt.exceptionOrNull()?.message
                feedAttempt.isFailure && _subFeed.value.isEmpty() -> feedAttempt.exceptionOrNull()?.message
                else -> null
            }

            _subLoading.value = false
            _subError.value = err

            if (showToast) {
                if (channelsAttempt.isSuccess) {
                    val count = channelsAttempt.getOrDefault(0)
                    val vidCount = feedAttempt.getOrDefault(emptyList()).size
                    _status.value = when {
                        count > 0 && vidCount > 0 -> "Synced $count channels & $vidCount latest videos"
                        count > 0 -> "Synced $count subscribed channels"
                        vidCount > 0 -> "Loaded $vidCount subscription videos"
                        else -> "No subscriptions found for this account"
                    }
                } else if (err != null) {
                    _status.value = "Subscriptions sync failed: $err"
                }
            }
        }
    }

    fun showMessage(msg: String) {
        _status.value = msg
    }

    fun clearStatus() {
        _status.value = null
    }

    fun toggleLike(track: PlayableTrack) {
        viewModelScope.launch { repository.toggleLike(track) }
    }

    fun removeLiked(trackId: String) {
        viewModelScope.launch { repository.removeLiked(trackId) }
    }

    fun createPlaylist(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createPlaylist(name)
            _status.value = "Created playlist \"$name\""
        }
    }

    fun renamePlaylist(id: String, name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { repository.renamePlaylist(id, name) }
    }

    fun deletePlaylist(id: String) {
        viewModelScope.launch { repository.deletePlaylist(id) }
    }

    fun addTrackToPlaylist(playlistId: String, playlistName: String, track: PlayableTrack) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlistId, track)
            _status.value = "Added to \"$playlistName\""
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch { repository.removeTrackFromPlaylist(playlistId, trackId) }
    }

    fun downloadOffline(track: PlayableTrack) {
        playbackController.downloadOffline(track) { success ->
            viewModelScope.launch {
                if (success) {
                    repository.saveCachedTrackMetadata(track)
                    _status.value = "Saved \"${track.title}\" for offline listening"
                } else {
                    _status.value = "Offline save failed for \"${track.title}\""
                }
            }
        }
    }

    fun downloadToMediaStore(
        context: Context,
        track: PlayableTrack,
        mediaType: DownloadMediaType,
        videoQuality: VideoQuality = VideoQuality.P1080,
    ) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            _status.value = "Starting ${mediaType.label} download..."
            runCatching {
                val excluded = mutableSetOf<String>()
                var lastError: Throwable? = null
                var completedDownload: io.github.aethermusic.player.downloader.CompletedMediaDownload? = null

                for (attempt in 0 until 5) {
                    val streamResult = runCatching {
                        repository.resolveStream(track.id, AudioQuality.HIGH, excluded)
                    }.getOrElse { err ->
                        lastError = err
                        break
                    }
                    val clientUsed = streamResult.clientName

                    // Skip HLS-only responses when saving direct MP4/M4A files.
                    val directAudioCandidates = streamResult.availableFormats.filterNot {
                        it.mimeType.equals("application/x-mpegURL", ignoreCase = true) || it.url.contains(".m3u8")
                    }
                    val preferredLangId = playbackController.state.value.selectedAudioLanguageId
                        ?.takeIf { playbackController.state.value.currentTrack?.id == track.id }
                    val audioFmt = PlayerParser.selectDownloadAudioFormat(
                        formats = directAudioCandidates,
                        preferredAudioTrackId = preferredLangId,
                    )
                    if (audioFmt == null) {
                        lastError = IllegalStateException("No direct audio format from ${clientUsed.ifBlank { "client" }}")
                        if (clientUsed.isNotBlank()) excluded.add(clientUsed) else break
                        continue
                    }

                    val specsToTry = when (mediaType) {
                        DownloadMediaType.AUDIO -> listOf(
                            DownloadSpec(
                                trackId = track.id,
                                title = track.title,
                                artist = track.artist,
                                mediaType = DownloadMediaType.AUDIO,
                                audioUrl = audioFmt.url,
                                audioMimeType = audioFmt.mimeType,
                                headers = streamResult.requestHeaders,
                                expectedAudioBytes = audioFmt.contentLength,
                            ),
                        )

                        DownloadMediaType.VIDEO -> buildList {
                            val adaptiveAvc = PlayerParser.selectVideoFormat(
                                formats = streamResult.videoFormats.filter { it.isAvcMp4 },
                                quality = videoQuality,
                                preferAvcMp4 = true,
                            )
                            val muxed = PlayerParser.selectVideoFormat(
                                formats = streamResult.muxedFormats,
                                quality = videoQuality,
                                preferAvcMp4 = true,
                            )
                            // Try adaptive AVC + AAC first (up to selected quality / 1080p), then muxed MP4 fallback.
                            if (adaptiveAvc != null && audioFmt.mimeType.equals("audio/mp4", ignoreCase = true)) {
                                add(
                                    DownloadSpec(
                                        trackId = track.id,
                                        title = track.title,
                                        artist = track.artist,
                                        mediaType = DownloadMediaType.VIDEO,
                                        audioUrl = audioFmt.url,
                                        audioMimeType = audioFmt.mimeType,
                                        videoUrl = adaptiveAvc.url,
                                        videoMimeType = adaptiveAvc.mimeType,
                                        isMuxedVideo = false,
                                        headers = streamResult.requestHeaders,
                                        qualityLabel = adaptiveAvc.resolutionLabel,
                                        expectedAudioBytes = audioFmt.contentLength,
                                        expectedVideoBytes = adaptiveAvc.contentLength,
                                    ),
                                )
                            }
                            if (muxed != null) {
                                add(
                                    DownloadSpec(
                                        trackId = track.id,
                                        title = track.title,
                                        artist = track.artist,
                                        mediaType = DownloadMediaType.VIDEO,
                                        audioUrl = audioFmt.url,
                                        audioMimeType = audioFmt.mimeType,
                                        videoUrl = muxed.url,
                                        videoMimeType = muxed.mimeType,
                                        isMuxedVideo = true,
                                        headers = streamResult.requestHeaders,
                                        qualityLabel = muxed.resolutionLabel,
                                        expectedVideoBytes = muxed.contentLength,
                                    ),
                                )
                            }
                        }
                    }

                    if (specsToTry.isEmpty()) {
                        lastError = IllegalStateException("No compatible MP4 video stream from ${clientUsed.ifBlank { "client" }}")
                        if (clientUsed.isNotBlank()) excluded.add(clientUsed) else break
                        continue
                    }

                    for (spec in specsToTry) {
                        val dlResult = runCatching { AetherMediaDownloader.download(appContext, spec) }
                        if (dlResult.isSuccess) {
                            completedDownload = dlResult.getOrNull()
                            break
                        } else {
                            lastError = dlResult.exceptionOrNull()
                        }
                    }

                    if (completedDownload != null) break
                    if (clientUsed.isNotBlank()) excluded.add(clientUsed) else break
                }

                val completed = completedDownload
                    ?: throw (lastError ?: IllegalStateException("Download failed across all stream clients"))

                repository.saveDownloadedMedia(
                    DownloadedMediaEntity(
                        key = "${completed.trackId}_${completed.mediaType.name}",
                        trackId = completed.trackId,
                        title = track.title,
                        artist = track.artist,
                        durationMs = track.durationMs,
                        artworkUrl = track.artworkUrl,
                        mediaType = completed.mediaType.name,
                        formatLabel = completed.formatLabel,
                        fileName = completed.fileName,
                        relativePath = completed.relativePath,
                        contentUri = completed.contentUri,
                        sizeBytes = completed.sizeBytes,
                    ),
                )
                completed
            }.onSuccess { completed ->
                _status.value = "Saved to ${completed.relativePath}${completed.fileName}"
            }.onFailure { error ->
                _status.value = "Download failed: ${error.message ?: "Unknown error"}"
            }
        }
    }

    fun deleteDownloadedMedia(context: Context, entity: DownloadedMediaEntity) {
        viewModelScope.launch {
            AetherMediaDownloader.deleteDownloaded(context.applicationContext, entity.contentUri)
            repository.removeDownloadedMedia(entity.key)
            _status.value = "Deleted \"${entity.fileName}\""
        }
    }

    fun removeOffline(trackId: String) {
        playbackController.removeOffline(trackId)
        viewModelScope.launch {
            repository.removeCachedTrackMetadata(trackId)
            _status.value = "Removed offline copy"
        }
    }

    suspend fun buildBackupJson(): String {
        val snap = preferences.currentSnapshot()
        return repository.exportFullBackupJson(snap)
    }

    fun restoreBackupJson(rawJson: String) {
        viewModelScope.launch {
            runCatching { repository.importFullBackupJson(rawJson) }
                .onSuccess { backup ->
                    backup.preferences?.let { snap ->
                        preferences.restoreSnapshot(snap)
                        playbackController.setCrossfadeDurationSec(snap.crossfadeDurationSec)
                        playbackController.setSkipNonMusicEnabled(snap.skipNonMusicEnabled)
                        val preset = io.github.aethermusic.player.EqPreset.entries
                            .firstOrNull { it.name == snap.eqPreset }
                            ?: io.github.aethermusic.player.EqPreset.FLAT
                        playbackController.applyAudioEffectsConfig(
                            enabled = snap.eqEnabled,
                            preset = preset,
                            bandLevelsMb = snap.eqBandLevelsMb,
                            bassBoostStrength = snap.bassBoostStrength,
                        )
                    }
                    val pCount = backup.playlists.size
                    val lCount = backup.likedTracks.size
                    _status.value = "Restored $lCount liked, $pCount ${if (pCount == 1) "playlist" else "playlists"}"
                }
                .onFailure { error ->
                    _status.value = "Backup import failed: ${error.message}"
                }
        }
    }
}

data class NowPlayingLyricsState(
    val trackId: String? = null,
    val document: LyricsDocument? = null,
    val isLoading: Boolean = false,
)

data class WatchDetailsState(
    val videoId: String? = null,
    val channelName: String? = null,
    val channelId: String? = null,
    val channelAvatarUrl: String? = null,
    val subscriberCountText: String? = null,
    val viewCountText: String? = null,
    val relatedVideos: List<MediaTrack> = emptyList(),
    val recommendedTracks: List<MediaTrack> = emptyList(),
    val comments: List<CommentItem> = emptyList(),
    val isLoadingWatch: Boolean = false,
    val isLoadingComments: Boolean = false,
    val isLoadingRecommendations: Boolean = false,
    val watchError: String? = null,
    val commentsLoaded: Boolean = false,
    private val commentsContinuation: String? = null,
) {
    val canLoadComments: Boolean
        get() = !commentsContinuation.isNullOrBlank() && !commentsLoaded && !isLoadingComments

    val continuationToken: String?
        get() = commentsContinuation
}

class PlayerViewModel(
    private val repository: AetherRepository,
    private val preferences: UserPreferences,
    private val playbackController: PlaybackController,
) : ViewModel() {
    val playbackState: StateFlow<PlaybackUiState> = playbackController.state
    val mediaController = playbackController.mediaController

    private val _lyricsState = MutableStateFlow(NowPlayingLyricsState())
    val lyricsState: StateFlow<NowPlayingLyricsState> = _lyricsState.asStateFlow()

    private val _watchState = MutableStateFlow(WatchDetailsState())
    val watchState: StateFlow<WatchDetailsState> = _watchState.asStateFlow()

    private var lastLoadedTrackId: String? = null

    init {
        viewModelScope.launch {
            playbackController.state.collect { state ->
                val track = state.currentTrack
                if (track != null && track.id != lastLoadedTrackId) {
                    lastLoadedTrackId = track.id
                    if (!track.isLocal) {
                        loadLyricsFor(track)
                        loadWatchDetailsFor(track)
                        loadRecommendationsFor(track)
                    } else {
                        _lyricsState.value = NowPlayingLyricsState(trackId = track.id)
                        _watchState.value = WatchDetailsState(videoId = track.id)
                    }
                }
            }
        }
    }

    private fun loadLyricsFor(track: PlayableTrack) {
        viewModelScope.launch {
            _lyricsState.value = NowPlayingLyricsState(trackId = track.id, isLoading = true)
            val doc = runCatching { repository.getLyrics(track) }.getOrNull()
            if (lastLoadedTrackId == track.id) {
                _lyricsState.value = NowPlayingLyricsState(
                    trackId = track.id,
                    document = doc,
                    isLoading = false,
                )
            }
        }
    }

    private fun loadWatchDetailsFor(track: PlayableTrack) {
        viewModelScope.launch {
            _watchState.update {
                WatchDetailsState(
                    videoId = track.id,
                    channelId = track.channelId,
                    channelName = track.artist,
                    recommendedTracks = if (it.videoId == track.id) it.recommendedTracks else emptyList(),
                    isLoadingWatch = true,
                    isLoadingRecommendations = if (it.videoId == track.id) it.isLoadingRecommendations else true,
                    watchError = null,
                )
            }
            val watchAttempt = runCatching { repository.getVideoWatchData(track.id) }
            val data = watchAttempt.getOrNull()
            var relatedList = data?.relatedVideos.orEmpty().filterNot { it.id == track.id }

            // Fallback to supported search/radio sources if the primary watch-next payload returned zero related videos
            if (relatedList.isEmpty()) {
                val query = listOfNotNull(
                    track.title.takeIf { it.isNotBlank() },
                    track.artist.takeIf { it.isNotBlank() && it != "Creator" },
                ).joinToString(" ").trim()
                if (query.isNotBlank()) {
                    relatedList = runCatching {
                        repository.searchVideos(query)
                            .filterNot { it.id == track.id }
                            .distinctBy { it.id }
                            .take(20)
                    }.getOrDefault(emptyList())
                }
                if (relatedList.isEmpty()) {
                    relatedList = runCatching {
                        repository.getRecommendedMusic(track.id)
                            .filterNot { it.id == track.id }
                            .distinctBy { it.id }
                            .take(15)
                    }.getOrDefault(emptyList())
                }
            }

            val errorMsg = if (watchAttempt.isFailure && relatedList.isEmpty()) {
                watchAttempt.exceptionOrNull()?.message ?: "Unable to load related videos."
            } else {
                null
            }

            if (lastLoadedTrackId == track.id) {
                _watchState.update { cur ->
                    cur.copy(
                        videoId = track.id,
                        channelName = data?.channelName ?: track.artist,
                        channelId = data?.channelId ?: track.channelId,
                        channelAvatarUrl = data?.channelAvatarUrl,
                        subscriberCountText = data?.subscriberCountText,
                        viewCountText = data?.viewCountText,
                        relatedVideos = relatedList,
                        isLoadingWatch = false,
                        watchError = errorMsg,
                        commentsContinuation = data?.commentsContinuation,
                    )
                }
            }
        }
    }

    fun retryWatchDetails() {
        val current = playbackController.state.value.currentTrack ?: return
        if (!current.isLocal) {
            loadWatchDetailsFor(current)
        }
    }

    private fun loadRecommendationsFor(track: PlayableTrack) {
        viewModelScope.launch {
            _watchState.update { if (it.videoId == track.id) it.copy(isLoadingRecommendations = true) else it }
            val recs = runCatching { repository.getRecommendedMusic(track.id) }.getOrDefault(emptyList())
            if (lastLoadedTrackId == track.id) {
                _watchState.update {
                    it.copy(
                        recommendedTracks = recs,
                        isLoadingRecommendations = false,
                    )
                }
            }
        }
    }

    fun toggleWatchChannelSubscribe() {
        val ws = _watchState.value
        val channelId = ws.channelId ?: return
        viewModelScope.launch {
            repository.toggleSubscription(
                channelId = channelId,
                name = ws.channelName ?: "Channel",
                avatarUrl = ws.channelAvatarUrl,
                subscriberCountText = ws.subscriberCountText,
                isArtist = false,
            )
        }
    }

    fun ensureCommentsLoaded() {
        val current = _watchState.value
        val token = current.continuationToken ?: return
        if (current.commentsLoaded || current.isLoadingComments) return
        val targetId = current.videoId
        viewModelScope.launch {
            _watchState.update { it.copy(isLoadingComments = true) }
            val page = runCatching { repository.getVideoComments(token) }.getOrNull()
            if (_watchState.value.videoId == targetId) {
                _watchState.update {
                    it.copy(
                        comments = page?.comments.orEmpty(),
                        isLoadingComments = false,
                        commentsLoaded = true,
                    )
                }
            }
        }
    }

    fun playQueue(
        tracks: List<PlayableTrack>,
        startIndex: Int = 0,
        startMode: PlaybackMediaMode = PlaybackMediaMode.AUDIO,
    ) {
        playbackController.playQueue(tracks, startIndex, startMode)
    }

    fun playSingle(
        track: PlayableTrack,
        startMode: PlaybackMediaMode = if (track.isVideo) PlaybackMediaMode.VIDEO else PlaybackMediaMode.AUDIO,
    ) = playbackController.playSingle(track, startMode)

    fun switchMediaMode(mode: PlaybackMediaMode) = playbackController.switchMediaMode(mode)

    fun setVideoQuality(quality: VideoResolutionOption) = playbackController.setVideoQuality(quality)

    fun setAudioLanguage(languageId: String?) = playbackController.setAudioLanguage(languageId)

    fun setPlaybackSpeed(speed: Float) = playbackController.setPlaybackSpeed(speed)

    fun setVideoDecodingEnabled(enabled: Boolean) = playbackController.setVideoDecodingEnabled(enabled)

    fun setFullscreen(fullscreen: Boolean) = playbackController.setFullscreen(fullscreen)

    fun setInPip(inPip: Boolean) = playbackController.setInPip(inPip)

    fun setOffScreenPlayEnabled(enabled: Boolean) = playbackController.setOffScreenPlayEnabled(enabled)

    fun addToQueue(track: PlayableTrack) = playbackController.addToQueue(track)

    fun removeFromQueue(index: Int) = playbackController.removeFromQueue(index)

    fun moveQueueItem(from: Int, to: Int) = playbackController.moveQueueItem(from, to)

    fun skipToIndex(index: Int) = playbackController.skipToIndex(index)

    fun togglePlayPause() = playbackController.togglePlayPause()

    fun pause() = playbackController.pause()

    fun seekTo(positionMs: Long) = playbackController.seekTo(positionMs)

    fun skipNext() = playbackController.skipNext()

    fun skipPrevious() = playbackController.skipPrevious()

    fun toggleShuffle() = playbackController.toggleShuffle()

    fun cycleRepeatMode() = playbackController.cycleRepeatMode()

    val audioQuality = preferences.audioQuality.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000L),
        AudioQuality.HIGH,
    )

    fun setCrossfadeDurationSec(seconds: Int) {
        val clamped = seconds.coerceIn(0, 10)
        playbackController.setCrossfadeDurationSec(clamped)
        viewModelScope.launch { preferences.setCrossfadeDurationSec(clamped) }
    }

    fun setSkipNonMusicEnabled(enabled: Boolean) {
        playbackController.setSkipNonMusicEnabled(enabled)
        viewModelScope.launch { preferences.setSkipNonMusicEnabled(enabled) }
    }

    fun setAudioQuality(quality: AudioQuality) {
        viewModelScope.launch { preferences.setAudioQuality(quality) }
    }

    fun setEqEnabled(enabled: Boolean) {
        playbackController.setEqEnabled(enabled)
        persistEffects()
    }

    fun selectEqPreset(preset: io.github.aethermusic.player.EqPreset) {
        playbackController.selectEqPreset(preset)
        persistEffects()
    }

    fun setEqBandLevel(bandIndex: Int, levelMb: Int) {
        playbackController.setEqBandLevel(bandIndex, levelMb)
        persistEffects()
    }

    fun setBassBoostStrength(strength: Int) {
        playbackController.setBassBoostStrength(strength)
        persistEffects()
    }

    private fun persistEffects() {
        val fx = playbackController.state.value.audioEffects
        viewModelScope.launch {
            preferences.setAudioEffects(
                enabled = fx.enabled,
                preset = fx.preset,
                bandLevelsMb = fx.bands.map { it.levelMb },
                bassBoostStrength = fx.bassBoostStrength,
            )
        }
    }

    fun setSleepTimer(option: SleepTimerOption) = playbackController.setSleepTimer(option)

    fun clearSkippedNotice() = playbackController.clearSkippedNotice()

    fun retryCurrentTrack() = playbackController.retryCurrentTrack()

    fun clearError() = playbackController.clearError()
}

data class NotificationsUiState(
    val items: List<io.github.aethermusic.app.data.db.NotificationItemEntity> = emptyList(),
    val unreadCount: Int = 0,
    val isChecking: Boolean = false,
    val globalMode: io.github.aethermusic.app.notifications.NotificationPreference =
        io.github.aethermusic.app.notifications.NotificationPreference.PERSONALIZED,
    val statusMessage: String? = null,
)

class NotificationsViewModel(
    private val repository: AetherRepository,
    private val preferences: UserPreferences,
) : ViewModel() {
    private val _isChecking = MutableStateFlow(false)
    private val _statusMessage = MutableStateFlow<String?>(null)

    val state: StateFlow<NotificationsUiState> = combine(
        repository.notifications,
        repository.unreadNotificationCount,
        _isChecking,
        preferences.globalNotificationMode,
        _statusMessage,
    ) { items, unread, checking, globalRaw, status ->
        NotificationsUiState(
            items = items,
            unreadCount = unread,
            isChecking = checking,
            globalMode = io.github.aethermusic.app.notifications.NotificationPreference.fromStored(globalRaw),
            statusMessage = status,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), NotificationsUiState())

    fun checkNow(context: Context, force: Boolean = true) {
        if (_isChecking.value) return
        val appContext = context.applicationContext
        viewModelScope.launch {
            _isChecking.value = true
            runCatching {
                io.github.aethermusic.app.notifications.NotificationCheckEngine.checkForUpdates(
                    context = appContext,
                    repository = repository,
                    preferences = preferences,
                    force = force,
                )
            }.onSuccess { result ->
                _isChecking.value = false
                when {
                    result.newlyAddedCount > 0 ->
                        _statusMessage.value = "Found ${result.newlyAddedCount} new update${if (result.newlyAddedCount == 1) "" else "s"}"
                    force && !result.skippedReason.isNullOrBlank() ->
                        _statusMessage.value = result.skippedReason
                    force ->
                        _statusMessage.value = "You're all caught up — no new uploads"
                }
            }.onFailure { err ->
                _isChecking.value = false
                if (force) {
                    _statusMessage.value = "Couldn't check updates: ${err.message ?: "network error"}"
                }
            }
        }
    }

    fun markRead(id: String) {
        viewModelScope.launch { repository.markNotificationRead(id) }
    }

    fun markAllRead() {
        viewModelScope.launch {
            repository.markAllNotificationsRead()
            _statusMessage.value = "All notifications marked as read"
        }
    }

    fun clearAll() {
        viewModelScope.launch {
            repository.clearNotifications()
            _statusMessage.value = "Notifications cleared"
        }
    }

    fun setGlobalMode(mode: io.github.aethermusic.app.notifications.NotificationPreference) {
        viewModelScope.launch {
            preferences.setGlobalNotificationMode(mode.storedValue)
            _statusMessage.value = "Default alerts set to ${mode.label}"
        }
    }

    fun clearStatus() {
        _statusMessage.value = null
    }
}

class AetherStudioViewModel(
    private val context: Context,
    private val repository: AetherRepository,
    private val preferences: UserPreferences,
    private val playbackController: PlaybackController,
) : ViewModel() {
    private val appContext = context.applicationContext

    val spatialConfig = MutableStateFlow(io.github.aethermusic.player.dsp.SpatialConfig())
    val tenBandEqConfig = MutableStateFlow(io.github.aethermusic.player.dsp.TenBandEqConfig())
    val lifelikeConfig = MutableStateFlow(io.github.aethermusic.player.dsp.LifelikeAudioConfig())
    val telemetry = playbackController.telemetry

    val shorts = MutableStateFlow<List<MediaTrack>>(emptyList())
    val shortsFeedLabel = MutableStateFlow("For You")
    val isLoadingShorts = MutableStateFlow(false)
    val isLoadingMoreShorts = MutableStateFlow(false)
    val hasMoreShorts = MutableStateFlow(false)
    val shortsError = MutableStateFlow<String?>(null)
    val shortComments = MutableStateFlow<List<CommentItem>>(emptyList())
    val isLoadingShortComments = MutableStateFlow(false)

    private var shortsContinuation: String? = null
    private var shortsActiveQuery: String = "#shorts"
    private var activeCommentsShortId: String? = null

    val musicHistory = repository.musicHistory.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())
    val videoHistory = repository.videoHistory.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())
    val shortsHistory = repository.shortsHistory.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())
    val isSyncingHistory = MutableStateFlow(false)
    val historySyncMessage = MutableStateFlow<String?>(null)
    val historySyncError = MutableStateFlow<String?>(null)

    val shortsEnabled = preferences.shortsEnabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), true)
    val historyPaused = preferences.historyPaused.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), false)
    val personalizationEnabled = preferences.personalizationEnabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), true)
    val preferredLanguages = preferences.preferredLanguages.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptySet())
    val dismissedShortIds = preferences.dismissedShortIds.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptySet())
    val showLessCreators = preferences.showLessCreators.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptySet())
    val showLessTopics = preferences.showLessTopics.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptySet())
    val wifiOnlyDownloads = preferences.wifiOnlyDownloads.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), false)
    val wifiQualityMode = preferences.wifiQualityMode.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000L),
        io.github.aethermusic.player.dsp.StreamingQualityMode.ADAPTIVE_LIFELIKE.name,
    )
    val mobileQualityMode = preferences.mobileQualityMode.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000L),
        io.github.aethermusic.player.dsp.StreamingQualityMode.MEDIUM.name,
    )
    val pcmBitDepthPref = preferences.pcmBitDepth.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), "AUTO")

    val privateJobs = io.github.aethermusic.player.downloader.PrivateOfflineDownloader.states
    val statusMessage = MutableStateFlow<String?>(null)

    init {
        // Hydrate DSP engine from saved DataStore preferences on startup
        viewModelScope.launch {
            preferences.wifiOnlyDownloads.collect {
                io.github.aethermusic.player.downloader.PrivateOfflineDownloader.wifiOnlyEnabled = it
            }
        }
        viewModelScope.launch {
            preferences.originalBypass.collect { playbackController.setOriginalBypass(it) }
        }
        viewModelScope.launch {
            combine(
                preferences.tenBandEqEnabled,
                preferences.tenBandEqPreset,
                preferences.tenBandEqGains,
            ) { en, preset, gains ->
                io.github.aethermusic.player.dsp.TenBandEqConfig(en, gains, preset)
            }.collect { cfg ->
                tenBandEqConfig.value = cfg
                playbackController.setTenBandEqConfig(cfg)
            }
        }
        viewModelScope.launch {
            combine(preferences.lifelikeEnabled, preferences.lifelikeIntensity) { en, intensity ->
                lifelikeConfig.value.copy(enabled = en, intensity = intensity)
            }.collect { cfg ->
                lifelikeConfig.value = cfg
                playbackController.setLifelikeConfig(cfg)
            }
        }
        viewModelScope.launch {
            combine(
                preferences.hrtfProfile,
                preferences.virtual71Enabled,
                preferences.loudnessNormEnabled,
                preferences.spatialProfileSpeaker,
            ) { hrtfRaw, v71, norm, spkRaw ->
                val hrtf = io.github.aethermusic.player.dsp.HrtfProfile.entries.firstOrNull { it.name == hrtfRaw }
                    ?: io.github.aethermusic.player.dsp.HrtfProfile.NEUTRAL
                val spk = io.github.aethermusic.player.dsp.SpatialAudioProfile.entries.firstOrNull { it.name == spkRaw }
                    ?: io.github.aethermusic.player.dsp.SpatialAudioProfile.OFF
                spatialConfig.value.copy(
                    profile = spk,
                    hrtfProfile = hrtf,
                    virtual71Enabled = v71,
                    loudnessNormalization = norm,
                )
            }.collect { cfg ->
                spatialConfig.value = cfg
                playbackController.setSpatialConfig(cfg)
            }
        }
    }

    fun updateSpatial(cfg: io.github.aethermusic.player.dsp.SpatialConfig) {
        spatialConfig.value = cfg
        playbackController.setSpatialConfig(cfg)
        viewModelScope.launch {
            preferences.setHrtfProfile(cfg.hrtfProfile.name)
            preferences.setVirtual71Enabled(cfg.virtual71Enabled)
            preferences.setLoudnessNormEnabled(cfg.loudnessNormalization)
        }
    }

    fun saveDeviceProfile(
        device: io.github.aethermusic.player.dsp.AudioOutputDeviceType,
        profile: io.github.aethermusic.player.dsp.SpatialAudioProfile,
    ) {
        viewModelScope.launch {
            preferences.setSpatialProfileForDevice(device.name, profile.name)
            statusMessage.value = "${profile.title} saved for ${device.label}"
        }
    }

    fun updateTenBandEq(cfg: io.github.aethermusic.player.dsp.TenBandEqConfig) {
        tenBandEqConfig.value = cfg
        playbackController.setTenBandEqConfig(cfg)
        viewModelScope.launch { preferences.setTenBandEq(cfg.enabled, cfg.presetName, cfg.gainsDb) }
    }

    fun updateLifelike(cfg: io.github.aethermusic.player.dsp.LifelikeAudioConfig) {
        lifelikeConfig.value = cfg
        playbackController.setLifelikeConfig(cfg)
        viewModelScope.launch { preferences.setLifelike(cfg.enabled, cfg.intensity) }
    }

    fun setOriginalBypass(bypass: Boolean) {
        playbackController.setOriginalBypass(bypass)
        viewModelScope.launch {
            preferences.setOriginalBypass(bypass)
            statusMessage.value = if (bypass) "Original audio bypass active" else "AETHER audio processing active"
        }
    }

    fun setWifiQuality(mode: io.github.aethermusic.player.dsp.StreamingQualityMode) {
        viewModelScope.launch {
            preferences.setWifiQualityMode(mode.name)
            statusMessage.value = "Wi-Fi quality set to ${mode.label}"
        }
    }

    fun setMobileQuality(mode: io.github.aethermusic.player.dsp.StreamingQualityMode) {
        viewModelScope.launch {
            preferences.setMobileQualityMode(mode.name)
            statusMessage.value = "Mobile quality set to ${mode.label}"
        }
    }

    fun setPcmBitDepth(pref: io.github.aethermusic.player.dsp.PcmBitDepthPreference) {
        viewModelScope.launch {
            preferences.setPcmBitDepth(pref.name)
            statusMessage.value = "PCM preference: ${pref.label}"
        }
    }

    fun reconnectAudio() {
        playbackController.reconnectAudioOutput()
        statusMessage.value = "Reconnecting audio output..."
    }

    fun setShortsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setShortsEnabled(enabled)
            statusMessage.value = if (enabled) "Shorts enabled" else "Shorts hidden"
        }
    }

    fun setPersonalizationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setPersonalizationEnabled(enabled)
            statusMessage.value = if (enabled) "Personalized recommendations on" else "Using general recommendations"
        }
    }

    fun togglePreferredLanguage(code: String) {
        viewModelScope.launch {
            val next = preferredLanguages.value.toMutableSet()
            val normalized = code.trim().lowercase()
            if (normalized in next) next.remove(normalized) else next.add(normalized)
            preferences.setPreferredLanguages(next)
        }
    }

    fun markShortNotInterested(short: MediaTrack) {
        val nextDismissed = dismissedShortIds.value + short.id
        val extracted = io.github.aethermusic.app.shorts.ShortsRecommendationEngine.extractKeywords(short.title).take(2)
        val nextTopics = showLessTopics.value + extracted
        shorts.value = shorts.value.filterNot { it.id == short.id }
        viewModelScope.launch {
            preferences.setShortsFeedback(nextDismissed, showLessCreators.value, nextTopics)
            statusMessage.value = "Not interested — we'll hide this & tune your Shorts"
        }
    }

    fun showLessFromCreator(short: MediaTrack) {
        val nextDismissed = dismissedShortIds.value + short.id
        val nextCreators = showLessCreators.value.toMutableSet()
        short.channelId?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.let(nextCreators::add)
        val artistKey = short.artist.trim().lowercase()
        if (artistKey.length >= 2 && artistKey != "creator" && artistKey != "shorts creator") {
            nextCreators.add(artistKey)
        }
        val nextTopics = showLessTopics.value +
            io.github.aethermusic.app.shorts.ShortsRecommendationEngine.extractKeywords(short.title).take(2)
        shorts.value = shorts.value.filterNot {
            it.id == short.id ||
                (!short.channelId.isNullOrBlank() && it.channelId == short.channelId) ||
                (artistKey != "shorts creator" && artistKey != "creator" && it.artist.trim().lowercase() == artistKey)
        }
        viewModelScope.launch {
            preferences.setShortsFeedback(nextDismissed, nextCreators, nextTopics)
            statusMessage.value = "Showing less from ${short.artist.ifBlank { "this creator" }}"
        }
    }

    fun resetShortsFeedback() {
        viewModelScope.launch {
            preferences.clearShortsFeedback()
            statusMessage.value = "Shorts feedback reset"
            loadShorts()
        }
    }

    fun loadShorts() {
        if (isLoadingShorts.value) return
        viewModelScope.launch {
            isLoadingShorts.value = true
            isLoadingMoreShorts.value = false
            shortsError.value = null
            runCatching {
                repository.getShortsFeed(
                    personalizationEnabled = personalizationEnabled.value,
                    historyPaused = historyPaused.value,
                    preferredLanguages = preferredLanguages.value,
                    dismissedShortIds = dismissedShortIds.value,
                    showLessCreators = showLessCreators.value,
                    showLessTopics = showLessTopics.value,
                )
            }
                .onSuccess { res ->
                    val strictShorts = res.items.filter { it.isShort }.distinctBy { it.id }
                    shorts.value = strictShorts
                    shortsFeedLabel.value = res.summaryLabel
                    shortsContinuation = res.continuationToken
                    shortsActiveQuery = res.activeQuery.ifBlank { "#shorts" }
                    hasMoreShorts.value = !res.continuationToken.isNullOrBlank()
                    isLoadingShorts.value = false
                }
                .onFailure { err ->
                    shorts.value = emptyList()
                    shortsContinuation = null
                    hasMoreShorts.value = false
                    shortsError.value = err.message ?: "Unable to load Shorts."
                    isLoadingShorts.value = false
                }
        }
    }

    fun loadMoreShorts() {
        val token = shortsContinuation ?: return
        if (isLoadingMoreShorts.value || isLoadingShorts.value) return
        viewModelScope.launch {
            isLoadingMoreShorts.value = true
            runCatching {
                repository.loadMoreShorts(
                    activeQuery = shortsActiveQuery,
                    continuationToken = token,
                    existingIds = shorts.value.map { it.id }.toSet(),
                    dismissedShortIds = dismissedShortIds.value,
                    showLessCreators = showLessCreators.value,
                    showLessTopics = showLessTopics.value,
                )
            }.onSuccess { (moreItems, nextToken) ->
                val strictMore = moreItems.filter { it.isShort }
                if (strictMore.isNotEmpty()) {
                    shorts.value = (shorts.value + strictMore).distinctBy { it.id }
                }
                shortsContinuation = nextToken
                hasMoreShorts.value = !nextToken.isNullOrBlank()
                isLoadingMoreShorts.value = false
            }.onFailure {
                hasMoreShorts.value = false
                isLoadingMoreShorts.value = false
            }
        }
    }

    fun loadCommentsForShort(short: MediaTrack) {
        if (activeCommentsShortId == short.id && shortComments.value.isNotEmpty()) return
        activeCommentsShortId = short.id
        shortComments.value = emptyList()
        isLoadingShortComments.value = true
        viewModelScope.launch {
            val loaded = runCatching {
                val watch = repository.getVideoWatchData(short.id)
                val token = watch.commentsContinuation
                if (token.isNullOrBlank()) emptyList()
                else repository.getVideoComments(token).comments
            }.getOrDefault(emptyList())
            if (activeCommentsShortId == short.id) {
                shortComments.value = loaded
                isLoadingShortComments.value = false
            }
        }
    }

    fun recordPlay(track: PlayableTrack, contentType: String, positionMs: Long = 0L) {
        if (historyPaused.value) return
        viewModelScope.launch { repository.recordHistoryPlay(track, contentType, positionMs) }
    }

    fun updateHistoryProgress(mediaId: String, contentType: String, positionMs: Long, durationMs: Long?) {
        if (historyPaused.value || positionMs < 2_000L) return
        viewModelScope.launch {
            repository.updateHistoryProgress(mediaId, contentType, positionMs, durationMs)
        }
    }

    fun setHistoryPaused(paused: Boolean) {
        viewModelScope.launch {
            preferences.setHistoryPaused(paused)
            statusMessage.value = if (paused) "Playback history paused" else "Playback history resumed"
        }
    }

    fun syncAllAccountHistory() {
        if (isSyncingHistory.value) return
        viewModelScope.launch {
            isSyncingHistory.value = true
            historySyncError.value = null
            historySyncMessage.value = null
            val summary = repository.syncAllAccountHistory()
            val total = summary.musicSynced + summary.videoAndShortsSynced
            if (total > 0) {
                historySyncMessage.value = "Synced ${summary.musicSynced} music & ${summary.videoAndShortsSynced} video/Shorts entries"
            } else if (summary.errorMessage == null) {
                historySyncMessage.value = "Account history is up to date (0 new entries)"
            }
            historySyncError.value = summary.errorMessage
            isSyncingHistory.value = false
        }
    }

    fun deleteHistoryEntry(id: String) {
        viewModelScope.launch { repository.deleteHistoryEntry(id) }
    }

    fun clearHistory(contentType: String?) {
        viewModelScope.launch {
            repository.clearHistory(contentType)
            historySyncMessage.value = when (contentType) {
                io.github.aethermusic.app.data.db.HistoryEntryEntity.CONTENT_TYPE_VIDEO -> "Video history cleared"
                io.github.aethermusic.app.data.db.HistoryEntryEntity.CONTENT_TYPE_SHORT -> "Shorts history cleared"
                io.github.aethermusic.app.data.db.HistoryEntryEntity.CONTENT_TYPE_MUSIC -> "Music history cleared"
                else -> "All history cleared"
            }
        }
    }

    fun setWifiOnlyDownloads(enabled: Boolean) {
        io.github.aethermusic.player.downloader.PrivateOfflineDownloader.wifiOnlyEnabled = enabled
        viewModelScope.launch { preferences.setWifiOnlyDownloads(enabled) }
    }

    fun totalPrivateStorageBytes(): Long =
        io.github.aethermusic.player.downloader.PrivateOfflineDownloader.totalStorageBytes(appContext)

    fun deleteAllDownloads() {
        viewModelScope.launch {
            val freed = io.github.aethermusic.player.downloader.PrivateOfflineDownloader.clearAllPrivateFiles(appContext)
            repository.clearAllDownloadedMedia()
            statusMessage.value = "Deleted private downloads (${io.github.aethermusic.app.ui.components.formatBytes(freed)} freed)"
        }
    }

    fun clearStatus() {
        statusMessage.value = null
    }
}


