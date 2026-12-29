package io.github.aethermusic.innertube.parser

import io.github.aethermusic.innertube.model.ChannelPage
import io.github.aethermusic.innertube.model.ChannelTab
import io.github.aethermusic.innertube.model.ChannelVideosPage
import io.github.aethermusic.innertube.model.MediaItemType
import io.github.aethermusic.innertube.model.MediaTrack
import io.github.aethermusic.innertube.parser.JsonNav.arr
import io.github.aethermusic.innertube.parser.JsonNav.obj
import io.github.aethermusic.innertube.parser.JsonNav.path
import io.github.aethermusic.innertube.parser.JsonNav.runsText
import io.github.aethermusic.innertube.parser.JsonNav.simpleText
import io.github.aethermusic.innertube.parser.JsonNav.str
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Parses `WEB` channel browse responses (`browseId = UC...`) supporting both
 * modern `pageHeaderRenderer` and classic `c4TabbedHeaderRenderer` layouts,
 * channel tabs (Home/Videos/Shorts/Live/Playlists), subscribed state,
 * continuation tokens, and subscription list feeds.
 */
object ChannelParser {
    fun parseChannel(channelId: String, root: JsonObject): ChannelPage {
        val headerObj = root["header"].obj()
        val metadataObj = root.path("metadata", "channelMetadataRenderer").obj()

        val c4 = headerObj?.get("c4TabbedHeaderRenderer").obj()
        val pageHeader = headerObj?.path("pageHeaderRenderer", "content", "pageHeaderViewModel").obj()

        val name = metadataObj?.get("title").str()
            ?: c4?.get("title").str()
            ?: pageHeader?.path("title", "dynamicTextViewModel", "text", "content").str()
            ?: "Channel"

        val handle = parseHandle(pageHeader)
        val subscribers = c4?.path("subscriberCountText", "simpleText").str()
            ?: extractMetadataPartContaining(pageHeader, "subscriber")
        val videoCountText = c4?.path("videosCountText", "runs").arr()?.firstOrNull().obj()?.get("text").str()
            ?: c4?.path("videosCountText", "simpleText").str()
            ?: extractMetadataPartContaining(pageHeader, "video")

        val isSubscribed = c4?.path("subscribeButton", "subscribeButtonRenderer", "subscribed").boolOrNull()
            ?: pageHeader?.path("actions", "flexibleActionsViewModel", "actionsRows").arr()
                ?.firstNotNullOfOrNull { row ->
                    row.obj()?.get("actions").arr()?.firstNotNullOfOrNull { act ->
                        act.obj()?.path("subscribeButtonViewModel", "isSubscribed").boolOrNull()
                    }
                }
            ?: false

        val description = metadataObj?.get("description").str()?.ifBlank { null }
            ?: pageHeader?.path("description", "descriptionPreviewViewModel", "description", "content").str()

        val avatarUrl = ThumbnailHelper.pickBestUrl(
            c4?.path("avatar", "thumbnails").arr()
                ?: pageHeader?.path(
                    "image",
                    "decoratedAvatarViewModel",
                    "avatar",
                    "avatarViewModel",
                    "image",
                    "sources",
                ).arr()
                ?: metadataObj?.path("avatar", "thumbnails").arr(),
        )

        val bannerUrl = ThumbnailHelper.pickBestUrl(
            c4?.path("banner", "thumbnails").arr()
                ?: pageHeader?.path("banner", "imageBannerViewModel", "image", "sources").arr(),
        )

        val rawTabs = root.path("contents", "twoColumnBrowseResultsRenderer", "tabs").arr().orEmpty()
        val parsedTabs = rawTabs.mapNotNull { tabEntry ->
            val tr = tabEntry.obj()?.get("tabRenderer").obj() ?: return@mapNotNull null
            val title = tr["title"].str()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val lower = title.lowercase()
            if (lower == "about" || lower == "search") return@mapNotNull null
            val endpoint = tr.path("endpoint", "browseEndpoint").obj()
            ChannelTab(
                title = title,
                params = endpoint?.get("params").str(),
                browseId = endpoint?.get("browseId").str(),
                selected = tr["selected"].boolOrNull() == true,
            )
        }

        val contentPage = parseTabContents(rawTabs, channelId, name, avatarUrl)

        return ChannelPage(
            channelId = channelId,
            name = name,
            handle = handle,
            subscriberCountText = subscribers,
            videoCountText = videoCountText,
            description = description,
            avatarUrl = avatarUrl,
            bannerUrl = bannerUrl,
            videos = contentPage.videos,
            playlists = contentPage.playlists,
            tabs = parsedTabs,
            continuation = contentPage.continuation,
            isSubscribed = isSubscribed,
        )
    }

    fun parseChannelContinuation(
        root: JsonObject,
        channelId: String,
        channelName: String,
        avatarUrl: String?,
    ): ChannelVideosPage {
        val videos = mutableListOf<MediaTrack>()
        val playlists = mutableListOf<MediaTrack>()
        val seenIds = mutableSetOf<String>()
        var nextToken: String? = null

        fun addVideo(track: MediaTrack?) {
            if (track != null && seenIds.add(track.id)) {
                videos += track.copy(
                    channelId = track.channelId ?: channelId,
                    artist = if (track.artist == "Creator" || track.artist.isBlank()) channelName else track.artist,
                    channelAvatarUrl = track.channelAvatarUrl ?: avatarUrl,
                )
            }
        }

        root["onResponseReceivedActions"].arr().orEmpty().forEach { action ->
            val items = action.obj()?.path("appendContinuationItemsAction", "continuationItems").arr().orEmpty()
            items.forEach { item ->
                val obj = item.obj() ?: return@forEach
                val richContent = obj.path("richItemRenderer", "content").obj()
                richContent?.get("videoRenderer").obj()
                    ?.let { addVideo(VideoBrowseParser.parseVideoRenderer(it)) }
                richContent?.get("lockupViewModel").obj()?.let { lm ->
                    val asVideo = VideoBrowseParser.parseLockupVideoRenderer(lm, channelId, channelName, avatarUrl)
                    if (asVideo != null) {
                        addVideo(asVideo)
                    } else {
                        parseLockupPlaylist(lm, channelId, channelName)?.let(playlists::add)
                    }
                }
                richContent?.get("reelItemRenderer").obj()
                    ?.let { addVideo(parseReelItem(it, channelId, channelName, avatarUrl)) }
                richContent?.get("shortsLockupViewModel").obj()
                    ?.let { addVideo(parseShortsLockup(it, channelId, channelName, avatarUrl)) }
                richContent?.get("gridPlaylistRenderer").obj()
                    ?.let { parsePlaylistRenderer(it, channelName)?.let(playlists::add) }
                obj["gridVideoRenderer"].obj()?.let { addVideo(VideoBrowseParser.parseVideoRenderer(it)) }
                obj["videoRenderer"].obj()?.let { addVideo(VideoBrowseParser.parseVideoRenderer(it)) }
                obj["lockupViewModel"].obj()?.let { lm ->
                    val asVideo = VideoBrowseParser.parseLockupVideoRenderer(lm, channelId, channelName, avatarUrl)
                    if (asVideo != null) addVideo(asVideo)
                }
                obj.path("continuationItemRenderer", "continuationEndpoint", "continuationCommand", "token").str()
                    ?.let { if (nextToken == null) nextToken = it }
            }
        }

        return ChannelVideosPage(
            videos = videos,
            playlists = playlists,
            continuation = nextToken,
        )
    }

    fun parseSubscribedChannels(root: JsonObject): List<MediaTrack> {
        val channels = mutableListOf<MediaTrack>()
        val seen = mutableSetOf<String>()

        fun visit(node: JsonObject) {
            node["guideEntryRenderer"].obj()?.let { entry ->
                val id = entry.path("navigationEndpoint", "browseEndpoint", "browseId").str()
                    ?.takeIf { it.startsWith("UC") }
                    ?: return@let
                if (seen.add(id)) {
                    val name = entry.simpleText("formattedTitle") ?: entry.runsText("formattedTitle") ?: "Channel"
                    val avatar = ThumbnailHelper.pickBestUrl(entry.path("thumbnail", "thumbnails").arr())
                    channels += MediaTrack(
                        id = id,
                        title = name,
                        artist = "",
                        artworkUrl = avatar,
                        channelAvatarUrl = avatar,
                        channelId = id,
                        browseId = id,
                        type = MediaItemType.CHANNEL,
                    )
                }
            }
            node["channelRenderer"].obj()?.let { cr ->
                val id = cr["channelId"].str()
                    ?: cr.path("navigationEndpoint", "browseEndpoint", "browseId").str()
                    ?: return@let
                if (seen.add(id)) {
                    val name = cr.simpleText("title") ?: cr.runsText("title") ?: "Channel"
                    val subs = cr.simpleText("subscriberCountText") ?: cr.simpleText("videoCountText")
                    val avatar = ThumbnailHelper.pickBestUrl(cr.path("thumbnail", "thumbnails").arr())
                    channels += MediaTrack(
                        id = id,
                        title = name,
                        artist = subs.orEmpty(),
                        artworkUrl = avatar,
                        channelAvatarUrl = avatar,
                        channelId = id,
                        browseId = id,
                        type = MediaItemType.CHANNEL,
                    )
                }
            }
            node["gridChannelRenderer"].obj()?.let { cr ->
                val id = cr["channelId"].str()
                    ?: cr.path("navigationEndpoint", "browseEndpoint", "browseId").str()
                    ?: return@let
                if (seen.add(id)) {
                    val name = cr.simpleText("title") ?: cr.runsText("title") ?: "Channel"
                    val subs = cr.simpleText("subscriberCountText")
                    val avatar = ThumbnailHelper.pickBestUrl(cr.path("thumbnail", "thumbnails").arr())
                    channels += MediaTrack(
                        id = id,
                        title = name,
                        artist = subs.orEmpty(),
                        artworkUrl = avatar,
                        channelAvatarUrl = avatar,
                        channelId = id,
                        browseId = id,
                        type = MediaItemType.CHANNEL,
                    )
                }
            }
            node.values.forEach { child ->
                when (child) {
                    is JsonObject -> visit(child)
                    is JsonArray -> child.forEach { el ->
                        if (el is JsonObject) visit(el)
                    }
                    else -> Unit
                }
            }
        }

        // Prefer guideSubscriptionsSectionRenderer when parsing /guide responses so non-subscription entries (Home/History) are skipped.
        val guideItems = root["items"].arr()
        if (guideItems != null) {
            var foundSubSection = false
            for (section in guideItems) {
                val subSection = section.obj()?.get("guideSubscriptionsSectionRenderer").obj() ?: continue
                foundSubSection = true
                visit(subSection)
            }
            if (foundSubSection) return channels
        }

        visit(root)
        return channels
    }

    private fun parseHandle(pageHeader: JsonObject?): String? {
        val rows = pageHeader?.path("metadata", "contentMetadataViewModel", "metadataRows").arr()
            ?: return null
        for (row in rows) {
            val parts = row.obj()?.get("metadataParts").arr().orEmpty()
            for (part in parts) {
                val text = part.obj()?.path("text", "content").str()?.trim() ?: continue
                if (text.startsWith("@")) return text
            }
        }
        return null
    }

    private fun extractMetadataPartContaining(pageHeader: JsonObject?, keyword: String): String? {
        val rows = pageHeader?.path("metadata", "contentMetadataViewModel", "metadataRows").arr()
            ?: return null
        for (row in rows) {
            val parts = row.obj()?.get("metadataParts").arr().orEmpty()
            for (part in parts) {
                val text = part.obj()?.path("text", "content").str()?.trim() ?: continue
                if (text.contains(keyword, ignoreCase = true)) return text
            }
        }
        return null
    }

    private fun parseTabContents(
        tabs: List<kotlinx.serialization.json.JsonElement>,
        channelId: String,
        channelName: String,
        avatarUrl: String?,
    ): ChannelVideosPage {
        val videos = mutableListOf<MediaTrack>()
        val playlists = mutableListOf<MediaTrack>()
        val seenIds = mutableSetOf<String>()
        val seenPlaylists = mutableSetOf<String>()
        var continuation: String? = null

        fun addIfUnique(track: MediaTrack?) {
            if (track != null && seenIds.add(track.id)) {
                videos += track.copy(
                    channelId = track.channelId ?: channelId,
                    artist = if (track.artist == "Creator" || track.artist.isBlank()) channelName else track.artist,
                    channelAvatarUrl = track.channelAvatarUrl ?: avatarUrl,
                )
            }
        }

        fun addPlaylist(track: MediaTrack?) {
            if (track != null && seenPlaylists.add(track.id)) {
                playlists += track
            }
        }

        // Prioritize selected tab first so continuation matches the visible tab
        val orderedTabs = tabs.sortedByDescending {
            if (it.obj()?.path("tabRenderer", "selected").boolOrNull() == true) 1 else 0
        }

        for (tabEntry in orderedTabs) {
            val tabObj = tabEntry.obj()?.get("tabRenderer").obj() ?: continue
            val isSelected = tabObj["selected"].boolOrNull() == true
            val content = tabObj["content"].obj() ?: continue

            // Videos / Shorts / Playlists grid (`richGridRenderer`)
            content.path("richGridRenderer", "contents").arr().orEmpty().forEach { item ->
                val rich = item.obj() ?: return@forEach
                val richContent = rich["richItemRenderer"].obj()?.get("content").obj()
                richContent?.get("videoRenderer").obj()?.let { addIfUnique(VideoBrowseParser.parseVideoRenderer(it)) }
                richContent?.get("lockupViewModel").obj()?.let { lm ->
                    val asVideo = VideoBrowseParser.parseLockupVideoRenderer(lm, channelId, channelName, avatarUrl)
                    if (asVideo != null) {
                        addIfUnique(asVideo)
                    } else {
                        addPlaylist(parseLockupPlaylist(lm, channelId, channelName))
                    }
                }
                richContent?.get("reelItemRenderer").obj()?.let {
                    addIfUnique(parseReelItem(it, channelId, channelName, avatarUrl))
                }
                richContent?.get("shortsLockupViewModel").obj()?.let {
                    addIfUnique(parseShortsLockup(it, channelId, channelName, avatarUrl))
                }
                richContent?.get("gridPlaylistRenderer").obj()?.let {
                    addPlaylist(parsePlaylistRenderer(it, channelName))
                }
                if (isSelected && continuation == null) {
                    continuation = rich.path(
                        "continuationItemRenderer",
                        "continuationEndpoint",
                        "continuationCommand",
                        "token",
                    ).str()
                }
            }

            // Home / Playlists shelves (`sectionListRenderer`)
            content.path("sectionListRenderer", "contents").arr().orEmpty().forEach { section ->
                val items = section.obj()?.path("itemSectionRenderer", "contents").arr().orEmpty()
                items.forEach { inner ->
                    val obj = inner.obj() ?: return@forEach
                    obj["channelVideoPlayerRenderer"].obj()?.let { featured ->
                        val vid = featured["videoId"].str()
                        val title = featured.runsText("title") ?: featured.simpleText("title")
                        if (!vid.isNullOrBlank() && !title.isNullOrBlank()) {
                            addIfUnique(
                                MediaTrack(
                                    id = vid,
                                    title = title,
                                    artist = channelName,
                                    artworkUrl = ThumbnailHelper.videoFallbackUrl(vid),
                                    channelId = channelId,
                                    channelAvatarUrl = avatarUrl,
                                    viewCountText = featured.simpleText("viewCountText"),
                                    publishedTimeText = featured.simpleText("publishedTimeText"),
                                    type = MediaItemType.VIDEO,
                                ),
                            )
                        }
                    }
                    obj["videoRenderer"].obj()?.let { addIfUnique(VideoBrowseParser.parseVideoRenderer(it)) }
                    obj["gridVideoRenderer"].obj()?.let { addIfUnique(VideoBrowseParser.parseVideoRenderer(it)) }
                    obj["lockupViewModel"].obj()?.let { lm ->
                        val asVideo = VideoBrowseParser.parseLockupVideoRenderer(lm, channelId, channelName, avatarUrl)
                        if (asVideo != null) {
                            addIfUnique(asVideo)
                        } else {
                            addPlaylist(parseLockupPlaylist(lm, channelId, channelName))
                        }
                    }
                    obj["gridPlaylistRenderer"].obj()?.let { addPlaylist(parsePlaylistRenderer(it, channelName)) }
                    obj["gridRenderer"].obj()?.get("items").arr().orEmpty().forEach { gItem ->
                        val go = gItem.obj() ?: return@forEach
                        go["gridVideoRenderer"].obj()?.let { addIfUnique(VideoBrowseParser.parseVideoRenderer(it)) }
                        go["gridPlaylistRenderer"].obj()?.let { addPlaylist(parsePlaylistRenderer(it, channelName)) }
                        go["lockupViewModel"].obj()?.let { lm ->
                            val asVideo = VideoBrowseParser.parseLockupVideoRenderer(lm, channelId, channelName, avatarUrl)
                            if (asVideo != null) {
                                addIfUnique(asVideo)
                            } else {
                                addPlaylist(parseLockupPlaylist(lm, channelId, channelName))
                            }
                        }
                    }
                    obj["shelfRenderer"].obj()?.let { shelf ->
                        val shelfItems = shelf.path("content", "horizontalListRenderer", "items").arr()
                            ?: shelf.path("content", "expandedShelfContentsRenderer", "items").arr()
                            ?: return@let
                        shelfItems.forEach { entry ->
                            val eo = entry.obj() ?: return@forEach
                            eo["gridVideoRenderer"].obj()?.let { addIfUnique(VideoBrowseParser.parseVideoRenderer(it)) }
                            eo["videoRenderer"].obj()?.let { addIfUnique(VideoBrowseParser.parseVideoRenderer(it)) }
                            eo["lockupViewModel"].obj()?.let { lm ->
                                val asVideo = VideoBrowseParser.parseLockupVideoRenderer(lm, channelId, channelName, avatarUrl)
                                if (asVideo != null) {
                                    addIfUnique(asVideo)
                                } else {
                                    addPlaylist(parseLockupPlaylist(lm, channelId, channelName))
                                }
                            }
                            eo["reelItemRenderer"].obj()?.let {
                                addIfUnique(parseReelItem(it, channelId, channelName, avatarUrl))
                            }
                            eo["shortsLockupViewModel"].obj()?.let {
                                addIfUnique(parseShortsLockup(it, channelId, channelName, avatarUrl))
                            }
                            eo["gridPlaylistRenderer"].obj()?.let {
                                addPlaylist(parsePlaylistRenderer(it, channelName))
                            }
                        }
                    }
                }
            }
        }
        return ChannelVideosPage(videos = videos, playlists = playlists, continuation = continuation)
    }

    private fun parseReelItem(
        reel: JsonObject,
        channelId: String,
        channelName: String,
        avatarUrl: String?,
    ): MediaTrack? = VideoBrowseParser.parseReelItemRenderer(reel, channelId, channelName, avatarUrl)

    private fun parseShortsLockup(
        vm: JsonObject,
        channelId: String,
        channelName: String,
        avatarUrl: String?,
    ): MediaTrack? = VideoBrowseParser.parseShortsLockupViewModel(vm, channelId, channelName, avatarUrl)

    private fun parsePlaylistRenderer(pl: JsonObject, channelName: String): MediaTrack? {
        val id = pl["playlistId"].str()
            ?: pl.path("navigationEndpoint", "browseEndpoint", "browseId").str()?.removePrefix("VL")
            ?: return null
        val title = pl.runsText("title") ?: pl.simpleText("title") ?: return null
        val count = pl.simpleText("videoCountShortText") ?: pl.runsText("videoCountText")
        val thumb = ThumbnailHelper.pickBestUrl(pl.path("thumbnail", "thumbnails").arr())
        return MediaTrack(
            id = id,
            title = title,
            artist = count ?: channelName,
            artworkUrl = thumb,
            playlistId = id,
            browseId = "VL$id",
            type = MediaItemType.PLAYLIST,
        )
    }

    private fun parseLockupPlaylist(vm: JsonObject, channelId: String, channelName: String): MediaTrack? {
        val id = vm["contentId"].str() ?: return null
        val contentType = vm["contentType"].str().orEmpty()
        val collectionImg = vm.path("contentImage", "collectionThumbnailViewModel").obj()
        // Guard against mistakenly treating video lockups as playlists.
        if (collectionImg == null && contentType.contains("VIDEO", ignoreCase = true)) return null
        val title = vm.path("metadata", "lockupMetadataViewModel", "title", "content").str() ?: return null
        val thumb = ThumbnailHelper.pickBestUrl(
            collectionImg?.path("primaryThumbnail", "thumbnailViewModel", "image", "sources").arr(),
        ) ?: ThumbnailHelper.pickBestUrl(
            vm.path("contentImage", "thumbnailViewModel", "image", "sources").arr(),
        )
        return MediaTrack(
            id = id,
            title = title,
            artist = channelName,
            artworkUrl = thumb,
            playlistId = id,
            channelId = channelId,
            browseId = "VL$id",
            type = MediaItemType.PLAYLIST,
        )
    }

    private fun kotlinx.serialization.json.JsonElement?.boolOrNull(): Boolean? {
        return (this as? JsonPrimitive)?.content?.toBooleanStrictOrNull()
    }
}

