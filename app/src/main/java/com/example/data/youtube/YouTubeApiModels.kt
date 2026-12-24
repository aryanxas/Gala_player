package com.example.data.youtube

enum class LibrarySearchFilter(val label: String) {
    ALL("All"),
    MY_SONGS("My Songs"),
    YOUTUBE("YouTube")
}

enum class YouTubeRepeatMode {
    OFF,
    ALL,
    ONE
}

data class YouTubeTrack(
    val videoId: String,
    val title: String,
    val channelTitle: String,
    val thumbnailUrl: String,
    val publishedAt: String = "",
    val durationMs: Long = 0L,
    val durationFormatted: String = "",
    val viewCount: Long = 0L,
    val isOfficialAudio: Boolean = false,
    val isMusicVideo: Boolean = false,
    val isRemix: Boolean = false,
    val isCover: Boolean = false,
    val embeddable: Boolean = true
) {
    val badges: List<String>
        get() = buildList {
            if (isOfficialAudio) add("Official Audio")
            else if (isMusicVideo) add("Music Video")
            if (isRemix) add("Remix")
            if (isCover) add("Cover")
            if (!embeddable) add("No Embed")
        }

    val watchUrl: String
        get() = "https://www.youtube.com/watch?v=$videoId"
}

data class YouTubePlaylistItem(
    val playlistId: String,
    val title: String,
    val channelTitle: String,
    val thumbnailUrl: String
) {
    val playlistUrl: String
        get() = "https://www.youtube.com/playlist?list=$playlistId"
}

data class YouTubeSearchPage(
    val items: List<YouTubeTrack>,
    val nextPageToken: String?,
    val totalResults: Int
)

data class YouTubeRelatedContent(
    val sameArtist: List<YouTubeTrack> = emptyList(),
    val similarSongs: List<YouTubeTrack> = emptyList(),
    val officialAudio: List<YouTubeTrack> = emptyList(),
    val remixesAndCovers: List<YouTubeTrack> = emptyList(),
    val playlists: List<YouTubePlaylistItem> = emptyList()
) {
    val isEmpty: Boolean
        get() = sameArtist.isEmpty() && similarSongs.isEmpty() &&
            officialAudio.isEmpty() && remixesAndCovers.isEmpty() && playlists.isEmpty()
}

sealed interface YouTubeApiResult<out T> {
    data class Success<T>(val data: T) : YouTubeApiResult<T>
    data class Error(
        val message: String,
        val isQuotaExceeded: Boolean = false,
        val isLoginRequired: Boolean = false
    ) : YouTubeApiResult<Nothing>
}
