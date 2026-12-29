package io.github.aethermusic.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class SkipSegment(
    val id: String,
    val category: String,
    val startMs: Long,
    val endMs: Long,
) {
    val isValid: Boolean
        get() = startMs >= 0L && endMs > startMs + 500L
}

/**
 * Pure parser and lookup helper for SponsorBlock skip segments
 * (`sponsor`, `intro`, `outro`, `selfpromo`, `music_offtopic`).
 */
object SponsorBlockParser {
    private val json = Json { ignoreUnknownKeys = true }
    const val CATEGORY_SPONSOR = "sponsor"
    const val CATEGORY_INTRO = "intro"
    const val CATEGORY_OUTRO = "outro"
    const val CATEGORY_SELFPROMO = "selfpromo"
    const val CATEGORY_MUSIC_OFFTOPIC = "music_offtopic"

    val ALL_CATEGORIES: Set<String> = setOf(
        CATEGORY_SPONSOR,
        CATEGORY_INTRO,
        CATEGORY_OUTRO,
        CATEGORY_SELFPROMO,
        CATEGORY_MUSIC_OFFTOPIC,
    )

    fun noticeForCategory(category: String): String = when (category) {
        CATEGORY_SPONSOR -> "Skipped sponsor"
        CATEGORY_INTRO -> "Skipped intro"
        CATEGORY_OUTRO -> "Skipped outro"
        CATEGORY_SELFPROMO -> "Skipped self-promo"
        else -> "Skipped non-music segment"
    }

    fun parseSegments(
        rawJson: String,
        allowedCategories: Set<String> = setOf(CATEGORY_MUSIC_OFFTOPIC),
    ): List<SkipSegment> {
        val array: JsonArray = runCatching { json.parseToJsonElement(rawJson).jsonArray }
            .getOrNull() ?: return emptyList()

        return array.mapNotNull { element ->
            val obj: JsonObject = element as? JsonObject ?: return@mapNotNull null
            val category = runCatching { obj["category"]?.jsonPrimitive?.content }.getOrNull()
                ?: return@mapNotNull null
            if (category !in allowedCategories) return@mapNotNull null

            val range = runCatching { obj["segment"]?.jsonArray }.getOrNull() ?: return@mapNotNull null
            if (range.size < 2) return@mapNotNull null

            val startSec = runCatching { range[0].jsonPrimitive.doubleOrNull }.getOrNull()
                ?: return@mapNotNull null
            val endSec = runCatching { range[1].jsonPrimitive.doubleOrNull }.getOrNull()
                ?: return@mapNotNull null
            if (!startSec.isFinite() || !endSec.isFinite()) return@mapNotNull null

            val startMs = (startSec * 1000.0).toLong()
            val endMs = (endSec * 1000.0).toLong()
            val uuid = runCatching { obj["UUID"]?.jsonPrimitive?.content }.getOrNull()
                ?: "${category}_${startMs}_$endMs"

            SkipSegment(
                id = uuid,
                category = category,
                startMs = startMs,
                endMs = endMs,
            ).takeIf { it.isValid }
        }.sortedBy { it.startMs }
    }

    /**
     * Returns the first unskipped segment containing [positionMs], or null if playback
     * is currently outside all unskipped segments.
     */
    fun findSegmentToSkip(
        segments: List<SkipSegment>,
        positionMs: Long,
        alreadySkippedIds: Set<String>,
    ): SkipSegment? {
        return segments.firstOrNull { seg ->
            seg.id !in alreadySkippedIds && positionMs in seg.startMs until (seg.endMs - 400L)
        }
    }
}

/**
 * Lightweight client querying the public SponsorBlock API for skip segments.
 */
class SponsorBlockClient {
    private val cache = ConcurrentHashMap<String, List<SkipSegment>>()
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    suspend fun fetchSkipSegments(
        trackId: String,
        categories: Set<String> = SponsorBlockParser.ALL_CATEGORIES,
    ): List<SkipSegment> {
        val cacheKey = "${trackId}_${categories.sorted().joinToString(",")}"
        cache[cacheKey]?.let { return it }
        return withContext(Dispatchers.IO) {
            val catJson = categories.joinToString(prefix = "[", postfix = "]") { "\"$it\"" }
            val encodedCategories = URLEncoder.encode(catJson, "UTF-8")
            val encodedId = URLEncoder.encode(trackId, "UTF-8")
            val url = "https://sponsor.ajay.app/api/skipSegments?videoID=$encodedId&categories=$encodedCategories"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Aether/1.0")
                .build()

            val parsed = runCatching {
                httpClient.newCall(request).execute().use { response ->
                    when (response.code) {
                        200 -> response.body?.string()
                            ?.let { SponsorBlockParser.parseSegments(it, categories) }
                            .orEmpty()
                        404 -> emptyList()
                        else -> emptyList()
                    }
                }
            }.getOrDefault(emptyList())

            cache[cacheKey] = parsed
            parsed
        }
    }

    suspend fun fetchNonMusicSegments(trackId: String): List<SkipSegment> {
        return fetchSkipSegments(trackId, SponsorBlockParser.ALL_CATEGORIES)
    }

    fun clearCache() {
        cache.clear()
    }
}
