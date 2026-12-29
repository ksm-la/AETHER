package io.github.aethermusic.lyrics

import io.github.aethermusic.lyrics.model.LyricsDocument
import io.github.aethermusic.lyrics.model.LyricsQuery
import io.github.aethermusic.lyrics.model.LyricsSource
import io.github.aethermusic.lyrics.model.RemoteLyricsSource
import java.util.concurrent.ConcurrentHashMap

/**
 * Coordinates remote catalog lyrics with LRCLIB fallback, preferring synced results.
 */
class LyricsCoordinator(
    private val remoteSource: RemoteLyricsSource,
    private val lrcLibProvider: LrcLibProvider = LrcLibProvider(),
) : AutoCloseable {

    private val cache = ConcurrentHashMap<String, LyricsDocument>()

    suspend fun getLyrics(
        query: LyricsQuery,
        forceRefresh: Boolean = false,
    ): LyricsDocument {
        if (!forceRefresh) {
            cache[query.trackId]?.let { return it }
        }

        val remote = runCatching { remoteSource.fetchLyrics(query.trackId) }.getOrNull()
        if (remote != null && remote.isSynced) {
            cache[query.trackId] = remote
            return remote
        }

        val fallback = runCatching { lrcLibProvider.fetchLyrics(query) }.getOrNull()
        val chosen = when {
            fallback != null && fallback.isSynced -> fallback
            remote != null && !remote.isEmpty -> remote
            fallback != null && !fallback.isEmpty -> fallback
            else -> LyricsDocument(trackId = query.trackId, source = LyricsSource.NONE)
        }

        if (!chosen.isEmpty) {
            cache[query.trackId] = chosen
        }
        return chosen
    }

    fun clearCache() {
        cache.clear()
    }

    override fun close() {
        lrcLibProvider.close()
    }
}
