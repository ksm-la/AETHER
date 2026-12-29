package io.github.aethermusic.innertube.parser

import io.github.aethermusic.innertube.model.ArtistPage
import io.github.aethermusic.innertube.model.ArtistSongsPage
import io.github.aethermusic.innertube.model.MediaItemType
import io.github.aethermusic.innertube.model.MediaTrack
import io.github.aethermusic.innertube.parser.JsonNav.arr
import io.github.aethermusic.innertube.parser.JsonNav.obj
import io.github.aethermusic.innertube.parser.JsonNav.parseDurationToMs
import io.github.aethermusic.innertube.parser.JsonNav.path
import io.github.aethermusic.innertube.parser.JsonNav.runsText
import io.github.aethermusic.innertube.parser.JsonNav.simpleText
import io.github.aethermusic.innertube.parser.JsonNav.str
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Parses `WEB_REMIX` artist browse pages (`UC...`) including Top Songs, the
 * "All Songs" shelf navigation endpoint, Albums, Singles, Videos, Related Artists,
 * and paginated All Songs playlist/shelf responses.
 */
object ArtistParser {

    fun parseArtist(artistId: String, root: JsonObject): ArtistPage {
        val headerObj = root["header"].obj()
        val immersive = headerObj?.get("musicImmersiveHeaderRenderer").obj()
        val visual = headerObj?.get("musicVisualHeaderRenderer").obj()
        val basic = headerObj?.get("musicHeaderRenderer").obj()

        val name = immersive?.runsText("title")
            ?: visual?.runsText("title")
            ?: basic?.runsText("title")
            ?: "Artist"

        val description = immersive?.runsText("description")
            ?: visual?.runsText("description")
            ?: root.path("metadata", "channelMetadataRenderer", "description").str()
                ?.ifBlank { null }

        val subBtn = immersive?.path("subscriptionButton", "subscribeButtonRenderer").obj()
            ?: visual?.path("subscriptionButton", "subscribeButtonRenderer").obj()

        val subscriberCount = subBtn?.runsText("longSubscriberCountText")
            ?: subBtn?.runsText("shortSubscriberCountText")
            ?: subBtn?.simpleText("longSubscriberCountText")
            ?: subBtn?.simpleText("shortSubscriberCountText")
            ?: immersive?.runsText("monthlyListenerCount")

        val isSubscribed = (subBtn?.get("subscribed") as? JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: false

        val bannerUrl = ThumbnailHelper.pickBestUrl(
            immersive?.path("thumbnail", "musicThumbnailRenderer", "thumbnail", "thumbnails").arr()
                ?: visual?.path("thumbnail", "musicThumbnailRenderer", "thumbnail", "thumbnails").arr(),
        )
        val avatarUrl = ThumbnailHelper.pickBestUrl(
            visual?.path("foregroundThumbnail", "musicThumbnailRenderer", "thumbnail", "thumbnails").arr()
                ?: immersive?.path("thumbnail", "musicThumbnailRenderer", "thumbnail", "thumbnails").arr(),
        )

        val sections = root.path(
            "contents",
            "singleColumnBrowseResultsRenderer",
            "tabs",
        ).arr()?.firstOrNull().obj()
            ?.path("tabRenderer", "content", "sectionListRenderer", "contents").arr()
            .orEmpty()

        val topSongs = mutableListOf<MediaTrack>()
        var allSongsBrowseId: String? = null
        var allSongsParams: String? = null
        val albums = mutableListOf<MediaTrack>()
        val singles = mutableListOf<MediaTrack>()
        val videos = mutableListOf<MediaTrack>()
        val relatedArtists = mutableListOf<MediaTrack>()

        for (secEl in sections) {
            val sec = secEl.obj() ?: continue

            sec["musicShelfRenderer"].obj()?.let { shelf ->
                val title = shelf.runsText("title")?.lowercase().orEmpty()
                val bottomEndpoint = shelf.path("bottomEndpoint", "browseEndpoint").obj()
                    ?: shelf.path("title", "runs").arr()?.firstOrNull().obj()
                        ?.path("navigationEndpoint", "browseEndpoint").obj()
                if (bottomEndpoint != null && (allSongsBrowseId == null || title.contains("song"))) {
                    allSongsBrowseId = bottomEndpoint["browseId"].str()
                    allSongsParams = bottomEndpoint["params"].str()
                }
                shelf["contents"].arr().orEmpty().forEach { entry ->
                    entry.obj()?.get("musicResponsiveListItemRenderer").obj()?.let { item ->
                        parseSongRow(item, artistId, name)?.let { topSongs += it }
                    }
                }
            }

            sec["musicCarouselShelfRenderer"].obj()?.let { carousel ->
                val headerTitle = carousel.path("header", "musicCarouselShelfBasicHeaderRenderer")
                    .obj()?.runsText("title")?.lowercase().orEmpty()
                val items = carousel["contents"].arr().orEmpty().mapNotNull { entry ->
                    val eo = entry.obj() ?: return@mapNotNull null
                    eo["musicTwoRowItemRenderer"].obj()?.let { parseTwoRowItem(it, artistId, name) }
                        ?: eo["musicResponsiveListItemRenderer"].obj()?.let { parseSongRow(it, artistId, name) }
                }
                when {
                    headerTitle.contains("single") || headerTitle.contains("ep") -> singles += items
                    headerTitle.contains("album") -> albums += items
                    headerTitle.contains("video") -> videos += items.map { it.copy(type = MediaItemType.VIDEO) }
                    headerTitle.contains("fan") || headerTitle.contains("similar") || headerTitle.contains("related") -> {
                        relatedArtists += items.map { it.copy(type = MediaItemType.ARTIST) }
                    }
                    headerTitle.contains("song") -> {
                        topSongs += items
                        val headerEp = carousel.path(
                            "header",
                            "musicCarouselShelfBasicHeaderRenderer",
                            "moreContentButton",
                            "buttonRenderer",
                            "navigationEndpoint",
                            "browseEndpoint",
                        ).obj()
                        if (allSongsBrowseId == null && headerEp != null) {
                            allSongsBrowseId = headerEp["browseId"].str()
                            allSongsParams = headerEp["params"].str()
                        }
                    }
                }
            }
        }

        return ArtistPage(
            artistId = artistId,
            name = name,
            subscriberCountText = subscriberCount,
            description = description,
            avatarUrl = avatarUrl,
            bannerUrl = bannerUrl,
            topSongs = topSongs.distinctBy { it.id },
            allSongsBrowseId = allSongsBrowseId,
            allSongsParams = allSongsParams,
            albums = albums.distinctBy { it.id },
            singles = singles.distinctBy { it.id },
            videos = videos.distinctBy { it.id },
            relatedArtists = relatedArtists.distinctBy { it.id },
            isSubscribed = isSubscribed,
        )
    }

    fun parseArtistSongsPage(
        root: JsonObject,
        fallbackArtistId: String? = null,
        fallbackArtistName: String = "Artist",
    ): ArtistSongsPage {
        val tracks = mutableListOf<MediaTrack>()
        val seen = mutableSetOf<String>()
        var continuation: String? = null

        fun addTrack(track: MediaTrack?) {
            if (track != null && seen.add(track.id)) {
                tracks += track
            }
        }

        // Direct playlist/songs browse response (`singleColumnBrowseResultsRenderer`)
        val sections = root.path(
            "contents",
            "singleColumnBrowseResultsRenderer",
            "tabs",
        ).arr()?.firstOrNull().obj()
            ?.path("tabRenderer", "content", "sectionListRenderer", "contents").arr()
            ?: root.path(
                "contents",
                "twoColumnBrowseResultsRenderer",
                "secondaryContents",
                "sectionListRenderer",
                "contents",
            ).arr()
            ?: root.path("continuationContents", "musicPlaylistShelfContinuation", "contents").arr()?.let { arr ->
                arr.forEach { el ->
                    el.obj()?.get("musicResponsiveListItemRenderer").obj()?.let { item ->
                        addTrack(parseSongRow(item, fallbackArtistId, fallbackArtistName))
                    }
                    if (continuation == null) continuation = extractContinuationFromItem(el.obj())
                }
                if (continuation == null) {
                    continuation = extractNextContinuation(
                        root.path("continuationContents", "musicPlaylistShelfContinuation", "continuations").arr(),
                    )
                }
                return ArtistSongsPage(tracks = tracks, continuation = continuation)
            }
            ?: root.path("continuationContents", "musicShelfContinuation", "contents").arr()?.let { arr ->
                arr.forEach { el ->
                    el.obj()?.get("musicResponsiveListItemRenderer").obj()?.let { item ->
                        addTrack(parseSongRow(item, fallbackArtistId, fallbackArtistName))
                    }
                    if (continuation == null) continuation = extractContinuationFromItem(el.obj())
                }
                if (continuation == null) {
                    continuation = extractNextContinuation(
                        root.path("continuationContents", "musicShelfContinuation", "continuations").arr(),
                    )
                }
                return ArtistSongsPage(tracks = tracks, continuation = continuation)
            }
            ?: return ArtistSongsPage()

        for (secEl in sections) {
            val sec = secEl.obj() ?: continue
            val shelf = sec["musicPlaylistShelfRenderer"].obj()
                ?: sec["musicShelfRenderer"].obj()
                ?: continue
            shelf["contents"].arr().orEmpty().forEach { entry ->
                val eo = entry.obj() ?: return@forEach
                eo["musicResponsiveListItemRenderer"].obj()?.let { item ->
                    addTrack(parseSongRow(item, fallbackArtistId, fallbackArtistName))
                }
                if (continuation == null) continuation = extractContinuationFromItem(eo)
            }
            if (continuation == null) {
                continuation = extractNextContinuation(shelf["continuations"].arr())
            }
        }

        // Also inspect `onResponseReceivedActions` for appendContinuationItemsAction
        root["onResponseReceivedActions"].arr().orEmpty().forEach { action ->
            val items = action.obj()?.path("appendContinuationItemsAction", "continuationItems").arr().orEmpty()
            items.forEach { el ->
                val eo = el.obj() ?: return@forEach
                eo["musicResponsiveListItemRenderer"].obj()?.let { item ->
                    addTrack(parseSongRow(item, fallbackArtistId, fallbackArtistName))
                }
                if (continuation == null) continuation = extractContinuationFromItem(eo)
            }
        }

        return ArtistSongsPage(tracks = tracks, continuation = continuation)
    }

    private fun parseSongRow(
        item: JsonObject,
        fallbackArtistId: String?,
        fallbackArtistName: String,
    ): MediaTrack? {
        val flexColumns = item["flexColumns"].arr() ?: return null
        val title = columnRuns(flexColumns, 0)?.mapNotNull { it.obj()?.get("text").str() }
            ?.joinToString("")?.trim()?.ifBlank { null }
            ?: return null

        val metaRuns = columnRuns(flexColumns, 1).orEmpty()
        val metaParts = metaRuns.mapNotNull { it.obj()?.get("text").str()?.trim() }
            .filter { it.isNotEmpty() && it != "•" }
        val durationFromFixed = item["fixedColumns"].arr()?.firstOrNull().obj()
            ?.path("musicResponsiveListItemFixedColumnRenderer", "text", "runs").arr()
            ?.mapNotNull { it.obj()?.get("text").str() }?.joinToString("")?.trim()
            ?.takeIf { looksLikeDuration(it) }
        val durationText = durationFromFixed ?: metaParts.lastOrNull()?.takeIf(::looksLikeDuration)
        val filtered = if (durationText != null && durationFromFixed == null) metaParts.dropLast(1) else metaParts

        val artist = filtered.firstOrNull { !it.contains("plays", ignoreCase = true) }
            ?.ifBlank { fallbackArtistName }
            ?: fallbackArtistName
        val artistId = metaRuns.firstNotNullOfOrNull { run ->
            run.obj()?.path("navigationEndpoint", "browseEndpoint", "browseId").str()
                ?.takeIf { it.startsWith("UC") }
        } ?: fallbackArtistId
        val album = filtered.drop(1).firstOrNull { !it.contains("plays", ignoreCase = true) && it != durationText }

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

    private fun parseTwoRowItem(
        item: JsonObject,
        fallbackArtistId: String?,
        fallbackArtistName: String,
    ): MediaTrack? {
        val title = item.runsText("title") ?: return null
        val subtitle = item.path("subtitle", "runs").arr()
            ?.mapNotNull { it.obj()?.get("text").str() }?.joinToString("")?.trim().orEmpty()
        val videoId = item.path("navigationEndpoint", "watchEndpoint", "videoId").str()
        val browseId = item.path("navigationEndpoint", "browseEndpoint", "browseId").str()
        val playlistId = item.path("navigationEndpoint", "watchEndpoint", "playlistId").str()
            ?: browseId?.takeIf { it.startsWith("VL") }?.removePrefix("VL")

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
            artist = subtitle.ifBlank { fallbackArtistName },
            artworkUrl = artwork,
            type = type,
            browseId = browseId,
            playlistId = playlistId,
            artistId = if (type == MediaItemType.ARTIST) browseId else fallbackArtistId,
            channelId = if (type == MediaItemType.ARTIST) browseId else fallbackArtistId,
        )
    }

    private fun extractNextContinuation(continuations: JsonArray?): String? {
        return continuations?.firstOrNull().obj()?.path("nextContinuationData", "continuation").str()
    }

    private fun extractContinuationFromItem(itemObj: JsonObject?): String? {
        return itemObj?.path("continuationItemRenderer", "continuationEndpoint", "continuationCommand", "token").str()
    }

    private fun columnRuns(flexColumns: JsonArray, index: Int): JsonArray? {
        return flexColumns.getOrNull(index).obj()
            ?.path("musicResponsiveListItemFlexColumnRenderer", "text", "runs").arr()
    }

    private fun looksLikeDuration(value: String): Boolean {
        return value.contains(':') && value.all { it.isDigit() || it == ':' }
    }
}
