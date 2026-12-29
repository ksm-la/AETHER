package io.github.aethermusic.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SponsorBlockParserTest {

    @Test
    fun `parses valid music_offtopic segments and ignores other categories`() {
        val raw = """
            [
              { "category": "music_offtopic", "segment": [0.0, 18.5], "UUID": "seg_intro" },
              { "category": "sponsor", "segment": [40.0, 55.0], "UUID": "seg_sponsor" },
              { "category": "music_offtopic", "segment": [190.2, 224.8], "UUID": "seg_outro" }
            ]
        """.trimIndent()

        val parsed = SponsorBlockParser.parseSegments(raw)
        assertEquals(2, parsed.size)
        assertEquals("seg_intro", parsed[0].id)
        assertEquals(0L, parsed[0].startMs)
        assertEquals(18_500L, parsed[0].endMs)
        assertEquals("seg_outro", parsed[1].id)
        assertEquals(190_200L, parsed[1].startMs)
        assertEquals(224_800L, parsed[1].endMs)
    }

    @Test
    fun `rejects inverted, negative, too-short, and malformed payloads`() {
        val raw = """
            [
              { "category": "music_offtopic", "segment": [12.0, 5.0], "UUID": "inverted" },
              { "category": "music_offtopic", "segment": [-2.0, 4.0], "UUID": "negative" },
              { "category": "music_offtopic", "segment": [10.0, 10.2], "UUID": "tiny" },
              { "category": "music_offtopic", "segment": [20.0], "UUID": "missing_end" }
            ]
        """.trimIndent()

        assertTrue(SponsorBlockParser.parseSegments(raw).isEmpty())
        assertTrue(SponsorBlockParser.parseSegments("not json").isEmpty())
        assertTrue(SponsorBlockParser.parseSegments("{}").isEmpty())
    }

    @Test
    fun `findSegmentToSkip returns active unskipped segment and avoids loop after skip`() {
        val segments = listOf(
            SkipSegment(id = "s1", category = "music_offtopic", startMs = 0L, endMs = 15_000L),
            SkipSegment(id = "s2", category = "music_offtopic", startMs = 120_000L, endMs = 140_000L),
        )

        val intro = SponsorBlockParser.findSegmentToSkip(segments, positionMs = 4_000L, alreadySkippedIds = emptySet())
        assertNotNull(intro)
        assertEquals("s1", intro?.id)

        // Once skipped, seeking back inside s1 does not re-trigger skip.
        assertNull(SponsorBlockParser.findSegmentToSkip(segments, positionMs = 4_000L, alreadySkippedIds = setOf("s1")))

        // Near the very end (<400ms left), avoid redundant seek.
        assertNull(SponsorBlockParser.findSegmentToSkip(segments, positionMs = 139_800L, alreadySkippedIds = emptySet()))

        // Inside second segment triggers skip.
        val outro = SponsorBlockParser.findSegmentToSkip(segments, positionMs = 125_000L, alreadySkippedIds = setOf("s1"))
        assertEquals("s2", outro?.id)
    }

    @Test
    fun `parses all five video and music sponsorblock categories`() {
        val raw = """
            [
              { "category": "sponsor", "segment": [10.0, 25.0], "UUID": "u_sp" },
              { "category": "intro", "segment": [0.0, 8.0], "UUID": "u_in" },
              { "category": "outro", "segment": [200.0, 220.0], "UUID": "u_out" },
              { "category": "selfpromo", "segment": [60.0, 72.0], "UUID": "u_self" },
              { "category": "music_offtopic", "segment": [120.0, 140.0], "UUID": "u_mo" },
              { "category": "interaction", "segment": [80.0, 85.0], "UUID": "u_ign" }
            ]
        """.trimIndent()

        val parsed = SponsorBlockParser.parseSegments(raw, SponsorBlockParser.ALL_CATEGORIES)
        assertEquals(5, parsed.size)
        assertEquals("Skipped intro", SponsorBlockParser.noticeForCategory(parsed[0].category))
        assertEquals("Skipped sponsor", SponsorBlockParser.noticeForCategory(parsed[1].category))
        assertEquals("Skipped self-promo", SponsorBlockParser.noticeForCategory(parsed[2].category))
        assertEquals("Skipped non-music segment", SponsorBlockParser.noticeForCategory(parsed[3].category))
        assertEquals("Skipped outro", SponsorBlockParser.noticeForCategory(parsed[4].category))
    }

    @Test
    fun `sanitizes downloaded media filenames safely`() {
        val safe = io.github.aethermusic.player.downloader.AetherMediaDownloader
            .sanitizeFileName("Artist / Name: \"Track?\" *Live* <2026>")
        assertEquals("Artist Name Track Live 2026", safe)
    }
}
