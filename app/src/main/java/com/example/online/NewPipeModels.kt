package com.example.online

import org.schabi.newpipe.extractor.Page

data class OnlineTrack(
    val title: String,
    val artist: String,
    val pageUrl: String,
    val durationSeconds: Long,
    val thumbnailUrl: String,
    val service: OnlineService,
    val viewCount: Long = -1L,
    val genre: String = "",
    val uploaderUrl: String = "",
    val resolvedVideoId: String = ""
)

data class OnlinePlaylist(
    val title: String,
    val creator: String,
    val pageUrl: String,
    val trackCount: Long,
    val thumbnailUrl: String,
    val service: OnlineService = OnlineService.SOUNDCLOUD
)

data class PagedOnlineTracks(
    val tracks: List<OnlineTrack>,
    val nextPage: Page? = null
)

data class YtMusicRadioChip(
    val label: String,
    val playlistId: String = "",
    val videoId: String = "",
    val params: String = ""
)

data class YtMusicRadioResult(
    val tracks: List<OnlineTrack>,
    val chips: List<YtMusicRadioChip> = emptyList(),
    val seedVideoId: String = ""
)

data class ResolvedAudioStream(
    val title: String,
    val artist: String,
    val durationSeconds: Long,
    val thumbnailUrl: String,
    val streamUrl: String,
    val bitrateKbps: Int,
    val formatName: String,
    val mimeType: String,
    val providerLabel: String = "YT Music",
    val isFallback: Boolean = false,
    val sourcePageUrl: String = "",
    val viewCount: Long = -1L,
    val genre: String = "",
    val hasVideo: Boolean = false,
    val refererUrl: String = "",
    val isYouTubeIframe: Boolean = false,
    val youtubeVideoId: String = "",
    val separateAudioUrl: String = "",
    val separateAudioMime: String = "",
    val audioCodec: String = "",
    val audioSampleRateHz: Int = 0,
    val audioChannels: Int = 0,
    val audioIsLossless: Boolean = false,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val videoCodec: String = "",
    val videoFps: Int = 0,
    val deliveryModeLabel: String = "",
    val videoQualitySelected: com.example.playback.VideoQualityPreference = com.example.playback.VideoQualityPreference.DEFAULT,
    val audioQualitySelected: com.example.playback.AudioQualityPreference = com.example.playback.AudioQualityPreference.DEFAULT
)

sealed class OnlineResult<out T> {
    data class Success<T>(val data: T) : OnlineResult<T>()
    data class Disabled(val message: String = "Online features are disabled.") : OnlineResult<Nothing>()
    data class Unavailable(val message: String) : OnlineResult<Nothing>()
    data class RateLimited(val message: String) : OnlineResult<Nothing>()
    data class Error(val message: String, val cause: Throwable? = null) : OnlineResult<Nothing>()
}

fun formatPlayCount(count: Long): String {
    if (count < 0L) return ""
    return when {
        count >= 1_000_000_000L -> String.format("%.1fB plays", count / 1_000_000_000.0).replace(".0B", "B")
        count >= 1_000_000L -> String.format("%.1fM plays", count / 1_000_000.0).replace(".0M", "M")
        count >= 1_000L -> String.format("%.1fK plays", count / 1_000.0).replace(".0K", "K")
        count > 0L -> "$count plays"
        else -> ""
    }
}
