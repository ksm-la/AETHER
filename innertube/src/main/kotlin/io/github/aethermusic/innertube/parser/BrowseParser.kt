package io.github.aethermusic.innertube.parser

import io.github.aethermusic.innertube.model.HomeShelf
import io.github.aethermusic.innertube.model.MediaItemType
import io.github.aethermusic.innertube.model.MediaTrack
import io.github.aethermusic.innertube.parser.JsonNav.arr
import io.github.aethermusic.innertube.parser.JsonNav.obj
import io.github.aethermusic.innertube.parser.JsonNav.parseDurationToMs
import io.github.aethermusic.innertube.parser.JsonNav.path
import io.github.aethermusic.innertube.parser.JsonNav.runsText
import io.github.aethermusic.innertube.parser.JsonNav.simpleText
import io.github.aethermusic.innertube.parser.JsonNav.str
import kotlinx.serialization.json.JsonObject

object BrowseParser {
    fun parseHomeShelves(root: JsonObject): List<HomeShelf> {
        val tabs = root.path("contents", "singleColumnBrowseResultsRenderer", "tabs").arr()
            ?: return emptyList()
        val selectedTab = tabs.firstOrNull {
            it.obj()?.path("tabRenderer", "selected").toString() == "true"
        } ?: tabs.firstOrNull()
        val firstTabContent = selectedTab.obj()
            ?.path("tabRenderer", "content", "sectionListRenderer", "contents").arr()
            ?: return emptyList()

        val shelves = mutableListOf<HomeShelf>()
        fun processSectionObject(elementObj: JsonObject, index: Int) {
            elementObj["musicCarouselShelfRenderer"].obj()?.let { carousel ->
                val title = carousel.path("header", "musicCarouselShelfBasicHeaderRenderer")
                    .obj()
                    .runsText("title")
                    ?: "Recommended"
                val items = carousel["contents"].arr().orEmpty().mapNotNull { entry ->
                    val obj = entry.obj() ?: return@mapNotNull null
                    obj["musicTwoRowItemRenderer"].obj()?.let(::parseTwoRowItem)
                        ?: obj["musicResponsiveListItemRenderer"].obj()?.let(::parseResponsiveItem)
                }
                if (items.isNotEmpty()) {
                    shelves += HomeShelf(
                        id = "${title.lowercase().replace(Regex("[^a-z0-9]+"), "_")}_$index",
                        title = title,
                        items = items,
                    )
                }
            }
            elementObj["musicShelfRenderer"].obj()?.let { shelf ->
                val title = shelf.runsText("title")
                    ?: shelf.simpleText("title")
                    ?: "History"
                val items = shelf["contents"].arr().orEmpty().mapNotNull { entry ->
                    val obj = entry.obj() ?: return@mapNotNull null
                    obj["musicResponsiveListItemRenderer"].obj()?.let(::parseResponsiveItem)
                        ?: obj["musicTwoRowItemRenderer"].obj()?.let(::parseTwoRowItem)
                }
                if (items.isNotEmpty()) {
                    shelves += HomeShelf(
                        id = "music_shelf_${title.lowercase().replace(Regex("[^a-z0-9]+"), "_")}_$index",
                        title = title,
                        items = items,
                    )
                }
            }
            elementObj["musicPlaylistShelfRenderer"].obj()?.let { shelf ->
                val items = shelf["contents"].arr().orEmpty().mapNotNull { entry ->
                    val obj = entry.obj() ?: return@mapNotNull null
                    obj["musicResponsiveListItemRenderer"].obj()?.let(::parseResponsiveItem)
                }
                if (items.isNotEmpty()) {
                    shelves += HomeShelf(
                        id = "music_playlist_shelf_$index",
                        title = "Songs",
                        items = items,
                    )
                }
            }
            elementObj["itemSectionRenderer"].obj()?.let { itemSec ->
                itemSec["contents"].arr().orEmpty().forEachIndexed { subIdx, sub ->
                    sub.obj()?.let { processSectionObject(it, index * 100 + subIdx) }
                }
            }
        }

        firstTabContent.forEachIndexed { index, element ->
            element.obj()?.let { processSectionObject(it, index) }
        }
        return shelves
    }

    /**
     * Parses `FEmusic_history` browse and continuation responses into ordered playable tracks
     * plus an optional continuation token.
     */
    fun parseMusicHistoryWithContinuation(root: JsonObject): Pair<List<MediaTrack>, String?> {
        val items = mutableListOf<MediaTrack>()
        var continuation: String? = null

        // Initial browse shelves (`musicShelfRenderer`, `musicCarouselShelfRenderer`, etc.)
        parseHomeShelves(root).forEach { shelf ->
            items.addAll(shelf.items.filter { it.isPlayable })
        }

        // Check continuation token inside sectionListRenderer / musicShelfRenderer
        val sections = root.path(
            "contents",
            "singleColumnBrowseResultsRenderer",
            "tabs",
        ).arr()?.firstOrNull().obj()
            ?.path("tabRenderer", "content", "sectionListRenderer").obj()

        if (continuation == null) {
            continuation = sections?.path("continuations").arr()
                ?.firstOrNull().obj()
                ?.path("nextContinuationData", "continuation").str()
        }
        sections?.path("contents").arr().orEmpty().forEach { sec ->
            val secObj = sec.obj() ?: return@forEach
            if (continuation == null) {
                continuation = secObj.path("continuationItemRenderer", "continuationEndpoint", "continuationCommand", "token").str()
                    ?: secObj.path("musicShelfRenderer", "continuations").arr()
                        ?.firstOrNull().obj()
                        ?.path("nextContinuationData", "continuation").str()
            }
        }

        // Continuation response (`continuationContents.musicShelfContinuation` or `sectionListContinuation`)
        val contShelf = root.path("continuationContents", "musicShelfContinuation").obj()
        contShelf?.get("contents")?.arr().orEmpty().forEach { entry ->
            val obj = entry.obj() ?: return@forEach
            obj["musicResponsiveListItemRenderer"].obj()?.let(::parseResponsiveItem)?.let { items += it }
        }
        if (continuation == null) {
            continuation = contShelf?.path("continuations").arr()
                ?.firstOrNull().obj()
                ?.path("nextContinuationData", "continuation").str()
        }

        return items.distinctBy { it.id } to continuation
    }

    private fun parseTwoRowItem(item: JsonObject): MediaTrack? {
        val title = item.runsText("title") ?: return null
        val subtitleRuns = item.path("subtitle", "runs").arr()
            ?.mapNotNull { it.obj()?.get("text").str() }
            ?.joinToString("")
            ?.trim()
            .orEmpty()

        val videoId = item.path("navigationEndpoint", "watchEndpoint", "videoId").str()
        val browseId = item.path("navigationEndpoint", "browseEndpoint", "browseId").str()
        val playlistId = item.path("navigationEndpoint", "watchEndpoint", "playlistId").str()
            ?: item.path("navigationEndpoint", "browseEndpoint", "browseId").str()
                ?.takeIf { it.startsWith("VL") }
                ?.removePrefix("VL")

        val type = when {
            !videoId.isNullOrBlank() -> MediaItemType.SONG
            browseId?.startsWith("MPRE") == true -> MediaItemType.ALBUM
            browseId?.startsWith("UC") == true -> MediaItemType.ARTIST
            else -> MediaItemType.PLAYLIST
        }

        val artwork = ThumbnailHelper.pickBestUrl(
            item.path("thumbnailRenderer", "musicThumbnailRenderer", "thumbnail", "thumbnails").arr(),
        )

        return MediaTrack(
            id = videoId ?: browseId ?: playlistId ?: return null,
            title = title,
            artist = subtitleRuns.ifBlank { type.name.lowercase().replaceFirstChar(Char::uppercase) },
            artworkUrl = artwork,
            type = type,
            browseId = browseId,
            playlistId = playlistId,
        )
    }

    private fun parseResponsiveItem(item: JsonObject): MediaTrack? {
        val columns = item["flexColumns"].arr() ?: return null
        val titleCol = columns.getOrNull(0).obj()
            ?.path("musicResponsiveListItemFlexColumnRenderer", "text", "runs").arr()
        val title = titleCol?.mapNotNull { it.obj()?.get("text").str() }?.joinToString("")?.trim()
            ?: return null
        val subtitleCol = columns.getOrNull(1).obj()
            ?.path("musicResponsiveListItemFlexColumnRenderer", "text", "runs").arr()
        val parts = subtitleCol
            ?.mapNotNull { it.obj()?.get("text").str()?.trim() }
            ?.filter { it.isNotEmpty() && it != "•" }
            .orEmpty()
        val artistId = subtitleCol?.firstNotNullOfOrNull { run ->
            run.obj()?.path("navigationEndpoint", "browseEndpoint", "browseId").str()
                ?.takeIf { it.startsWith("UC") }
        }

        val durationText = parts.lastOrNull()?.takeIf { it.contains(':') && it.all { c -> c.isDigit() || c == ':' } }
        val artist = parts.firstOrNull().orEmpty()
        val album = parts.drop(1).firstOrNull { it != durationText }

        val videoId = item.path("playlistItemData", "videoId").str()
            ?: item.path("navigationEndpoint", "watchEndpoint", "videoId").str()
            ?: item.path("overlay", "musicItemThumbnailOverlayRenderer", "content", "musicPlayButtonRenderer", "playNavigationEndpoint", "watchEndpoint", "videoId").str()
            ?: return null

        val artwork = ThumbnailHelper.pickBestUrl(
            item.path("thumbnail", "musicThumbnailRenderer", "thumbnail", "thumbnails").arr(),
        )

        return MediaTrack(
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
}
