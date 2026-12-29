package io.github.aethermusic.lyrics

import io.github.aethermusic.lyrics.model.LyricLine
import io.github.aethermusic.lyrics.model.LyricWord
import io.github.aethermusic.lyrics.model.LyricsDocument
import io.github.aethermusic.lyrics.model.LyricsSource

/**
 * Pure parser for plain text, standard LRC ([mm:ss.xx]), multi-tag lines,
 * and enhanced word-by-word (<mm:ss.xx>) karaoke lyrics.
 */
object LrcParser {
    private val lineTagRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val wordTagRegex = Regex("""<(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?>([^<]*)""")
    private val offsetRegex = Regex("""^\[offset:\s*(-?\d+)\s*]$""", RegexOption.IGNORE_CASE)

    fun parse(
        trackId: String,
        lrcText: String,
        source: LyricsSource = LyricsSource.LRCLIB,
        attribution: String? = null,
    ): LyricsDocument {
        val rawLines = lrcText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        var offsetMs = 0L
        val parsedLines = mutableListOf<LyricLine>()

        for (rawLine in rawLines) {
            offsetRegex.matchEntire(rawLine)?.let { match ->
                offsetMs = match.groupValues[1].toLongOrNull() ?: 0L
                continue
            }

            val lineMatches = lineTagRegex.findAll(rawLine).toList()
            if (lineMatches.isEmpty()) {
                // Skip metadata tags like [ar:...], [ti:...], [al:...], [by:...]
                if (rawLine.startsWith("[") && rawLine.endsWith("]") && rawLine.contains(':')) {
                    continue
                }
                continue
            }

            val afterTags = rawLine.substring(lineMatches.last().range.last + 1).trim()
            val words = parseWordTimestamps(afterTags, offsetMs)
            val plainLineText = if (words.isNotEmpty()) {
                words.joinToString(" ") { it.text }.replace(Regex("""\s+"""), " ").trim()
            } else {
                afterTags
            }

            for (tag in lineMatches) {
                val startMs = (toMillis(
                    tag.groupValues[1],
                    tag.groupValues[2],
                    tag.groupValues[3],
                ) + offsetMs).coerceAtLeast(0L)

                parsedLines += LyricLine(
                    text = plainLineText,
                    startTimeMs = startMs,
                    words = if (lineMatches.size == 1) words else emptyList(),
                )
            }
        }

        if (parsedLines.isEmpty()) {
            return LyricsDocument(
                trackId = trackId,
                source = source,
                attribution = attribution,
                plainText = lrcText.trim().ifBlank { null },
            )
        }

        val sorted = parsedLines.sortedBy { it.startTimeMs ?: 0L }.mapIndexed { index, line ->
            val nextStart = parsedLines.sortedBy { it.startTimeMs ?: 0L }
                .getOrNull(index + 1)?.startTimeMs
            line.copy(endTimeMs = nextStart)
        }

        return LyricsDocument(
            trackId = trackId,
            source = source,
            attribution = attribution,
            lines = sorted,
            plainText = sorted.joinToString("\n") { it.text },
        )
    }

    private fun parseWordTimestamps(text: String, offsetMs: Long): List<LyricWord> {
        val matches = wordTagRegex.findAll(text).toList()
        if (matches.isEmpty()) return emptyList()

        val rawWords = matches.mapNotNull { match ->
            val wordText = match.groupValues[4].trim()
            if (wordText.isEmpty()) return@mapNotNull null
            val startMs = (toMillis(
                match.groupValues[1],
                match.groupValues[2],
                match.groupValues[3],
            ) + offsetMs).coerceAtLeast(0L)
            wordText to startMs
        }

        return rawWords.mapIndexed { index, (word, startMs) ->
            val nextStart = rawWords.getOrNull(index + 1)?.second
            LyricWord(
                text = word,
                startTimeMs = startMs,
                endTimeMs = nextStart,
            )
        }
    }

    private fun toMillis(minutes: String, seconds: String, fraction: String): Long {
        val mins = minutes.toLongOrNull() ?: 0L
        val secs = seconds.toLongOrNull() ?: 0L
        val millis = when (fraction.length) {
            0 -> 0L
            1 -> (fraction.toLongOrNull() ?: 0L) * 100L
            2 -> (fraction.toLongOrNull() ?: 0L) * 10L
            else -> fraction.take(3).toLongOrNull() ?: 0L
        }
        return mins * 60_000L + secs * 1_000L + millis
    }
}
