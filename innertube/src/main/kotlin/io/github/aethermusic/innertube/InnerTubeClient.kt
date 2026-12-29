package io.github.aethermusic.innertube

import io.github.aethermusic.innertube.client.AuthHelper
import io.github.aethermusic.innertube.client.EndpointConfig
import io.github.aethermusic.innertube.model.ArtistPage
import io.github.aethermusic.innertube.model.ArtistSongsPage
import io.github.aethermusic.innertube.model.AudioQuality
import io.github.aethermusic.innertube.model.ChannelPage
import io.github.aethermusic.innertube.model.ChannelVideosPage
import io.github.aethermusic.innertube.model.CommentsPage
import io.github.aethermusic.innertube.model.HomeShelf
import io.github.aethermusic.innertube.model.InnerTubeAuth
import io.github.aethermusic.innertube.model.MediaItemType
import io.github.aethermusic.innertube.model.MediaTrack
import io.github.aethermusic.innertube.model.NextQueueResult
import io.github.aethermusic.innertube.model.RemoteLyricsPayload
import io.github.aethermusic.innertube.model.SearchFilter
import io.github.aethermusic.innertube.model.SearchResult
import io.github.aethermusic.innertube.model.StreamResult
import io.github.aethermusic.innertube.model.VideoWatchResult
import io.github.aethermusic.innertube.parser.ArtistParser
import io.github.aethermusic.innertube.parser.BrowseParser
import io.github.aethermusic.innertube.parser.ChannelParser
import io.github.aethermusic.innertube.parser.CommentsParser
import io.github.aethermusic.innertube.parser.JsonNav.obj
import io.github.aethermusic.innertube.parser.JsonNav.path
import io.github.aethermusic.innertube.parser.JsonNav.str
import io.github.aethermusic.innertube.parser.NextParser
import io.github.aethermusic.innertube.parser.PlayerParser
import io.github.aethermusic.innertube.parser.SearchParser
import io.github.aethermusic.innertube.parser.StreamExtractionException
import io.github.aethermusic.innertube.parser.VideoBrowseParser
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

class InnerTubeClient(
    engine: HttpClientEngine = OkHttp.create(),
    private val language: String = "en",
    private val region: String = "IN",
) : AutoCloseable {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    private val httpClient = HttpClient(engine) {
        install(ContentNegotiation) {
            json(this@InnerTubeClient.json)
        }
        install(HttpTimeout) {
            requestTimeoutMillis = 20_000
            connectTimeoutMillis = 12_000
            socketTimeoutMillis = 20_000
        }
    }

    @Volatile
    private var visitorData: String? = null

    @Volatile
    private var authSession: InnerTubeAuth? = null

    val isSignedIn: Boolean
        get() = authSession?.cookie?.let(AuthHelper::hasRequiredAuthCookies) == true

    val currentAuth: InnerTubeAuth?
        get() = authSession

    fun setAuth(auth: InnerTubeAuth?) {
        authSession = auth?.takeIf { AuthHelper.hasRequiredAuthCookies(it.cookie) }
        if (!auth?.visitorData.isNullOrBlank()) {
            visitorData = auth.visitorData
        }
    }

    suspend fun browseHome(): List<HomeShelf> {
        val body = buildJsonObject {
            put("context", EndpointConfig.buildContext(EndpointConfig.WEB_REMIX, language, region, visitorData))
            put("browseId", EndpointConfig.HOME_BROWSE_ID)
        }
        val response = post("browse", EndpointConfig.WEB_REMIX, body)
        captureVisitorData(response)
        return BrowseParser.parseHomeShelves(response)
    }

    suspend fun browseVideoHome(): List<HomeShelf> {
        val body = buildJsonObject {
            put("context", EndpointConfig.buildContext(EndpointConfig.WEB, language, region, visitorData))
            put("browseId", EndpointConfig.VIDEO_HOME_BROWSE_ID)
        }
        val response = post("browse", EndpointConfig.WEB, body)
        captureVisitorData(response)
        return VideoBrowseParser.parseVideoHomeShelves(response)
    }

    suspend fun search(
        query: String,
        filter: SearchFilter = SearchFilter.SONGS,
    ): SearchResult {
        val body = buildJsonObject {
            put("context", EndpointConfig.buildContext(EndpointConfig.WEB_REMIX, language, region, visitorData))
            put("query", query)
            put("params", filter.param)
        }
        val response = post("search", EndpointConfig.WEB_REMIX, body)
        captureVisitorData(response)
        val parsed = SearchParser.parseSearch(query, filter, response)
        if (parsed.items.isNotEmpty()) return parsed

        // Fallback to unfiltered query if filtered endpoint yields empty results anonymously.
        val fallbackBody = buildJsonObject {
            put("context", EndpointConfig.buildContext(EndpointConfig.WEB_REMIX, language, region, visitorData))
            put("query", query)
        }
        val fallbackResponse = post("search", EndpointConfig.WEB_REMIX, fallbackBody)
        captureVisitorData(fallbackResponse)
        val unfiltered = SearchParser.parseSearch(query, filter, fallbackResponse)
        return unfiltered.copy(
            items = unfiltered.items.filter { item ->
                when (filter) {
                    SearchFilter.SONGS -> item.isPlayable
                    SearchFilter.ALBUMS -> item.type == MediaItemType.ALBUM
                    SearchFilter.ARTISTS -> item.type == MediaItemType.ARTIST
                    SearchFilter.PLAYLISTS -> item.type == MediaItemType.PLAYLIST
                }
            },
        )
    }

    suspend fun searchVideos(query: String): List<MediaTrack> {
        val body = buildJsonObject {
            put("context", EndpointConfig.buildContext(EndpointConfig.WEB, language, region, visitorData))
            put("query", query)
        }
        val response = post("search", EndpointConfig.WEB, body)
        captureVisitorData(response)
        return VideoBrowseParser.parseVideoSearch(response)
    }

    suspend fun getChannel(channelId: String, params: String? = null): ChannelPage {
        val body = buildJsonObject {
            put("context", EndpointConfig.buildContext(EndpointConfig.WEB, language, region, visitorData))
            put("browseId", channelId)
            params?.takeIf { it.isNotBlank() }?.let { put("params", it) }
        }
        val response = post("browse", EndpointConfig.WEB, body)
        captureVisitorData(response)
        return ChannelParser.parseChannel(channelId, response)
    }

    suspend fun getChannelContinuation(
        continuation: String,
        channelId: String,
        channelName: String,
        avatarUrl: String?,
    ): ChannelVideosPage {
        val body = buildJsonObject {
            put("context", EndpointConfig.buildContext(EndpointConfig.WEB, language, region, visitorData))
            put("continuation", continuation)
        }
        val response = post("browse", EndpointConfig.WEB, body)
        captureVisitorData(response)
        return ChannelParser.parseChannelContinuation(response, channelId, channelName, avatarUrl)
    }

    suspend fun subscribeChannel(channelId: String): Boolean {
        if (!isSignedIn) return false
        val body = buildJsonObject {
            put("context", EndpointConfig.buildContext(EndpointConfig.WEB, language, region, visitorData))
            putJsonArray("channelIds") { add(channelId) }
        }
        post("subscription/subscribe", EndpointConfig.WEB, body)
        return true
    }

    suspend fun unsubscribeChannel(channelId: String): Boolean {
        if (!isSignedIn) return false
        val body = buildJsonObject {
            put("context", EndpointConfig.buildContext(EndpointConfig.WEB, language, region, visitorData))
            putJsonArray("channelIds") { add(channelId) }
        }
        post("subscription/unsubscribe", EndpointConfig.WEB, body)
        return true
    }

    suspend fun getSubscribedChannels(): List<MediaTrack> {
        if (!isSignedIn) {
            throw IllegalStateException("Please sign in first to load your subscriptions.")
        }
        val merged = LinkedHashMap<String, MediaTrack>()
        var lastError: Throwable? = null

        // Primary: /youtubei/v1/guide (returns full subscribed channels sidebar for authenticated account)
        runCatching {
            val guideBody = buildJsonObject {
                put("context", EndpointConfig.buildContext(EndpointConfig.WEB, language, region, visitorData))
            }
            val guideResp = post("guide", EndpointConfig.WEB, guideBody)
            captureVisitorData(guideResp)
            checkApiError(guideResp)
            ChannelParser.parseSubscribedChannels(guideResp)
        }.onSuccess { list ->
            list.forEach { merged.putIfAbsent(it.id, it) }
        }.onFailure { lastError = it }

        // Secondary: FEchannels browse (adds subscriber counts when available)
        runCatching {
            val body = buildJsonObject {
                put("context", EndpointConfig.buildContext(EndpointConfig.WEB, language, region, visitorData))
                put("browseId", EndpointConfig.CHANNELS_BROWSE_ID)
            }
            val response = post("browse", EndpointConfig.WEB, body)
            captureVisitorData(response)
            checkApiError(response)
            ChannelParser.parseSubscribedChannels(response)
        }.onSuccess { list ->
            list.forEach { ch ->
                val existing = merged[ch.id]
                if (existing == null) {
                    merged[ch.id] = ch
                } else if (existing.artist.isBlank() && ch.artist.isNotBlank()) {
                    merged[ch.id] = existing.copy(artist = ch.artist)
                }
            }
        }.onFailure { if (lastError == null) lastError = it }

        if (merged.isEmpty() && lastError != null) {
            throw lastError
        }
        return merged.values.toList()
    }

    suspend fun getSubscriptionFeed(): List<HomeShelf> {
        if (!isSignedIn) return emptyList()
        val body = buildJsonObject {
            put("context", EndpointConfig.buildContext(EndpointConfig.WEB, language, region, visitorData))
            put("browseId", EndpointConfig.SUBSCRIPTIONS_BROWSE_ID)
        }
        val response = post("browse", EndpointConfig.WEB, body)
        captureVisitorData(response)
        checkApiError(response)
        return VideoBrowseParser.parseVideoHomeShelves(response)
    }

    suspend fun searchShortsWithContinuation(
        query: String,
        continuation: String? = null,
    ): Pair<List<MediaTrack>, String?> {
        val body = buildJsonObject {
            put("context", EndpointConfig.buildContext(EndpointConfig.WEB, language, region, visitorData))
            if (!continuation.isNullOrBlank()) {
                put("continuation", continuation)
            } else {
                put("query", query)
            }
        }
        val response = post("search", EndpointConfig.WEB, body)
        captureVisitorData(response)
        return VideoBrowseParser.parseShortsSearchWithContinuation(response)
    }

    suspend fun searchShorts(query: String): List<MediaTrack> {
        return searchShortsWithContinuation(query).first
    }

    suspend fun getShortsFeed(): List<MediaTrack> {
        val primary = runCatching { searchShorts("#shorts") }.getOrDefault(emptyList())
        if (primary.isNotEmpty()) return primary.distinctBy { it.id }.take(30)
        val secondary = runCatching { searchShorts("trending #shorts") }.getOrDefault(emptyList())
        if (secondary.isNotEmpty()) return secondary.distinctBy { it.id }.take(30)
        return emptyList()
    }

    suspend fun getAccountHistory(isMusic: Boolean): List<MediaTrack> {
        if (!isSignedIn) {
            throw IllegalStateException("Please sign in to sync account history.")
        }
        val profile = if (isMusic) EndpointConfig.WEB_REMIX else EndpointConfig.WEB
        val browseId = if (isMusic) "FEmusic_history" else "FEhistory"

        suspend fun fetch(body: JsonObject, includePageId: Boolean): JsonObject {
            val resp = post("browse", profile, body, includePageId = includePageId)
            captureVisitorData(resp)
            checkApiError(resp)
            return resp
        }

        val initialBody = buildJsonObject {
            put("context", EndpointConfig.buildContext(profile, language, region, visitorData))
            put("browseId", browseId)
        }
        // Retry once without X-Goog-PageId when a personal account's DELEGATED_SESSION_ID causes a rejection.
        val firstResp = try {
            fetch(initialBody, includePageId = true)
        } catch (firstErr: Throwable) {
            if (!authSession?.dataSyncId.isNullOrBlank()) {
                fetch(initialBody, includePageId = false)
            } else {
                throw firstErr
            }
        }

        val (page1, nextToken) = if (isMusic) {
            BrowseParser.parseMusicHistoryWithContinuation(firstResp)
        } else {
            VideoBrowseParser.parseVideoHistoryWithContinuation(firstResp)
        }

        val combined = LinkedHashMap<String, MediaTrack>()
        page1.forEach { combined.putIfAbsent(it.id, it) }

        if (!nextToken.isNullOrBlank() && combined.size < 60) {
            runCatching {
                val contBody = buildJsonObject {
                    put("context", EndpointConfig.buildContext(profile, language, region, visitorData))
                    put("continuation", nextToken)
                }
                val contResp = fetch(contBody, includePageId = true)
                val (page2, _) = if (isMusic) {
                    BrowseParser.parseMusicHistoryWithContinuation(contResp)
                } else {
                    VideoBrowseParser.parseVideoHistoryWithContinuation(contResp)
                }
                page2.forEach { combined.putIfAbsent(it.id, it) }
            }
        }

        return combined.values.toList()
    }

    private fun checkApiError(response: JsonObject) {
        val errObj = response["error"].obj() ?: return
        val message = errObj["message"].str() ?: "Account request failed (${errObj["code"]})"
        throw IllegalStateException(message)
    }

    suspend fun getArtist(artistId: String): ArtistPage {
        val body = buildJsonObject {
            put("context", EndpointConfig.buildContext(EndpointConfig.WEB_REMIX, language, region, visitorData))
            put("browseId", artistId)
        }
        val response = post("browse", EndpointConfig.WEB_REMIX, body)
        captureVisitorData(response)
        return ArtistParser.parseArtist(artistId, response)
    }

    suspend fun getArtistAllSongs(
        browseId: String,
        params: String? = null,
        fallbackArtistId: String? = null,
        fallbackArtistName: String = "Artist",
    ): ArtistSongsPage {
        val body = buildJsonObject {
            put("context", EndpointConfig.buildContext(EndpointConfig.WEB_REMIX, language, region, visitorData))
            put("browseId", browseId)
            params?.takeIf { it.isNotBlank() }?.let { put("params", it) }
        }
        val response = post("browse", EndpointConfig.WEB_REMIX, body)
        captureVisitorData(response)
        return ArtistParser.parseArtistSongsPage(response, fallbackArtistId, fallbackArtistName)
    }

    suspend fun getArtistSongsContinuation(
        continuation: String,
        fallbackArtistId: String? = null,
        fallbackArtistName: String = "Artist",
    ): ArtistSongsPage {
        val body = buildJsonObject {
            put("context", EndpointConfig.buildContext(EndpointConfig.WEB_REMIX, language, region, visitorData))
            put("continuation", continuation)
        }
        val response = post("browse", EndpointConfig.WEB_REMIX, body)
        captureVisitorData(response)
        return ArtistParser.parseArtistSongsPage(response, fallbackArtistId, fallbackArtistName)
    }

    suspend fun getVideoWatchData(videoId: String): VideoWatchResult {
        val body = buildJsonObject {
            put("context", EndpointConfig.buildContext(EndpointConfig.WEB, language, region, visitorData))
            put("videoId", videoId)
        }
        val response = post("next", EndpointConfig.WEB, body)
        captureVisitorData(response)
        return CommentsParser.parseWatchNext(videoId, response)
    }

    suspend fun getVideoComments(continuation: String): CommentsPage {
        val body = buildJsonObject {
            put("context", EndpointConfig.buildContext(EndpointConfig.WEB, language, region, visitorData))
            put("continuation", continuation)
        }
        val response = post("next", EndpointConfig.WEB, body)
        captureVisitorData(response)
        return CommentsParser.parseCommentsPage(response)
    }

    suspend fun next(trackId: String): NextQueueResult {
        val body = buildJsonObject {
            put("context", EndpointConfig.buildContext(EndpointConfig.WEB_REMIX, language, region, visitorData))
            put("videoId", trackId)
            put("isAudioOnly", true)
        }
        val response = post("next", EndpointConfig.WEB_REMIX, body)
        captureVisitorData(response)
        return NextParser.parseNext(response)
    }

    suspend fun browseLyrics(browseId: String): RemoteLyricsPayload {
        val body = buildJsonObject {
            put("context", EndpointConfig.buildContext(EndpointConfig.ANDROID_MUSIC, language, region, visitorData))
            put("browseId", browseId)
        }
        val response = post("browse", EndpointConfig.ANDROID_MUSIC, body)
        return NextParser.parseLyricsBrowse(browseId, response)
    }

    suspend fun player(
        trackId: String,
        quality: AudioQuality = AudioQuality.HIGH,
        excludeClientNames: Set<String> = emptySet(),
    ): StreamResult {
        val candidates = EndpointConfig.STREAM_FALLBACK_PROFILES.filterNot {
            it.clientName in excludeClientNames
        }
        val errors = mutableListOf<String>()
        for (profile in candidates) {
            try {
                val body = buildJsonObject {
                    put("context", EndpointConfig.buildContext(profile, language, region, visitorData))
                    put("videoId", trackId)
                    put("contentCheckOk", true)
                    put("racyCheckOk", true)
                }
                val response = post("player", profile, body)
                captureVisitorData(response)
                return PlayerParser.parsePlayer(
                    root = response,
                    quality = quality,
                    requestHeaders = EndpointConfig.streamHeadersFor(profile),
                    clientName = profile.clientName,
                )
            } catch (t: Throwable) {
                errors += "${profile.clientName}: ${t.message ?: t::class.simpleName}"
            }
        }
        throw StreamExtractionException(
            "Unable to resolve audio stream for $trackId (${errors.joinToString("; ")})",
        )
    }

    private fun captureVisitorData(response: JsonObject) {
        val extracted = response.path("responseContext", "visitorData").str()
        if (!extracted.isNullOrBlank()) {
            visitorData = extracted
        }
    }

    private suspend fun post(
        endpoint: String,
        profile: EndpointConfig.ClientProfile,
        body: JsonObject,
        includePageId: Boolean = true,
    ): JsonObject {
        val url = "${profile.host}${EndpointConfig.API_PATH}/$endpoint?prettyPrint=false"
        return httpClient.post(url) {
            contentType(ContentType.Application.Json)
            header(HttpHeaders.UserAgent, profile.userAgent)
            header(EndpointConfig.HEADER_CLIENT_NAME, profile.clientHeaderId)
            header(EndpointConfig.HEADER_CLIENT_VERSION, profile.clientVersion)
            header(EndpointConfig.HEADER_API_FORMAT_VERSION, "2")
            visitorData?.takeIf { it.isNotBlank() }?.let {
                header(EndpointConfig.HEADER_VISITOR_ID, it)
            }
            if (profile.sendOriginHeaders) {
                header(HttpHeaders.Origin, profile.host)
                header(HttpHeaders.Referrer, "${profile.host}/")
            }
            val activeAuth = authSession
            if (activeAuth != null && (endpoint != "player" || profile.sendOriginHeaders)) {
                header(HttpHeaders.Cookie, activeAuth.cookie)
                header(EndpointConfig.HEADER_AUTH_USER, activeAuth.authUser)
                if (includePageId) {
                    activeAuth.dataSyncId?.takeIf { it.isNotBlank() }?.let { raw ->
                        val pageId = raw.substringBefore("||").takeIf { it.isNotBlank() }
                        if (pageId != null) header(EndpointConfig.HEADER_PAGE_ID, pageId)
                    }
                }
                header(EndpointConfig.HEADER_X_ORIGIN, profile.host)
                AuthHelper.computeSapiSidHash(activeAuth.cookie, profile.host)?.let { hash ->
                    header(HttpHeaders.Authorization, hash)
                }
            }
            setBody(body)
        }.body()
    }

    override fun close() {
        httpClient.close()
    }
}
