package io.github.aethermusic.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IntelligencePromptingTest {

    @Test
    fun `buildRankingPrompt formats ChatML prompt with capped real candidates`() {
        val current = CandidateSong("s0", "Softly", "Karan Aujla")
        val profile = ListeningTasteProfile(
            recentTrackTitles = listOf("Winning Speech", "Admiring You"),
            favouriteArtists = listOf("Karan Aujla", "Diljit Dosanjh"),
            preferredGenres = listOf("Punjabi", "Pop"),
            preferredLanguages = listOf("pa", "en"),
        )
        val candidates = (1..12).map { i ->
            CandidateSong("c$i", "Track $i", "Artist $i")
        }

        val prompt = IntelligencePrompting.buildRankingPrompt(current, profile, candidates)

        assertTrue(prompt.contains("<|im_start|>system"))
        assertTrue(prompt.contains("<|im_start|>user"))
        assertTrue(prompt.contains("Playing: Softly - Karan Aujla"))
        assertTrue(prompt.contains("Fav artists: Karan Aujla, Diljit Dosanjh"))
        assertTrue(prompt.contains("[0] Track 1 - Artist 1"))
        assertTrue(prompt.contains("[9] Track 10 - Artist 10"))
        assertFalse(prompt.contains("[10] Track 11"))
        assertTrue(prompt.endsWith("<|im_start|>assistant\n["))
    }

    @Test
    fun `parseRankedIndices handles malformed text duplicates and out of bounds safely`() {
        val parsed = IntelligencePrompting.parseRankedIndices("3, 1, 99, 1, abc, 0] extra trailing 2", candidateCount = 5)
        assertEquals(listOf(3, 1, 0, 2, 4), parsed)
    }

    @Test
    fun `parseRankedIndices returns sequential fallback on empty output`() {
        assertEquals(listOf(0, 1, 2), IntelligencePrompting.parseRankedIndices("", candidateCount = 3))
        assertEquals(emptyList<Int>(), IntelligencePrompting.parseRankedIndices("0,1", candidateCount = 0))
    }

    @Test
    fun `rankHeuristic prioritizes favourite artists languages genres and excludes queued tracks`() {
        val profile = ListeningTasteProfile(
            favouriteArtists = listOf("Karan Aujla"),
            likedTitles = listOf("Midnight Vibe"),
            preferredGenres = listOf("punjabi"),
            preferredLanguages = listOf("punjabi"),
            excludedIds = setOf("excluded_id"),
        )
        val candidates = listOf(
            CandidateSong("generic", "Morning Walk", "Random Band"),
            CandidateSong("excluded_id", "Already Queued", "Karan Aujla"),
            CandidateSong("lang_match", "Neon Drive", "Indie Artist", genreHint = "Punjabi", languageHint = "Punjabi"),
            CandidateSong("fav_match", "Midnight Echo", "Karan Aujla"),
        )

        val ranked = IntelligencePrompting.rankHeuristic(
            currentSong = CandidateSong("seed", "Softly", "Karan Aujla"),
            profile = profile,
            candidates = candidates,
        )

        assertFalse("excluded_id" in ranked)
        assertEquals("fav_match", ranked.first())
        assertEquals("lang_match", ranked[1])
        assertEquals("generic", ranked.last())
    }

    @Test
    fun `ListeningTasteProfile cacheKey is deterministic and reacts to seed and taste changes`() {
        val p1 = ListeningTasteProfile(
            favouriteArtists = listOf("Artist A"),
            preferredLanguages = listOf("hi", "en"),
        )
        val p2 = ListeningTasteProfile(
            favouriteArtists = listOf("Artist A"),
            preferredLanguages = listOf("en", "hi"),
        )
        val p3 = ListeningTasteProfile(
            favouriteArtists = listOf("Artist B"),
            preferredLanguages = listOf("en", "hi"),
        )

        assertEquals(p1.cacheKey("seed1"), p2.cacheKey("seed1"))
        assertNotEquals(p1.cacheKey("seed1"), p1.cacheKey("seed2"))
        assertNotEquals(p1.cacheKey("seed1"), p3.cacheKey("seed1"))
    }

    @Test
    fun `NativeGenerationResult parses OK ERROR ABORTED and malformed payloads accurately`() {
        val ok = NativeGenerationResult.parse("OK\t148\t7\t1820\t2410\t11.86\t2,0,1]")
        // Wait: verify exact 8-field tab protocol!
        val ok8 = NativeGenerationResult.parse("OK\t148\t7\t1820\t590\t2410\t11.86\t2,0,1]")
        assertFalse(ok.ok)
        assertTrue(ok8.ok)
        assertFalse(ok8.aborted)
        assertEquals(148, ok8.promptTokens)
        assertEquals(7, ok8.generatedTokens)
        assertEquals(1820L, ok8.prefillTimeMs)
        assertEquals(590L, ok8.decodeTimeMs)
        assertEquals(2410L, ok8.totalTimeMs)
        assertEquals(11.86f, ok8.tokensPerSec, 0.01f)
        assertEquals("2,0,1]", ok8.output)

        val err = NativeGenerationResult.parse("ERROR\t120\t0\t0\t0\t15\t0.0\tllama_decode prompt failed with rc=-1")
        assertFalse(err.ok)
        assertFalse(err.aborted)
        assertEquals("llama_decode prompt failed with rc=-1", err.errorMessage)

        val aborted = NativeGenerationResult.parse("ABORTED\t120\t2\t500\t120\t620\t16.6\tGeneration stopped")
        assertFalse(aborted.ok)
        assertTrue(aborted.aborted)
        assertEquals("Generation stopped", aborted.errorMessage)
    }

    @Test
    fun `ModelRuntimeStatus exposes exact user-facing labels`() {
        assertEquals("Unloaded", ModelRuntimeStatus.UNLOADED.label)
        assertEquals("Loading", ModelRuntimeStatus.LOADING.label)
        assertEquals("Ready", ModelRuntimeStatus.READY.label)
        assertEquals("Generating", ModelRuntimeStatus.GENERATING.label)
        assertEquals("Error", ModelRuntimeStatus.ERROR.label)
    }
}
