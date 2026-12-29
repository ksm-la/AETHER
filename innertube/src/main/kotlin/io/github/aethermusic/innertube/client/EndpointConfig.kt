package io.github.aethermusic.innertube.client

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Public protocol entry URLs isolated inside :innertube so UI modules stay branding-free.
 */
object AuthEndpoints {
    const val SIGN_IN_URL = "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fwww.youtube.com%2F"
    const val MUSIC_ORIGIN = "https://music.youtube.com"
    const val VIDEO_ORIGIN = "https://www.youtube.com"
}

/**
 * Isolated internal protocol configuration for remote catalog requests.
 * Contributors updating client versions, headers, or endpoints only need to edit this file.
 */
internal object EndpointConfig {
    const val CATALOG_HOST = "https://music.youtube.com"
    const val PLAYER_HOST = "https://www.youtube.com"
    const val API_PATH = "/youtubei/v1"
    const val HOME_BROWSE_ID = "FEmusic_home"
    const val VIDEO_HOME_BROWSE_ID = "FEwhat_to_watch"
    const val SUBSCRIPTIONS_BROWSE_ID = "FEsubscriptions"
    const val CHANNELS_BROWSE_ID = "FEchannels"

    const val HEADER_CLIENT_NAME = "X-YouTube-Client-Name"
    const val HEADER_CLIENT_VERSION = "X-YouTube-Client-Version"
    const val HEADER_API_FORMAT_VERSION = "X-Goog-Api-Format-Version"
    const val HEADER_VISITOR_ID = "X-Goog-Visitor-Id"
    const val HEADER_AUTH_USER = "X-Goog-AuthUser"
    const val HEADER_PAGE_ID = "X-Goog-PageId"
    const val HEADER_X_ORIGIN = "X-Origin"

    data class ClientProfile(
        val clientName: String,
        val clientVersion: String,
        val userAgent: String,
        val clientHeaderId: String,
        val host: String = CATALOG_HOST,
        val deviceMake: String? = null,
        val deviceModel: String? = null,
        val osName: String? = null,
        val osVersion: String? = null,
        val androidSdkVersion: Int? = null,
        val sendOriginHeaders: Boolean = true,
    )

    val WEB = ClientProfile(
        clientName = "WEB",
        clientVersion = "2.20261201.00.00",
        userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
        clientHeaderId = "1",
        host = PLAYER_HOST,
        sendOriginHeaders = true,
    )

    val WEB_REMIX = ClientProfile(
        clientName = "WEB_REMIX",
        clientVersion = "1.20261201.01.00",
        userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
        clientHeaderId = "67",
        host = CATALOG_HOST,
        sendOriginHeaders = true,
    )

    val ANDROID_MUSIC = ClientProfile(
        clientName = "ANDROID_MUSIC",
        clientVersion = "7.27.52",
        userAgent = "com.google.android.apps.youtube.music/7.27.52 (Linux; U; Android 14; gzip)",
        clientHeaderId = "21",
        host = CATALOG_HOST,
        osName = "Android",
        osVersion = "14",
        androidSdkVersion = 34,
        sendOriginHeaders = false,
    )

    // Current no-JS player profiles returning direct playable adaptive audio URLs.
    val ANDROID_VR = ClientProfile(
        clientName = "ANDROID_VR",
        clientVersion = "1.65.10",
        userAgent = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
        clientHeaderId = "28",
        host = PLAYER_HOST,
        deviceMake = "Oculus",
        deviceModel = "Quest 3",
        osName = "Android",
        osVersion = "12L",
        androidSdkVersion = 32,
        sendOriginHeaders = false,
    )

    val VISIONOS = ClientProfile(
        clientName = "VISIONOS",
        clientVersion = "1.02",
        userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15",
        clientHeaderId = "101",
        host = PLAYER_HOST,
        deviceMake = "Apple",
        deviceModel = "RealityDevice17,1",
        osName = "visionOS",
        osVersion = "26.5.23O471",
        sendOriginHeaders = false,
    )

    val IOS_PRODUCER = ClientProfile(
        clientName = "IOS_PRODUCER",
        clientVersion = "0.147.945",
        userAgent = "com.google.ios.youtubeproducer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
        clientHeaderId = "92",
        host = PLAYER_HOST,
        deviceMake = "Apple",
        deviceModel = "iPhone16,2",
        osName = "iPhone",
        osVersion = "18.3.2.22D82",
        sendOriginHeaders = false,
    )

    val IOS = ClientProfile(
        clientName = "IOS",
        clientVersion = "21.26.4",
        userAgent = "com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
        clientHeaderId = "5",
        host = PLAYER_HOST,
        deviceMake = "Apple",
        deviceModel = "iPhone16,2",
        osName = "iPhone",
        osVersion = "18.3.2.22D82",
        sendOriginHeaders = false,
    )

    val ANDROID = ClientProfile(
        clientName = "ANDROID",
        clientVersion = "21.26.364",
        userAgent = "com.google.android.youtube/21.26.364 (Linux; U; Android 11) gzip",
        clientHeaderId = "3",
        host = PLAYER_HOST,
        osName = "Android",
        osVersion = "11",
        androidSdkVersion = 30,
        sendOriginHeaders = false,
    )

    // Prioritize profiles that do not require GVS PO tokens for direct HTTPS audio streams.
    val STREAM_FALLBACK_PROFILES = listOf(VISIONOS, IOS_PRODUCER, ANDROID_VR, ANDROID, IOS)

    fun buildContext(
        profile: ClientProfile,
        language: String = "en",
        region: String = "US",
        visitorData: String? = null,
    ): JsonObject = buildJsonObject {
        putJsonObject("client") {
            put("clientName", profile.clientName)
            put("clientVersion", profile.clientVersion)
            put("hl", language)
            put("gl", region)
            profile.deviceMake?.let { put("deviceMake", it) }
            profile.deviceModel?.let { put("deviceModel", it) }
            profile.osName?.let { put("osName", it) }
            profile.osVersion?.let { put("osVersion", it) }
            profile.androidSdkVersion?.let { put("androidSdkVersion", it) }
            visitorData?.takeIf { it.isNotBlank() }?.let { put("visitorData", it) }
        }
        putJsonObject("user") {
            put("lockedSafetyMode", false)
        }
    }

    fun streamHeadersFor(profile: ClientProfile): Map<String, String> = buildMap {
        put("User-Agent", profile.userAgent)
        if (profile.sendOriginHeaders) {
            put("Origin", profile.host)
            put("Referer", "${profile.host}/")
        }
    }
}
