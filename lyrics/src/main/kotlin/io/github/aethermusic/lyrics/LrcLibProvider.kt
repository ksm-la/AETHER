package io.github.aethermusic.lyrics

import io.github.aethermusic.lyrics.model.LyricsDocument
import io.github.aethermusic.lyrics.model.LyricsQuery
import io.github.aethermusic.lyrics.model.LyricsSource
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs

@Serializable
private data class LrcLibResponse(
    val id: Long? = null,
    val trackName: String? = null,
    val artistName: String? = null,
    val albumName: String? = null,
    val duration: Double? = null,
    val syncedLyrics: String? = null,
    val plainLyrics: String? = null,
)

class LrcLibProvider(
    engine: HttpClientEngine = OkHttp.create(),
) : AutoCloseable {

    private val httpClient = HttpClient(engine) {
        install(ContentNegotiation) {
            json(
                Json {
                    ignoreUnknownKeys = true
                    isLenient = true
                },
            )
        }
        install(HttpTimeout) {
            requestTimeoutMillis = 12_000
            connectTimeoutMillis = 8_000
        }
    }

    suspend fun fetchLyrics(query: LyricsQuery): LyricsDocument? {
        if (query.title.isBlank()) return null
        val exact = fetchExact(query)
        val chosen = exact ?: fetchSearchBest(query) ?: return null

        val synced = chosen.syncedLyrics?.takeIf { it.isNotBlank() }
        if (synced != null) {
            return LrcParser.parse(
                trackId = query.trackId,
                lrcText = synced,
                source = LyricsSource.LRCLIB,
                attribution = "LRCLIB",
            )
        }

        val plain = chosen.plainLyrics?.takeIf { it.isNotBlank() } ?: return null
        return LyricsDocument(
            trackId = query.trackId,
            source = LyricsSource.LRCLIB,
            attribution = "LRCLIB",
            plainText = plain,
        )
    }

    private suspend fun fetchExact(query: LyricsQuery): LrcLibResponse? {
        return runCatching {
            val response = httpClient.get("https://lrclib.net/api/get") {
                header(HttpHeaders.UserAgent, "AetherMusic/1.0 (https://github.com/aethermusic)")
                parameter("track_name", query.title)
                if (query.artist.isNotBlank()) parameter("artist_name", query.artist)
                if (!query.album.isNullOrBlank()) parameter("album_name", query.album)
                query.durationMs?.let { parameter("duration", (it / 1000L).toInt()) }
            }
            if (response.status == HttpStatusCode.OK) response.body<LrcLibResponse>() else null
        }.getOrNull()
    }

    private suspend fun fetchSearchBest(query: LyricsQuery): LrcLibResponse? {
        return runCatching {
            val response = httpClient.get("https://lrclib.net/api/search") {
                header(HttpHeaders.UserAgent, "AetherMusic/1.0 (https://github.com/aethermusic)")
                parameter("track_name", query.title)
                if (query.artist.isNotBlank()) parameter("artist_name", query.artist)
            }
            if (response.status != HttpStatusCode.OK) return@runCatching null
            val list = response.body<List<LrcLibResponse>>()
            if (list.isEmpty()) return@runCatching null
            val targetSec = query.durationMs?.div(1000.0)
            list.minByOrNull { item ->
                val durationPenalty = if (targetSec != null && item.duration != null) {
                    abs(item.duration - targetSec)
                } else {
                    15.0
                }
                val syncBonus = if (!item.syncedLyrics.isNullOrBlank()) -5.0 else 0.0
                durationPenalty + syncBonus
            }
        }.getOrNull()
    }

    override fun close() {
        httpClient.close()
    }
}
