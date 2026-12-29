package io.github.aethermusic.app.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.security.MessageDigest

/**
 * Pure Kotlin semantic version comparator for GitHub release tags (e.g. "v1.3.0", "1.2.4").
 */
data class SemanticVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<SemanticVersion> {
    override fun compareTo(other: SemanticVersion): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        return patch.compareTo(other.patch)
    }

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        private val VERSION_REGEX = Regex("""^\s*[vV]?(\d+)(?:\.(\d+))?(?:\.(\d+))?(?:[+-].*)?\s*$""")

        fun parse(raw: String?): SemanticVersion? {
            if (raw.isNullOrBlank()) return null
            val match = VERSION_REGEX.matchEntire(raw) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: 0
            val patch = match.groupValues[3].toIntOrNull() ?: 0
            return SemanticVersion(major, minor, patch)
        }
    }
}

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseName: String,
    val releaseNotes: String,
    val publishedAt: String?,
    val htmlUrl: String?,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val expectedSha256: String? = null,
    val sha256AssetUrl: String? = null,
)

enum class UpdateStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    DOWNLOADING,
    PAUSED,
    VERIFYING,
    READY_TO_INSTALL,
    FAILED,
}

data class AppUpdateState(
    val status: UpdateStatus = UpdateStatus.IDLE,
    val installedVersionName: String = "",
    val installedVersionCode: Long = 0L,
    val latestRelease: ReleaseInfo? = null,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val bytesPerSecond: Long = 0L,
    val etaSeconds: Long? = null,
    val downloadedApkPath: String? = null,
    val verificationSummary: String? = null,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val lastCheckedMs: Long = 0L,
    val autoCheckEnabled: Boolean = true,
    val wifiOnly: Boolean = true,
    val repoSlug: String = "",
) {
    val progress: Float
        get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Pure, unit-testable policy determining whether the voluntary Support AETHER popup should show.
 * Never interrupts active playback, splash, or mandatory legal disclaimer, and respects
 * Don't Show Again permanently across future updates.
 */
object SupportPopupPolicy {
    fun shouldShow(
        currentVersionCode: Int,
        lastShownVersionCode: Int,
        dontShowAgain: Boolean,
        disclaimerAccepted: Boolean,
        isSplashVisible: Boolean,
        isPlaying: Boolean,
        alreadyDismissedThisSession: Boolean,
        isUpdatePromptVisible: Boolean = false,
    ): Boolean {
        if (dontShowAgain) return false
        if (!disclaimerAccepted || isSplashVisible || isPlaying || alreadyDismissedThisSession || isUpdatePromptVisible) {
            return false
        }
        return lastShownVersionCode < 0 || currentVersionCode > lastShownVersionCode
    }
}

/**
 * Pure Kotlin parser for GitHub Releases API JSON arrays.
 * Skips drafts and prereleases, selects the highest stable semantic version containing an APK asset,
 * and extracts optional SHA-256 digest metadata when present.
 */
object GitHubReleaseParser {
    private val json = Json { ignoreUnknownKeys = true }
    private val BODY_SHA_REGEX = Regex("""(?i)\bsha[-_]?256\s*[:=]\s*([0-9a-f]{64})\b""")

    fun isValidRepoSlug(slug: String): Boolean {
        return Regex("""^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$""").matches(slug.trim())
    }

    fun findLatestStableUpdate(
        rawJson: String,
        installedVersionName: String,
    ): ReleaseInfo? {
        val installedSemver = SemanticVersion.parse(installedVersionName) ?: SemanticVersion(0, 0, 0)
        val releases = runCatching { json.parseToJsonElement(rawJson).jsonArray }.getOrNull() ?: return null
        return findLatestStableUpdateFromArray(releases, installedSemver)
    }

    fun findLatestStableRelease(rawJson: String): ReleaseInfo? {
        val releases = runCatching { json.parseToJsonElement(rawJson).jsonArray }.getOrNull() ?: return null
        return findBestStableRelease(releases)
    }

    private fun findLatestStableUpdateFromArray(
        releases: JsonArray,
        installedSemver: SemanticVersion,
    ): ReleaseInfo? {
        val best = findBestStableRelease(releases) ?: return null
        val bestSemver = SemanticVersion.parse(best.versionName) ?: return null
        return if (bestSemver > installedSemver) best else null
    }

    private fun findBestStableRelease(releases: JsonArray): ReleaseInfo? {
        var bestPair: Pair<SemanticVersion, ReleaseInfo>? = null

        for (elem in releases) {
            val obj = elem as? JsonObject ?: continue
            val isDraft = obj["draft"]?.jsonPrimitive?.booleanOrNull ?: false
            val isPrerelease = obj["prerelease"]?.jsonPrimitive?.booleanOrNull ?: false
            if (isDraft || isPrerelease) continue

            val tagName = obj["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val semver = SemanticVersion.parse(tagName) ?: continue
            if (tagName.contains("alpha", ignoreCase = true) ||
                tagName.contains("beta", ignoreCase = true) ||
                tagName.contains("-rc", ignoreCase = true)
            ) {
                continue
            }

            val assets = (obj["assets"] as? JsonArray) ?: continue
            val apkAsset = assets
                .mapNotNull { it as? JsonObject }
                .filter { asset ->
                    val name = asset["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    name.endsWith(".apk", ignoreCase = true)
                }
                .firstOrNull { asset ->
                    val name = asset["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    !name.contains("unsigned", ignoreCase = true)
                } ?: continue

            val apkName = apkAsset["name"]?.jsonPrimitive?.contentOrNull ?: continue
            val apkUrl = apkAsset["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: continue
            val apkSize = apkAsset["size"]?.jsonPrimitive?.longOrNull ?: 0L
            val assetDigest = apkAsset["digest"]?.jsonPrimitive?.contentOrNull
                ?.removePrefix("sha256:")
                ?.trim()
                ?.takeIf { Regex("""^[0-9a-fA-F]{64}$""").matches(it) }
                ?.lowercase()

            val body = obj["body"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val bodySha = BODY_SHA_REGEX.find(body)?.groupValues?.getOrNull(1)?.lowercase()
            val shaAssetUrl = assets
                .mapNotNull { it as? JsonObject }
                .firstOrNull { asset ->
                    val n = asset["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    n.equals("$apkName.sha256", ignoreCase = true) ||
                        n.equals("sha256sums.txt", ignoreCase = true) ||
                        n.endsWith(".sha256", ignoreCase = true)
                }
                ?.get("browser_download_url")
                ?.jsonPrimitive
                ?.contentOrNull

            val candidate = ReleaseInfo(
                tagName = tagName,
                versionName = semver.toString(),
                releaseName = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: tagName,
                releaseNotes = body.ifBlank { "Bug fixes and improvements." },
                publishedAt = obj["published_at"]?.jsonPrimitive?.contentOrNull,
                htmlUrl = obj["html_url"]?.jsonPrimitive?.contentOrNull,
                apkDownloadUrl = apkUrl,
                apkFileName = apkName,
                apkSizeBytes = apkSize,
                expectedSha256 = assetDigest ?: bodySha,
                sha256AssetUrl = shaAssetUrl,
            )

            if (bestPair == null || semver > bestPair.first) {
                bestPair = semver to candidate
            }
        }
        return bestPair?.second
    }

    fun parseSha256FromChecksumFile(text: String, apkFileName: String): String? {
        val hexRegex = Regex("""\b([0-9a-fA-F]{64})\b""")
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val matchingLine = lines.firstOrNull { it.contains(apkFileName, ignoreCase = true) }
        val target = matchingLine ?: lines.firstOrNull() ?: return null
        return hexRegex.find(target)?.groupValues?.getOrNull(1)?.lowercase()
    }
}

/**
 * Pure Kotlin helpers for APK integrity and signing certificate comparison.
 */
object ApkVerificationHelpers {
    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun isChecksumValid(expectedHex: String?, actualHex: String): Boolean {
        if (expectedHex.isNullOrBlank()) return true
        return expectedHex.trim().equals(actualHex.trim(), ignoreCase = true)
    }

    fun signaturesMatch(installedFingerprints: Set<String>, candidateFingerprints: Set<String>): Boolean {
        if (installedFingerprints.isEmpty() || candidateFingerprints.isEmpty()) return false
        val normInstalled = installedFingerprints.map { it.lowercase() }.toSet()
        val normCandidate = candidateFingerprints.map { it.lowercase() }.toSet()
        return normInstalled.intersect(normCandidate).isNotEmpty()
    }
}
