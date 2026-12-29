package io.github.aethermusic.app

import io.github.aethermusic.app.update.ApkVerificationHelpers
import io.github.aethermusic.app.update.GitHubReleaseParser
import io.github.aethermusic.app.update.SemanticVersion
import io.github.aethermusic.app.update.SupportPopupPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateAndSupportPolicyTest {

    @Test
    fun `SupportPopupPolicy shows on first install and post-update, never during playback, and respects dontShowAgain forever`() {
        // First launch after install (lastShownVersionCode == -1)
        assertTrue(
            SupportPopupPolicy.shouldShow(
                currentVersionCode = 7,
                lastShownVersionCode = -1,
                dontShowAgain = false,
                disclaimerAccepted = true,
                isSplashVisible = false,
                isPlaying = false,
                alreadyDismissedThisSession = false,
            ),
        )
        // Same version already seen -> suppressed
        assertFalse(
            SupportPopupPolicy.shouldShow(
                currentVersionCode = 7,
                lastShownVersionCode = 7,
                dontShowAgain = false,
                disclaimerAccepted = true,
                isSplashVisible = false,
                isPlaying = false,
                alreadyDismissedThisSession = false,
            ),
        )
        // Successful update (8 > 7) -> shows once
        assertTrue(
            SupportPopupPolicy.shouldShow(
                currentVersionCode = 8,
                lastShownVersionCode = 7,
                dontShowAgain = false,
                disclaimerAccepted = true,
                isSplashVisible = false,
                isPlaying = false,
                alreadyDismissedThisSession = false,
            ),
        )
        // Don't Show Again MUST stay suppressed even after future updates (99 > 7)
        assertFalse(
            SupportPopupPolicy.shouldShow(
                currentVersionCode = 99,
                lastShownVersionCode = 7,
                dontShowAgain = true,
                disclaimerAccepted = true,
                isSplashVisible = false,
                isPlaying = false,
                alreadyDismissedThisSession = false,
            ),
        )
        // Never interrupt active playback
        assertFalse(
            SupportPopupPolicy.shouldShow(
                currentVersionCode = 8,
                lastShownVersionCode = 7,
                dontShowAgain = false,
                disclaimerAccepted = true,
                isSplashVisible = false,
                isPlaying = true,
                alreadyDismissedThisSession = false,
            ),
        )
        // Never stack over splash, disclaimer, or update dialog
        assertFalse(SupportPopupPolicy.shouldShow(8, 7, false, disclaimerAccepted = false, false, false, false))
        assertFalse(SupportPopupPolicy.shouldShow(8, 7, false, true, isSplashVisible = true, false, false))
        assertFalse(SupportPopupPolicy.shouldShow(8, 7, false, true, false, false, false, isUpdatePromptVisible = true))
    }

    @Test
    fun `SemanticVersion parses and compares release tags accurately`() {
        val v122 = SemanticVersion.parse("v1.2.2")
        val v123 = SemanticVersion.parse("1.2.3")
        val v110 = SemanticVersion.parse("v1.10.0")
        val v2 = SemanticVersion.parse("2.0")

        assertNotNull(v122)
        assertNotNull(v123)
        assertNotNull(v110)
        assertNotNull(v2)
        assertTrue(v122!! < v123!!)
        assertTrue(v123 < v110!!)
        assertTrue(v110 < v2!!)
        assertNull(SemanticVersion.parse("nightly"))
        assertNull(SemanticVersion.parse(""))
    }

    @Test
    fun `GitHubReleaseParser skips drafts and prereleases and extracts APK metadata and SHA256 digest`() {
        val digestHex = "a".repeat(64)
        val raw = """
            [
              {
                "tag_name": "v9.9.9",
                "draft": true,
                "prerelease": false,
                "assets": [{ "name": "aether-v9.9.9.apk", "browser_download_url": "https://example.com/draft.apk", "size": 100 }]
              },
              {
                "tag_name": "v2.0.0-beta.1",
                "draft": false,
                "prerelease": true,
                "assets": [{ "name": "aether-v2.0.0-beta.1.apk", "browser_download_url": "https://example.com/beta.apk", "size": 200 }]
              },
              {
                "tag_name": "v1.3.0",
                "name": "Aether 1.3.0",
                "body": "Improved Shorts & faster startup.",
                "draft": false,
                "prerelease": false,
                "published_at": "2026-12-30T00:00:00Z",
                "html_url": "https://github.com/aethermusic/aether/releases/tag/v1.3.0",
                "assets": [
                  {
                    "name": "aether-v1.3.0.apk",
                    "browser_download_url": "https://example.com/aether-v1.3.0.apk",
                    "size": 36000000,
                    "digest": "sha256:$digestHex"
                  },
                  {
                    "name": "aether-v1.3.0.apk.sha256",
                    "browser_download_url": "https://example.com/aether-v1.3.0.apk.sha256",
                    "size": 84
                  }
                ]
              }
            ]
        """.trimIndent()

        val found = GitHubReleaseParser.findLatestStableUpdate(raw, "1.2.3")
        assertNotNull(found)
        assertEquals("1.3.0", found!!.versionName)
        assertEquals("aether-v1.3.0.apk", found.apkFileName)
        assertEquals(36_000_000L, found.apkSizeBytes)
        assertEquals(digestHex, found.expectedSha256)
        assertEquals("https://example.com/aether-v1.3.0.apk.sha256", found.sha256AssetUrl)

        // Already up to date -> null
        assertNull(GitHubReleaseParser.findLatestStableUpdate(raw, "1.3.0"))
        assertNull(GitHubReleaseParser.findLatestStableUpdate(raw, "2.0.0"))
    }

    @Test
    fun `GitHubReleaseParser checksum file and repo slug validation work cleanly`() {
        val hex1 = "1".repeat(64)
        val hex2 = "2".repeat(64)
        val fileText = """
            $hex1  other-file.apk
            $hex2  aether-v1.3.0.apk
        """.trimIndent()
        assertEquals(hex2, GitHubReleaseParser.parseSha256FromChecksumFile(fileText, "aether-v1.3.0.apk"))
        assertTrue(GitHubReleaseParser.isValidRepoSlug("aethermusic/aether"))
        assertFalse(GitHubReleaseParser.isValidRepoSlug("https://github.com/a/b"))
        assertFalse(GitHubReleaseParser.isValidRepoSlug("onlyowner"))
    }

    @Test
    fun `ApkVerificationHelpers validates SHA256 and signing certificates strictly`() {
        val sampleSha = ApkVerificationHelpers.sha256Hex("hello".toByteArray())
        assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824", sampleSha)
        assertTrue(ApkVerificationHelpers.isChecksumValid(sampleSha.uppercase(), sampleSha))
        assertFalse(ApkVerificationHelpers.isChecksumValid("0".repeat(64), sampleSha))
        assertTrue(ApkVerificationHelpers.isChecksumValid(null, sampleSha))

        assertTrue(ApkVerificationHelpers.signaturesMatch(setOf("AABB"), setOf("aabb", "ccdd")))
        assertFalse(ApkVerificationHelpers.signaturesMatch(setOf("AABB"), setOf("CCDD")))
        assertFalse(ApkVerificationHelpers.signaturesMatch(emptySet(), setOf("AABB")))
    }
}
