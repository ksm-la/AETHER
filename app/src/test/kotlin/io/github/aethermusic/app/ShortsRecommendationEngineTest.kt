package io.github.aethermusic.app

import io.github.aethermusic.app.data.db.HistoryEntryEntity
import io.github.aethermusic.app.data.db.LikedTrackEntity
import io.github.aethermusic.app.data.db.SubscribedChannelEntity
import io.github.aethermusic.app.shorts.ShortsRecommendationEngine
import io.github.aethermusic.innertube.model.MediaTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortsRecommendationEngineTest {

    @Test
    fun `personalization disabled returns general feed and skips signals`() {
        val profile = ShortsRecommendationEngine.buildProfile(
            personalizationEnabled = false,
            historyPaused = false,
            shortsHistory = listOf(
                HistoryEntryEntity(
                    id = HistoryEntryEntity.keyFor(HistoryEntryEntity.CONTENT_TYPE_SHORT, "s1"),
                    mediaId = "s1",
                    title = "Punjabi cooking hacks",
                    artist = "Chef A",
                    contentType = HistoryEntryEntity.CONTENT_TYPE_SHORT,
                ),
            ),
            videoHistory = emptyList(),
            subscriptions = listOf(SubscribedChannelEntity(channelId = "UC1", name = "TechLab")),
            likedTracks = listOf(LikedTrackEntity(id = "l1", title = "Gaming clip", artist = "GamerX")),
            preferredLanguageCodes = setOf("pa", "hi"),
        )
        assertFalse(profile.isPersonalized)
        assertEquals(listOf("#shorts"), ShortsRecommendationEngine.buildDiscoveryQueries(profile))
    }

    @Test
    fun `history paused ignores watch and shorts history while keeping explicit prefs`() {
        val profile = ShortsRecommendationEngine.buildProfile(
            personalizationEnabled = true,
            historyPaused = true,
            shortsHistory = listOf(
                HistoryEntryEntity(
                    id = HistoryEntryEntity.keyFor(HistoryEntryEntity.CONTENT_TYPE_SHORT, "s_hist"),
                    mediaId = "s_hist",
                    title = "Secret history topic",
                    artist = "HiddenCreator",
                    channelId = "UCHIDDEN",
                    contentType = HistoryEntryEntity.CONTENT_TYPE_SHORT,
                ),
            ),
            videoHistory = listOf(
                HistoryEntryEntity(
                    id = HistoryEntryEntity.keyFor(HistoryEntryEntity.CONTENT_TYPE_VIDEO, "v_hist"),
                    mediaId = "v_hist",
                    title = "Another video topic",
                    artist = "HiddenVideoCreator",
                    contentType = HistoryEntryEntity.CONTENT_TYPE_VIDEO,
                ),
            ),
            subscriptions = listOf(SubscribedChannelEntity(channelId = "UC_SUB", name = "FavCreator")),
            likedTracks = emptyList(),
            preferredLanguageCodes = setOf("pa"),
        )
        assertTrue(profile.isPersonalized)
        assertTrue(profile.watchedShortIds.isEmpty())
        assertFalse(profile.creatorScores.containsKey("hiddencreator"))
        assertFalse(profile.creatorScores.containsKey("hiddenvideocreator"))
        assertTrue(profile.creatorScores.containsKey("favcreator"))
        assertTrue("pa" in profile.preferredLanguageCodes)
    }

    @Test
    fun `rankCandidates boosts subscribed creator and language and demotes watched shorts`() {
        val profile = ShortsRecommendationEngine.buildProfile(
            personalizationEnabled = true,
            historyPaused = false,
            shortsHistory = listOf(
                HistoryEntryEntity(
                    id = HistoryEntryEntity.keyFor(HistoryEntryEntity.CONTENT_TYPE_SHORT, "watched1"),
                    mediaId = "watched1",
                    title = "Already watched Punjabi comedy",
                    artist = "RandomGuy",
                    contentType = HistoryEntryEntity.CONTENT_TYPE_SHORT,
                ),
            ),
            videoHistory = emptyList(),
            subscriptions = listOf(SubscribedChannelEntity(channelId = "UC_FAV", name = "DiljitClips")),
            likedTracks = emptyList(),
            preferredLanguageCodes = setOf("pa"),
        )
        val candidates = listOf(
            MediaTrack(id = "watched1", title = "Already watched Punjabi comedy #shorts", artist = "RandomGuy", durationMs = 35_000L, type = io.github.aethermusic.innertube.model.MediaItemType.VIDEO),
            MediaTrack(id = "generic1", title = "Random viral clip", artist = "SomeoneElse", durationMs = 180_000L, type = io.github.aethermusic.innertube.model.MediaItemType.VIDEO),
            MediaTrack(id = "best1", title = "New Punjabi concert moment #shorts", artist = "DiljitClips", channelId = "UC_FAV", durationMs = 28_000L, type = io.github.aethermusic.innertube.model.MediaItemType.VIDEO),
        )
        val ranked = ShortsRecommendationEngine.rankCandidates(candidates, profile)
        assertEquals("best1", ranked.first().id)
        assertEquals("watched1", ranked.last().id)
    }

    @Test
    fun `isLikelyShort separates shorts from regular videos accurately`() {
        val shortByDuration = MediaTrack(id = "a", title = "Quick tip", artist = "Ch", durationMs = 45_000L, type = io.github.aethermusic.innertube.model.MediaItemType.VIDEO)
        val shortByTag = MediaTrack(id = "b", title = "Funny cat #shorts", artist = "Ch", durationMs = null, type = io.github.aethermusic.innertube.model.MediaItemType.VIDEO)
        val longVideo = MediaTrack(id = "c", title = "Full documentary", artist = "Ch", durationMs = 600_000L, type = io.github.aethermusic.innertube.model.MediaItemType.VIDEO)
        assertTrue(ShortsRecommendationEngine.isLikelyShort(shortByDuration))
        assertTrue(ShortsRecommendationEngine.isLikelyShort(shortByTag))
        assertFalse(ShortsRecommendationEngine.isLikelyShort(longVideo))
    }

    @Test
    fun `HistoryEntryEntity keyFor isolates MUSIC VIDEO and SHORT entries`() {
        val mKey = HistoryEntryEntity.keyFor(HistoryEntryEntity.CONTENT_TYPE_MUSIC, "abc123")
        val vKey = HistoryEntryEntity.keyFor(HistoryEntryEntity.CONTENT_TYPE_VIDEO, "abc123")
        val sKey = HistoryEntryEntity.keyFor(HistoryEntryEntity.CONTENT_TYPE_SHORT, "abc123")
        assertEquals("music_abc123", mKey)
        assertEquals("video_abc123", vKey)
        assertEquals("short_abc123", sKey)
    }

    @Test
    fun `not interested hides exact id and show less demotes creator and topic`() {
        val profile = ShortsRecommendationEngine.buildProfile(
            personalizationEnabled = false,
            historyPaused = false,
            shortsHistory = emptyList(),
            videoHistory = emptyList(),
            subscriptions = emptyList(),
            likedTracks = emptyList(),
            preferredLanguageCodes = emptySet(),
            dismissedShortIds = setOf("hide_me"),
            showLessCreators = setOf("noisycreator"),
            showLessTopics = setOf("prank"),
        )
        val candidates = listOf(
            MediaTrack(id = "hide_me", title = "Annoying clip #shorts", artist = "Other", type = io.github.aethermusic.innertube.model.MediaItemType.VIDEO, isShort = true),
            MediaTrack(id = "less_creator", title = "Another upload #shorts", artist = "NoisyCreator", type = io.github.aethermusic.innertube.model.MediaItemType.VIDEO, isShort = true),
            MediaTrack(id = "less_topic", title = "Street prank gone wrong #shorts", artist = "SomeGuy", type = io.github.aethermusic.innertube.model.MediaItemType.VIDEO, isShort = true),
            MediaTrack(id = "good_one", title = "Peaceful mountain sunrise #shorts", artist = "NatureHD", type = io.github.aethermusic.innertube.model.MediaItemType.VIDEO, isShort = true),
        )
        val ranked = ShortsRecommendationEngine.rankCandidates(candidates, profile)
        assertFalse(ranked.any { it.id == "hide_me" })
        assertEquals("good_one", ranked.first().id)
        assertEquals("less_creator", ranked.last().id)
    }

    @Test
    fun `rankCandidates removes near-duplicate titles and prevents repetitive creator runs`() {
        val profile = ShortsRecommendationEngine.buildProfile(
            personalizationEnabled = true,
            historyPaused = false,
            shortsHistory = emptyList(),
            videoHistory = emptyList(),
            subscriptions = listOf(io.github.aethermusic.app.data.db.SubscribedChannelEntity(channelId = "UCA", name = "CreatorA")),
            likedTracks = emptyList(),
            preferredLanguageCodes = emptySet(),
        )
        val candidates = listOf(
            MediaTrack(id = "a1", title = "Morning workout routine #shorts", artist = "CreatorA", channelId = "UCA", type = io.github.aethermusic.innertube.model.MediaItemType.VIDEO, isShort = true),
            MediaTrack(id = "a2_dup", title = "Morning workout routine #viral #fyp", artist = "CopyCat", type = io.github.aethermusic.innertube.model.MediaItemType.VIDEO, isShort = true),
            MediaTrack(id = "a3", title = "Quick cardio blast #shorts", artist = "CreatorA", channelId = "UCA", type = io.github.aethermusic.innertube.model.MediaItemType.VIDEO, isShort = true),
            MediaTrack(id = "a4", title = "Best stretching tips #shorts", artist = "CreatorA", channelId = "UCA", type = io.github.aethermusic.innertube.model.MediaItemType.VIDEO, isShort = true),
            MediaTrack(id = "b1", title = "Guitar riff lesson #shorts", artist = "CreatorB", channelId = "UCB", type = io.github.aethermusic.innertube.model.MediaItemType.VIDEO, isShort = true),
        )
        val ranked = ShortsRecommendationEngine.rankCandidates(candidates, profile)
        assertFalse(ranked.any { it.id == "a2_dup" })
        // CreatorA should not appear 3 times in a row before CreatorB breaks up the run.
        val firstThreeCreators = ranked.take(3).map { it.channelId }
        assertTrue(firstThreeCreators.contains("UCB"))
    }
}
