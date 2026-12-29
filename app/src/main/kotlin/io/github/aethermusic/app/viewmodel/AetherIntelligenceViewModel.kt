package io.github.aethermusic.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.aethermusic.app.data.repository.AetherRepository
import io.github.aethermusic.app.data.repository.toPlayableTrack
import io.github.aethermusic.app.data.prefs.UserPreferences
import io.github.aethermusic.innertube.model.MediaTrack
import io.github.aethermusic.innertube.model.SearchFilter
import io.github.aethermusic.intelligence.AetherIntelligenceEngine
import io.github.aethermusic.intelligence.CandidateSong
import io.github.aethermusic.intelligence.ListeningTasteProfile
import io.github.aethermusic.intelligence.ModelRuntimeStatus
import io.github.aethermusic.intelligence.QwenModelManager
import io.github.aethermusic.intelligence.QwenModelState
import io.github.aethermusic.intelligence.RankingEngineUsed
import io.github.aethermusic.player.PlayableTrack
import io.github.aethermusic.player.PlaybackController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PersonalizedMix(
    val id: String,
    val title: String,
    val subtitle: String,
    val tracks: List<MediaTrack>,
    val engineUsed: RankingEngineUsed,
)

data class AiNextSuggestion(
    val track: MediaTrack,
    val engineUsed: RankingEngineUsed,
    val fromCache: Boolean,
)

class AetherIntelligenceViewModel(
    private val repository: AetherRepository,
    private val preferences: UserPreferences,
    private val playbackController: PlaybackController,
    private val modelManager: QwenModelManager,
    private val engine: AetherIntelligenceEngine,
) : ViewModel() {

    val modelState: StateFlow<QwenModelState> = modelManager.state
    val runtimeStatus: StateFlow<ModelRuntimeStatus> = engine.runtimeStatus
    val telemetry: StateFlow<io.github.aethermusic.intelligence.IntelligenceTelemetry> = engine.telemetry

    val aiAutoplayEnabled: StateFlow<Boolean> = preferences.aiAutoplayEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), true)
    val aiUseOfflineModel: StateFlow<Boolean> = preferences.aiUseOfflineModel
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), true)
    val aiWifiOnly: StateFlow<Boolean> = preferences.aiWifiOnly
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), true)
    val preferredGenres: StateFlow<Set<String>> = preferences.aiPreferredGenres
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptySet())

    private val _mixes = MutableStateFlow<List<PersonalizedMix>>(emptyList())
    val mixes: StateFlow<List<PersonalizedMix>> = _mixes.asStateFlow()

    private val _isBuildingMixes = MutableStateFlow(false)
    val isBuildingMixes: StateFlow<Boolean> = _isBuildingMixes.asStateFlow()

    private val _nextSuggestion = MutableStateFlow<AiNextSuggestion?>(null)
    val nextSuggestion: StateFlow<AiNextSuggestion?> = _nextSuggestion.asStateFlow()

    private val _isRankingNext = MutableStateFlow(false)
    val isRankingNext: StateFlow<Boolean> = _isRankingNext.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private var lastAutoplaySeedId: String? = null
    private var lastRankedSeedId: String? = null

    init {
        viewModelScope.launch {
            preferences.aiWifiOnly.collect { wifi ->
                modelManager.setWifiOnly(wifi)
            }
        }
    }

    fun storageUsedBytes(): Long = modelManager.storageUsedBytes()

    fun refreshRamTelemetry() {
        engine.refreshRamTelemetry()
    }

    fun downloadOrResumeModel() {
        modelManager.startOrResumeDownload()
        _statusMessage.value = "Starting Qwen2.5-0.5B offline model download..."
    }

    fun pauseModelDownload() {
        modelManager.pauseDownload()
        _statusMessage.value = "Model download paused — progress saved"
    }

    fun cancelModelDownload() {
        modelManager.cancelDownload()
        _statusMessage.value = "Model download cancelled"
    }

    fun deleteModel() {
        modelManager.deleteModel {
            engine.unloadModel()
            engine.clearCache()
        }
        _statusMessage.value = "Offline AI model deleted — storage freed"
    }

    fun loadModelNow() {
        viewModelScope.launch {
            val result = engine.loadModel()
            result.onSuccess {
                val ms = engine.telemetry.value.loadTimeMs
                _statusMessage.value = if (ms != null) {
                    "Qwen2.5-0.5B loaded & ready (${ms}ms)"
                } else {
                    "Qwen2.5-0.5B loaded & ready"
                }
            }.onFailure { err ->
                _statusMessage.value = "Model load error: ${err.message ?: "unknown error"}"
            }
        }
    }

    fun unloadModelNow() {
        engine.stopActiveInference()
        engine.unloadModel()
        _statusMessage.value = "AI model unloaded from RAM"
    }

    fun runSelfTestInference() {
        viewModelScope.launch {
            _statusMessage.value = "Running Qwen2.5-0.5B verification inference..."
            val sampleCandidates = listOf(
                CandidateSong("t0", "Midnight Rain", "Indie Lo-Fi"),
                CandidateSong("t1", "Softly", "Karan Aujla"),
                CandidateSong("t2", "Summer Echo", "Pop Collective"),
            )
            val profile = buildTasteProfile()
            engine.clearCache()
            val ranked = engine.rankCandidates(
                currentSong = CandidateSong("seed", "Admiring You", "Karan Aujla"),
                profile = profile,
                candidates = sampleCandidates,
                useOfflineLlm = true,
            )
            _statusMessage.value = if (ranked.engineUsed == RankingEngineUsed.QWEN_OFFLINE) {
                "Verified Qwen inference: ${ranked.rawOutput.orEmpty()} (${ranked.generationTimeMs ?: 0}ms, ${"%.1f".format(ranked.tokensPerSec ?: 0f)} tok/s)"
            } else {
                "Qwen fallback: ${ranked.fallbackReason ?: "model not installed"}"
            }
        }
    }

    fun setAiWifiOnly(enabled: Boolean) {
        modelManager.setWifiOnly(enabled)
        viewModelScope.launch {
            preferences.setAiWifiOnly(enabled)
        }
    }

    fun setAiAutoplay(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setAiAutoplayEnabled(enabled)
            _statusMessage.value = if (enabled) "AETHER Intelligence autoplay enabled" else "AI autoplay disabled"
        }
    }

    fun setAiUseOfflineModel(enabled: Boolean) {
        if (!enabled) {
            engine.unloadModel()
        }
        viewModelScope.launch {
            preferences.setAiUseOfflineModel(enabled)
            _statusMessage.value = if (enabled) {
                "Offline Qwen2.5 ranking enabled (when downloaded)"
            } else {
                "Using fast standard local recommendations"
            }
        }
    }

    fun toggleGenre(genre: String) {
        viewModelScope.launch {
            val next = preferredGenres.value.toMutableSet()
            if (genre in next) next.remove(genre) else next.add(genre)
            preferences.setAiPreferredGenres(next)
            engine.clearCache()
        }
    }

    fun clearStatus() {
        _statusMessage.value = null
    }

    private suspend fun buildTasteProfile(excludedIds: Set<String> = emptySet()): ListeningTasteProfile {
        val history = repository.musicHistory.firstOrNull().orEmpty()
        val liked = repository.likedTracks.firstOrNull().orEmpty()
        val subs = repository.subscribedChannels.firstOrNull().orEmpty()
        val langs = preferences.preferredLanguages.firstOrNull().orEmpty()
        val genres = preferredGenres.value

        val artistCounts = mutableMapOf<String, Int>()
        history.take(30).forEach { entry ->
            val a = entry.artist.trim()
            if (a.isNotBlank() && a.length >= 2) artistCounts[a] = (artistCounts[a] ?: 0) + 2
        }
        liked.take(30).forEach { entry ->
            val a = entry.artist.trim()
            if (a.isNotBlank() && a.length >= 2) artistCounts[a] = (artistCounts[a] ?: 0) + 3
        }
        subs.filter { it.isArtist }.forEach { sub ->
            val a = sub.name.trim()
            if (a.isNotBlank()) artistCounts[a] = (artistCounts[a] ?: 0) + 3
        }
        val favArtists = artistCounts.entries.sortedByDescending { it.value }.map { it.key }.take(6)

        return ListeningTasteProfile(
            recentTrackTitles = history.take(10).map { it.title },
            favouriteArtists = favArtists,
            likedTitles = liked.take(10).map { it.title },
            preferredGenres = genres.toList(),
            preferredLanguages = langs.toList(),
            excludedIds = excludedIds,
        )
    }

    fun recommendNextForQueue(
        currentTrack: PlayableTrack,
        queue: List<PlayableTrack>,
        forceAutoplayAppend: Boolean = false,
    ) {
        if (currentTrack.isLocal) return
        val shouldSkipSuggestion = !forceAutoplayAppend && lastRankedSeedId == currentTrack.id && _nextSuggestion.value != null
        val shouldSkipAutoplay = forceAutoplayAppend && lastAutoplaySeedId == currentTrack.id
        if (shouldSkipSuggestion || shouldSkipAutoplay) return

        if (forceAutoplayAppend) {
            if (!aiAutoplayEnabled.value) return
            lastAutoplaySeedId = currentTrack.id
        } else {
            lastRankedSeedId = currentTrack.id
        }

        viewModelScope.launch {
            _isRankingNext.value = true
            runCatching {
                val queueIds = queue.map { it.id }.toSet() + currentTrack.id
                val profile = buildTasteProfile(excludedIds = queueIds)
                val candidates = repository.getRecommendedMusic(currentTrack.id)
                    .filter { it.isPlayable && it.id !in queueIds }
                    .distinctBy { it.id }
                    .take(16)
                if (candidates.isEmpty()) return@runCatching null

                val songInputs = candidates.map {
                    CandidateSong(id = it.id, title = it.title, artist = it.artist)
                }
                val ranked = engine.rankCandidates(
                    currentSong = CandidateSong(
                        id = currentTrack.id,
                        title = currentTrack.title,
                        artist = currentTrack.artist,
                    ),
                    profile = profile,
                    candidates = songInputs,
                    useOfflineLlm = aiUseOfflineModel.value,
                )
                val byId = candidates.associateBy { it.id }
                val ordered = ranked.orderedIds.mapNotNull { byId[it] }
                val top = ordered.firstOrNull() ?: return@runCatching null
                Triple(
                    AiNextSuggestion(top, ranked.engineUsed, ranked.cached),
                    ranked.fallbackReason,
                    ranked.tokensPerSec,
                )
            }.onSuccess { triple ->
                _isRankingNext.value = false
                if (triple != null) {
                    val (suggestion, fallbackReason, _) = triple
                    _nextSuggestion.value = suggestion
                    if (forceAutoplayAppend && aiAutoplayEnabled.value) {
                        playbackController.addToQueue(suggestion.track.toPlayableTrack())
                        _statusMessage.value = if (fallbackReason != null) {
                            "Up next (fallback — $fallbackReason): ${suggestion.track.title}"
                        } else {
                            "Up next (${suggestion.engineUsed.label}): ${suggestion.track.title}"
                        }
                    } else if (fallbackReason != null) {
                        _statusMessage.value = "Qwen fallback: $fallbackReason"
                    }
                }
            }.onFailure {
                _isRankingNext.value = false
            }
        }
    }

    fun queueSuggestedNext() {
        val suggestion = _nextSuggestion.value ?: return
        playbackController.addToQueue(suggestion.track.toPlayableTrack())
        _statusMessage.value = "Queued \"${suggestion.track.title}\" (${suggestion.engineUsed.label})"
    }

    fun refreshPersonalizedMixes() {
        if (_isBuildingMixes.value) return
        viewModelScope.launch {
            _isBuildingMixes.value = true
            runCatching {
                val profile = buildTasteProfile()
                val history = repository.musicHistory.firstOrNull().orEmpty()
                val liked = repository.likedTracks.firstOrNull().orEmpty()
                val built = mutableListOf<PersonalizedMix>()

                // 1) For You Mix — ranked from liked / recent seed recommendations
                val seedId = history.firstOrNull()?.mediaId
                    ?: liked.firstOrNull()?.id
                    ?: playbackController.state.value.currentTrack?.id
                if (!seedId.isNullOrBlank()) {
                    val recCandidates = repository.getRecommendedMusic(seedId)
                        .filter { it.isPlayable }
                        .distinctBy { it.id }
                        .take(18)
                    if (recCandidates.isNotEmpty()) {
                        val ranked = engine.rankCandidates(
                            currentSong = null,
                            profile = profile,
                            candidates = recCandidates.map { CandidateSong(it.id, it.title, it.artist) },
                            useOfflineLlm = aiUseOfflineModel.value,
                        )
                        val byId = recCandidates.associateBy { it.id }
                        val ordered = ranked.orderedIds.mapNotNull { byId[it] }.take(12)
                        built += PersonalizedMix(
                            id = "ai_for_you",
                            title = "For You Mix",
                            subtitle = "Tailored to your recent listening",
                            tracks = ordered,
                            engineUsed = ranked.engineUsed,
                        )
                    }
                }

                // 2) Favourite Artists Mix — real catalog songs from top local artists
                val topArtist = profile.favouriteArtists.firstOrNull()
                if (!topArtist.isNullOrBlank()) {
                    val res = runCatching {
                        repository.search("$topArtist songs", SearchFilter.SONGS).items
                    }.getOrDefault(emptyList())
                        .filter { it.isPlayable }
                        .distinctBy { it.id }
                        .take(16)
                    if (res.isNotEmpty()) {
                        val ranked = engine.rankCandidates(
                            currentSong = null,
                            profile = profile,
                            candidates = res.map { CandidateSong(it.id, it.title, it.artist) },
                            useOfflineLlm = aiUseOfflineModel.value,
                        )
                        val byId = res.associateBy { it.id }
                        built += PersonalizedMix(
                            id = "ai_artist_mix",
                            title = "$topArtist Radio",
                            subtitle = "Inspired by your favourite artists",
                            tracks = ranked.orderedIds.mapNotNull { byId[it] }.take(12),
                            engineUsed = ranked.engineUsed,
                        )
                    }
                }

                // 3) Mood & Genre Mix — based on user-selected genres/languages or catalog home
                val genreQuery = listOfNotNull(
                    profile.preferredLanguages.firstOrNull(),
                    profile.preferredGenres.firstOrNull(),
                ).joinToString(" ").trim()
                val moodCandidates = if (genreQuery.isNotBlank()) {
                    runCatching { repository.search("$genreQuery hits", SearchFilter.SONGS).items }
                        .getOrDefault(emptyList())
                } else {
                    runCatching { repository.getHomeShelves().flatMap { it.items } }
                        .getOrDefault(emptyList())
                }.filter { it.isPlayable }.distinctBy { it.id }.take(16)

                if (moodCandidates.isNotEmpty()) {
                    val ranked = engine.rankCandidates(
                        currentSong = null,
                        profile = profile,
                        candidates = moodCandidates.map { CandidateSong(it.id, it.title, it.artist) },
                        useOfflineLlm = aiUseOfflineModel.value,
                    )
                    val byId = moodCandidates.associateBy { it.id }
                    built += PersonalizedMix(
                        id = "ai_mood_mix",
                        title = if (genreQuery.isNotBlank()) {
                            "${genreQuery.replaceFirstChar(Char::uppercase)} Mix"
                        } else {
                            "Discovery Mix"
                        },
                        subtitle = if (genreQuery.isNotBlank()) {
                            "Ranked for your genre & language taste"
                        } else {
                            "Fresh picks ranked locally"
                        },
                        tracks = ranked.orderedIds.mapNotNull { byId[it] }.take(12),
                        engineUsed = ranked.engineUsed,
                    )
                }

                built.toList()
            }.onSuccess { built ->
                _mixes.value = built
                _isBuildingMixes.value = false
                if (built.isEmpty()) {
                    _statusMessage.value = "Play or like a few songs to personalize your mixes"
                }
            }.onFailure { err ->
                _isBuildingMixes.value = false
                _statusMessage.value = "Could not build mixes: ${err.message ?: "network error"}"
            }
        }
    }

    companion object {
        val AVAILABLE_GENRES = listOf(
            "Punjabi", "Hindi", "Pop", "Hip-Hop", "Lo-Fi", "Indie", "R&B", "Rock", "EDM", "Acoustic",
        )
    }
}
