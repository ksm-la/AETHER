package io.github.aethermusic.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager as AndroidNotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.aethermusic.app.AetherApplication
import io.github.aethermusic.app.MainActivity
import io.github.aethermusic.app.data.db.NotificationItemEntity
import io.github.aethermusic.app.data.prefs.UserPreferences
import io.github.aethermusic.app.data.repository.AetherRepository
import io.github.aethermusic.innertube.model.MediaTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

enum class NotificationPreference(val storedValue: String, val label: String, val description: String) {
    ALL("ALL", "All", "Notify for every new video or music release"),
    PERSONALIZED("PERSONALIZED", "Personalized", "Only highlight top recent uploads and releases"),
    NONE("NONE", "None", "Mute notifications from this channel or artist");

    companion object {
        fun fromStored(raw: String?): NotificationPreference =
            entries.firstOrNull { it.storedValue.equals(raw, ignoreCase = true) } ?: PERSONALIZED
    }
}

/**
 * Pure filtering & deduplication helpers (covered by unit tests).
 */
object NotificationFilter {
    fun buildId(mediaId: String, isVideo: Boolean): String {
        val prefix = if (isVideo) "video" else "song"
        return "${prefix}_${mediaId.trim()}"
    }

    fun shouldNotify(
        mode: NotificationPreference,
        isAuthorizedFeedItem: Boolean,
        isPersonalizedTopPick: Boolean,
    ): Boolean = when (mode) {
        NotificationPreference.NONE -> false
        NotificationPreference.ALL -> isAuthorizedFeedItem
        NotificationPreference.PERSONALIZED -> isAuthorizedFeedItem && isPersonalizedTopPick
    }

    fun resolveEffectiveMode(
        channelModeRaw: String?,
        globalModeRaw: String?,
    ): NotificationPreference {
        return if (!channelModeRaw.isNullOrBlank()) {
            NotificationPreference.fromStored(channelModeRaw)
        } else {
            NotificationPreference.fromStored(globalModeRaw)
        }
    }

    fun isRecentEnoughForPersonalized(publishedTimeText: String?, indexInFeed: Int): Boolean {
        if (indexInFeed < 5) return true
        val lower = publishedTimeText.orEmpty().lowercase()
        if (lower.isBlank()) return indexInFeed < 6
        return lower.contains("minute") ||
            lower.contains("hour") ||
            lower.contains("day") ||
            lower.contains("just now") ||
            lower.contains("today")
    }
}

data class NotificationDeepLink(
    val mediaId: String,
    val title: String,
    val channelName: String,
    val channelId: String?,
    val thumbnailUrl: String?,
    val isVideo: Boolean,
    val notificationId: String?,
)

data class NotificationCheckResult(
    val newlyAddedCount: Int,
    val systemPostedCount: Int,
    val skippedReason: String? = null,
)

object NotificationCheckEngine {
    const val CHANNEL_ID = "aether_new_releases"
    const val JOB_ID = 42071
    private const val MIN_CHECK_INTERVAL_MS = 15L * 60L * 1000L // 15 minutes throttle for automatic checks
    private const val MAX_ARTISTS_PER_RUN = 5
    private const val MAX_ITEMS_PER_SOURCE = 20

    const val EXTRA_MEDIA_ID = "aether_notif_media_id"
    const val EXTRA_TITLE = "aether_notif_title"
    const val EXTRA_CHANNEL_NAME = "aether_notif_channel_name"
    const val EXTRA_CHANNEL_ID = "aether_notif_channel_id"
    const val EXTRA_THUMBNAIL = "aether_notif_thumbnail"
    const val EXTRA_IS_VIDEO = "aether_notif_is_video"
    const val EXTRA_NOTIFICATION_ID = "aether_notif_id"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? AndroidNotificationManager
                ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "New Videos & Releases",
                AndroidNotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Periodic updates for new videos from subscribed channels and releases from followed artists."
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun hasSystemPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun extractDeepLink(intent: Intent?): NotificationDeepLink? {
        val mediaId = intent?.getStringExtra(EXTRA_MEDIA_ID)?.takeIf { it.isNotBlank() } ?: return null
        return NotificationDeepLink(
            mediaId = mediaId,
            title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "New Release" },
            channelName = intent.getStringExtra(EXTRA_CHANNEL_NAME).orEmpty().ifBlank { "Aether" },
            channelId = intent.getStringExtra(EXTRA_CHANNEL_ID)?.takeIf { it.isNotBlank() },
            thumbnailUrl = intent.getStringExtra(EXTRA_THUMBNAIL)?.takeIf { it.isNotBlank() },
            isVideo = intent.getBooleanExtra(EXTRA_IS_VIDEO, true),
            notificationId = intent.getStringExtra(EXTRA_NOTIFICATION_ID)?.takeIf { it.isNotBlank() },
        )
    }

    fun clearDeepLinkExtras(intent: Intent?) {
        intent ?: return
        intent.removeExtra(EXTRA_MEDIA_ID)
        intent.removeExtra(EXTRA_TITLE)
        intent.removeExtra(EXTRA_CHANNEL_NAME)
        intent.removeExtra(EXTRA_CHANNEL_ID)
        intent.removeExtra(EXTRA_THUMBNAIL)
        intent.removeExtra(EXTRA_IS_VIDEO)
        intent.removeExtra(EXTRA_NOTIFICATION_ID)
    }

    fun schedulePeriodicChecks(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        // Avoid duplicating an already-scheduled job
        if (scheduler.allPendingJobs.any { it.id == JOB_ID }) return
        val component = ComponentName(context, NotificationJobService::class.java)
        val jobInfo = JobInfo.Builder(JOB_ID, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(TimeUnit.HOURS.toMillis(6), TimeUnit.HOURS.toMillis(1))
            .setPersisted(true)
            .setRequiresBatteryNotLow(true)
            .build()
        runCatching { scheduler.schedule(jobInfo) }
    }

    suspend fun checkForUpdates(
        context: Context,
        repository: AetherRepository,
        preferences: UserPreferences,
        force: Boolean = false,
    ): NotificationCheckResult {
        ensureChannel(context)
        val now = System.currentTimeMillis()
        if (!force) {
            val lastCheck = preferences.getLastNotificationCheckMs()
            if (now - lastCheck < MIN_CHECK_INTERVAL_MS) {
                return NotificationCheckResult(0, 0, skippedReason = "Checked recently")
            }
        }

        val globalMode = NotificationPreference.fromStored(preferences.getGlobalNotificationMode())
        val subscribed = repository.getAllSubscribedChannels()
        val subscribedMap = subscribed.associateBy { it.channelId }
        val subscribedByName = subscribed.associateBy { it.name.trim().lowercase() }

        if (!repository.innerTube.isSignedIn && subscribed.isEmpty()) {
            preferences.setLastNotificationCheckMs(now)
            return NotificationCheckResult(0, 0, skippedReason = "Sign in or follow channels to receive updates")
        }

        val candidates = mutableListOf<NotificationItemEntity>()

        // 1. Authorized subscription feed (videos from subscribed channels)
        if (repository.innerTube.isSignedIn) {
            val feedItems = runCatching {
                repository.getSubscriptionFeed()
                    .flatMap { it.items }
                    .distinctBy { it.id }
                    .take(MAX_ITEMS_PER_SOURCE)
            }.getOrDefault(emptyList())

            feedItems.forEachIndexed { idx, track ->
                val chEntity = track.channelId?.let { subscribedMap[it] }
                    ?: subscribedByName[track.artist.trim().lowercase()]
                val mode = NotificationFilter.resolveEffectiveMode(
                    channelModeRaw = chEntity?.notificationMode,
                    globalModeRaw = globalMode.storedValue,
                )
                val isTopPick = NotificationFilter.isRecentEnoughForPersonalized(
                    track.publishedTimeText ?: track.viewCountText ?: track.durationText,
                    idx,
                )
                if (NotificationFilter.shouldNotify(mode, isAuthorizedFeedItem = true, isPersonalizedTopPick = isTopPick)) {
                    candidates += track.toNotificationEntity(
                        isVideo = true,
                        sourceLabel = "New video",
                        createdAtMs = now - idx * 1000L,
                    )
                }
            }
        }

        // 2. Followed artists' latest releases (authorized public/signed-in artist browse)
        val followedArtists = subscribed.filter { ch ->
            ch.isArtist && NotificationPreference.fromStored(ch.notificationMode) != NotificationPreference.NONE
        }.take(MAX_ARTISTS_PER_RUN)

        followedArtists.forEachIndexed { artistIdx, artist ->
            val mode = NotificationPreference.fromStored(artist.notificationMode)
            val artistPage = runCatching { repository.getArtist(artist.channelId) }.getOrNull() ?: return@forEachIndexed
            val latestReleases = (artistPage.singles + artistPage.topSongs + artistPage.videos)
                .filter { it.isPlayable }
                .distinctBy { it.id }
                .take(3)

            latestReleases.forEachIndexed { idx, track ->
                val isTopPick = idx == 0
                if (NotificationFilter.shouldNotify(mode, isAuthorizedFeedItem = true, isPersonalizedTopPick = isTopPick)) {
                    candidates += track.toNotificationEntity(
                        isVideo = false,
                        sourceLabel = "New release",
                        fallbackChannelName = artist.name,
                        fallbackChannelId = artist.channelId,
                        fallbackThumb = artist.avatarUrl,
                        createdAtMs = now - (artistIdx * 5000L) - idx * 1000L,
                    )
                }
            }
        }

        preferences.setLastNotificationCheckMs(now)

        if (candidates.isEmpty()) {
            return NotificationCheckResult(0, 0)
        }

        // Strictly deduplicated insert via PrimaryKey + OnConflictStrategy.IGNORE
        val uniqueCandidates = candidates.distinctBy { it.id }
        val newlyInserted = repository.insertNotificationsIgnore(uniqueCandidates)

        var posted = 0
        if (newlyInserted.isNotEmpty() && hasSystemPermission(context)) {
            val manager = NotificationManagerCompat.from(context)
            // Post up to 4 individual system notifications to avoid flooding the shade
            newlyInserted.take(4).forEach { item ->
                val intent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_MEDIA_ID, item.mediaId)
                    putExtra(EXTRA_TITLE, item.title)
                    putExtra(EXTRA_CHANNEL_NAME, item.channelName)
                    putExtra(EXTRA_CHANNEL_ID, item.channelId)
                    putExtra(EXTRA_THUMBNAIL, item.thumbnailUrl)
                    putExtra(EXTRA_IS_VIDEO, item.isVideo)
                    putExtra(EXTRA_NOTIFICATION_ID, item.id)
                }
                val pendingIntent = PendingIntent.getActivity(
                    context,
                    item.id.hashCode(),
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_media_play)
                    .setContentTitle(item.title)
                    .setContentText("${item.sourceLabel} • ${item.channelName}")
                    .setAutoCancel(true)
                    .setContentIntent(pendingIntent)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .build()
                runCatching {
                    manager.notify(item.id.hashCode(), notification)
                    posted++
                }
            }
        }

        return NotificationCheckResult(
            newlyAddedCount = newlyInserted.size,
            systemPostedCount = posted,
        )
    }

    private fun MediaTrack.toNotificationEntity(
        isVideo: Boolean,
        sourceLabel: String,
        fallbackChannelName: String = "Creator",
        fallbackChannelId: String? = null,
        fallbackThumb: String? = null,
        createdAtMs: Long,
    ): NotificationItemEntity {
        val channelNameValue = artist.ifBlank { fallbackChannelName }
        return NotificationItemEntity(
            id = NotificationFilter.buildId(id, isVideo),
            mediaId = id,
            title = title,
            channelName = channelNameValue,
            channelId = channelId ?: artistId ?: fallbackChannelId,
            thumbnailUrl = artworkUrl ?: channelAvatarUrl ?: fallbackThumb,
            publishedTimeText = publishedTimeText ?: viewCountText ?: durationText,
            sourceLabel = sourceLabel,
            isVideo = isVideo,
            isRead = false,
            createdAtMs = createdAtMs,
        )
    }
}

/**
 * Battery-efficient periodic background job using Android's native JobScheduler.
 * Does not claim real-time push delivery; respects Doze and battery constraints.
 */
class NotificationJobService : JobService() {
    private var serviceScope: CoroutineScope? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        val app = application as? AetherApplication ?: return false
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        serviceScope = scope
        scope.launch {
            try {
                NotificationCheckEngine.checkForUpdates(
                    context = applicationContext,
                    repository = app.repository,
                    preferences = app.preferences,
                    force = false,
                )
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        serviceScope?.cancel()
        serviceScope = null
        return true // Reschedule gently if interrupted by system constraints
    }
}
