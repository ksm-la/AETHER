package io.github.aethermusic.app.shorts

import io.github.aethermusic.app.data.db.HistoryEntryEntity
import io.github.aethermusic.app.data.db.LikedTrackEntity
import io.github.aethermusic.app.data.db.SubscribedChannelEntity
import io.github.aethermusic.innertube.model.MediaTrack

data class ShortsLanguageOption(
    val code: String,
    val label: String,
    val queryHint: String,
    val keywords: Set<String> = emptySet(),
) {
    companion object {
        val ALL_OPTIONS: List<ShortsLanguageOption> = listOf(
            ShortsLanguageOption("en", "English", "english trending", setOf("english")),
            ShortsLanguageOption("hi", "Hindi", "hindi trending", setOf("hindi", "bollywood", "desi")),
            ShortsLanguageOption("pa", "Punjabi", "punjabi trending", setOf("punjabi", "punjab", "bhangra")),
            ShortsLanguageOption("ta", "Tamil", "tamil trending", setOf("tamil", "kollywood")),
            ShortsLanguageOption("te", "Telugu", "telugu trending", setOf("telugu", "tollywood")),
            ShortsLanguageOption("ml", "Malayalam", "malayalam trending", setOf("malayalam", "mollywood")),
            ShortsLanguageOption("bn", "Bengali", "bengali trending", setOf("bengali", "bangla")),
            ShortsLanguageOption("mr", "Marathi", "marathi trending", setOf("marathi")),
            ShortsLanguageOption("es", "Spanish", "spanish trending", setOf("spanish", "espanol", "latino")),
            ShortsLanguageOption("ko", "Korean", "korean kpop trending", setOf("korean", "kpop")),
            ShortsLanguageOption("ja", "Japanese", "japanese anime trending", setOf("japanese", "anime", "jpop")),
        )

        fun byCode(code: String): ShortsLanguageOption? =
            ALL_OPTIONS.firstOrNull { it.code.equals(code, ignoreCase = true) }
    }
}

data class ShortsSignalProfile(
    val creatorScores: Map<String, Float> = emptyMap(),
    val channelIdScores: Map<String, Float> = emptyMap(),
    val topicScores: Map<String, Float> = emptyMap(),
    val preferredLanguageCodes: Set<String> = emptySet(),
    val watchedShortIds: Set<String> = emptySet(),
    val dismissedShortIds: Set<String> = emptySet(),
    val showLessCreators: Set<String> = emptySet(),
    val showLessTopics: Set<String> = emptySet(),
    val isPersonalized: Boolean = false,
)

data class ShortsFeedResult(
    val items: List<MediaTrack>,
    val isPersonalized: Boolean,
    val summaryLabel: String,
    val continuationToken: String? = null,
    val activeQuery: String = "#shorts",
)

/**
 * Pure, testable Shorts personalization engine that uses real Shorts signals
 * (view history, Shorts history, subscriptions/favourite creators, liked items,
 * and preferred languages) while honoring Pause History, Personalization,
 * Not Interested, and Show Less feedback and preventing repetitive feeds.
 */
object ShortsRecommendationEngine {

    private val STOP_WORDS = setOf(
        "the", "and", "for", "with", "that", "this", "from", "your", "have", "what",
        "when", "where", "which", "about", "into", "over", "after", "before", "just",
        "like", "video", "short", "shorts", "official", "full", "song", "music", "new",
        "best", "top", "trending", "viral", "part", "reel", "reels", "fyp", "subscribe",
        "youtube", "live", "hd", "4k", "feat", "ft", "vs", "how", "why", "who",
    )

    fun isLikelyShort(track: MediaTrack): Boolean {
        if (track.isShort) return true
        val dur = track.durationMs
        if (dur != null && dur in 1_000L..65_000L) return true
        val lowerTitle = track.title.lowercase()
        return lowerTitle.contains("#short") ||
            lowerTitle.contains("#shorts") ||
            lowerTitle.contains("youtube.com/shorts")
    }

    fun buildProfile(
        personalizationEnabled: Boolean,
        historyPaused: Boolean,
        shortsHistory: List<HistoryEntryEntity>,
        videoHistory: List<HistoryEntryEntity>,
        subscriptions: List<SubscribedChannelEntity>,
        likedTracks: List<LikedTrackEntity>,
        preferredLanguageCodes: Set<String>,
        dismissedShortIds: Set<String> = emptySet(),
        showLessCreators: Set<String> = emptySet(),
        showLessTopics: Set<String> = emptySet(),
    ): ShortsSignalProfile {
        val cleanDismissed = dismissedShortIds.map { it.trim() }.filter { it.isNotBlank() }.toSet()
        val cleanLessCreators = showLessCreators.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        val cleanLessTopics = showLessTopics.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()

        if (!personalizationEnabled) {
            return ShortsSignalProfile(
                dismissedShortIds = cleanDismissed,
                showLessCreators = cleanLessCreators,
                showLessTopics = cleanLessTopics,
                isPersonalized = false,
            )
        }

        val normalizedLangs = preferredLanguageCodes
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
            .toSet()

        val creatorScores = mutableMapOf<String, Float>()
        val channelIdScores = mutableMapOf<String, Float>()
        val topicScores = mutableMapOf<String, Float>()
        val watchedIds = mutableSetOf<String>()

        fun addCreator(name: String?, channelId: String?, weight: Float) {
            val cleanName = name?.trim()?.lowercase()?.takeIf {
                it.length >= 2 && it != "creator" && it != "shorts creator"
            }
            if (cleanName != null && cleanName !in cleanLessCreators) {
                creatorScores[cleanName] = (creatorScores[cleanName] ?: 0f) + weight
            }
            val cleanId = channelId?.trim()?.takeIf { it.isNotBlank() }
            if (cleanId != null && cleanId.lowercase() !in cleanLessCreators) {
                channelIdScores[cleanId] = (channelIdScores[cleanId] ?: 0f) + weight * 1.25f
            }
        }

        fun addTopics(title: String, weight: Float) {
            extractKeywords(title).forEach { kw ->
                if (kw !in cleanLessTopics) {
                    topicScores[kw] = (topicScores[kw] ?: 0f) + weight
                }
            }
        }

        subscriptions.take(40).forEach { sub ->
            addCreator(sub.name, sub.channelId, weight = 4.5f)
        }

        likedTracks.take(40).forEachIndexed { idx, liked ->
            val decay = (1f - idx * 0.015f).coerceAtLeast(0.4f)
            addCreator(liked.artist, null, weight = 2.6f * decay)
            addTopics(liked.title, weight = 1.4f * decay)
        }

        if (!historyPaused) {
            shortsHistory.take(50).forEachIndexed { idx, entry ->
                val decay = (1f - idx * 0.014f).coerceAtLeast(0.3f)
                watchedIds.add(entry.mediaId)
                addCreator(entry.artist, entry.channelId, weight = 3.2f * decay)
                addTopics(entry.title, weight = 2.0f * decay)
            }
            videoHistory.take(40).forEachIndexed { idx, entry ->
                val decay = (1f - idx * 0.016f).coerceAtLeast(0.3f)
                addCreator(entry.artist, entry.channelId, weight = 2.2f * decay)
                addTopics(entry.title, weight = 1.6f * decay)
            }
        }

        val hasSignals = creatorScores.isNotEmpty() ||
            channelIdScores.isNotEmpty() ||
            topicScores.isNotEmpty() ||
            normalizedLangs.isNotEmpty()

        return ShortsSignalProfile(
            creatorScores = creatorScores,
            channelIdScores = channelIdScores,
            topicScores = topicScores,
            preferredLanguageCodes = normalizedLangs,
            watchedShortIds = watchedIds,
            dismissedShortIds = cleanDismissed,
            showLessCreators = cleanLessCreators,
            showLessTopics = cleanLessTopics,
            isPersonalized = hasSignals,
        )
    }

    fun buildDiscoveryQueries(
        profile: ShortsSignalProfile,
        maxQueries: Int = 5,
    ): List<String> {
        if (!profile.isPersonalized) {
            return listOf("#shorts")
        }

        val queries = mutableListOf<String>()

        profile.preferredLanguageCodes
            .mapNotNull { ShortsLanguageOption.byCode(it) }
            .take(2)
            .forEach { lang -> queries.add("${lang.queryHint} #shorts") }

        profile.creatorScores.entries
            .sortedByDescending { it.value }
            .take(2)
            .forEach { (creator, _) -> queries.add("$creator #shorts") }

        val topTopics = profile.topicScores.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .take(3)
        if (topTopics.isNotEmpty()) {
            queries.add("${topTopics.take(2).joinToString(" ")} #shorts")
        }

        if (queries.size < maxQueries) {
            queries.add("#shorts")
        }

        return queries.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(maxQueries)
    }

    /**
     * Ranks, deduplicates (by ID and near-duplicate title), filters out Not Interested Shorts,
     * strongly demotes Show Less creators / topics / watched Shorts, and diversifies consecutive
     * items to prevent repetitive feeds.
     */
    fun rankCandidates(
        candidates: List<MediaTrack>,
        profile: ShortsSignalProfile,
    ): List<MediaTrack> {
        val seenTitleKeys = mutableSetOf<String>()
        val filtered = candidates
            .distinctBy { it.id }
            .filterNot { it.id in profile.dismissedShortIds }
            .filter { track ->
                val normTitle = normalizeTitleKey(track.title)
                if (normTitle.length >= 12) seenTitleKeys.add(normTitle) else true
            }

        val langKeywords = profile.preferredLanguageCodes
            .mapNotNull { ShortsLanguageOption.byCode(it)?.keywords }
            .flatten()
            .toSet()

        val scored = filtered.mapIndexed { originalIndex, track ->
            var score = 0f
            val artistKey = track.artist.trim().lowercase()
            val channelId = track.channelId?.trim()

            // Respect Show Less creators even when personalization is off.
            if (artistKey in profile.showLessCreators ||
                (!channelId.isNullOrBlank() && channelId.lowercase() in profile.showLessCreators)
            ) {
                score -= 28f
            }

            // Softly penalize topics from Not Interested / Show Less feedback.
            val titleTokens = extractKeywords(track.title)
            titleTokens.forEach { token ->
                if (token in profile.showLessTopics) score -= 6.5f
            }

            if (profile.isPersonalized) {
                if (!channelId.isNullOrBlank()) {
                    profile.channelIdScores[channelId]?.let { score += it * 2.0f }
                }
                profile.creatorScores[artistKey]?.let { score += it * 1.5f }
                if (artistKey.length >= 3 && artistKey != "shorts creator" && artistKey != "creator") {
                    profile.creatorScores.entries.firstOrNull { (k, _) ->
                        k != artistKey && (artistKey.contains(k) || k.contains(artistKey))
                    }?.let { score += it.value * 0.7f }
                }

                titleTokens.forEach { token ->
                    profile.topicScores[token]?.let { score += it * 1.2f }
                }

                val lowerTitle = track.title.lowercase()
                if (langKeywords.isNotEmpty() && langKeywords.any { lowerTitle.contains(it) || artistKey.contains(it) }) {
                    score += 3.5f
                }

                if ("hi" in profile.preferredLanguageCodes && containsDevanagari(track.title)) score += 3.0f
                if ("pa" in profile.preferredLanguageCodes && containsGurmukhi(track.title)) score += 3.5f
                if ("ta" in profile.preferredLanguageCodes && containsTamil(track.title)) score += 3.5f
                if ("te" in profile.preferredLanguageCodes && containsTelugu(track.title)) score += 3.5f
                if ("ko" in profile.preferredLanguageCodes && containsHangul(track.title)) score += 3.5f
                if ("ja" in profile.preferredLanguageCodes && containsJapanese(track.title)) score += 3.5f
            }

            // Prefer genuine Shorts over regular videos.
            if (track.isShort) score += 4.0f
            else if (isLikelyShort(track)) score += 1.5f

            // Strongly demote already-watched Shorts so fresh items always appear first.
            if (track.id in profile.watchedShortIds) score -= 50f

            score -= originalIndex * 0.01f
            track to score
        }.sortedByDescending { it.second }.map { it.first }

        return diversifyConsecutiveCreators(scored, maxInARow = 2)
    }

    /**
     * Prevents repetitive back-to-back runs from the same creator while preserving ranking order.
     */
    internal fun diversifyConsecutiveCreators(
        items: List<MediaTrack>,
        maxInARow: Int = 2,
    ): List<MediaTrack> {
        if (items.size <= maxInARow) return items
        val remaining = items.toMutableList()
        val result = ArrayList<MediaTrack>(items.size)
        var lastCreator = ""
        var runCount = 0

        while (remaining.isNotEmpty()) {
            val pickIdx = remaining.indexOfFirst { track ->
                val c = track.channelId ?: track.artist.trim().lowercase()
                c.isBlank() || c == "shorts creator" || c == "creator" || c != lastCreator || runCount < maxInARow
            }.takeIf { it >= 0 } ?: 0

            val chosen = remaining.removeAt(pickIdx)
            val c = chosen.channelId ?: chosen.artist.trim().lowercase()
            if (c.isNotBlank() && c != "shorts creator" && c != "creator" && c == lastCreator) {
                runCount++
            } else {
                lastCreator = c
                runCount = 1
            }
            result.add(chosen)
        }
        return result
    }

    internal fun extractKeywords(text: String): List<String> {
        return text.lowercase()
            .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
            .split(Regex("""\s+"""))
            .filter { it.length >= 3 && it !in STOP_WORDS && !it.all { ch -> ch.isDigit() } }
            .distinct()
            .take(8)
    }

    private fun normalizeTitleKey(title: String): String {
        return title.lowercase()
            .replace(Regex("""#\S+"""), "")
            .replace(Regex("""[^\p{L}\p{N}\s]"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(36)
    }

    private fun containsDevanagari(s: String): Boolean = s.any { it in '\u0900'..'\u097F' }
    private fun containsGurmukhi(s: String): Boolean = s.any { it in '\u0A00'..'\u0A7F' }
    private fun containsTamil(s: String): Boolean = s.any { it in '\u0B80'..'\u0BFF' }
    private fun containsTelugu(s: String): Boolean = s.any { it in '\u0C00'..'\u0C7F' }
    private fun containsHangul(s: String): Boolean = s.any { it in '\uAC00'..'\uD7AF' }
    private fun containsJapanese(s: String): Boolean =
        s.any { it in '\u3040'..'\u30FF' || it in '\u4E00'..'\u9FAF' }
}
