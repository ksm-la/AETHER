package io.github.aethermusic.app.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import io.github.aethermusic.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

enum class InstallLaunchResult {
    LAUNCHED_SYSTEM_INSTALLER,
    NEEDS_UNKNOWN_SOURCES_PERMISSION,
    MISSING_OR_INVALID_APK,
    LAUNCH_ERROR,
}

/**
 * Built-in GitHub Releases updater with resumable HTTP Range downloads, Wi-Fi-only guard,
 * SHA-256 + package identity + signing certificate verification, and Android standard
 * installation confirmation via [FileProvider].
 *
 * Strictly voluntary: never forces updates or installs without explicit user action.
 */
class AppUpdateManager(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val updatesDir = File(appContext.filesDir, UPDATES_DIR_NAME).apply { mkdirs() }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var downloadJob: Job? = null

    private val _state = MutableStateFlow(
        AppUpdateState(
            installedVersionName = BuildConfig.VERSION_NAME,
            installedVersionCode = BuildConfig.VERSION_CODE.toLong(),
            repoSlug = BuildConfig.GITHUB_RELEASES_REPO,
        ),
    )
    val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    init {
        cleanupObsoleteApks()
    }

    fun configure(autoCheckEnabled: Boolean, wifiOnly: Boolean, repoSlug: String) {
        val cleaned = repoSlug.trim().ifBlank { BuildConfig.GITHUB_RELEASES_REPO }
        _state.update {
            it.copy(
                autoCheckEnabled = autoCheckEnabled,
                wifiOnly = wifiOnly,
                repoSlug = cleaned,
            )
        }
    }

    fun setLastCheckedMs(ms: Long) {
        _state.update { it.copy(lastCheckedMs = ms) }
    }

    fun checkForUpdates(
        isAutomatic: Boolean = false,
        onPersistLastChecked: (Long) -> Unit = {},
        onUpdateAvailable: (ReleaseInfo) -> Unit = {},
    ) {
        val cur = _state.value
        if (cur.status == UpdateStatus.CHECKING || cur.status == UpdateStatus.DOWNLOADING || cur.status == UpdateStatus.VERIFYING) {
            return
        }
        if (isAutomatic && !cur.autoCheckEnabled) return
        val now = System.currentTimeMillis()
        if (isAutomatic && cur.lastCheckedMs > 0L && now - cur.lastCheckedMs < AUTO_CHECK_INTERVAL_MS) {
            return
        }
        val slug = cur.repoSlug.trim()
        if (!GitHubReleaseParser.isValidRepoSlug(slug)) {
            if (!isAutomatic) {
                _state.update {
                    it.copy(
                        status = UpdateStatus.FAILED,
                        errorMessage = "Invalid GitHub repository format. Use owner/repo.",
                    )
                }
            }
            return
        }

        scope.launch {
            _state.update {
                it.copy(
                    status = UpdateStatus.CHECKING,
                    errorMessage = null,
                    statusMessage = null,
                )
            }
            try {
                val url = "https://api.github.com/repos/$slug/releases?per_page=15"
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "Aether/${BuildConfig.VERSION_NAME}")
                    .build()

                client.newCall(request).execute().use { resp ->
                    val checkedAt = System.currentTimeMillis()
                    onPersistLastChecked(checkedAt)

                    if (resp.code == 404) {
                        val msg = "No GitHub releases repository found at $slug (HTTP 404)."
                        _state.update {
                            it.copy(
                                status = if (isAutomatic) UpdateStatus.IDLE else UpdateStatus.FAILED,
                                lastCheckedMs = checkedAt,
                                errorMessage = if (isAutomatic) null else msg,
                            )
                        }
                        return@launch
                    }
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("GitHub API returned HTTP ${resp.code}")
                    }
                    val rawBody = resp.body?.string().orEmpty()
                    val update = GitHubReleaseParser.findLatestStableUpdate(rawBody, BuildConfig.VERSION_NAME)
                    if (update == null) {
                        _state.update {
                            it.copy(
                                status = UpdateStatus.UP_TO_DATE,
                                latestRelease = null,
                                lastCheckedMs = checkedAt,
                                errorMessage = null,
                                statusMessage = "You are on the latest stable version (v${BuildConfig.VERSION_NAME}).",
                            )
                        }
                    } else {
                        val resolvedSha = update.expectedSha256 ?: fetchChecksumAsset(update)
                        val enriched = update.copy(expectedSha256 = resolvedSha)
                        val existingFile = apkFileFor(enriched)
                        val alreadyDownloaded = existingFile.exists() && existingFile.length() > 1024L &&
                            (enriched.apkSizeBytes <= 0L || existingFile.length() == enriched.apkSizeBytes)
                        val partialFile = partialFileFor(enriched)
                        val partialBytes = if (partialFile.exists()) partialFile.length() else 0L

                        if (alreadyDownloaded) {
                            val verification = ApkVerifier.verify(appContext, existingFile, enriched.expectedSha256)
                            if (verification.isValid) {
                                _state.update {
                                    it.copy(
                                        status = UpdateStatus.READY_TO_INSTALL,
                                        latestRelease = enriched,
                                        bytesDownloaded = existingFile.length(),
                                        totalBytes = existingFile.length(),
                                        downloadedApkPath = existingFile.absolutePath,
                                        verificationSummary = verification.summary,
                                        lastCheckedMs = checkedAt,
                                        errorMessage = null,
                                    )
                                }
                                onUpdateAvailable(enriched)
                                return@launch
                            }
                        }

                        _state.update {
                            it.copy(
                                status = if (partialBytes > 0L) UpdateStatus.PAUSED else UpdateStatus.UPDATE_AVAILABLE,
                                latestRelease = enriched,
                                bytesDownloaded = partialBytes,
                                totalBytes = enriched.apkSizeBytes.coerceAtLeast(partialBytes),
                                downloadedApkPath = null,
                                verificationSummary = null,
                                lastCheckedMs = checkedAt,
                                errorMessage = null,
                            )
                        }
                        onUpdateAvailable(enriched)
                    }
                }
            } catch (t: Throwable) {
                if (!isAutomatic) {
                    _state.update {
                        it.copy(
                            status = UpdateStatus.FAILED,
                            errorMessage = t.message ?: "Unable to reach GitHub Releases.",
                        )
                    }
                } else {
                    _state.update { it.copy(status = UpdateStatus.IDLE) }
                }
            }
        }
    }

    private fun fetchChecksumAsset(release: ReleaseInfo): String? {
        val shaUrl = release.sha256AssetUrl ?: return null
        return runCatching {
            val req = Request.Builder()
                .url(shaUrl)
                .header("User-Agent", "Aether/${BuildConfig.VERSION_NAME}")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val text = resp.body?.string().orEmpty()
                GitHubReleaseParser.parseSha256FromChecksumFile(text, release.apkFileName)
            }
        }.getOrNull()
    }

    fun startOrResumeDownload() {
        if (downloadJob?.isActive == true) return
        val release = _state.value.latestRelease ?: return

        if (_state.value.wifiOnly && !isOnUnmeteredWifi()) {
            _state.update {
                val partial = partialFileFor(release)
                it.copy(
                    status = if (partial.exists() && partial.length() > 0L) UpdateStatus.PAUSED else UpdateStatus.FAILED,
                    errorMessage = "Connect to Wi-Fi or turn off Wi-Fi-only update downloads.",
                )
            }
            return
        }

        val targetFile = apkFileFor(release)
        val partFile = partialFileFor(release)

        downloadJob = scope.launch {
            updatesDir.mkdirs()
            val existing = if (partFile.exists()) partFile.length() else 0L
            _state.update {
                it.copy(
                    status = UpdateStatus.DOWNLOADING,
                    bytesDownloaded = existing,
                    totalBytes = release.apkSizeBytes.coerceAtLeast(existing),
                    bytesPerSecond = 0L,
                    etaSeconds = null,
                    errorMessage = null,
                    verificationSummary = null,
                )
            }

            try {
                val reqBuilder = Request.Builder()
                    .url(release.apkDownloadUrl)
                    .header("User-Agent", "Aether/${BuildConfig.VERSION_NAME}")
                if (existing > 0L) {
                    reqBuilder.header("Range", "bytes=$existing-")
                }

                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 206) {
                        throw IllegalStateException("APK download failed (HTTP ${resp.code})")
                    }
                    val body = resp.body ?: throw IllegalStateException("Empty APK download response")
                    val append = resp.code == 206 && existing > 0L
                    val contentLen = body.contentLength().takeIf { it > 0L }
                    val total = when {
                        append && contentLen != null -> existing + contentLen
                        !append && contentLen != null -> contentLen
                        release.apkSizeBytes > 0L -> release.apkSizeBytes
                        else -> 0L
                    }

                    var downloaded = if (append) existing else 0L
                    var lastReportMs = System.currentTimeMillis()
                    var bytesSinceReport = 0L
                    _state.update { it.copy(bytesDownloaded = downloaded, totalBytes = total) }

                    body.byteStream().use { input ->
                        FileOutputStream(partFile, append).use { out ->
                            val buf = ByteArray(64 * 1024)
                            while (isActive) {
                                val read = input.read(buf)
                                if (read < 0) break
                                out.write(buf, 0, read)
                                downloaded += read
                                bytesSinceReport += read

                                val now = System.currentTimeMillis()
                                val dt = now - lastReportMs
                                if (dt >= 300L) {
                                    val bps = (bytesSinceReport * 1000L) / dt.coerceAtLeast(1L)
                                    val remaining = (total - downloaded).coerceAtLeast(0L)
                                    val eta = if (total > 0L && bps > 10_000L) remaining / bps else null
                                    _state.update {
                                        it.copy(
                                            status = UpdateStatus.DOWNLOADING,
                                            bytesDownloaded = downloaded,
                                            totalBytes = total,
                                            bytesPerSecond = bps,
                                            etaSeconds = eta,
                                        )
                                    }
                                    lastReportMs = now
                                    bytesSinceReport = 0L
                                }
                            }
                            out.fd.sync()
                        }
                    }

                    if (!isActive) {
                        _state.update {
                            it.copy(
                                status = UpdateStatus.PAUSED,
                                bytesDownloaded = downloaded,
                                totalBytes = total,
                                bytesPerSecond = 0L,
                                etaSeconds = null,
                            )
                        }
                        return@launch
                    }

                    if (targetFile.exists()) targetFile.delete()
                    if (!partFile.renameTo(targetFile)) {
                        partFile.copyTo(targetFile, overwrite = true)
                        partFile.delete()
                    }

                    // Mandatory integrity, package identity, downgrade & signing cert verification
                    _state.update {
                        it.copy(
                            status = UpdateStatus.VERIFYING,
                            bytesDownloaded = targetFile.length(),
                            totalBytes = targetFile.length(),
                            bytesPerSecond = 0L,
                            etaSeconds = null,
                        )
                    }

                    val verification = ApkVerifier.verify(appContext, targetFile, release.expectedSha256)
                    if (!verification.isValid) {
                        runCatching { targetFile.delete() }
                        _state.update {
                            it.copy(
                                status = UpdateStatus.FAILED,
                                downloadedApkPath = null,
                                bytesDownloaded = 0L,
                                errorMessage = verification.errorReason ?: "APK verification failed.",
                            )
                        }
                        return@launch
                    }

                    _state.update {
                        it.copy(
                            status = UpdateStatus.READY_TO_INSTALL,
                            downloadedApkPath = targetFile.absolutePath,
                            verificationSummary = verification.summary,
                            errorMessage = null,
                            statusMessage = "Update verified and ready to install.",
                        )
                    }
                }
            } catch (t: Throwable) {
                val partialLen = if (partFile.exists()) partFile.length() else 0L
                if (!isActive) {
                    _state.update {
                        it.copy(
                            status = if (partialLen > 0L) UpdateStatus.PAUSED else UpdateStatus.UPDATE_AVAILABLE,
                            bytesDownloaded = partialLen,
                            bytesPerSecond = 0L,
                            etaSeconds = null,
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            status = UpdateStatus.FAILED,
                            bytesDownloaded = partialLen,
                            bytesPerSecond = 0L,
                            etaSeconds = null,
                            errorMessage = t.message ?: "Download failed. Tap Retry to resume.",
                        )
                    }
                }
            }
        }
    }

    fun pauseDownload() {
        downloadJob?.cancel()
        downloadJob = null
        val release = _state.value.latestRelease
        val curBytes = release?.let { partialFileFor(it) }?.takeIf { it.exists() }?.length() ?: 0L
        _state.update {
            it.copy(
                status = if (curBytes > 0L) UpdateStatus.PAUSED else UpdateStatus.UPDATE_AVAILABLE,
                bytesDownloaded = curBytes,
                bytesPerSecond = 0L,
                etaSeconds = null,
            )
        }
    }

    fun retryDownload() {
        startOrResumeDownload()
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        val release = _state.value.latestRelease
        if (release != null) {
            runCatching { partialFileFor(release).delete() }
            runCatching { apkFileFor(release).delete() }
        }
        _state.update {
            it.copy(
                status = if (release != null) UpdateStatus.UPDATE_AVAILABLE else UpdateStatus.IDLE,
                bytesDownloaded = 0L,
                bytesPerSecond = 0L,
                etaSeconds = null,
                downloadedApkPath = null,
                verificationSummary = null,
                errorMessage = null,
            )
        }
    }

    fun installVerifiedApk(activityContext: Context): InstallLaunchResult {
        val path = _state.value.downloadedApkPath ?: return InstallLaunchResult.MISSING_OR_INVALID_APK
        val apkFile = File(path)
        if (!apkFile.exists()) return InstallLaunchResult.MISSING_OR_INVALID_APK

        // Re-verify right before launching system installer
        val release = _state.value.latestRelease
        val check = ApkVerifier.verify(appContext, apkFile, release?.expectedSha256)
        if (!check.isValid) {
            runCatching { apkFile.delete() }
            _state.update {
                it.copy(
                    status = UpdateStatus.FAILED,
                    downloadedApkPath = null,
                    errorMessage = check.errorReason ?: "APK verification failed.",
                )
            }
            return InstallLaunchResult.MISSING_OR_INVALID_APK
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !appContext.packageManager.canRequestPackageInstalls()) {
            return InstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION
        }

        return runCatching {
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activityContext.startActivity(intent)
            InstallLaunchResult.LAUNCHED_SYSTEM_INSTALLER
        }.getOrElse {
            InstallLaunchResult.LAUNCH_ERROR
        }
    }

    fun openInstallUnknownAppsSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}"),
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(intent)
            }
        }
    }

    private fun apkFileFor(release: ReleaseInfo): File {
        val safe = release.apkFileName.replace(Regex("""[^A-Za-z0-9._-]"""), "_")
        val finalName = if (safe.endsWith(".apk", ignoreCase = true)) safe else "$safe.apk"
        return File(updatesDir, finalName)
    }

    private fun partialFileFor(release: ReleaseInfo): File = File(updatesDir, "${apkFileFor(release).name}.part")

    private fun cleanupObsoleteApks() {
        scope.launch {
            val files = updatesDir.listFiles() ?: return@launch
            for (file in files) {
                if (!file.name.endsWith(".apk", ignoreCase = true)) continue
                val info = runCatching {
                    val pm = appContext.packageManager
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getPackageArchiveInfo(file.absolutePath, PackageManager.PackageInfoFlags.of(0L))
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getPackageArchiveInfo(file.absolutePath, 0)
                    }
                }.getOrNull()
                if (info != null && ApkVerifier.packageLongVersionCode(info) <= BuildConfig.VERSION_CODE.toLong()) {
                    runCatching { file.delete() }
                }
            }
        }
    }

    private fun isOnUnmeteredWifi(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    companion object {
        const val UPDATES_DIR_NAME = "aether_updates"
        const val AUTO_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L // Battery-friendly 6h throttle
    }
}
