package io.github.aethermusic.lyrics.model

import kotlinx.serialization.Serializable

@Serializable
enum class LyricsSource {
    REMOTE_CATALOG,
    LRCLIB,
    NONE,
}

@Serializable
data class LyricWord(
    val text: String,
    val startTimeMs: Long,
    val endTimeMs: Long? = null,
)

@Serializable
data class LyricLine(
    val text: String,
    val startTimeMs: Long? = null,
    val endTimeMs: Long? = null,
    val words: List<LyricWord> = emptyList(),
) {
    val hasWordSync: Boolean
        get() = words.isNotEmpty()
}

@Serializable
data class LyricsDocument(
    val trackId: String,
    val source: LyricsSource = LyricsSource.NONE,
    val attribution: String? = null,
    val lines: List<LyricLine> = emptyList(),
    val plainText: String? = null,
) {
    val isSynced: Boolean
        get() = lines.any { it.startTimeMs != null }

    val hasWordSync: Boolean
        get() = lines.any { it.hasWordSync }

    val isEmpty: Boolean
        get() = lines.isEmpty() && plainText.isNullOrBlank()
}

data class LyricsQuery(
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long? = null,
)

/**
 * Decoupled interface allowing :lyrics to query catalog lyrics without depending on :innertube.
 */
fun interface RemoteLyricsSource {
    suspend fun fetchLyrics(trackId: String): LyricsDocument?
}
