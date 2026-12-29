package io.github.aethermusic.player

import android.net.Uri
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class CachingStreamResolverTest {

    @Test
    fun `caching resolver reuses entry within ttl`() = runBlocking {
        var calls = 0
        val resolver = CachingStreamResolver(
            delegate = { id ->
                calls++
                ResolvedStream(url = "https://stream.example.com/$id-$calls", expiresInSeconds = 3600)
            },
        )

        val first = resolver.resolve("trk_1")
        val second = resolver.resolve("trk_1")
        assertEquals(first.url, second.url)
        assertEquals(1, calls)

        resolver.invalidate("trk_1")
        val third = resolver.resolve("trk_1")
        assertEquals(2, calls)
        assertEquals("https://stream.example.com/trk_1-2", third.url)
    }

    @Test
    fun `sleep timer options match expected durations`() {
        assertEquals(null, SleepTimerOption.OFF.durationMs)
        assertEquals(15 * 60_000L, SleepTimerOption.MIN_15.durationMs)
        assertEquals(-1L, SleepTimerOption.END_OF_TRACK.durationMs)
    }
}
