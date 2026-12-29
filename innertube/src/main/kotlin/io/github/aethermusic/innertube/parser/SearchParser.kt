package io.github.aethermusic.innertube.parser

import io.github.aethermusic.innertube.model.MediaItemType
import io.github.aethermusic.innertube.model.MediaTrack
import io.github.aethermusic.innertube.model.SearchFilter
import io.github.aethermusic.innertube.model.SearchResult
import io.github.aethermusic.innertube.parser.JsonNav.arr
import io.github.aethermusic.innertube.parser.JsonNav.obj
import io.github.aethermusic.innertube.parser.JsonNav.parseDurationToMs
import io.github.aethermusic.innertube.parser.JsonNav.path
import io.github.aethermusic.innertube.parser.JsonNav.str
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

object SearchParser {
    fun parseSearch(
        query: String,
        filter: SearchFilter,
        root: JsonObject,
    ): SearchResult {
        val sections = root.path("contents", "tabbedSearchResultsRenderer", "tabs").arr()
            ?.firstOrNull().obj()
            ?.path("tabRenderer", "content", "sectionListRenderer", "contents").arr()
            ?: return SearchResult(query = query, filter = filter, items = emptyList())

        val items = mutableListOf<MediaTrack>()
        var continuation: String? = null

        for (sectionElement in sections) {
            val shelf = sectionElement.obj()?.get("musicShelfRenderer").obj() ?: continue
            val rawContents = shelf["contents"].arr().orEmpty()
            for (entry in rawContents) {
                val renderer = entry.obj()?.get("musicResponsiveListItemRenderer").obj() ?: continue
                parseListItem(renderer, filter)?.let { items += it }
            }
            if (continuation == null) {
                continuation = shelf.path("continuations").arr()
                    ?.firstOrNull().obj()
                    ?.path("nextContinuationData", "continuation").str()
            }
        }

        return SearchResult(
            query = query,
            filter = filter,
            items = items,
            continuation = continuation,
        )
    }

    private fun parseListItem(item: JsonObject, filter: SearchFilter): MediaTrack? {
        val flexColumns = item["flexColumns"].arr() ?: return null
        val title = columnRuns(flexColumns, 0)?.joinToString("")?.trim()?.ifBlank { null }
            ?: return null

        val metaParts = columnRuns(flexColumns, 1)
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() && it != "•" }
            .orEmpty()

        val videoId = item.path("playlistItemData", "videoId").str()
            ?: item.path("navigationEndpoint", "watchEndpoint", "videoId").str()
            ?: item.path(
                "overlay",
                "musicItemThumbnailOverlayRenderer",
                "content",
                "musicPlayButtonRenderer",
                "playNavigationEndpoint",
                "watchEndpoint",
                "videoId",
            ).str()

        val browseId = item.path("navigationEndpoint", "browseEndpoint", "browseId").str()
        val playlistId = item.path("navigationEndpoint", "watchEndpoint", "playlistId").str()
            ?: browseId?.takeIf { it.startsWith("VL") }?.removePrefix("VL")

        val type = when {
            filter == SearchFilter.SONGS && !videoId.isNullOrBlank() -> MediaItemType.SONG
            filter == SearchFilter.ALBUMS -> MediaItemType.ALBUM
            filter == SearchFilter.ARTISTS -> MediaItemType.ARTIST
            filter == SearchFilter.PLAYLISTS -> MediaItemType.PLAYLIST
            !videoId.isNullOrBlank() -> MediaItemType.SONG
            browseId?.startsWith("MPRE") == true -> MediaItemType.ALBUM
            browseId?.startsWith("UC") == true -> MediaItemType.ARTIST
            else -> MediaItemType.PLAYLIST
        }

        val id = when (type) {
            MediaItemType.SONG, MediaItemType.VIDEO -> videoId ?: return null
            MediaItemType.ALBUM, MediaItemType.ARTIST, MediaItemType.CHANNEL -> browseId ?: videoId ?: return null
            MediaItemType.PLAYLIST -> playlistId ?: browseId ?: videoId ?: return null
        }

        val durationText = metaParts.lastOrNull()?.takeIf(::looksLikeDuration)
        val filteredMeta = if (durationText != null) metaParts.dropLast(1) else metaParts
        val artist = when (type) {
            MediaItemType.ARTIST, MediaItemType.CHANNEL -> filteredMeta.firstOrNull() ?: "Artist"
            MediaItemType.ALBUM -> filteredMeta.drop(1).firstOrNull() ?: filteredMeta.firstOrNull().orEmpty()
            MediaItemType.PLAYLIST -> filteredMeta.firstOrNull().orEmpty()
            MediaItemType.SONG, MediaItemType.VIDEO -> filteredMeta.firstOrNull().orEmpty()
        }
        val album = if (type == MediaItemType.SONG) filteredMeta.getOrNull(1) else null

        val metaRuns = flexColumns.getOrNull(1).obj()
            ?.path("musicResponsiveListItemFlexColumnRenderer", "text", "runs").arr()
        val artistId = if (type == MediaItemType.ARTIST || type == MediaItemType.CHANNEL) {
            browseId
        } else {
            metaRuns?.firstNotNullOfOrNull { run ->
                run.obj()?.path("navigationEndpoint", "browseEndpoint", "browseId").str()
                    ?.takeIf { it.startsWith("UC") }
            }
        }

        val artwork = ThumbnailHelper.pickBestUrl(
            item.path("thumbnail", "musicThumbnailRenderer", "thumbnail", "thumbnails").arr(),
        )

        return MediaTrack(
            id = id,
            title = title,
            artist = artist,
            album = album,
            durationText = durationText,
            durationMs = parseDurationToMs(durationText),
            artworkUrl = artwork,
            type = type,
            browseId = browseId,
            playlistId = playlistId,
            artistId = artistId,
            channelId = artistId,
        )
    }

    private fun columnRuns(flexColumns: JsonArray, index: Int): List<String>? {
        val runs = flexColumns.getOrNull(index).obj()
            ?.path("musicResponsiveListItemFlexColumnRenderer", "text", "runs").arr()
            ?: return null
        return runs.mapNotNull { it.obj()?.get("text").str() }
    }

    private fun looksLikeDuration(value: String): Boolean {
        return value.contains(':') && value.all { it.isDigit() || it == ':' }
    }
}
