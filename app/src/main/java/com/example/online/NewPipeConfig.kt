package com.example.online

import org.schabi.newpipe.extractor.ServiceList

object NewPipeConfig {
    // Flip to false to disable all online requests without deleting this module
    const val ONLINE_ENABLED: Boolean = true
    val DEFAULT_SERVICE: OnlineService = OnlineService.SOUNDCLOUD
    const val DEFAULT_USER_AGENT: String =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
    const val DEFAULT_ACCEPT_LANGUAGE: String = "en-US,en;q=0.9"
}

enum class OnlineService(val label: String, val serviceId: Int) {
    SOUNDCLOUD("SoundCloud", ServiceList.SoundCloud.serviceId),
    YOUTUBE_MUSIC("YT Music", ServiceList.YouTube.serviceId)
}

enum class SoundCloudChartKind(val label: String, val apiKind: String) {
    NEW_AND_HOT("New & hot", "trending"),
    TOP_50("Top 50", "top")
}

enum class SoundCloudGenre(val label: String, val apiGenre: String, val fallbackQuery: String) {
    ALL_MUSIC("All Music", "soundcloud:genres:all-music", "trending hits"),
    HIP_HOP_RAP("Hip-Hop & Rap", "soundcloud:genres:hiphoprap", "hip hop rap"),
    ELECTRONIC("Electronic", "soundcloud:genres:electronic", "electronic house"),
    POP("Pop", "soundcloud:genres:pop", "pop music"),
    LOFI("Lo-Fi", "soundcloud:genres:ambient", "lofi chill beats"),
    INDIE("Indie", "soundcloud:genres:indie", "indie alternative")
}
