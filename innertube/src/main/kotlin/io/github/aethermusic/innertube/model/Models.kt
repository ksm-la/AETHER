package io.github.aethermusic.innertube.model

import kotlinx.serialization.Serializable

@Serializable
enum class AppContentMode(val label: String) {
    MUSIC("Music"),
    VIDEO("Video"),
}

@Serializable
enum class SearchFilter(val param: String, val label: String) {
    SONGS("EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D", "Songs"),
    ALBUMS("EgWKAQIYAWoKEAkQBRAKEAMQBA%3D%3D", "Albums"),
    ARTISTS("EgWKAQIgAWoKEAkQBRAKEAMQBA%3D%3D", "Artists"),
    PLAYLISTS("EgeKAQQoAEABagoQAxAEEAoQCRAF", "Playlists"),
}

@Serializable
enum class AudioQuality {
    LOW,
    MEDIUM,
    HIGH,
}

@Serializable
enum class VideoQuality(val maxHeight: Int?, val label: String) {
    AUTO(1080, "Auto"),
    P1080(1080, "1080p"),
    P720(720, "720p"),
    P480(480, "480p"),
    P360(360, "360p"),
}

@Serializable
enum class MediaItemType {
    SONG,
    VIDEO,
    ALBUM,
    ARTIST,
    CHANNEL,
    PLAYLIST,
}

@Serializable
data class MediaTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationText: String? = null,
    val durationMs: Long? = null,
    val artworkUrl: String? = null,
    val type: MediaItemType = MediaItemType.SONG,
    val browseId: String? = null,
    val playlistId: String? = null,
    val channelId: String? = null,
    val viewCountText: String? = null,
    val publishedTimeText: String? = null,
    val channelAvatarUrl: String? = null,
    val artistId: String? = null,
    val isShort: Boolean = false,
) {
    val isPlayable: Boolean
        get() = (type == MediaItemType.SONG || type == MediaItemType.VIDEO) && id.isNotBlank()

    val isVideo: Boolean
        get() = type == MediaItemType.VIDEO
}

@Serializable
data class HomeShelf(
    val id: String,
    val title: String,
    val items: List<MediaTrack>,
)

@Serializable
data class SearchResult(
    val query: String,
    val filter: SearchFilter,
    val items: List<MediaTrack>,
    val continuation: String? = null,
)

@Serializable
data class AudioTrackOption(
    val id: String,
    val languageCode: String,
    val displayName: String,
    val isDefault: Boolean = false,
    val isAutoDubbed: Boolean = false,
) {
    val shortBadge: String
        get() = languageCode.substringBefore('-').uppercase().ifBlank { "AUD" }
}

@Serializable
data class AudioFormat(
    val itag: Int,
    val url: String,
    val mimeType: String,
    val bitrate: Int,
    val contentLength: Long? = null,
    val loudnessDb: Double? = null,
    val sampleRate: Int? = null,
    val codecs: String? = null,
    val audioTrackId: String? = null,
    val audioTrackDisplayName: String? = null,
    val languageCode: String? = null,
    val isDefaultTrack: Boolean = false,
    val isAutoDubbed: Boolean = false,
)

@Serializable
data class VideoFormat(
    val itag: Int,
    val url: String,
    val mimeType: String,
    val width: Int = 0,
    val height: Int = 0,
    val fps: Int = 30,
    val bitrate: Int = 0,
    val contentLength: Long? = null,
    val codecs: String? = null,
    val qualityLabel: String? = null,
    val isMuxed: Boolean = false,
) {
    val isAvcMp4: Boolean
        get() = mimeType.equals("video/mp4", ignoreCase = true) &&
            (codecs == null || codecs.startsWith("avc1", ignoreCase = true))

    val resolutionLabel: String
        get() = qualityLabel ?: if (height > 0) "${height}p" else "Video"
}

@Serializable
data class StreamResult(
    val trackId: String,
    val title: String,
    val artist: String,
    val artworkUrl: String? = null,
    val durationMs: Long? = null,
    val selectedFormat: AudioFormat,
    val availableFormats: List<AudioFormat> = emptyList(),
    val availableAudioTracks: List<AudioTrackOption> = emptyList(),
    val videoFormats: List<VideoFormat> = emptyList(),
    val muxedFormats: List<VideoFormat> = emptyList(),
    val hlsManifestUrl: String? = null,
    val expiresInSeconds: Long = 14_400L,
    val requestHeaders: Map<String, String> = emptyMap(),
    val isHls: Boolean = false,
    val clientName: String = "",
)

@Serializable
data class InnerTubeAuth(
    val cookie: String,
    val visitorData: String? = null,
    val authUser: String = "0",
    val dataSyncId: String? = null,
    val accountName: String? = null,
    val accountEmail: String? = null,
    val accountAvatarUrl: String? = null,
)

@Serializable
data class ChannelTab(
    val title: String,
    val params: String? = null,
    val browseId: String? = null,
    val selected: Boolean = false,
)

@Serializable
data class ChannelVideosPage(
    val videos: List<MediaTrack> = emptyList(),
    val playlists: List<MediaTrack> = emptyList(),
    val continuation: String? = null,
)

@Serializable
data class ChannelPage(
    val channelId: String,
    val name: String,
    val handle: String? = null,
    val subscriberCountText: String? = null,
    val videoCountText: String? = null,
    val description: String? = null,
    val avatarUrl: String? = null,
    val bannerUrl: String? = null,
    val videos: List<MediaTrack> = emptyList(),
    val playlists: List<MediaTrack> = emptyList(),
    val tabs: List<ChannelTab> = emptyList(),
    val continuation: String? = null,
    val isSubscribed: Boolean = false,
)

@Serializable
data class ArtistSongsPage(
    val tracks: List<MediaTrack> = emptyList(),
    val continuation: String? = null,
)

@Serializable
data class ArtistPage(
    val artistId: String,
    val name: String,
    val subscriberCountText: String? = null,
    val description: String? = null,
    val avatarUrl: String? = null,
    val bannerUrl: String? = null,
    val topSongs: List<MediaTrack> = emptyList(),
    val allSongsBrowseId: String? = null,
    val allSongsParams: String? = null,
    val albums: List<MediaTrack> = emptyList(),
    val singles: List<MediaTrack> = emptyList(),
    val videos: List<MediaTrack> = emptyList(),
    val relatedArtists: List<MediaTrack> = emptyList(),
    val isSubscribed: Boolean = false,
)

@Serializable
data class CommentItem(
    val id: String,
    val author: String,
    val authorAvatarUrl: String? = null,
    val text: String,
    val publishedTimeText: String? = null,
    val likeCountText: String? = null,
    val replyCountText: String? = null,
)

@Serializable
data class CommentsPage(
    val comments: List<CommentItem> = emptyList(),
    val continuation: String? = null,
)

@Serializable
data class VideoWatchResult(
    val videoId: String,
    val title: String? = null,
    val channelName: String? = null,
    val channelId: String? = null,
    val channelAvatarUrl: String? = null,
    val subscriberCountText: String? = null,
    val viewCountText: String? = null,
    val relatedVideos: List<MediaTrack> = emptyList(),
    val commentsContinuation: String? = null,
)

@Serializable
data class NextQueueResult(
    val tracks: List<MediaTrack>,
    val lyricsBrowseId: String? = null,
    val continuation: String? = null,
)

@Serializable
data class RawLyricLine(
    val text: String,
    val startTimeMs: Long? = null,
    val endTimeMs: Long? = null,
)

@Serializable
data class RemoteLyricsPayload(
    val browseId: String,
    val source: String? = null,
    val plainText: String? = null,
    val timedLines: List<RawLyricLine> = emptyList(),
)
