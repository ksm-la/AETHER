package io.github.aethermusic.app

import io.github.aethermusic.app.notifications.NotificationFilter
import io.github.aethermusic.app.notifications.NotificationPreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationFilterTest {

    @Test
    fun shouldNotifyRespectsAllPersonalizedAndNoneModes() {
        assertTrue(NotificationFilter.shouldNotify(NotificationPreference.ALL, isAuthorizedFeedItem = true, isPersonalizedTopPick = false))
        assertTrue(NotificationFilter.shouldNotify(NotificationPreference.ALL, isAuthorizedFeedItem = true, isPersonalizedTopPick = true))
        assertFalse(NotificationFilter.shouldNotify(NotificationPreference.ALL, isAuthorizedFeedItem = false, isPersonalizedTopPick = true))

        assertTrue(NotificationFilter.shouldNotify(NotificationPreference.PERSONALIZED, isAuthorizedFeedItem = true, isPersonalizedTopPick = true))
        assertFalse(NotificationFilter.shouldNotify(NotificationPreference.PERSONALIZED, isAuthorizedFeedItem = true, isPersonalizedTopPick = false))

        assertFalse(NotificationFilter.shouldNotify(NotificationPreference.NONE, isAuthorizedFeedItem = true, isPersonalizedTopPick = true))
        assertFalse(NotificationFilter.shouldNotify(NotificationPreference.NONE, isAuthorizedFeedItem = true, isPersonalizedTopPick = false))
    }

    @Test
    fun deduplicationIdsDistinguishVideoAndSong() {
        assertEquals("video_abc123", NotificationFilter.buildId("abc123", isVideo = true))
        assertEquals("song_abc123", NotificationFilter.buildId("abc123", isVideo = false))
        assertEquals("video_abc123", NotificationFilter.buildId("  abc123  ", isVideo = true))
    }

    @Test
    fun effectiveModeFallsBackToGlobalAndDefaultsToPersonalized() {
        assertEquals(NotificationPreference.ALL, NotificationFilter.resolveEffectiveMode("ALL", "NONE"))
        assertEquals(NotificationPreference.NONE, NotificationFilter.resolveEffectiveMode(null, "NONE"))
        assertEquals(NotificationPreference.PERSONALIZED, NotificationFilter.resolveEffectiveMode(null, null))
        assertEquals(NotificationPreference.PERSONALIZED, NotificationPreference.fromStored("UNKNOWN"))
    }

    @Test
    fun recentCheckIdentifiesFreshPersonalizedUploads() {
        assertTrue(NotificationFilter.isRecentEnoughForPersonalized("3 months ago", indexInFeed = 0))
        assertTrue(NotificationFilter.isRecentEnoughForPersonalized("2 hours ago", indexInFeed = 12))
        assertTrue(NotificationFilter.isRecentEnoughForPersonalized("1 day ago", indexInFeed = 9))
        assertFalse(NotificationFilter.isRecentEnoughForPersonalized("2 years ago", indexInFeed = 12))
    }
}
