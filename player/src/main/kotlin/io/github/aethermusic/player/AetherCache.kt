package io.github.aethermusic.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Singleton wrapper around Media3 [SimpleCache] supporting transparent streaming cache
 * and explicit offline downloads.
 *
 * [CacheDataSource] wraps [ResolvingDataSource] so offline cached tracks play immediately
 * with zero network calls, while cache misses resolve a fresh direct stream URL and send
 * the exact matching request headers (such as User-Agent) required by the media CDN.
 */
@OptIn(UnstableApi::class)
object AetherCache {
    private const val CACHE_DIR_NAME = "aether_audio_cache"
    private const val MAX_CACHE_BYTES = 256L * 1024L * 1024L // 256 MB

    @Volatile
    private var cacheInstance: SimpleCache? = null

    internal val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(okhttp3.ConnectionPool(4, 2, TimeUnit.MINUTES))
            .protocols(listOf(okhttp3.Protocol.HTTP_2, okhttp3.Protocol.HTTP_1_1))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val trackCacheKeyFactory = CacheKeyFactory { dataSpec ->
        PlayableTrack.extractTrackId(dataSpec.uri) ?: dataSpec.key ?: dataSpec.uri.toString()
    }

    fun getCache(context: Context): SimpleCache {
        return cacheInstance ?: synchronized(this) {
            cacheInstance ?: SimpleCache(
                File(context.applicationContext.filesDir, CACHE_DIR_NAME),
                LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES),
                StandaloneDatabaseProvider(context.applicationContext),
            ).also { cacheInstance = it }
        }
    }

    fun createDataSourceFactory(context: Context): DataSource.Factory {
        val okHttpFactory = OkHttpDataSource.Factory(okHttpClient)

        val resolvingUpstream = ResolvingDataSource.Factory(okHttpFactory) { dataSpec ->
            val trackId = PlayableTrack.extractTrackId(dataSpec.uri)
                ?: return@Factory dataSpec
            val resolver = PlayerRuntimeConfig.streamResolver
                ?: throw IOException("Stream resolver is not configured")
            val resolved = try {
                runBlocking(Dispatchers.IO) { resolver.resolve(trackId) }
            } catch (t: Throwable) {
                throw IOException(t.message ?: "Failed to resolve audio stream", t)
            }
            val mergedHeaders = buildMap {
                putAll(dataSpec.httpRequestHeaders)
                putAll(resolved.headers)
            }
            dataSpec.buildUpon()
                .setUri(resolved.url)
                .setKey(trackId)
                .setHttpRequestHeaders(mergedHeaders)
                .build()
        }

        return CacheDataSource.Factory()
            .setCache(getCache(context))
            .setCacheKeyFactory(trackCacheKeyFactory)
            .setUpstreamDataSourceFactory(resolvingUpstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    suspend fun downloadTrack(
        context: Context,
        track: PlayableTrack,
        onProgress: (Float) -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        val resolver = PlayerRuntimeConfig.streamResolver
            ?: throw IOException("Stream resolver is not configured")
        val resolved = resolver.resolve(track.id)
        val cacheDataSource = CacheDataSource.Factory()
            .setCache(getCache(context))
            .setCacheKeyFactory(trackCacheKeyFactory)
            .setUpstreamDataSourceFactory(OkHttpDataSource.Factory(okHttpClient))
            .createDataSource()

        val dataSpec = DataSpec.Builder()
            .setUri(resolved.url)
            .setKey(track.id)
            .setHttpRequestHeaders(resolved.headers)
            .build()

        val writer = CacheWriter(
            cacheDataSource,
            dataSpec,
            null,
        ) { requestLength, bytesCached, _ ->
            if (requestLength > 0L) {
                onProgress((bytesCached.toFloat() / requestLength.toFloat()).coerceIn(0f, 1f))
            }
        }
        writer.cache()
    }

    fun removeTrack(context: Context, trackId: String) {
        val cache = getCache(context)
        cache.removeResource(trackId)
    }

    fun isTrackCached(context: Context, trackId: String): Boolean {
        val cache = getCache(context)
        return cache.getCachedBytes(trackId, 0L, 64_000L) > 0L
    }

    fun totalCacheBytes(context: Context): Long {
        return getCache(context).cacheSpace
    }
}
