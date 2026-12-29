package io.github.aethermusic.innertube.parser

import io.github.aethermusic.innertube.model.CommentItem
import io.github.aethermusic.innertube.model.CommentsPage
import io.github.aethermusic.innertube.model.MediaTrack
import io.github.aethermusic.innertube.model.VideoWatchResult
import io.github.aethermusic.innertube.parser.JsonNav.arr
import io.github.aethermusic.innertube.parser.JsonNav.obj
import io.github.aethermusic.innertube.parser.JsonNav.path
import io.github.aethermusic.innertube.parser.JsonNav.runsText
import io.github.aethermusic.innertube.parser.JsonNav.simpleText
import io.github.aethermusic.innertube.parser.JsonNav.str
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Parses `WEB` `next` watch responses (channel header, related videos, comments continuation)
 * and comments continuation payloads (supporting both `commentEntityPayload` and `commentRenderer`).
 */
object CommentsParser {

    fun parseWatchNext(videoId: String, root: JsonObject): VideoWatchResult {
        val watchResults = root.path("contents", "twoColumnWatchNextResults").obj()

        var title: String? = null
        var viewCountText: String? = null
        var channelName: String? = null
        var channelId: String? = null
        var channelAvatarUrl: String? = null
        var subscriberCountText: String? = null
        var commentsContinuation: String? = null

        val primaryContents = watchResults
            ?.path("results", "results", "contents").arr().orEmpty()

        for (element in primaryContents) {
            val obj = element.obj() ?: continue
            obj["videoPrimaryInfoRenderer"].obj()?.let { primary ->
                title = primary.simpleText("title") ?: title
                viewCountText = primary.path("viewCount", "videoViewCountRenderer").obj()
                    ?.let { vc -> vc.simpleText("shortViewCount") ?: vc.simpleText("viewCount") }
                    ?: viewCountText
            }
            obj["videoSecondaryInfoRenderer"].obj()?.let { secondary ->
                val owner = secondary.path("owner", "videoOwnerRenderer").obj()
                if (owner != null) {
                    channelName = owner.runsText("title") ?: channelName
                    channelId = owner.path("navigationEndpoint", "browseEndpoint", "browseId").str()
                        ?: owner.path("title", "runs").arr()?.firstOrNull().obj()
                            ?.path("navigationEndpoint", "browseEndpoint", "browseId").str()
                        ?: channelId
                    channelAvatarUrl = ThumbnailHelper.pickBestUrl(
                        owner.path("thumbnail", "thumbnails").arr(),
                    ) ?: channelAvatarUrl
                    subscriberCountText = owner.simpleText("subscriberCountText") ?: subscriberCountText
                }
            }
            obj["itemSectionRenderer"].obj()?.let { section ->
                val sectionId = section["sectionIdentifier"].str()
                if (commentsContinuation == null && (sectionId == "comment-item-section" || section["targetId"].str() == "comments-section")) {
                    commentsContinuation = extractContinuationToken(section["contents"].arr())
                }
            }
        }

        // Also check engagementPanels for comments continuation if absent in primary contents.
        if (commentsContinuation == null) {
            root["engagementPanels"].arr().orEmpty().forEach { panel ->
                val renderer = panel.obj()?.get("engagementPanelSectionListRenderer").obj() ?: return@forEach
                val targetId = renderer["targetId"].str().orEmpty()
                if (commentsContinuation == null && targetId.contains("comment", ignoreCase = true)) {
                    val sectionContents = renderer.path("content", "sectionListRenderer", "contents").arr().orEmpty()
                    for (entry in sectionContents) {
                        val token = extractContinuationToken(
                            entry.obj()?.path("itemSectionRenderer", "contents").arr(),
                        )
                        if (!token.isNullOrBlank()) {
                            commentsContinuation = token
                            break
                        }
                    }
                }
            }
        }

        // Related videos from secondary column (supports modern lockupViewModel + classic renderers)
        val secondaryResults = watchResults
            ?.path("secondaryResults", "secondaryResults", "results").arr().orEmpty()
        val related = mutableListOf<MediaTrack>()
        val seenIds = mutableSetOf(videoId)

        fun collectRelatedEntry(entryObj: JsonObject) {
            val candidate = entryObj["lockupViewModel"].obj()?.let {
                VideoBrowseParser.parseLockupVideoRenderer(it)
            } ?: entryObj["compactVideoRenderer"].obj()?.let(VideoBrowseParser::parseCompactVideoRenderer)
                ?: entryObj["videoRenderer"].obj()?.let(VideoBrowseParser::parseVideoRenderer)
                ?: entryObj["gridVideoRenderer"].obj()?.let(VideoBrowseParser::parseVideoRenderer)

            if (candidate != null && seenIds.add(candidate.id)) {
                related += candidate
                return
            }

            // Recurse into nested sections / autoplay containers
            entryObj["itemSectionRenderer"].obj()?.get("contents").arr()?.forEach { child ->
                child.obj()?.let(::collectRelatedEntry)
            }
            entryObj["compactAutoplayRenderer"].obj()?.get("contents").arr()?.forEach { child ->
                child.obj()?.let(::collectRelatedEntry)
            }
        }

        for (entry in secondaryResults) {
            entry.obj()?.let(::collectRelatedEntry)
        }

        return VideoWatchResult(
            videoId = videoId,
            title = title,
            channelName = channelName,
            channelId = channelId,
            channelAvatarUrl = channelAvatarUrl,
            subscriberCountText = subscriberCountText,
            viewCountText = viewCountText,
            relatedVideos = related,
            commentsContinuation = commentsContinuation,
        )
    }

    fun parseCommentsPage(root: JsonObject): CommentsPage {
        val comments = mutableListOf<CommentItem>()
        val seenIds = mutableSetOf<String>()
        var nextContinuation: String? = null

        // Modern frameworkUpdates entity payloads (`commentEntityPayload`)
        val mutations = root.path("frameworkUpdates", "entityBatchUpdate", "mutations").arr().orEmpty()
        for (mutation in mutations) {
            val payload = mutation.obj()?.path("payload", "commentEntityPayload").obj() ?: continue
            val props = payload["properties"].obj() ?: continue
            val id = props["commentId"].str() ?: continue
            val text = props.path("content", "content").str()?.trim()?.ifBlank { null } ?: continue
            val authorObj = payload["author"].obj()
            val author = authorObj?.get("displayName").str()?.ifBlank { null } ?: "Viewer"
            val avatar = authorObj?.get("avatarThumbnailUrl").str()
            val published = props["publishedTime"].str()
            val toolbar = payload["toolbar"].obj()
            val likes = toolbar?.get("likeCountNotliked").str()?.ifBlank { null }
                ?: toolbar?.get("likeCountA11y").str()?.ifBlank { null }
            val replies = toolbar?.get("replyCount").str()?.ifBlank { null }

            if (seenIds.add(id)) {
                comments += CommentItem(
                    id = id,
                    author = author,
                    authorAvatarUrl = avatar,
                    text = text,
                    publishedTimeText = published,
                    likeCountText = likes,
                    replyCountText = replies,
                )
            }
        }

        // Classic `onResponseReceivedEndpoints` -> `commentThreadRenderer` -> `commentRenderer`
        val endpoints = root["onResponseReceivedEndpoints"].arr().orEmpty()
        for (ep in endpoints) {
            val epObj = ep.obj() ?: continue
            val items = epObj.path("reloadContinuationItemsCommand", "continuationItems").arr()
                ?: epObj.path("appendContinuationItemsAction", "continuationItems").arr()
                ?: continue

            for (item in items) {
                val obj = item.obj() ?: continue
                if (nextContinuation == null) {
                    obj.path("continuationItemRenderer", "continuationEndpoint", "continuationCommand", "token")
                        .str()?.let { nextContinuation = it }
                }
                val commentRenderer = obj.path("commentThreadRenderer", "comment", "commentRenderer").obj()
                    ?: continue
                val id = commentRenderer["commentId"].str() ?: continue
                val text = commentRenderer.runsText("contentText") ?: commentRenderer.simpleText("contentText")
                    ?: continue
                val author = commentRenderer.simpleText("authorText") ?: "Viewer"
                val avatar = ThumbnailHelper.pickBestUrl(
                    commentRenderer.path("authorThumbnail", "thumbnails").arr(),
                )
                val published = commentRenderer.simpleText("publishedTimeText")
                val likes = commentRenderer.simpleText("voteCount")
                val replies = commentRenderer.path("replyCount").str()

                if (seenIds.add(id)) {
                    comments += CommentItem(
                        id = id,
                        author = author,
                        authorAvatarUrl = avatar,
                        text = text,
                        publishedTimeText = published,
                        likeCountText = likes,
                        replyCountText = replies,
                    )
                }
            }
        }

        return CommentsPage(
            comments = comments,
            continuation = nextContinuation,
        )
    }

    private fun extractContinuationToken(array: kotlinx.serialization.json.JsonArray?): String? {
        if (array.isNullOrEmpty()) return null
        for (element: JsonElement in array) {
            val token = element.obj()
                ?.path("continuationItemRenderer", "continuationEndpoint", "continuationCommand", "token")
                .str()
            if (!token.isNullOrBlank()) return token
        }
        return null
    }
}
