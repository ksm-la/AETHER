package io.github.aethermusic.app.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

data class ApkVerificationResult(
    val isValid: Boolean,
    val sha256Hex: String = "",
    val packageName: String? = null,
    val versionCode: Long = 0L,
    val versionName: String? = null,
    val summary: String = "",
    val errorReason: String? = null,
)

/**
 * Verifies a downloaded APK before handing it to Android's standard package installer:
 * 1. Non-empty file & streaming SHA-256 integrity check (if release provided a checksum)
 * 2. Valid Android archive with exact package identity match (`context.packageName`)
 * 3. Rejects downgrades (`candidateVersionCode >= installedVersionCode`)
 * 4. Verifies signing certificate SHA-256 fingerprint matches currently installed AETHER APK
 *    (guaranteeing safe in-place upgrade that preserves user data, playlists, history, downloads & AI models).
 */
object ApkVerifier {

    fun verify(
        context: Context,
        apkFile: File,
        expectedSha256: String? = null,
    ): ApkVerificationResult {
        if (!apkFile.exists() || apkFile.length() < 1024L) {
            return ApkVerificationResult(
                isValid = false,
                errorReason = "Downloaded APK file is missing or incomplete.",
            )
        }

        val actualSha = computeFileSha256(apkFile)
        if (!expectedSha256.isNullOrBlank() && !ApkVerificationHelpers.isChecksumValid(expectedSha256, actualSha)) {
            return ApkVerificationResult(
                isValid = false,
                sha256Hex = actualSha,
                errorReason = "SHA-256 integrity mismatch — download may be corrupted or altered.",
            )
        }

        val pm = context.packageManager
        val flags = signingFlags()

        val archiveInfo = getArchiveInfo(pm, apkFile.absolutePath, flags)
            ?: return ApkVerificationResult(
                isValid = false,
                sha256Hex = actualSha,
                errorReason = "Downloaded file is not a valid Android APK archive.",
            )

        val installedInfo = runCatching { getInstalledInfo(pm, context.packageName, flags) }.getOrNull()
            ?: return ApkVerificationResult(
                isValid = false,
                sha256Hex = actualSha,
                errorReason = "Unable to inspect installed app signature for verification.",
            )

        // Package identity check
        if (archiveInfo.packageName != context.packageName) {
            return ApkVerificationResult(
                isValid = false,
                sha256Hex = actualSha,
                packageName = archiveInfo.packageName,
                errorReason = "Package mismatch (${archiveInfo.packageName} != ${context.packageName}).",
            )
        }

        val installedCode = packageLongVersionCode(installedInfo)
        val candidateCode = packageLongVersionCode(archiveInfo)
        if (candidateCode < installedCode) {
            return ApkVerificationResult(
                isValid = false,
                sha256Hex = actualSha,
                packageName = archiveInfo.packageName,
                versionCode = candidateCode,
                versionName = archiveInfo.versionName,
                errorReason = "Refusing downgrade ($candidateCode < installed $installedCode).",
            )
        }

        // Signing certificate verification (ensures in-place update keeps all user data safely)
        val installedCerts = extractCertFingerprints(installedInfo)
        val candidateCerts = extractCertFingerprints(archiveInfo)
        if (!ApkVerificationHelpers.signaturesMatch(installedCerts, candidateCerts)) {
            return ApkVerificationResult(
                isValid = false,
                sha256Hex = actualSha,
                packageName = archiveInfo.packageName,
                versionCode = candidateCode,
                versionName = archiveInfo.versionName,
                errorReason = "Signing certificate does not match installed AETHER. Installation blocked to protect your data.",
            )
        }

        val checksumNote = if (!expectedSha256.isNullOrBlank()) "SHA-256 verified" else "SHA-256 computed"
        return ApkVerificationResult(
            isValid = true,
            sha256Hex = actualSha,
            packageName = archiveInfo.packageName,
            versionCode = candidateCode,
            versionName = archiveInfo.versionName,
            summary = "Verified package, signature & $checksumNote (${actualSha.take(12)}…)",
        )
    }

    private fun computeFileSha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    @Suppress("DEPRECATION")
    private fun signingFlags(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
    }

    @Suppress("DEPRECATION")
    private fun getArchiveInfo(pm: PackageManager, path: String, flags: Int): PackageInfo? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageArchiveInfo(path, flags)
        }
    }

    @Suppress("DEPRECATION")
    private fun getInstalledInfo(pm: PackageManager, packageName: String, flags: Int): PackageInfo {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageInfo(packageName, flags)
        }
    }

    @Suppress("DEPRECATION")
    fun packageLongVersionCode(info: PackageInfo): Long {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            info.versionCode.toLong()
        }
    }

    @Suppress("DEPRECATION")
    private fun extractCertFingerprints(info: PackageInfo): Set<String> {
        val set = mutableSetOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo
            if (signingInfo != null) {
                val certs = if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo.signingCertificateHistory
                }
                certs?.forEach { sig ->
                    set.add(ApkVerificationHelpers.sha256Hex(sig.toByteArray()))
                }
            }
        } else {
            info.signatures?.forEach { sig ->
                set.add(ApkVerificationHelpers.sha256Hex(sig.toByteArray()))
            }
        }
        return set
    }
}
