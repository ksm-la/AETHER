package io.github.aethermusic.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.aethermusic.innertube.model.AudioQuality
import io.github.aethermusic.player.EqPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

private val Context.aetherDataStore by preferencesDataStore(name = "aether_preferences")

@Serializable
data class PreferencesSnapshot(
    val crossfadeDurationSec: Int = 0,
    val skipNonMusicEnabled: Boolean = false,
    val audioQuality: String = AudioQuality.HIGH.name,
    val eqEnabled: Boolean = false,
    val eqPreset: String = EqPreset.FLAT.name,
    val eqBandLevelsMb: List<Int> = listOf(0, 0, 0, 0, 0),
    val bassBoostStrength: Int = 0,
)

class UserPreferences(private val context: Context) {
    private object Keys {
        val CROSSFADE_DURATION_SEC = intPreferencesKey("crossfade_duration_sec")
        val SKIP_NON_MUSIC_ENABLED = booleanPreferencesKey("skip_non_music_enabled")
        val AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BAND_LEVELS = stringPreferencesKey("eq_band_levels_mb")
        val BASS_BOOST_STRENGTH = intPreferencesKey("bass_boost_strength")
        val DISCLAIMER_ACCEPTED = booleanPreferencesKey("disclaimer_accepted")
        val DOWNLOAD_DISCLAIMER_ACCEPTED = booleanPreferencesKey("download_disclaimer_accepted")
        val GLOBAL_NOTIFICATION_MODE = stringPreferencesKey("global_notification_mode")
        val LAST_NOTIFICATION_CHECK_MS = androidx.datastore.preferences.core.longPreferencesKey("last_notification_check_ms")
        val SHORTS_ENABLED = booleanPreferencesKey("shorts_enabled")
        val HISTORY_PAUSED = booleanPreferencesKey("history_paused")
        val WIFI_ONLY_DOWNLOADS = booleanPreferencesKey("wifi_only_downloads")
        val WIFI_QUALITY_MODE = stringPreferencesKey("wifi_quality_mode")
        val MOBILE_QUALITY_MODE = stringPreferencesKey("mobile_quality_mode")
        val SPATIAL_PROFILE_SPEAKER = stringPreferencesKey("spatial_profile_speaker")
        val SPATIAL_PROFILE_WIRED = stringPreferencesKey("spatial_profile_wired")
        val SPATIAL_PROFILE_BT = stringPreferencesKey("spatial_profile_bt")
        val HRTF_PROFILE = stringPreferencesKey("hrtf_profile")
        val VIRTUAL_71_ENABLED = booleanPreferencesKey("virtual_71_enabled")
        val LOUDNESS_NORM_ENABLED = booleanPreferencesKey("loudness_norm_enabled")
        val ORIGINAL_BYPASS = booleanPreferencesKey("original_bypass")
        val TEN_BAND_EQ_ENABLED = booleanPreferencesKey("ten_band_eq_enabled")
        val TEN_BAND_EQ_PRESET = stringPreferencesKey("ten_band_eq_preset")
        val TEN_BAND_EQ_GAINS = stringPreferencesKey("ten_band_eq_gains")
        val LIFELIKE_ENABLED = booleanPreferencesKey("lifelike_enabled")
        val LIFELIKE_INTENSITY = androidx.datastore.preferences.core.floatPreferencesKey("lifelike_intensity")
        val PCM_BIT_DEPTH = stringPreferencesKey("pcm_bit_depth")
        val PERSONALIZATION_ENABLED = booleanPreferencesKey("personalization_enabled")
        val PREFERRED_LANGUAGES = stringPreferencesKey("preferred_languages")
        val DISMISSED_SHORT_IDS = stringPreferencesKey("dismissed_short_ids")
        val SHOW_LESS_CREATORS = stringPreferencesKey("show_less_creators")
        val SHOW_LESS_TOPICS = stringPreferencesKey("show_less_topics")
        val AI_AUTOPLAY_ENABLED = booleanPreferencesKey("ai_autoplay_enabled")
        val AI_USE_OFFLINE_MODEL = booleanPreferencesKey("ai_use_offline_model")
        val AI_WIFI_ONLY = booleanPreferencesKey("ai_wifi_only")
        val AI_PREFERRED_GENRES = stringPreferencesKey("ai_preferred_genres")
        val SUPPORT_DONT_SHOW_AGAIN = booleanPreferencesKey("support_dont_show_again")
        val SUPPORT_LAST_SHOWN_VERSION_CODE = intPreferencesKey("support_last_shown_version_code")
        val UPDATE_AUTO_CHECK_ENABLED = booleanPreferencesKey("update_auto_check_enabled")
        val UPDATE_WIFI_ONLY = booleanPreferencesKey("update_wifi_only")
        val UPDATE_LAST_CHECKED_MS = androidx.datastore.preferences.core.longPreferencesKey("update_last_checked_ms")
        val UPDATE_REPO_SLUG = stringPreferencesKey("update_repo_slug")
    }

    val crossfadeDurationSec: Flow<Int> = context.aetherDataStore.data.map { prefs ->
        (prefs[Keys.CROSSFADE_DURATION_SEC] ?: 0).coerceIn(0, 10)
    }

    val skipNonMusicEnabled: Flow<Boolean> = context.aetherDataStore.data.map { prefs ->
        prefs[Keys.SKIP_NON_MUSIC_ENABLED] ?: false
    }

    val audioQuality: Flow<AudioQuality> = context.aetherDataStore.data.map { prefs ->
        val raw = prefs[Keys.AUDIO_QUALITY]
        AudioQuality.entries.firstOrNull { it.name == raw } ?: AudioQuality.HIGH
    }

    val disclaimerAccepted: Flow<Boolean> = context.aetherDataStore.data.map { prefs ->
        prefs[Keys.DISCLAIMER_ACCEPTED] ?: false
    }

    val downloadDisclaimerAccepted: Flow<Boolean> = context.aetherDataStore.data.map { prefs ->
        prefs[Keys.DOWNLOAD_DISCLAIMER_ACCEPTED] ?: false
    }

    val globalNotificationMode: Flow<String> = context.aetherDataStore.data.map { prefs ->
        prefs[Keys.GLOBAL_NOTIFICATION_MODE] ?: "PERSONALIZED"
    }

    val shortsEnabled: Flow<Boolean> = context.aetherDataStore.data.map { it[Keys.SHORTS_ENABLED] ?: true }
    val historyPaused: Flow<Boolean> = context.aetherDataStore.data.map { it[Keys.HISTORY_PAUSED] ?: false }
    val wifiOnlyDownloads: Flow<Boolean> = context.aetherDataStore.data.map { it[Keys.WIFI_ONLY_DOWNLOADS] ?: false }
    val wifiQualityMode: Flow<String> = context.aetherDataStore.data.map {
        it[Keys.WIFI_QUALITY_MODE] ?: io.github.aethermusic.player.dsp.StreamingQualityMode.ADAPTIVE_LIFELIKE.name
    }
    val mobileQualityMode: Flow<String> = context.aetherDataStore.data.map {
        it[Keys.MOBILE_QUALITY_MODE] ?: io.github.aethermusic.player.dsp.StreamingQualityMode.MEDIUM.name
    }
    val spatialProfileSpeaker: Flow<String> = context.aetherDataStore.data.map { it[Keys.SPATIAL_PROFILE_SPEAKER] ?: "OFF" }
    val spatialProfileWired: Flow<String> = context.aetherDataStore.data.map { it[Keys.SPATIAL_PROFILE_WIRED] ?: "OFF" }
    val spatialProfileBluetooth: Flow<String> = context.aetherDataStore.data.map { it[Keys.SPATIAL_PROFILE_BT] ?: "OFF" }
    val hrtfProfile: Flow<String> = context.aetherDataStore.data.map { it[Keys.HRTF_PROFILE] ?: "NEUTRAL" }
    val virtual71Enabled: Flow<Boolean> = context.aetherDataStore.data.map { it[Keys.VIRTUAL_71_ENABLED] ?: true }
    val loudnessNormEnabled: Flow<Boolean> = context.aetherDataStore.data.map { it[Keys.LOUDNESS_NORM_ENABLED] ?: false }
    val originalBypass: Flow<Boolean> = context.aetherDataStore.data.map { it[Keys.ORIGINAL_BYPASS] ?: false }
    val tenBandEqEnabled: Flow<Boolean> = context.aetherDataStore.data.map { it[Keys.TEN_BAND_EQ_ENABLED] ?: false }
    val tenBandEqPreset: Flow<String> = context.aetherDataStore.data.map { it[Keys.TEN_BAND_EQ_PRESET] ?: "Flat" }
    val tenBandEqGains: Flow<List<Float>> = context.aetherDataStore.data.map { prefs ->
        prefs[Keys.TEN_BAND_EQ_GAINS]?.split(",")?.mapNotNull { it.trim().toFloatOrNull() }
            ?.takeIf { it.size == 10 } ?: List(10) { 0f }
    }
    val lifelikeEnabled: Flow<Boolean> = context.aetherDataStore.data.map { it[Keys.LIFELIKE_ENABLED] ?: false }
    val lifelikeIntensity: Flow<Float> = context.aetherDataStore.data.map { (it[Keys.LIFELIKE_INTENSITY] ?: 0.65f).coerceIn(0f, 1f) }
    val pcmBitDepth: Flow<String> = context.aetherDataStore.data.map { it[Keys.PCM_BIT_DEPTH] ?: "AUTO" }
    val personalizationEnabled: Flow<Boolean> = context.aetherDataStore.data.map { it[Keys.PERSONALIZATION_ENABLED] ?: true }
    val preferredLanguages: Flow<Set<String>> = context.aetherDataStore.data.map { prefs ->
        prefs[Keys.PREFERRED_LANGUAGES]
            ?.split(",")
            ?.map { it.trim().lowercase() }
            ?.filter { it.isNotBlank() }
            ?.toSet()
            ?: emptySet()
    }
    val dismissedShortIds: Flow<Set<String>> = context.aetherDataStore.data.map { prefs ->
        prefs[Keys.DISMISSED_SHORT_IDS]
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?.toSet()
            ?: emptySet()
    }
    val showLessCreators: Flow<Set<String>> = context.aetherDataStore.data.map { prefs ->
        prefs[Keys.SHOW_LESS_CREATORS]
            ?.split(",")
            ?.map { it.trim().lowercase() }
            ?.filter { it.isNotBlank() }
            ?.toSet()
            ?: emptySet()
    }
    val showLessTopics: Flow<Set<String>> = context.aetherDataStore.data.map { prefs ->
        prefs[Keys.SHOW_LESS_TOPICS]
            ?.split(",")
            ?.map { it.trim().lowercase() }
            ?.filter { it.isNotBlank() }
            ?.toSet()
            ?: emptySet()
    }
    val aiAutoplayEnabled: Flow<Boolean> = context.aetherDataStore.data.map { it[Keys.AI_AUTOPLAY_ENABLED] ?: true }
    val aiUseOfflineModel: Flow<Boolean> = context.aetherDataStore.data.map { it[Keys.AI_USE_OFFLINE_MODEL] ?: true }
    val aiWifiOnly: Flow<Boolean> = context.aetherDataStore.data.map { it[Keys.AI_WIFI_ONLY] ?: true }
    val aiPreferredGenres: Flow<Set<String>> = context.aetherDataStore.data.map { prefs ->
        prefs[Keys.AI_PREFERRED_GENRES]
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?.toSet()
            ?: emptySet()
    }
    val supportDontShowAgain: Flow<Boolean> = context.aetherDataStore.data.map { it[Keys.SUPPORT_DONT_SHOW_AGAIN] ?: false }
    val supportLastShownVersionCode: Flow<Int> = context.aetherDataStore.data.map { it[Keys.SUPPORT_LAST_SHOWN_VERSION_CODE] ?: -1 }
    val updateAutoCheckEnabled: Flow<Boolean> = context.aetherDataStore.data.map { it[Keys.UPDATE_AUTO_CHECK_ENABLED] ?: true }
    val updateWifiOnly: Flow<Boolean> = context.aetherDataStore.data.map { it[Keys.UPDATE_WIFI_ONLY] ?: true }
    val updateLastCheckedMs: Flow<Long> = context.aetherDataStore.data.map { it[Keys.UPDATE_LAST_CHECKED_MS] ?: 0L }
    val updateRepoSlug: Flow<String> = context.aetherDataStore.data.map {
        it[Keys.UPDATE_REPO_SLUG]?.takeIf { s -> s.isNotBlank() } ?: io.github.aethermusic.app.BuildConfig.GITHUB_RELEASES_REPO
    }

    val snapshot: Flow<PreferencesSnapshot> = context.aetherDataStore.data.map { prefs ->
        val bandsRaw = prefs[Keys.EQ_BAND_LEVELS]
        val parsedBands = bandsRaw
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(0, 0, 0, 0, 0)
        PreferencesSnapshot(
            crossfadeDurationSec = (prefs[Keys.CROSSFADE_DURATION_SEC] ?: 0).coerceIn(0, 10),
            skipNonMusicEnabled = prefs[Keys.SKIP_NON_MUSIC_ENABLED] ?: false,
            audioQuality = prefs[Keys.AUDIO_QUALITY] ?: AudioQuality.HIGH.name,
            eqEnabled = prefs[Keys.EQ_ENABLED] ?: false,
            eqPreset = prefs[Keys.EQ_PRESET] ?: EqPreset.FLAT.name,
            eqBandLevelsMb = parsedBands,
            bassBoostStrength = (prefs[Keys.BASS_BOOST_STRENGTH] ?: 0).coerceIn(0, 1000),
        )
    }

    suspend fun currentSnapshot(): PreferencesSnapshot = snapshot.first()

    suspend fun setCrossfadeDurationSec(seconds: Int) {
        context.aetherDataStore.edit { it[Keys.CROSSFADE_DURATION_SEC] = seconds.coerceIn(0, 10) }
    }

    suspend fun setSkipNonMusicEnabled(enabled: Boolean) {
        context.aetherDataStore.edit { it[Keys.SKIP_NON_MUSIC_ENABLED] = enabled }
    }

    suspend fun setAudioQuality(quality: AudioQuality) {
        context.aetherDataStore.edit { it[Keys.AUDIO_QUALITY] = quality.name }
    }

    suspend fun setDisclaimerAccepted(accepted: Boolean) {
        context.aetherDataStore.edit { it[Keys.DISCLAIMER_ACCEPTED] = accepted }
    }

    suspend fun setDownloadDisclaimerAccepted(accepted: Boolean) {
        context.aetherDataStore.edit { it[Keys.DOWNLOAD_DISCLAIMER_ACCEPTED] = accepted }
    }

    suspend fun getGlobalNotificationMode(): String {
        return context.aetherDataStore.data.first()[Keys.GLOBAL_NOTIFICATION_MODE] ?: "PERSONALIZED"
    }

    suspend fun setGlobalNotificationMode(mode: String) {
        context.aetherDataStore.edit { it[Keys.GLOBAL_NOTIFICATION_MODE] = mode }
    }

    suspend fun getLastNotificationCheckMs(): Long {
        return context.aetherDataStore.data.first()[Keys.LAST_NOTIFICATION_CHECK_MS] ?: 0L
    }

    suspend fun setLastNotificationCheckMs(timeMs: Long) {
        context.aetherDataStore.edit { it[Keys.LAST_NOTIFICATION_CHECK_MS] = timeMs }
    }

    suspend fun setShortsEnabled(enabled: Boolean) { context.aetherDataStore.edit { it[Keys.SHORTS_ENABLED] = enabled } }
    suspend fun setHistoryPaused(paused: Boolean) { context.aetherDataStore.edit { it[Keys.HISTORY_PAUSED] = paused } }
    suspend fun setWifiOnlyDownloads(wifiOnly: Boolean) { context.aetherDataStore.edit { it[Keys.WIFI_ONLY_DOWNLOADS] = wifiOnly } }
    suspend fun setWifiQualityMode(mode: String) { context.aetherDataStore.edit { it[Keys.WIFI_QUALITY_MODE] = mode } }
    suspend fun setMobileQualityMode(mode: String) { context.aetherDataStore.edit { it[Keys.MOBILE_QUALITY_MODE] = mode } }
    suspend fun setPersonalizationEnabled(enabled: Boolean) { context.aetherDataStore.edit { it[Keys.PERSONALIZATION_ENABLED] = enabled } }
    suspend fun setPreferredLanguages(codes: Set<String>) {
        context.aetherDataStore.edit {
            it[Keys.PREFERRED_LANGUAGES] = codes.map { c -> c.trim().lowercase() }.filter { c -> c.isNotBlank() }.sorted().joinToString(",")
        }
    }
    suspend fun setShortsFeedback(
        dismissedIds: Set<String>,
        showLessCreators: Set<String>,
        showLessTopics: Set<String>,
    ) {
        context.aetherDataStore.edit {
            it[Keys.DISMISSED_SHORT_IDS] = dismissedIds.toList().takeLast(200).joinToString(",")
            it[Keys.SHOW_LESS_CREATORS] = showLessCreators.map { c -> c.trim().lowercase() }.filter { c -> c.isNotBlank() }.takeLast(100).joinToString(",")
            it[Keys.SHOW_LESS_TOPICS] = showLessTopics.map { t -> t.trim().lowercase() }.filter { t -> t.isNotBlank() }.takeLast(150).joinToString(",")
        }
    }
    suspend fun clearShortsFeedback() {
        context.aetherDataStore.edit {
            it.remove(Keys.DISMISSED_SHORT_IDS)
            it.remove(Keys.SHOW_LESS_CREATORS)
            it.remove(Keys.SHOW_LESS_TOPICS)
        }
    }
    suspend fun setAiAutoplayEnabled(enabled: Boolean) { context.aetherDataStore.edit { it[Keys.AI_AUTOPLAY_ENABLED] = enabled } }
    suspend fun setAiUseOfflineModel(enabled: Boolean) { context.aetherDataStore.edit { it[Keys.AI_USE_OFFLINE_MODEL] = enabled } }
    suspend fun setAiWifiOnly(enabled: Boolean) { context.aetherDataStore.edit { it[Keys.AI_WIFI_ONLY] = enabled } }
    suspend fun setAiPreferredGenres(genres: Set<String>) {
        context.aetherDataStore.edit {
            it[Keys.AI_PREFERRED_GENRES] = genres.map { g -> g.trim() }.filter { g -> g.isNotBlank() }.sorted().joinToString(",")
        }
    }
    suspend fun setSupportDontShowAgain(dontShow: Boolean) { context.aetherDataStore.edit { it[Keys.SUPPORT_DONT_SHOW_AGAIN] = dontShow } }
    suspend fun setSupportLastShownVersionCode(versionCode: Int) { context.aetherDataStore.edit { it[Keys.SUPPORT_LAST_SHOWN_VERSION_CODE] = versionCode } }
    suspend fun setUpdateAutoCheckEnabled(enabled: Boolean) { context.aetherDataStore.edit { it[Keys.UPDATE_AUTO_CHECK_ENABLED] = enabled } }
    suspend fun setUpdateWifiOnly(wifiOnly: Boolean) { context.aetherDataStore.edit { it[Keys.UPDATE_WIFI_ONLY] = wifiOnly } }
    suspend fun setUpdateLastCheckedMs(timeMs: Long) { context.aetherDataStore.edit { it[Keys.UPDATE_LAST_CHECKED_MS] = timeMs } }
    suspend fun setUpdateRepoSlug(slug: String) { context.aetherDataStore.edit { it[Keys.UPDATE_REPO_SLUG] = slug.trim() } }
    suspend fun setSpatialProfileForDevice(deviceKey: String, profileName: String) {
        context.aetherDataStore.edit { prefs ->
            when (deviceKey) {
                "WIRED" -> prefs[Keys.SPATIAL_PROFILE_WIRED] = profileName
                "BLUETOOTH" -> prefs[Keys.SPATIAL_PROFILE_BT] = profileName
                else -> prefs[Keys.SPATIAL_PROFILE_SPEAKER] = profileName
            }
        }
    }
    suspend fun setHrtfProfile(profile: String) { context.aetherDataStore.edit { it[Keys.HRTF_PROFILE] = profile } }
    suspend fun setVirtual71Enabled(enabled: Boolean) { context.aetherDataStore.edit { it[Keys.VIRTUAL_71_ENABLED] = enabled } }
    suspend fun setLoudnessNormEnabled(enabled: Boolean) { context.aetherDataStore.edit { it[Keys.LOUDNESS_NORM_ENABLED] = enabled } }
    suspend fun setOriginalBypass(bypass: Boolean) { context.aetherDataStore.edit { it[Keys.ORIGINAL_BYPASS] = bypass } }
    suspend fun setTenBandEq(enabled: Boolean, preset: String, gains: List<Float>) {
        context.aetherDataStore.edit {
            it[Keys.TEN_BAND_EQ_ENABLED] = enabled
            it[Keys.TEN_BAND_EQ_PRESET] = preset
            it[Keys.TEN_BAND_EQ_GAINS] = gains.joinToString(",")
        }
    }
    suspend fun setLifelike(enabled: Boolean, intensity: Float) {
        context.aetherDataStore.edit {
            it[Keys.LIFELIKE_ENABLED] = enabled
            it[Keys.LIFELIKE_INTENSITY] = intensity.coerceIn(0f, 1f)
        }
    }
    suspend fun setPcmBitDepth(mode: String) { context.aetherDataStore.edit { it[Keys.PCM_BIT_DEPTH] = mode } }

    suspend fun setAudioEffects(
        enabled: Boolean,
        preset: EqPreset,
        bandLevelsMb: List<Int>,
        bassBoostStrength: Int,
    ) {
        context.aetherDataStore.edit { prefs ->
            prefs[Keys.EQ_ENABLED] = enabled
            prefs[Keys.EQ_PRESET] = preset.name
            prefs[Keys.EQ_BAND_LEVELS] = bandLevelsMb.joinToString(",")
            prefs[Keys.BASS_BOOST_STRENGTH] = bassBoostStrength.coerceIn(0, 1000)
        }
    }

    suspend fun restoreSnapshot(snapshot: PreferencesSnapshot) {
        context.aetherDataStore.edit { prefs ->
            prefs[Keys.CROSSFADE_DURATION_SEC] = snapshot.crossfadeDurationSec.coerceIn(0, 10)
            prefs[Keys.SKIP_NON_MUSIC_ENABLED] = snapshot.skipNonMusicEnabled
            val quality = AudioQuality.entries.firstOrNull { it.name == snapshot.audioQuality }
                ?: AudioQuality.HIGH
            prefs[Keys.AUDIO_QUALITY] = quality.name
            prefs[Keys.EQ_ENABLED] = snapshot.eqEnabled
            val preset = EqPreset.entries.firstOrNull { it.name == snapshot.eqPreset }
                ?: EqPreset.FLAT
            prefs[Keys.EQ_PRESET] = preset.name
            prefs[Keys.EQ_BAND_LEVELS] = snapshot.eqBandLevelsMb.joinToString(",")
            prefs[Keys.BASS_BOOST_STRENGTH] = snapshot.bassBoostStrength.coerceIn(0, 1000)
        }
    }
}
