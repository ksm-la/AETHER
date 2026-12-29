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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/**
 * Parses `WEB` browse feeds (`FEwhat_to_watch`, `FEhistory`, `FEsubscriptions`) and video/Shorts
 * search results — including modern `gridShelfViewModel`, `shortsLockupViewModel`,
 * `reelShelfRenderer`, `reelItemRenderer`, and `lockupViewModel` payloads.
 */
object VideoBrowseParser {

    fun parseVideoHomeShelves(root: JsonObject): List<HomeShelf> {
        val tabs = root.path("contents", "twoColumnBrowseResultsRenderer", "tabs").arr()
            ?: root.path("contents", "singleColumnBrowseResultsRenderer", "tabs").arr()
            ?: return emptyList()

        val selectedTab = tabs.firstOrNull {
            it.obj()?.path("tabRenderer", "selected").toString() == "true"
        } ?: tabs.firstOrNull()

        val tabContent = selectedTab.obj()?.path("tabRenderer", "content").obj() ?: return emptyList()
        val shelves = mutableListOf<HomeShelf>()

        // Rich grid home feed (`richGridRenderer`)
        val richContents = tabContent.path("richGridRenderer", "contents").arr()
        if (!richContents.isNullOrEmpty()) {
            val featured = mutableListOf<MediaTrack>()
            richContents.forEachIndexed { idx, entry ->
                val obj = entry.obj() ?: return@forEachIndexed
                obj["richItemRenderer"].obj()
                    ?.path("content").obj()?.let(::parseSingleVideoContent)
                    ?.let { featured += it }

                obj["richSectionRenderer"].obj()
                    ?.path("content").obj()?.let { secContent ->
                        secContent["richShelfRenderer"].obj()?.let { shelfObj ->
                            val title = shelfObj.simpleText("title") ?: shelfObj.runsText("title") ?: "Featured"
                            val items = shelfObj["contents"].arr().orEmpty().mapNotNull { nested ->
                                val c = nested.obj()?.path("richItemRenderer", "content").obj() ?: return@mapNotNull null
                                parseSingleVideoContent(c)
                            }
                            if (items.isNotEmpty()) {
                                shelves += HomeShelf(
                                    id = "video_shelf_${idx}_${title.lowercase().replace(Regex("[^a-z0-9]+"), "_")}",
                                    title = title,
                                    items = items,
                                )
                            }
                        }
                        secContent["reelShelfRenderer"].obj()?.let { reelShelf ->
                            val title = reelShelf.simpleText("title") ?: reelShelf.runsText("title") ?: "Shorts"
                            val items = parseReelShelfRenderer(reelShelf)
                            if (items.isNotEmpty()) {
                                shelves += HomeShelf(id = "video_reels_$idx", title = title, items = items)
                            }
                        }
                        secContent["gridShelfViewModel"].obj()?.let { gridShelf ->
                            val items = parseGridShelfViewModel(gridShelf)
                            if (items.isNotEmpty()) {
                                shelves += HomeShelf(id = "video_grid_shelf_$idx", title = "Shorts", items = items)
                            }
                        }
                    }
            }
            if (featured.isNotEmpty()) {
                shelves.add(
                    0,
                    HomeShelf(
                        id = "video_trending",
                        title = "Recommended Videos",
                        items = featured,
                    ),
                )
            }
        }

        // Section list shelves (`sectionListRenderer` -> `itemSectionRenderer`, `reelShelfRenderer`, `gridShelfViewModel`, `shelfRenderer`)
        val sections = tabContent.path("sectionListRenderer", "contents").arr().orEmpty()
        sections.forEachIndexed { idx, entry ->
            val entryObj = entry.obj() ?: return@forEachIndexed
            val sectionHeaderTitle = entryObj.path("itemSectionRenderer", "header", "itemSectionHeaderRenderer").obj()
                ?.let { it.simpleText("title") ?: it.runsText("title") }
                ?: "History"

            val directShelf = entryObj["shelfRenderer"].obj()
            if (directShelf != null) {
                val title = directShelf.simpleText("title") ?: directShelf.runsText("title") ?: "Videos"
                val items = extractVideosFromShelf(directShelf)
                if (items.isNotEmpty()) {
                    shelves += HomeShelf(id = "video_direct_shelf_$idx", title = title, items = items)
                }
            }
            entryObj["reelShelfRenderer"].obj()?.let { reelShelf ->
                val title = reelShelf.simpleText("title") ?: reelShelf.runsText("title") ?: "Shorts"
                val items = parseReelShelfRenderer(reelShelf)
                if (items.isNotEmpty()) {
                    shelves += HomeShelf(id = "video_direct_reel_$idx", title = title, items = items)
                }
            }
            entryObj["gridShelfViewModel"].obj()?.let { gridShelf ->
                val items = parseGridShelfViewModel(gridShelf)
                if (items.isNotEmpty()) {
                    shelves += HomeShelf(id = "video_direct_grid_$idx", title = "Shorts", items = items)
                }
            }

            val section = entryObj["itemSectionRenderer"].obj() ?: return@forEachIndexed
            val sectionItems = section["contents"].arr().orEmpty()
            val looseItems = mutableListOf<MediaTrack>()
            sectionItems.forEachIndexed { subIdx, sub ->
                val subObj = sub.obj() ?: return@forEachIndexed
                when {
                    subObj["shelfRenderer"].obj() != null -> {
                        val shelfObj = subObj["shelfRenderer"].obj()!!
                        val title = shelfObj.simpleText("title") ?: shelfObj.runsText("title") ?: sectionHeaderTitle
                        val videoList = extractVideosFromShelf(shelfObj)
                        if (videoList.isNotEmpty()) {
                            shelves += HomeShelf(id = "video_sec_${idx}_$subIdx", title = title, items = videoList)
                        }
                    }

                    subObj["reelShelfRenderer"].obj() != null -> {
                        val reelShelf = subObj["reelShelfRenderer"].obj()!!
                        val title = reelShelf.simpleText("title") ?: reelShelf.runsText("title") ?: "Shorts"
                        val items = parseReelShelfRenderer(reelShelf)
                        if (items.isNotEmpty()) {
                            shelves += HomeShelf(id = "video_sec_reel_${idx}_$subIdx", title = title, items = items)
                        }
                    }

                    subObj["gridShelfViewModel"].obj() != null -> {
                        val items = parseGridShelfViewModel(subObj["gridShelfViewModel"].obj()!!)
                        if (items.isNotEmpty()) {
                            shelves += HomeShelf(id = "video_sec_grid_${idx}_$subIdx", title = "Shorts", items = items)
                        }
                    }

                    else -> {
                        parseSingleVideoContent(subObj)?.let { looseItems += it }
                    }
                }
            }
            if (looseItems.isNotEmpty()) {
                shelves += HomeShelf(
                    id = "video_sec_misc_$idx",
                    title = sectionHeaderTitle,
                    items = looseItems,
                )
            }
        }

        return shelves
    }

    /**
     * Parses `FEhistory` browse and continuation responses, preserving [MediaTrack.isShort]
     * from `reelShelfRenderer` / `shortsLockupViewModel` / `reelItemRenderer` / `reelWatchEndpoint`.
     */
    fun parseVideoHistoryWithContinuation(root: JsonObject): Pair<List<MediaTrack>, String?> {
        val items = mutableListOf<MediaTrack>()
        var continuation: String? = null

        parseVideoHomeShelves(root).forEach { shelf ->
            items.addAll(shelf.items)
        }

        val tabs = root.path("contents", "twoColumnBrowseResultsRenderer", "tabs").arr()
            ?: root.path("contents", "singleColumnBrowseResultsRenderer", "tabs").arr()
        val selectedTab = tabs?.firstOrNull {
            it.obj()?.path("tabRenderer", "selected").toString() == "true"
        } ?: tabs?.firstOrNull()
        val sectionContents = selectedTab?.obj()
            ?.path("tabRenderer", "content", "sectionListRenderer", "contents").arr().orEmpty()
        sectionContents.forEach { el ->
            val obj = el.obj() ?: return@forEach
            if (continuation == null) {
                continuation = obj.path("continuationItemRenderer", "continuationEndpoint", "continuationCommand", "token").str()
            }
        }

        // Continuation response (`onResponseReceivedActions[].appendContinuationItemsAction.continuationItems[]`)
        root["onResponseReceivedActions"].arr().orEmpty().forEach { action ->
            val contItems = action.obj()
                ?.path("appendContinuationItemsAction", "continuationItems").arr().orEmpty()
            contItems.forEach { entry ->
                val obj = entry.obj() ?: return@forEach
                obj["itemSectionRenderer"].obj()?.get("contents")?.arr().orEmpty().forEach { sub ->
                    val subObj = sub.obj() ?: return@forEach
                    subObj["reelShelfRenderer"].obj()?.let { items.addAll(parseReelShelfRenderer(it)) }
                    subObj["gridShelfViewModel"].obj()?.let { items.addAll(parseGridShelfViewModel(it)) }
                    parseSingleVideoContent(subObj)?.let { items += it }
                }
                obj["reelShelfRenderer"].obj()?.let { items.addAll(parseReelShelfRenderer(it)) }
                obj["gridShelfViewModel"].obj()?.let { items.addAll(parseGridShelfViewModel(it)) }
                parseSingleVideoContent(obj)?.let { items += it }
                if (continuation == null) {
                    continuation = obj.path("continuationItemRenderer", "continuationEndpoint", "continuationCommand", "token").str()
                }
            }
        }

        return items.distinctBy { it.id } to continuation
    }

    fun parseVideoSearch(root: JsonObject): List<MediaTrack> {
        val sections = root.path(
            "contents",
            "twoColumnSearchResultsRenderer",
            "primaryContents",
            "sectionListRenderer",
            "contents",
        ).arr() ?: return emptyList()

        val results = mutableListOf<MediaTrack>()
        for (section in sections) {
            val contents = section.obj()?.path("itemSectionRenderer", "contents").arr().orEmpty()
            for (item in contents) {
                val obj = item.obj() ?: continue
                obj["gridShelfViewModel"].obj()?.let { results.addAll(parseGridShelfViewModel(it)) }
                obj["reelShelfRenderer"].obj()?.let { results.addAll(parseReelShelfRenderer(it)) }
                parseSingleVideoContent(obj)?.let { results += it }
            }
        }
        return results.distinctBy { it.id }
    }

    /**
     * Parses Shorts specifically from search results — strictly keeping genuine Shorts
     * (`gridShelfViewModel`, `shortsLockupViewModel`, `reelShelfRenderer`, `reelItemRenderer`,
     * `/shorts/` or `reelWatchEndpoint`, or explicitly `#shorts`-tagged `<= 65s` clips).
     * Never returns regular long-form videos.
     */
    fun parseShortsSearch(root: JsonObject): List<MediaTrack> {
        return parseShortsSearchWithContinuation(root).first
    }

    fun parseShortsSearchWithContinuation(root: JsonObject): Pair<List<MediaTrack>, String?> {
        val shorts = mutableListOf<MediaTrack>()
        var continuation: String? = null

        fun handleEntry(obj: JsonObject) {
            obj["gridShelfViewModel"].obj()?.let { shelf ->
                shorts.addAll(parseGridShelfViewModel(shelf).filter { it.isShort })
            }
            obj["reelShelfRenderer"].obj()?.let { shelf ->
                shorts.addAll(parseReelShelfRenderer(shelf).filter { it.isShort })
            }
            obj["shortsLockupViewModel"].obj()?.let {
                parseShortsLockupViewModel(it)?.let(shorts::add)
            }
            obj["reelItemRenderer"].obj()?.let {
                parseReelItemRenderer(it)?.let(shorts::add)
            }
            // Only accept videoRenderer / lockupViewModel if genuinely a Short (<=65s & #short or explicit isShort flag)
            obj["videoRenderer"].obj()?.let(::parseVideoRenderer)?.let { v ->
                if (v.isShort || (v.durationMs != null && v.durationMs in 1_000L..65_000L && v.title.contains("#short", ignoreCase = true))) {
                    shorts.add(v.copy(isShort = true))
                }
            }
            obj["lockupViewModel"].obj()?.let(::parseLockupVideoRenderer)?.let { v ->
                if (v.isShort || (v.durationMs != null && v.durationMs in 1_000L..65_000L && v.title.contains("#short", ignoreCase = true))) {
                    shorts.add(v.copy(isShort = true))
                }
            }
            if (continuation == null) {
                continuation = obj.path("continuationItemRenderer", "continuationEndpoint", "continuationCommand", "token").str()
            }
        }

        val sections = root.path(
            "contents",
            "twoColumnSearchResultsRenderer",
            "primaryContents",
            "sectionListRenderer",
            "contents",
        ).arr().orEmpty()
        for (section in sections) {
            val secObj = section.obj() ?: continue
            secObj.path("continuationItemRenderer", "continuationEndpoint", "continuationCommand", "token").str()
                ?.let { if (continuation == null) continuation = it }
            secObj.path("itemSectionRenderer", "contents").arr().orEmpty().forEach { entry ->
                entry.obj()?.let(::handleEntry)
            }
        }

        // Continuation response (`onResponseReceivedCommands[].appendContinuationItemsAction.continuationItems[]`)
        root["onResponseReceivedCommands"].arr().orEmpty().forEach { cmd ->
            val contItems = cmd.obj()?.path("appendContinuationItemsAction", "continuationItems").arr().orEmpty()
            contItems.forEach { entry ->
                val obj = entry.obj() ?: return@forEach
                obj.path("itemSectionRenderer", "contents").arr().orEmpty().forEach { sub ->
                    sub.obj()?.let(::handleEntry)
                }
                handleEntry(obj)
            }
        }

        return shorts.distinctBy { it.id } to continuation
    }

    internal fun parseSingleVideoContent(obj: JsonObject): MediaTrack? {
        return obj["shortsLockupViewModel"].obj()?.let { parseShortsLockupViewModel(it) }
            ?: obj["reelItemRenderer"].obj()?.let { parseReelItemRenderer(it) }
            ?: obj["videoRenderer"].obj()?.let(::parseVideoRenderer)
            ?: obj["compactVideoRenderer"].obj()?.let(::parseCompactVideoRenderer)
            ?: obj["gridVideoRenderer"].obj()?.let(::parseVideoRenderer)
            ?: obj["lockupViewModel"].obj()?.let(::parseLockupVideoRenderer)
    }

    internal fun parseGridShelfViewModel(shelf: JsonObject): List<MediaTrack> {
        return shelf["contents"].arr().orEmpty().mapNotNull { entry ->
            val obj = entry.obj() ?: return@mapNotNull null
            parseSingleVideoContent(obj)
        }
    }

    internal fun parseReelShelfRenderer(shelf: JsonObject): List<MediaTrack> {
        return shelf["items"].arr().orEmpty().mapNotNull { entry ->
            val obj = entry.obj() ?: return@mapNotNull null
            obj["reelItemRenderer"].obj()?.let { parseReelItemRenderer(it) }
                ?: obj["shortsLockupViewModel"].obj()?.let { parseShortsLockupViewModel(it) }
        }
    }

    internal fun parseShortsLockupViewModel(
        vm: JsonObject,
        fallbackChannelId: String? = null,
        fallbackChannelName: String? = null,
        fallbackAvatarUrl: String? = null,
    ): MediaTrack? {
        val videoId = vm.path("onTap", "innertubeCommand", "reelWatchEndpoint", "videoId").str()
            ?: vm.path("onTap", "innertubeCommand", "watchEndpoint", "videoId").str()
            ?: vm["entityId"].str()?.substringAfter("shorts-shelf-item-", "")?.takeIf { it.length >= 6 }
            ?: return null

        val rawTitle = vm.path("overlayMetadata", "primaryText", "content").str()?.trim()
            ?: vm["accessibilityText"].str()?.substringBefore(" - play Short")?.trim()
            ?: "Short"
        val title = rawTitle.ifBlank { "Short" }

        val secondaryRaw = vm.path("overlayMetadata", "secondRow", "metadataParts").arr()
            ?.firstOrNull().obj()?.path("text", "content").str()?.trim()
            ?: vm.path("overlayMetadata", "secondaryText", "content").str()?.trim()
            .orEmpty()

        val secParts = secondaryRaw.split("·", "•").map { it.trim() }.filter { it.isNotEmpty() }
        val views = secParts.firstOrNull { it.contains("view", ignoreCase = true) }
            ?: secParts.firstOrNull()?.takeIf { !it.contains("ago", ignoreCase = true) }
        val published = secParts.firstOrNull { it.contains("ago", ignoreCase = true) }

        val thumb = ThumbnailHelper.pickBestUrl(
            vm.path("thumbnailViewModel", "thumbnailViewModel", "image", "sources").arr(),
        )
            ?: ThumbnailHelper.pickBestUrl(
                vm.path("onTap", "innertubeCommand", "reelWatchEndpoint", "thumbnail", "thumbnails").arr(),
            )
            ?: ThumbnailHelper.pickBestUrl(vm.path("thumbnail", "sources").arr())
            ?: ThumbnailHelper.videoFallbackUrl(videoId)

        // Extract channel hint when embedded inside params/accessibility if absent
        val channelIdFromParams = fallbackChannelId
            ?: vm.path("onTap", "innertubeCommand", "browseEndpoint", "browseId").str()?.takeIf { it.startsWith("UC") }

        return MediaTrack(
            id = videoId,
            title = title,
            artist = fallbackChannelName?.ifBlank { null } ?: "Shorts Creator",
            artworkUrl = thumb,
            channelId = channelIdFromParams,
            channelAvatarUrl = fallbackAvatarUrl,
            viewCountText = views,
            publishedTimeText = published,
            type = MediaItemType.VIDEO,
            isShort = true,
        )
    }

    internal fun parseReelItemRenderer(
        reel: JsonObject,
        fallbackChannelId: String? = null,
        fallbackChannelName: String? = null,
        fallbackAvatarUrl: String? = null,
    ): MediaTrack? {
        val videoId = reel["videoId"].str()
            ?: reel.path("navigationEndpoint", "reelWatchEndpoint", "videoId").str()
            ?: return null
        val title = reel.simpleText("headline") ?: reel.runsText("headline") ?: "Short"
        val views = reel.simpleText("viewCountText")
        val thumb = pickBestRawUrl(reel.path("thumbnail", "thumbnails").arr())
            ?: ThumbnailHelper.videoFallbackUrl(videoId)
        val channelId = fallbackChannelId
            ?: reel.path("navigationEndpoint", "browseEndpoint", "browseId").str()?.takeIf { it.startsWith("UC") }
        return MediaTrack(
            id = videoId,
            title = title,
            artist = fallbackChannelName?.ifBlank { null } ?: "Shorts Creator",
            artworkUrl = thumb,
            channelId = channelId,
            channelAvatarUrl = fallbackAvatarUrl,
            viewCountText = views,
            type = MediaItemType.VIDEO,
            isShort = true,
        )
    }

    internal fun parseLockupVideoRenderer(
        vm: JsonObject,
        fallbackChannelId: String? = null,
        fallbackChannelName: String? = null,
        fallbackAvatarUrl: String? = null,
    ): MediaTrack? {
        val contentType = vm["contentType"].str().orEmpty()
        if (contentType.isNotEmpty() &&
            contentType != "LOCKUP_CONTENT_TYPE_VIDEO" &&
            !contentType.contains("VIDEO", ignoreCase = true)
        ) {
            return null
        }

        val contentImage = vm["contentImage"].obj()
        val thumbVm = contentImage?.get("thumbnailViewModel").obj() ?: return null

        val videoId = vm["contentId"].str()
            ?: vm.path("rendererContext", "commandContext", "onTap", "innertubeCommand", "watchEndpoint", "videoId").str()
            ?: return null

        val metadataVm = vm.path("metadata", "lockupMetadataViewModel").obj()
        val title = metadataVm?.path("title", "content").str()?.trim()?.ifBlank { null }
            ?: vm.path("rendererContext", "accessibilityContext", "label").str()?.trim()?.ifBlank { null }
            ?: return null

        val durationText = thumbVm["overlays"].arr()?.firstNotNullOfOrNull { overlay ->
            overlay.obj()?.path("thumbnailBottomOverlayViewModel", "badges").arr()
                ?.firstNotNullOfOrNull { badge ->
                    val txt = badge.obj()?.path("thumbnailBadgeViewModel", "text").str()?.trim()
                    txt?.takeIf { it.isNotEmpty() }
                }
        }?.takeIf { looksLikeDuration(it) || it.equals("LIVE", ignoreCase = true) }

        val webPageType = vm.path(
            "rendererContext",
            "commandContext",
            "onTap",
            "innertubeCommand",
            "commandMetadata",
            "webCommandMetadata",
            "webPageType",
        ).str().orEmpty()
        val webUrl = vm.path(
            "rendererContext",
            "commandContext",
            "onTap",
            "innertubeCommand",
            "commandMetadata",
            "webCommandMetadata",
            "url",
        ).str().orEmpty()

        val artwork = pickBestRawUrl(thumbVm.path("image", "sources").arr())
            ?: ThumbnailHelper.videoFallbackUrl(videoId)

        var channelName: String? = null
        var viewCountText: String? = null
        var publishedText: String? = null

        val rows = metadataVm?.path("metadata", "contentMetadataViewModel", "metadataRows").arr().orEmpty()
        for ((rowIdx, rowEl) in rows.withIndex()) {
            val parts = rowEl.obj()?.get("metadataParts").arr().orEmpty()
            for (partEl in parts) {
                val part = partEl.obj() ?: continue
                val text = part.path("text", "content").str()?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                val a11y = part["accessibilityLabel"].str().orEmpty()
                val lowerText = text.lowercase()
                val lowerA11y = a11y.lowercase()
                when {
                    lowerText.contains("view") || lowerText.contains("watching") ||
                        lowerA11y.contains("view") || lowerA11y.contains("watching") -> {
                        viewCountText = if (lowerText.contains("view") || lowerText.contains("watching")) {
                            text
                        } else {
                            "$text views"
                        }
                    }

                    lowerText.contains("ago") || lowerText.startsWith("streamed") ||
                        lowerText.startsWith("premiered") || lowerA11y.contains("ago") -> {
                        publishedText = text
                    }

                    rowIdx == 0 && channelName == null -> {
                        channelName = text
                    }
                }
            }
        }

        val avatarObj = metadataVm?.path("image", "decoratedAvatarViewModel").obj()
        val channelAvatar = pickBestRawUrl(
            avatarObj?.path("avatar", "avatarViewModel", "image", "sources").arr(),
        ) ?: fallbackAvatarUrl
        val channelId = avatarObj?.path(
            "rendererContext",
            "commandContext",
            "onTap",
            "innertubeCommand",
            "browseEndpoint",
            "browseId",
        ).str()?.takeIf { it.startsWith("UC") } ?: fallbackChannelId

        val isShortItem = webPageType == "WEB_PAGE_TYPE_SHORTS" ||
            webUrl.startsWith("/shorts/") ||
            durationText?.equals("SHORTS", ignoreCase = true) == true

        return MediaTrack(
            id = videoId,
            title = title,
            artist = channelName ?: fallbackChannelName ?: "Creator",
            durationText = durationText,
            durationMs = parseDurationToMs(durationText),
            artworkUrl = artwork,
            type = MediaItemType.VIDEO,
            channelId = channelId,
            viewCountText = viewCountText,
            publishedTimeText = publishedText,
            channelAvatarUrl = channelAvatar,
            isShort = isShortItem,
        )
    }

    internal fun parseVideoRenderer(renderer: JsonObject): MediaTrack? {
        val videoId = renderer["videoId"].str() ?: return null
        val title = renderer.simpleText("title") ?: return null

        val ownerRuns = renderer.path("ownerText", "runs").arr()
            ?: renderer.path("longBylineText", "runs").arr()
            ?: renderer.path("shortBylineText", "runs").arr()
        val channelName = ownerRuns?.mapNotNull { it.obj()?.get("text").str() }
            ?.joinToString("")?.trim()?.ifBlank { null }
            ?: "Creator"
        val channelId = ownerRuns?.firstOrNull().obj()
            ?.path("navigationEndpoint", "browseEndpoint", "browseId").str()
            ?.takeIf { it.startsWith("UC") }

        val durationText = renderer.simpleText("lengthText")
            ?: renderer.path("thumbnailOverlays").arr()?.firstNotNullOfOrNull { overlay ->
                overlay.obj()?.path("thumbnailOverlayTimeStatusRenderer", "text")?.let { el ->
                    el.obj()?.get("simpleText").str()
                        ?: el.obj()?.runsText()?.takeIf { it.isNotBlank() }
                }
            }
        val overlayStyle = renderer.path("thumbnailOverlays").arr()?.firstNotNullOfOrNull { overlay ->
            overlay.obj()?.path("thumbnailOverlayTimeStatusRenderer", "style").str()
        }
        val webUrl = renderer.path("navigationEndpoint", "commandMetadata", "webCommandMetadata", "url").str().orEmpty()
        val isShortItem = renderer.path("navigationEndpoint", "reelWatchEndpoint", "videoId").str() != null ||
            overlayStyle.equals("SHORTS", ignoreCase = true) ||
            webUrl.startsWith("/shorts/")

        val viewCountText = renderer.simpleText("shortViewCountText")
            ?: renderer.simpleText("viewCountText")
        val publishedText = renderer.simpleText("publishedTimeText")

        val artwork = pickBestRawUrl(renderer.path("thumbnail", "thumbnails").arr())
            ?: pickBestRawUrl(renderer.path("thumbnail", "sources").arr())
            ?: ThumbnailHelper.videoFallbackUrl(videoId)
        val avatar = pickBestRawUrl(
            renderer.path(
                "channelThumbnailSupportedRenderers",
                "channelThumbnailWithLinkRenderer",
                "thumbnail",
                "thumbnails",
            ).arr(),
        )

        return MediaTrack(
            id = videoId,
            title = title,
            artist = channelName,
            durationText = durationText,
            durationMs = parseDurationToMs(durationText),
            artworkUrl = artwork,
            type = MediaItemType.VIDEO,
            channelId = channelId,
            viewCountText = viewCountText,
            publishedTimeText = publishedText,
            channelAvatarUrl = avatar,
            isShort = isShortItem,
        )
    }

    internal fun parseCompactVideoRenderer(renderer: JsonObject): MediaTrack? {
        val videoId = renderer["videoId"].str() ?: return null
        val title = renderer.simpleText("title") ?: return null
        val bylineRuns = renderer.path("longBylineText", "runs").arr()
            ?: renderer.path("shortBylineText", "runs").arr()
        val channelName = bylineRuns?.mapNotNull { it.obj()?.get("text").str() }
            ?.joinToString("")?.trim()?.ifBlank { null }
            ?: "Creator"
        val channelId = bylineRuns?.firstOrNull().obj()
            ?.path("navigationEndpoint", "browseEndpoint", "browseId").str()
            ?.takeIf { it.startsWith("UC") }

        val webUrl = renderer.path("navigationEndpoint", "commandMetadata", "webCommandMetadata", "url").str().orEmpty()
        val isShortItem = renderer.path("navigationEndpoint", "reelWatchEndpoint", "videoId").str() != null ||
            webUrl.startsWith("/shorts/")

        val durationText = renderer.simpleText("lengthText")
        val viewCountText = renderer.simpleText("shortViewCountText")
            ?: renderer.simpleText("viewCountText")
        val publishedText = renderer.simpleText("publishedTimeText")
        val artwork = pickBestRawUrl(renderer.path("thumbnail", "thumbnails").arr())
            ?: pickBestRawUrl(renderer.path("thumbnail", "sources").arr())
            ?: ThumbnailHelper.videoFallbackUrl(videoId)
        val avatar = pickBestRawUrl(renderer.path("channelThumbnail", "thumbnails").arr())

        return MediaTrack(
            id = videoId,
            title = title,
            artist = channelName,
            durationText = durationText,
            durationMs = parseDurationToMs(durationText),
            artworkUrl = artwork,
            type = MediaItemType.VIDEO,
            channelId = channelId,
            viewCountText = viewCountText,
            publishedTimeText = publishedText,
            channelAvatarUrl = avatar,
            isShort = isShortItem,
        )
    }

    private fun extractVideosFromShelf(shelfObj: JsonObject): List<MediaTrack> {
        val items = shelfObj.path("content", "horizontalListRenderer", "items").arr()
            ?: shelfObj.path("content", "expandedShelfContentsRenderer", "items").arr()
            ?: shelfObj.path("content", "gridRenderer", "items").arr()
            ?: return emptyList()
        return items.mapNotNull { entry ->
            val obj = entry.obj() ?: return@mapNotNull null
            parseSingleVideoContent(obj)
        }
    }

    private fun looksLikeDuration(value: String): Boolean {
        return value.contains(':') && value.all { it.isDigit() || it == ':' }
    }

    internal fun pickBestRawUrl(thumbnails: JsonArray?): String? {
        return ThumbnailHelper.pickBestUrl(thumbnails)
    }
}
