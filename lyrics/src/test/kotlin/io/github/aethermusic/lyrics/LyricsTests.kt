package io.github.aethermusic.lyrics

import io.github.aethermusic.lyrics.model.LyricLine
import io.github.aethermusic.lyrics.model.LyricsDocument
import io.github.aethermusic.lyrics.model.LyricsQuery
import io.github.aethermusic.lyrics.model.LyricsSource
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsTests {

    @Test
    fun `parses standard lrc lines and multi-tag chorus`() {
        val lrc = """
            [ar:Solace]
            [ti:Glass Horizon]
            [00:10.50]First line here
            [00:15.00][01:02.25]Repeating chorus
            [00:20.123]Millisecond line
        """.trimIndent()

        val doc = LrcParser.parse("t1", lrc)
        assertTrue(doc.isSynced)
        assertFalse(doc.hasWordSync)
        assertEquals(4, doc.lines.size)
        assertEquals(10_500L, doc.lines[0].startTimeMs)
        assertEquals("First line here", doc.lines[0].text)
        assertEquals(15_000L, doc.lines[1].startTimeMs)
        assertEquals(20_123L, doc.lines[2].startTimeMs)
        assertEquals(62_250L, doc.lines[3].startTimeMs)
        assertEquals("Repeating chorus", doc.lines[3].text)
    }

    @Test
    fun `parses enhanced word-by-word karaoke timestamps`() {
        val enhanced = """
            [00:05.00]<00:05.00>Soft <00:05.45>lights <00:06.10>glow
            [00:08.00]<00:08.00>Drift <00:08.50>away
        """.trimIndent()

        val doc = LrcParser.parse("t2", enhanced)
        assertTrue(doc.isSynced)
        assertTrue(doc.hasWordSync)
        assertEquals(2, doc.lines.size)
        assertEquals("Soft lights glow", doc.lines[0].text)
        assertEquals(3, doc.lines[0].words.size)
        assertEquals("Soft", doc.lines[0].words[0].text)
        assertEquals(5_000L, doc.lines[0].words[0].startTimeMs)
        assertEquals(5_450L, doc.lines[0].words[0].endTimeMs)
        assertEquals("glow", doc.lines[0].words[2].text)
        assertEquals(6_100L, doc.lines[0].words[2].startTimeMs)
    }

    @Test
    fun `applies offset tag to parsed timestamps`() {
        val lrc = """
            [offset:500]
            [00:02.00]Shifted line
        """.trimIndent()

        val doc = LrcParser.parse("t3", lrc)
        assertEquals(2_500L, doc.lines.first().startTimeMs)
    }

    @Test
    fun `coordinator prefers synced lrclib fallback over plain remote lyrics`() = runTest {
        val mockEngine = MockEngine { request ->
            assertTrue(request.url.host.contains("lrclib.net"))
            respond(
                content = """
                    {
                      "id": 99,
                      "trackName": "Glass Horizon",
                      "artistName": "Solace",
                      "syncedLyrics": "[00:01.00]Synced fallback line\n[00:04.00]Second line"
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val coordinator = LyricsCoordinator(
            remoteSource = { id ->
                LyricsDocument(
                    trackId = id,
                    source = LyricsSource.REMOTE_CATALOG,
                    plainText = "Unsynced remote text",
                )
            },
            lrcLibProvider = LrcLibProvider(mockEngine),
        )

        val result = coordinator.getLyrics(
            LyricsQuery(trackId = "t1", title = "Glass Horizon", artist = "Solace", durationMs = 200_000L),
        )
        assertEquals(LyricsSource.LRCLIB, result.source)
        assertTrue(result.isSynced)
        assertEquals(2, result.lines.size)
        coordinator.close()
    }

    @Test
    fun `coordinator returns remote timed lyrics without calling lrclib`() = runTest {
        var lrcCalled = false
        val mockEngine = MockEngine {
            lrcCalled = true
            respond("", HttpStatusCode.NotFound)
        }

        val coordinator = LyricsCoordinator(
            remoteSource = { id ->
                LyricsDocument(
                    trackId = id,
                    source = LyricsSource.REMOTE_CATALOG,
                    lines = listOf(LyricLine(text = "Native synced line", startTimeMs = 2_000L)),
                )
            },
            lrcLibProvider = LrcLibProvider(mockEngine),
        )

        val result = coordinator.getLyrics(
            LyricsQuery(trackId = "t2", title = "Native", artist = "Artist"),
        )
        assertEquals(LyricsSource.REMOTE_CATALOG, result.source)
        assertFalse(lrcCalled)
        coordinator.close()
    }
}
