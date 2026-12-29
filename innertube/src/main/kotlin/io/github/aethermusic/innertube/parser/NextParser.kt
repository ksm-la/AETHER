package io.github.aethermusic.innertube.parser

import io.github.aethermusic.innertube.model.MediaItemType
import io.github.aethermusic.innertube.model.MediaTrack
import io.github.aethermusic.innertube.model.NextQueueResult
import io.github.aethermusic.innertube.model.RawLyricLine
import io.github.aethermusic.innertube.model.RemoteLyricsPayload
import io.github.aethermusic.innertube.parser.JsonNav.arr
import io.github.aethermusic.innertube.parser.JsonNav.long
import io.github.aethermusic.innertube.parser.JsonNav.obj
import io.github.aethermusic.innertube.parser.JsonNav.parseDurationToMs
import io.github.aethermusic.innertube.parser.JsonNav.path
import io.github.aethermusic.innertube.parser.JsonNav.runsText
import io.github.aethermusic.innertube.parser.JsonNav.simpleText
import io.github.aethermusic.innertube.parser.JsonNav.str
import kotlinx.serialization.json.JsonObject

object NextParser {
    fun parseNext(root: JsonObject): NextQueueResult {
        val tabs = root.path(
            "contents",
            "singleColumnMusicWatchNextResultsRenderer",
            "tabbedRenderer",
            "watchNextTabbedResultsRenderer",
            "tabs",
        ).arr() ?: return NextQueueResult(tracks = emptyList())

        var lyricsBrowseId: String? = null
        val tracks = mutableListOf<MediaTrack>()
        var continuation: String? = null

        for (tabElement in tabs) {
            val tab = tabElement.obj()?.get("tabRenderer").obj() ?: continue
            val tabTitle = tab["title"].str()?.lowercase().orEmpty()
            val tabBrowseId = tab.path("endpoint", "browseEndpoint", "browseId").str()

            if (lyricsBrowseId == null && (tabTitle.contains("lyric") || tabBrowseId?.startsWith("MPLYt") == true)) {
                lyricsBrowseId = tabBrowseId
            }

            val queueRenderer = tab.path("content", "musicQueueRenderer", "content", "playlistPanelRenderer").obj()
                ?: continue

            val items = queueRenderer["contents"].arr().orEmpty()
            for (itemElement in items) {
                val renderer = itemElement.obj()?.get("playlistPanelVideoRenderer").obj() ?: continue
                val videoId = renderer["videoId"].str() ?: continue
                val title = renderer.runsText("title") ?: continue
                val byline = renderer.path("longBylineText", "runs").arr()
                    ?: renderer.path("shortBylineText", "runs").arr()
                val bylineParts = byline
                    ?.mapNotNull { it.obj()?.get("text").str()?.trim() }
                    ?.filter { it.isNotEmpty() && it != "•" }
                    .orEmpty()
                val artist = bylineParts.firstOrNull().orEmpty()
                val album = bylineParts.getOrNull(1)?.takeUnless { it.all(Char::isDigit) }
                val durationText = renderer.simpleText("lengthText")
                val artwork = ThumbnailHelper.pickBestUrl(
                    renderer.path("thumbnail", "thumbnails").arr(),
                )

                val artistId = byline?.firstNotNullOfOrNull { run ->
                    run.obj()?.path("navigationEndpoint", "browseEndpoint", "browseId").str()
                        ?.takeIf { it.startsWith("UC") }
                }

                tracks += MediaTrack(
                    id = videoId,
                    title = title,
                    artist = artist,
                    album = album,
                    durationText = durationText,
                    durationMs = parseDurationToMs(durationText),
                    artworkUrl = artwork,
                    type = MediaItemType.SONG,
                    artistId = artistId,
                    channelId = artistId,
                )
            }

            continuation = queueRenderer["continuations"].arr()
                ?.firstOrNull().obj()
                ?.path("nextRadioContinuationData", "continuation").str()
                ?: queueRenderer["continuations"].arr()
                    ?.firstOrNull().obj()
                    ?.path("nextContinuationData", "continuation").str()
        }

        return NextQueueResult(
            tracks = tracks,
            lyricsBrowseId = lyricsBrowseId,
            continuation = continuation,
        )
    }

    fun parseLyricsBrowse(browseId: String, root: JsonObject): RemoteLyricsPayload {
        // Attempt timed lyrics shelf first
        val timedData = root.path("contents", "elementRenderer", "newElement", "type", "componentType", "model", "timedLyricsModel", "lyricsData").obj()
        if (timedData != null) {
            val source = timedData["sourceMessage"].str()
            val lines = timedData["timedLyricsData"].arr().orEmpty().mapNotNull { entry ->
                val obj = entry.obj() ?: return@mapNotNull null
                val text = obj["lyricLine"].str() ?: return@mapNotNull null
                val cue = obj["cueRange"].obj()
                RawLyricLine(
                    text = text,
                    startTimeMs = cue?.get("startTimeMilliseconds").long(),
                    endTimeMs = cue?.get("endTimeMilliseconds").long(),
                )
            }
            if (lines.isNotEmpty()) {
                return RemoteLyricsPayload(
                    browseId = browseId,
                    source = source,
                    plainText = lines.joinToString("\n") { it.text },
                    timedLines = lines,
                )
            }
        }

        // Fall back to plain description shelf lyrics
        val sections = root.path("contents", "sectionListRenderer", "contents").arr().orEmpty()
        for (section in sections) {
            val shelf = section.obj()?.get("musicDescriptionShelfRenderer").obj() ?: continue
            val plain = shelf.runsText("description") ?: shelf.simpleText("description")
            val source = shelf.runsText("footer") ?: shelf.simpleText("footer")
            if (!plain.isNullOrBlank()) {
                return RemoteLyricsPayload(
                    browseId = browseId,
                    source = source,
                    plainText = plain,
                )
            }
        }

        return RemoteLyricsPayload(browseId = browseId)
    }
}
