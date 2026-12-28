package com.example.online

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YouTubeVideoIdResolutionTest {

    @Test
    fun extractYouTubeVideoId_handlesCommonFormatsAndQueryEdgeCases() {
        assertEquals(
            "dQw4w9WgXcQ",
            SnapWcMp4Extractor.extractYouTubeVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        )
        assertEquals(
            "dQw4w9WgXcQ",
            SnapWcMp4Extractor.extractYouTubeVideoId("https://www.youtube.com/watch?prev=abc123def45&v=dQw4w9WgXcQ&list=RD1")
        )
        assertEquals(
            "dQw4w9WgXcQ",
            SnapWcMp4Extractor.extractYouTubeVideoId("https://music.youtube.com/watch?v=dQw4w9WgXcQ&si=xyz")
        )
        assertEquals(
            "dQw4w9WgXcQ",
            SnapWcMp4Extractor.extractYouTubeVideoId("https://m.youtube.com/watch?v=dQw4w9WgXcQ")
        )
        assertEquals(
            "dQw4w9WgXcQ",
            SnapWcMp4Extractor.extractYouTubeVideoId("https://youtu.be/dQw4w9WgXcQ?t=12")
        )
        assertEquals(
            "dQw4w9WgXcQ",
            SnapWcMp4Extractor.extractYouTubeVideoId("https://www.youtube.com/shorts/dQw4w9WgXcQ")
        )
        assertEquals(
            "dQw4w9WgXcQ",
            SnapWcMp4Extractor.extractYouTubeVideoId("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ")
        )
        assertNull(
            SnapWcMp4Extractor.extractYouTubeVideoId("https://soundcloud.com/artist/some-track")
        )
    }

    @Test
    fun resolveYouTubeVideoIdFromTrack_prefersResolvedIdOverPageUrl() {
        val soundCloudWithResolvedId = OnlineTrack(
            title = "Midnight",
            artist = "Artist",
            pageUrl = "https://soundcloud.com/artist/midnight",
            durationSeconds = 180L,
            thumbnailUrl = "",
            service = OnlineService.SOUNDCLOUD,
            resolvedVideoId = "dQw4w9WgXcQ"
        )
        assertEquals(
            "dQw4w9WgXcQ",
            NewPipeService.resolveYouTubeVideoIdFromTrack(soundCloudWithResolvedId)
        )

        val youtubeWithBadResolvedId = OnlineTrack(
            title = "Midnight",
            artist = "Artist",
            pageUrl = "https://music.youtube.com/watch?v=abcDEF12345",
            durationSeconds = 180L,
            thumbnailUrl = "",
            service = OnlineService.YOUTUBE_MUSIC,
            resolvedVideoId = "short"
        )
        assertEquals(
            "abcDEF12345",
            NewPipeService.resolveYouTubeVideoIdFromTrack(youtubeWithBadResolvedId)
        )

        val soundCloudWithoutId = OnlineTrack(
            title = "Midnight",
            artist = "Artist",
            pageUrl = "https://soundcloud.com/artist/midnight",
            durationSeconds = 180L,
            thumbnailUrl = "",
            service = OnlineService.SOUNDCLOUD
        )
        assertEquals(
            "",
            NewPipeService.resolveYouTubeVideoIdFromTrack(soundCloudWithoutId)
        )
    }
}
