package io.github.aethermusic.intelligence

import android.os.Process
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.LinkedHashMap

data class CandidateSong(
    val id: String,
    val title: String,
    val artist: String,
    val genreHint: String? = null,
    val languageHint: String? = null,
)

data class ListeningTasteProfile(
    val recentTrackTitles: List<String> = emptyList(),
    val favouriteArtists: List<String> = emptyList(),
    val likedTitles: List<String> = emptyList(),
    val preferredGenres: List<String> = emptyList(),
    val preferredLanguages: List<String> = emptyList(),
    val excludedIds: Set<String> = emptySet(),
) {
    fun cacheKey(seedTrackId: String?): String {
        val raw = "${seedTrackId.orEmpty()}|${favouriteArtists.take(5).joinToString(",")}|" +
            "${preferredLanguages.sorted().joinToString(",")}|${likedTitles.take(5).joinToString(",")}"
        return raw.hashCode().toString()
    }
}

enum class RankingEngineUsed(val label: String) {
    QWEN_OFFLINE("Qwen2.5 Offline"),
    STANDARD_LOCAL("Standard Local"),
}

data class RankedRecommendations(
    val orderedIds: List<String>,
    val engineUsed: RankingEngineUsed,
    val cached: Boolean = false,
    val fallbackReason: String? = null,
    val rawOutput: String? = null,
    val tokensPerSec: Float? = null,
    val generationTimeMs: Long? = null,
)

enum class ModelRuntimeStatus(val label: String) {
    NOT_READY("Not installed"),
    UNLOADED("Unloaded"),
    LOADING("Loading"),
    READY("Ready"),
    GENERATING("Generating"),
    ERROR("Error"),
}

data class IntelligenceTelemetry(
    val status: ModelRuntimeStatus = ModelRuntimeStatus.UNLOADED,
    val loadProgress: Float = 0f,
    val loadTimeMs: Long? = null,
    val inferenceTokensPerSec: Float? = null,
    val generationTimeMs: Long? = null,
    val promptEvalTimeMs: Long? = null,
    val decodeTimeMs: Long? = null,
    val promptTokens: Int = 0,
    val generatedTokens: Int = 0,
    val processRamBytes: Long = 0L,
    val modelRamBytes: Long = 0L,
    val lastRawOutput: String? = null,
    val lastError: String? = null,
    val lastInferenceEngine: RankingEngineUsed? = null,
    val lastFallbackReason: String? = null,
    val idleUnloadSecondsRemaining: Int? = null,
)

/**
 * Pure, testable prompt builder, output parser, and local heuristic ranker for AETHER Intelligence.
 */
object IntelligencePrompting {

    fun buildRankingPrompt(
        currentSong: CandidateSong?,
        profile: ListeningTasteProfile,
        candidates: List<CandidateSong>,
    ): String {
        val capped = candidates.take(10)
        val artists = profile.favouriteArtists.take(5).joinToString(", ").ifBlank { "none" }
        val genres = profile.preferredGenres.take(4).joinToString(", ").ifBlank { "mixed" }
        val langs = profile.preferredLanguages.take(4).joinToString(", ").ifBlank { "any" }
        val recent = profile.recentTrackTitles.take(4).joinToString("; ").ifBlank { "none" }
        val nowLine = currentSong?.let { "${it.title} - ${it.artist}" } ?: "Mix"

        val listBlock = capped.mapIndexed { idx, c ->
            "[$idx] ${c.title.take(40)} - ${c.artist.take(28)}"
        }.joinToString("\n")

        return buildString {
            append("<|im_start|>system\n")
            append("You rank real song candidates for the user. Reply ONLY with a JSON array of candidate indices from best to worst, e.g. [2,0,1].\n")
            append("<|im_end|>\n")
            append("<|im_start|>user\n")
            append("Playing: ").append(nowLine).append('\n')
            append("Fav artists: ").append(artists).append('\n')
            append("Recent: ").append(recent).append('\n')
            append("Genres: ").append(genres).append(" | Langs: ").append(langs).append('\n')
            append("Candidates:\n").append(listBlock).append('\n')
            append("Return JSON index array:\n")
            append("<|im_end|>\n")
            append("<|im_start|>assistant\n[")
        }
    }

    /**
     * Parses a model response like `2,0,4,1]` or `[2, 0, 4, 1]` into valid unique indices in `0 until candidateCount`,
     * appending any omitted indices in their original order so no real candidate is ever lost or invented.
     */
    fun parseRankedIndices(rawOutput: String, candidateCount: Int): List<Int> {
        if (candidateCount <= 0) return emptyList()
        val parsed = Regex("""\d+""")
            .findAll(rawOutput.substringBefore(']'))
            .mapNotNull { it.value.toIntOrNull() }
            .filter { it in 0 until candidateCount }
            .distinct()
            .toMutableList()

        for (i in 0 until candidateCount) {
            if (i !in parsed) parsed.add(i)
        }
        return parsed
    }

    /**
     * Fast, zero-RAM standard recommendation ranker used when the Qwen GGUF model
     * is not installed, disabled, or unavailable on the device.
     */
    fun rankHeuristic(
        currentSong: CandidateSong?,
        profile: ListeningTasteProfile,
        candidates: List<CandidateSong>,
    ): List<String> {
        val favArtists = profile.favouriteArtists.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        val likedKeywords = extractKeywords(profile.likedTitles.joinToString(" "))
        val recentKeywords = extractKeywords(profile.recentTrackTitles.joinToString(" "))
        val currentArtist = currentSong?.artist?.trim()?.lowercase().orEmpty()
        val currentKeywords = extractKeywords(currentSong?.title.orEmpty())
        val langKeys = profile.preferredLanguages.map { it.trim().lowercase() }.toSet()
        val genreKeys = profile.preferredGenres.map { it.trim().lowercase() }.toSet()

        return candidates
            .distinctBy { it.id }
            .filterNot { it.id in profile.excludedIds }
            .mapIndexed { idx, song ->
                var score = 0f
                val artistLower = song.artist.trim().lowercase()
                val titleLower = song.title.trim().lowercase()
                val songKeywords = extractKeywords(song.title)

                if (favArtists.any { artistLower.contains(it) || it.contains(artistLower) }) score += 5.0f
                if (currentArtist.isNotBlank() && artistLower == currentArtist) score += 2.2f
                songKeywords.forEach { kw ->
                    if (kw in likedKeywords) score += 2.0f
                    if (kw in recentKeywords) score += 1.2f
                    if (kw in currentKeywords) score += 1.5f
                }
                if (langKeys.isNotEmpty()) {
                    val hint = song.languageHint?.lowercase().orEmpty()
                    if (langKeys.any { hint.contains(it) || titleLower.contains(it) || artistLower.contains(it) }) {
                        score += 2.8f
                    }
                }
                if (genreKeys.isNotEmpty()) {
                    val gHint = song.genreHint?.lowercase().orEmpty()
                    if (genreKeys.any { gHint.contains(it) || titleLower.contains(it) }) {
                        score += 2.0f
                    }
                }
                score -= idx * 0.02f
                song.id to score
            }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    private fun extractKeywords(text: String): Set<String> {
        val stop = setOf("the", "and", "for", "with", "official", "audio", "video", "song", "remix", "feat", "full")
        return text.lowercase()
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
            .split(Regex("""\s+"""))
            .filter { it.length >= 3 && it !in stop }
            .toSet()
    }
}

private object ProcessMemoryReader {
    fun readRssBytes(): Long {
        if (LlamaBridge.isNativeAvailable) {
            val nativeRss = runCatching { LlamaBridge.nativeGetProcessRssBytes() }.getOrDefault(0L)
            if (nativeRss > 0L) return nativeRss
        }
        return runCatching {
            File("/proc/self/status").useLines { lines ->
                val vmRss = lines.firstOrNull { it.startsWith("VmRSS:") } ?: return@useLines 0L
                val kb = Regex("""\d+""").find(vmRss)?.value?.toLongOrNull() ?: 0L
                kb * 1024L
            }
        }.getOrDefault(0L)
    }
}

/**
 * Low-overhead offline AI inference engine wrapping `Qwen2.5-0.5B-Instruct Q4_K_M` via llama.cpp.
 * - Single low-priority background thread (never blocks audio playback or UI)
 * - Capped at 2 CPU threads and 512 context tokens for Vivo Y28s thermal/RAM safety
 * - Real-time telemetry: Unloaded / Loading / Ready / Generating / Error, load progress, tok/s,
 *   process + model RAM RSS, generation time, and raw output proof
 * - Manual `loadModel()` and `unloadModel()`, automatic load on recommendation requests, and
 *   automatic unload after 60s of inactivity or on memory pressure
 * - Never silently hides Qwen errors: surfaces exact `Error` status & `fallbackReason` if inference fails.
 */
class AetherIntelligenceEngine(
    private val modelManager: QwenModelManager,
) {
    private val inferenceDispatcher = Dispatchers.Default.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + inferenceDispatcher)
    private val loadMutex = Mutex()
    private var idleUnloadJob: Job? = null

    @Volatile
    private var nativeHandle: Long = 0L

    @Volatile
    private var cancelLoadRequested: Boolean = false

    private data class CacheEntry(
        val result: RankedRecommendations,
        val createdAtMs: Long,
    )

    private val cacheLock = Any()
    private val recCache = object : LinkedHashMap<String, CacheEntry>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>?): Boolean = size > 24
    }

    private val _telemetry = MutableStateFlow(initialTelemetry())
    val telemetry: StateFlow<IntelligenceTelemetry> = _telemetry.asStateFlow()

    private val _runtimeStatus = MutableStateFlow(_telemetry.value.status)
    val runtimeStatus: StateFlow<ModelRuntimeStatus> = _runtimeStatus.asStateFlow()

    val isModelLoaded: Boolean
        get() = nativeHandle != 0L

    init {
        // Keep status synchronized when the model finishes downloading or is deleted.
        scope.launch {
            modelManager.state.collect { st ->
                val cur = _telemetry.value.status
                if (st.isInstalled) {
                    if (cur == ModelRuntimeStatus.NOT_READY) {
                        if (!LlamaBridge.isNativeAvailable) {
                            updateStatus(
                                ModelRuntimeStatus.ERROR,
                                lastError = LlamaBridge.loadError ?: "Native inference library unavailable",
                            )
                        } else {
                            updateStatus(ModelRuntimeStatus.UNLOADED, lastError = null)
                        }
                    }
                } else if (cur != ModelRuntimeStatus.LOADING && cur != ModelRuntimeStatus.GENERATING) {
                    if (nativeHandle == 0L) {
                        updateStatus(ModelRuntimeStatus.NOT_READY, loadProgress = 0f, modelRamBytes = 0L)
                    }
                }
            }
        }
    }

    private fun initialTelemetry(): IntelligenceTelemetry {
        val rss = ProcessMemoryReader.readRssBytes()
        return when {
            !modelManager.state.value.isInstalled -> IntelligenceTelemetry(
                status = ModelRuntimeStatus.NOT_READY,
                processRamBytes = rss,
            )
            !LlamaBridge.isNativeAvailable -> IntelligenceTelemetry(
                status = ModelRuntimeStatus.ERROR,
                processRamBytes = rss,
                lastError = LlamaBridge.loadError ?: "libaether_llama.so is unavailable on this device ABI",
            )
            else -> IntelligenceTelemetry(
                status = ModelRuntimeStatus.UNLOADED,
                processRamBytes = rss,
            )
        }
    }

    fun refreshRamTelemetry() {
        val rss = ProcessMemoryReader.readRssBytes()
        val modelRam = if (nativeHandle != 0L && LlamaBridge.isNativeAvailable) {
            runCatching { LlamaBridge.nativeGetModelRamDeltaBytes(nativeHandle) }.getOrDefault(0L)
        } else 0L
        _telemetry.update { it.copy(processRamBytes = rss, modelRamBytes = modelRam) }
    }

    /**
     * Explicitly loads Qwen2.5-0.5B into memory on the low-priority background thread.
     * Automatically schedules the 60-second idle unload timer once ready.
     */
    suspend fun loadModel(): Result<Long> = withContext(inferenceDispatcher) {
        loadMutex.withLock {
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
            if (nativeHandle != 0L) {
                scheduleIdleUnload()
                return@withLock Result.success(nativeHandle)
            }
            if (!modelManager.state.value.isInstalled || !modelManager.modelFile.exists()) {
                val msg = "Model file is not downloaded yet"
                updateStatus(ModelRuntimeStatus.ERROR, lastError = msg, loadProgress = 0f)
                return@withLock Result.failure(IllegalStateException(msg))
            }
            if (!LlamaBridge.isNativeAvailable) {
                val msg = LlamaBridge.loadError ?: "libaether_llama.so is unavailable on this device ABI"
                updateStatus(ModelRuntimeStatus.ERROR, lastError = msg, loadProgress = 0f)
                return@withLock Result.failure(IllegalStateException(msg))
            }

            cancelLoadRequested = false
            idleUnloadJob?.cancel()
            val handle = ensureLoadedLocked(modelManager.modelFile)
            if (handle != 0L) {
                scheduleIdleUnload()
                Result.success(handle)
            } else {
                val err = _telemetry.value.lastError ?: "Failed to load Qwen2.5-0.5B model"
                Result.failure(IllegalStateException(err))
            }
        }
    }

    suspend fun rankCandidates(
        currentSong: CandidateSong?,
        profile: ListeningTasteProfile,
        candidates: List<CandidateSong>,
        useOfflineLlm: Boolean = true,
    ): RankedRecommendations {
        val cleanCandidates = candidates
            .distinctBy { it.id }
            .filterNot { it.id in profile.excludedIds }
        if (cleanCandidates.isEmpty()) {
            return RankedRecommendations(emptyList(), RankingEngineUsed.STANDARD_LOCAL)
        }

        val cacheKey = "${profile.cacheKey(currentSong?.id)}_${cleanCandidates.take(10).joinToString(",") { it.id }}_$useOfflineLlm"
        val now = System.currentTimeMillis()
        synchronized(cacheLock) {
            val cached = recCache[cacheKey]
            if (cached != null && now - cached.createdAtMs < CACHE_TTL_MS) {
                return cached.result.copy(cached = true)
            }
        }

        val modelInstalled = modelManager.state.value.isInstalled && modelManager.modelFile.exists()
        val result = when {
            !useOfflineLlm || !modelInstalled -> RankedRecommendations(
                orderedIds = IntelligencePrompting.rankHeuristic(currentSong, profile, cleanCandidates),
                engineUsed = RankingEngineUsed.STANDARD_LOCAL,
            )

            !LlamaBridge.isNativeAvailable -> {
                val err = LlamaBridge.loadError ?: "libaether_llama.so is unavailable on this device ABI"
                updateStatus(
                    ModelRuntimeStatus.ERROR,
                    lastError = err,
                    lastInferenceEngine = RankingEngineUsed.STANDARD_LOCAL,
                    lastFallbackReason = err,
                )
                RankedRecommendations(
                    orderedIds = IntelligencePrompting.rankHeuristic(currentSong, profile, cleanCandidates),
                    engineUsed = RankingEngineUsed.STANDARD_LOCAL,
                    fallbackReason = err,
                )
            }

            else -> {
                runCatching {
                    runQwenRanking(currentSong, profile, cleanCandidates)
                }.getOrElse { t ->
                    val err = t.message ?: "Unexpected inference failure"
                    updateStatus(
                        ModelRuntimeStatus.ERROR,
                        lastError = err,
                        lastInferenceEngine = RankingEngineUsed.STANDARD_LOCAL,
                        lastFallbackReason = err,
                    )
                    RankedRecommendations(
                        orderedIds = IntelligencePrompting.rankHeuristic(currentSong, profile, cleanCandidates),
                        engineUsed = RankingEngineUsed.STANDARD_LOCAL,
                        fallbackReason = err,
                    )
                }
            }
        }

        // Only cache genuine Qwen results or intentional Standard Local mode — never cache error fallbacks
        // so the next request genuinely retries Qwen instead of staying stuck on a fallback!
        if (result.fallbackReason == null) {
            synchronized(cacheLock) {
                recCache[cacheKey] = CacheEntry(result, now)
            }
        }
        return result
    }

    private suspend fun runQwenRanking(
        currentSong: CandidateSong?,
        profile: ListeningTasteProfile,
        candidates: List<CandidateSong>,
    ): RankedRecommendations = withContext(inferenceDispatcher) {
        loadMutex.withLock {
            idleUnloadJob?.cancel()
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }

            val topSubset = candidates.take(10)
            val remainder = candidates.drop(10).map { it.id }

            val handle = if (nativeHandle != 0L) {
                nativeHandle
            } else {
                cancelLoadRequested = false
                ensureLoadedLocked(modelManager.modelFile)
            }
            if (handle == 0L) {
                val err = _telemetry.value.lastError ?: "Model failed to load"
                updateStatus(
                    ModelRuntimeStatus.ERROR,
                    lastError = err,
                    lastInferenceEngine = RankingEngineUsed.STANDARD_LOCAL,
                    lastFallbackReason = err,
                )
                return@withLock RankedRecommendations(
                    orderedIds = IntelligencePrompting.rankHeuristic(currentSong, profile, candidates),
                    engineUsed = RankingEngineUsed.STANDARD_LOCAL,
                    fallbackReason = err,
                )
            }

            updateStatus(
                ModelRuntimeStatus.GENERATING,
                lastError = null,
                idleUnloadSecondsRemaining = null,
            )
            val prompt = IntelligencePrompting.buildRankingPrompt(currentSong, profile, topSubset)
            val encoded = LlamaBridge.nativeGenerateWithStats(handle, prompt, maxTokens = 48, temperature = 0.0f)
            val gen = NativeGenerationResult.parse(encoded)
            val rssAfter = ProcessMemoryReader.readRssBytes()
            val modelRam = runCatching { LlamaBridge.nativeGetModelRamDeltaBytes(handle) }.getOrDefault(0L)

            if (nativeHandle == 0L || gen.aborted) {
                val targetStatus = if (nativeHandle == 0L) ModelRuntimeStatus.UNLOADED else ModelRuntimeStatus.READY
                updateStatus(
                    targetStatus,
                    processRamBytes = rssAfter,
                    modelRamBytes = modelRam,
                    lastFallbackReason = gen.errorMessage ?: "Generation stopped",
                )
                if (nativeHandle != 0L) scheduleIdleUnload()
                return@withLock RankedRecommendations(
                    orderedIds = IntelligencePrompting.rankHeuristic(currentSong, profile, candidates),
                    engineUsed = RankingEngineUsed.STANDARD_LOCAL,
                    fallbackReason = gen.errorMessage ?: "Generation stopped",
                )
            }

            if (!gen.ok || gen.output.isBlank()) {
                val err = gen.errorMessage ?: "Qwen returned empty output"
                updateStatus(
                    ModelRuntimeStatus.ERROR,
                    processRamBytes = rssAfter,
                    modelRamBytes = modelRam,
                    generationTimeMs = gen.totalTimeMs,
                    promptEvalTimeMs = gen.prefillTimeMs,
                    decodeTimeMs = gen.decodeTimeMs,
                    promptTokens = gen.promptTokens,
                    generatedTokens = gen.generatedTokens,
                    inferenceTokensPerSec = gen.tokensPerSec.takeIf { it > 0f },
                    lastError = err,
                    lastInferenceEngine = RankingEngineUsed.STANDARD_LOCAL,
                    lastFallbackReason = err,
                )
                scheduleIdleUnload()
                return@withLock RankedRecommendations(
                    orderedIds = IntelligencePrompting.rankHeuristic(currentSong, profile, candidates),
                    engineUsed = RankingEngineUsed.STANDARD_LOCAL,
                    fallbackReason = err,
                )
            }

            val indices = IntelligencePrompting.parseRankedIndices(gen.output, topSubset.size)
            val rankedIds = indices.map { topSubset[it].id } + remainder
            val formattedOut = "[${gen.output.trim().trimStart('[')}"

            _telemetry.update {
                it.copy(
                    status = ModelRuntimeStatus.READY,
                    inferenceTokensPerSec = gen.tokensPerSec,
                    generationTimeMs = gen.totalTimeMs,
                    promptEvalTimeMs = gen.prefillTimeMs,
                    decodeTimeMs = gen.decodeTimeMs,
                    promptTokens = gen.promptTokens,
                    generatedTokens = gen.generatedTokens,
                    processRamBytes = rssAfter,
                    modelRamBytes = modelRam,
                    lastRawOutput = formattedOut,
                    lastError = null,
                    lastInferenceEngine = RankingEngineUsed.QWEN_OFFLINE,
                    lastFallbackReason = null,
                )
            }
            _runtimeStatus.value = ModelRuntimeStatus.READY
            scheduleIdleUnload()

            RankedRecommendations(
                orderedIds = rankedIds,
                engineUsed = RankingEngineUsed.QWEN_OFFLINE,
                rawOutput = formattedOut,
                tokensPerSec = gen.tokensPerSec,
                generationTimeMs = gen.totalTimeMs,
            )
        }
    }

    private fun ensureLoadedLocked(file: File): Long {
        if (nativeHandle != 0L) return nativeHandle
        if (!LlamaBridge.isNativeAvailable || !file.exists()) return 0L

        val loadStartMs = System.currentTimeMillis()
        updateStatus(
            ModelRuntimeStatus.LOADING,
            loadProgress = 0.02f,
            lastError = null,
            idleUnloadSecondsRemaining = null,
            processRamBytes = ProcessMemoryReader.readRssBytes(),
        )
        val listener = object : LoadProgressListener {
            override fun onProgress(progress: Float) {
                val clamped = progress.coerceIn(0f, 1f)
                _telemetry.update { it.copy(loadProgress = clamped) }
            }
        }
        val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 2)
        val loaded = LlamaBridge.nativeLoadModel(
            path = file.absolutePath,
            nCtx = 512,
            nThreads = threads,
            progressListener = listener,
        )
        val elapsedMs = (System.currentTimeMillis() - loadStartMs).coerceAtLeast(1L)
        val rssAfter = ProcessMemoryReader.readRssBytes()

        if (loaded == 0L || cancelLoadRequested) {
            if (loaded != 0L) {
                LlamaBridge.nativeFreeModel(loaded)
            }
            nativeHandle = 0L
            if (cancelLoadRequested) {
                cancelLoadRequested = false
                updateStatus(
                    ModelRuntimeStatus.UNLOADED,
                    loadProgress = 0f,
                    modelRamBytes = 0L,
                    processRamBytes = rssAfter,
                    lastError = null,
                )
            } else {
                val nativeErr = runCatching { LlamaBridge.nativeGetLastError() }.getOrDefault("")
                    .ifBlank { "Failed to load GGUF model" }
                updateStatus(
                    ModelRuntimeStatus.ERROR,
                    loadProgress = 0f,
                    modelRamBytes = 0L,
                    processRamBytes = rssAfter,
                    lastError = nativeErr,
                )
            }
            return 0L
        }

        nativeHandle = loaded
        val modelRam = runCatching { LlamaBridge.nativeGetModelRamDeltaBytes(loaded) }.getOrDefault(0L)
        _telemetry.update {
            it.copy(
                status = ModelRuntimeStatus.READY,
                loadProgress = 1f,
                loadTimeMs = elapsedMs,
                processRamBytes = rssAfter,
                modelRamBytes = modelRam,
                lastError = null,
            )
        }
        _runtimeStatus.value = ModelRuntimeStatus.READY
        return loaded
    }

    private fun scheduleIdleUnload() {
        idleUnloadJob?.cancel()
        idleUnloadJob = scope.launch {
            var remainingSec = (IDLE_UNLOAD_TIMEOUT_MS / 1000L).toInt()
            while (remainingSec > 0 && nativeHandle != 0L) {
                _telemetry.update { it.copy(idleUnloadSecondsRemaining = remainingSec) }
                delay(1_000L)
                remainingSec--
            }
            if (nativeHandle != 0L) {
                unloadModel()
            }
        }
    }

    fun stopActiveInference() {
        val h = nativeHandle
        if (h != 0L && LlamaBridge.isNativeAvailable) {
            LlamaBridge.nativeStopGeneration(h)
        }
    }

    fun unloadModel() {
        idleUnloadJob?.cancel()
        idleUnloadJob = null
        if (_telemetry.value.status == ModelRuntimeStatus.LOADING) {
            cancelLoadRequested = true
            if (LlamaBridge.isNativeAvailable) {
                runCatching { LlamaBridge.nativeCancelLoad() }
            }
        }
        val h = nativeHandle
        if (h != 0L) {
            nativeHandle = 0L
            if (LlamaBridge.isNativeAvailable) {
                LlamaBridge.nativeStopGeneration(h)
                LlamaBridge.nativeFreeModel(h)
            }
        }
        val nextStatus = when {
            !modelManager.state.value.isInstalled -> ModelRuntimeStatus.NOT_READY
            !LlamaBridge.isNativeAvailable -> ModelRuntimeStatus.ERROR
            else -> ModelRuntimeStatus.UNLOADED
        }
        val rssAfter = ProcessMemoryReader.readRssBytes()
        _telemetry.update {
            it.copy(
                status = nextStatus,
                loadProgress = 0f,
                modelRamBytes = 0L,
                processRamBytes = rssAfter,
                idleUnloadSecondsRemaining = null,
                lastError = if (!LlamaBridge.isNativeAvailable) {
                    LlamaBridge.loadError ?: "Native library unavailable"
                } else {
                    null
                },
            )
        }
        _runtimeStatus.value = nextStatus
    }

    fun clearCache() {
        synchronized(cacheLock) {
            recCache.clear()
        }
    }

    private fun updateStatus(
        status: ModelRuntimeStatus,
        loadProgress: Float = _telemetry.value.loadProgress,
        processRamBytes: Long = _telemetry.value.processRamBytes,
        modelRamBytes: Long = _telemetry.value.modelRamBytes,
        generationTimeMs: Long? = _telemetry.value.generationTimeMs,
        promptEvalTimeMs: Long? = _telemetry.value.promptEvalTimeMs,
        decodeTimeMs: Long? = _telemetry.value.decodeTimeMs,
        promptTokens: Int = _telemetry.value.promptTokens,
        generatedTokens: Int = _telemetry.value.generatedTokens,
        inferenceTokensPerSec: Float? = _telemetry.value.inferenceTokensPerSec,
        lastError: String? = _telemetry.value.lastError,
        lastInferenceEngine: RankingEngineUsed? = _telemetry.value.lastInferenceEngine,
        lastFallbackReason: String? = _telemetry.value.lastFallbackReason,
        idleUnloadSecondsRemaining: Int? = _telemetry.value.idleUnloadSecondsRemaining,
    ) {
        _telemetry.update {
            it.copy(
                status = status,
                loadProgress = loadProgress,
                processRamBytes = processRamBytes,
                modelRamBytes = modelRamBytes,
                generationTimeMs = generationTimeMs,
                promptEvalTimeMs = promptEvalTimeMs,
                decodeTimeMs = decodeTimeMs,
                promptTokens = promptTokens,
                generatedTokens = generatedTokens,
                inferenceTokensPerSec = inferenceTokensPerSec,
                lastError = lastError,
                lastInferenceEngine = lastInferenceEngine,
                lastFallbackReason = lastFallbackReason,
                idleUnloadSecondsRemaining = idleUnloadSecondsRemaining,
            )
        }
        _runtimeStatus.value = status
    }

    companion object {
        private const val CACHE_TTL_MS = 30L * 60L * 1000L
        const val IDLE_UNLOAD_TIMEOUT_MS = 60_000L // Free ~450MB RAM promptly when idle
    }
}
