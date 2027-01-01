package com.example

import com.example.browser.BrowserShieldsEngine
import com.example.model.VisualizerStyle
import com.example.online.AsQueueState
import com.example.online.HomeFeedMode
import com.example.online.OnlineArtworkUtils
import com.example.online.OnlineService
import com.example.online.OnlineTrack
import com.example.online.OnlineUiState
import com.example.online.YouTubeOfficialVideoMatcher
import com.example.playback.EarbudControlsConfig
import com.example.playback.EarbudTapAction
import com.example.playback.EarbudTapTracker
import androidx.compose.ui.text.font.FontWeight
import com.example.data.local.TrackEntity
import com.example.online.SavedSongIdPolicy
import com.example.share.DownloadTelemetryPolicy
import com.example.share.GalaNotificationRoutes
import com.example.share.ShareMediaHtmlExtractor
import com.example.share.ShareMediaLinkParser
import com.example.share.SharePlatform
import com.example.ui.screens.PlaylistSongItem
import com.example.ui.screens.buildLikedSongsList
import com.example.ui.screens.buildPlayedSongsList
import com.example.ui.theme.LauncherIconStyle
import com.example.ui.theme.TextWeightLevel
import com.example.ui.theme.shiftFontWeight
import com.example.video.ExternalSubtitleParser
import com.example.video.SubtitleBgMode
import com.example.video.SubtitleColorPreset
import com.example.video.SubtitlePosition
import com.example.video.SubtitlePositionMode
import com.example.video.SubtitlePositionPolicy
import com.example.video.SubtitleSize
import com.example.video.VaultAutoLockMode
import com.example.video.VaultCooldownPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GalaImprovementsTest {

    @Test
    fun upgradeArtworkUrl_upgradesGoogleAndYouTubeAndSoundCloudThumbnails() {
        assertEquals(
            "https://lh3.googleusercontent.com/abc=w600-h600-l90-rj",
            OnlineArtworkUtils.upgradeArtworkUrl("https://lh3.googleusercontent.com/abc=w120-h120-l90-rj", 600)
        )
        assertEquals(
            "https://yt3.ggpht.com/xyz=w800-h800-l90-rj",
            OnlineArtworkUtils.upgradeArtworkUrl("https://yt3.ggpht.com/xyz=s60-c-k-c0x00ffffff-no-rj", 800)
        )
        assertEquals(
            "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
            OnlineArtworkUtils.upgradeArtworkUrl("https://i.ytimg.com/vi/dQw4w9WgXcQ/mqdefault.jpg", 600)
        )
        assertEquals(
            "https://i.ytimg.com/vi/dQw4w9WgXcQ/sddefault.jpg",
            OnlineArtworkUtils.upgradeArtworkUrl("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", 800)
        )
        assertEquals(
            "https://i1.sndcdn.com/artworks-1234-t500x500.jpg",
            OnlineArtworkUtils.upgradeArtworkUrl("https://i1.sndcdn.com/artworks-1234-large.jpg", 600)
        )
        assertEquals("", OnlineArtworkUtils.upgradeArtworkUrl("   "))
    }

    @Test
    fun earbudDefaultsAndMultiTapTracker_mapSingleDoubleTripleTapsCorrectly() {
        val config = EarbudControlsConfig()
        assertEquals(EarbudTapAction.PLAY_PAUSE, config.actionForTapCount(1))
        assertEquals(EarbudTapAction.PAUSE_STOP, config.actionForTapCount(2))
        assertEquals(EarbudTapAction.NEXT, config.actionForTapCount(3))

        val tracker = EarbudTapTracker(windowMs = 550L)
        assertEquals(1, tracker.recordTap(1000L))
        assertEquals(2, tracker.recordTap(1250L))
        assertEquals(3, tracker.recordTap(1500L))
        assertEquals(3, tracker.consumeCount())

        // After window expires, count resets to 1
        assertEquals(1, tracker.recordTap(3000L))
        assertEquals(1, tracker.recordTap(3700L))
        assertEquals(1, tracker.consumeCount())
    }

    @Test
    fun homeFeedMode_defaultsToAllWithEmptySeed() {
        val state = OnlineUiState()
        assertEquals(HomeFeedMode.ALL, state.homeFeedMode)
        assertEquals("", state.homeSeedTitle)
        assertEquals("", state.homeSeedQuery)
        assertTrue(state.familiarHomeTracks.isEmpty())
    }

    @Test
    fun asQueueState_radioFallbackDefaultsFalseAndCanBeEnabled() {
        val defaultState = AsQueueState()
        assertFalse(defaultState.isRadioFallback)
        val fallbackState = defaultState.copy(isRadioFallback = true)
        assertTrue(fallbackState.isRadioFallback)
    }

    @Test
    fun browserShields_blocksKnownAdAndTrackerDomainsAndSubdomains() {
        assertTrue(BrowserShieldsEngine.isBlockedDomain("doubleclick.net"))
        assertTrue(BrowserShieldsEngine.isBlockedDomain("stats.g.doubleclick.net"))
        assertTrue(BrowserShieldsEngine.isBlockedDomain("pagead2.googlesyndication.com"))
        assertTrue(BrowserShieldsEngine.isBlockedDomain("www.google-analytics.com"))
        assertTrue(BrowserShieldsEngine.isPopupOrRedirectDomain("cdn.popads.net"))
        assertFalse(BrowserShieldsEngine.isBlockedDomain("example.com"))
        assertFalse(BrowserShieldsEngine.isBlockedDomain("en.wikipedia.org"))
        assertFalse(BrowserShieldsEngine.isBlockedDomain("github.com"))
    }

    @Test
    fun browserShields_requestAndPerSiteFilteringWorkCorrectly() {
        assertTrue(
            BrowserShieldsEngine.shouldBlockRequest(
                requestUrl = "https://securepubads.g.doubleclick.net/tag/js/gpt.js",
                requestHost = "securepubads.g.doubleclick.net",
                pageHost = "news.example.com",
                isMainFrame = false
            )
        )
        assertTrue(
            BrowserShieldsEngine.shouldBlockRequest(
                requestUrl = "https://tracker.other.net/collect?v=2&tid=123",
                requestHost = "tracker.other.net",
                pageHost = "news.example.com",
                isMainFrame = false
            )
        )
        // Never block main-frame navigation in shouldInterceptRequest
        assertFalse(
            BrowserShieldsEngine.shouldBlockRequest(
                requestUrl = "https://doubleclick.net/",
                requestHost = "doubleclick.net",
                pageHost = "doubleclick.net",
                isMainFrame = true
            )
        )
        // Normal first-party site assets remain allowed
        assertFalse(
            BrowserShieldsEngine.shouldBlockRequest(
                requestUrl = "https://en.wikipedia.org/static/images/logo.png",
                requestHost = "en.wikipedia.org",
                pageHost = "en.wikipedia.org",
                isMainFrame = false
            )
        )
        // Per-site and global toggle checks
        assertTrue(
            BrowserShieldsEngine.isShieldsActiveForPage(
                pageUrl = "https://www.example.com/article",
                globalEnabled = true,
                disabledHosts = setOf("other.org")
            )
        )
        assertFalse(
            BrowserShieldsEngine.isShieldsActiveForPage(
                pageUrl = "https://www.example.com/article",
                globalEnabled = true,
                disabledHosts = setOf("example.com")
            )
        )
        assertFalse(
            BrowserShieldsEngine.isShieldsActiveForPage(
                pageUrl = "https://www.example.com/article",
                globalEnabled = false,
                disabledHosts = emptySet()
            )
        )
        assertTrue(BrowserShieldsEngine.isSameSite("m.example.co.uk", "cdn.example.co.uk"))
        assertFalse(BrowserShieldsEngine.isSameSite("example.com", "tracker.net"))
    }

    @Test
    fun visualizerStyle_replacesNeonMatrixWithFullSimple() {
        assertEquals("Full Simple", VisualizerStyle.FULL_SIMPLE.displayName)
        assertTrue(VisualizerStyle.entries.none { it.name == "NEON_MATRIX" })
        assertTrue(VisualizerStyle.entries.any { it == VisualizerStyle.FULL_SIMPLE })
        assertEquals("Ribbon Wave", VisualizerStyle.RIBBON.displayName)
        assertTrue(VisualizerStyle.entries.none { it.name == "WAVE" || it.name == "HORIZON" })
    }

    @Test
    fun launcherIconStyles_onlyKeepDefaultAndSilverG() {
        assertEquals(
            listOf(LauncherIconStyle.GLASS_G, LauncherIconStyle.SILVER_G),
            LauncherIconStyle.entries
        )
        assertEquals(LauncherIconStyle.GLASS_G, LauncherIconStyle.fromId("ROYAL_GOLD"))
        assertEquals(LauncherIconStyle.SILVER_G, LauncherIconStyle.fromId("SILVER_G"))
    }

    @Test
    fun externalSubtitleParser_parsesSrtAndVttWithOffsetAndTags() {
        val srt = """
            1
            00:00:01,500 --> 00:00:04,000
            <i>Hello</i> {\an8}world!
            Second line

            2
            bad block without timestamp

            3
            00:00:06,000 --> 00:00:08,250
            Later cue
        """.trimIndent()
        val srtCues = ExternalSubtitleParser.parse(srt)
        assertEquals(2, srtCues.size)
        assertEquals(listOf("Hello world!", "Second line"), ExternalSubtitleParser.activeCueLinesAt(srtCues, 2_000L))
        // Positive offset delays subtitles: at 2_000ms with +1_000ms offset, adjusted time is 1_000ms (before cue 1)
        assertTrue(ExternalSubtitleParser.activeCueLinesAt(srtCues, 2_000L, offsetMs = 1_000L).isEmpty())
        assertEquals(listOf("Hello world!", "Second line"), ExternalSubtitleParser.activeCueLinesAt(srtCues, 2_600L, offsetMs = 1_000L))
        // Negative offset displays subtitles earlier
        assertEquals(listOf("Later cue"), ExternalSubtitleParser.activeCueLinesAt(srtCues, 5_500L, offsetMs = -1_000L))

        val vtt = """
            WEBVTT

            NOTE header comment

            00:01.200 --> 00:03.400 align:start
            <b>WebVTT</b> line
        """.trimIndent()
        val vttCues = ExternalSubtitleParser.parse(vtt)
        assertEquals(1, vttCues.size)
        assertEquals(listOf("WebVTT line"), ExternalSubtitleParser.activeCueLinesAt(vttCues, 2_000L))
    }

    @Test
    fun vaultCooldownPolicy_escalatesAfterThreshold() {
        assertEquals(0L, VaultCooldownPolicy.cooldownDurationMs(0))
        assertEquals(0L, VaultCooldownPolicy.cooldownDurationMs(4))
        assertEquals(15_000L, VaultCooldownPolicy.cooldownDurationMs(5))
        assertEquals(30_000L, VaultCooldownPolicy.cooldownDurationMs(6))
        assertEquals(60_000L, VaultCooldownPolicy.cooldownDurationMs(7))
        assertEquals(120_000L, VaultCooldownPolicy.cooldownDurationMs(8))
        assertEquals(120_000L, VaultCooldownPolicy.cooldownDurationMs(15))
        assertEquals("15s", VaultCooldownPolicy.formatCooldownSeconds(14_200L))
        assertEquals("2m", VaultCooldownPolicy.formatCooldownSeconds(120_000L))
        assertEquals("1m 5s", VaultCooldownPolicy.formatCooldownSeconds(64_500L))
        assertEquals(0L, VaultCooldownPolicy.remainingCooldownMs(1_000L, 2_000L))
        assertEquals(5_000L, VaultCooldownPolicy.remainingCooldownMs(10_000L, 5_000L))
    }

    @Test
    fun subtitleStyleAndVaultAutoLockEnums_fallbackSafely() {
        assertEquals(SubtitleSize.MEDIUM, SubtitleSize.fromName("UNKNOWN"))
        assertEquals(SubtitleColorPreset.WHITE, SubtitleColorPreset.fromName(null))
        assertEquals(SubtitleBgMode.SOFT, SubtitleBgMode.fromName("INVALID"))
        assertEquals(SubtitlePosition.BOTTOM, SubtitlePosition.fromName("BOGUS"))
        assertEquals(VaultAutoLockMode.IMMEDIATE, VaultAutoLockMode.fromName("INVALID"))
        assertEquals(VaultAutoLockMode.FIVE_MIN, VaultAutoLockMode.fromName("FIVE_MIN"))
    }

    @Test
    fun youTubeOfficialVideoMatcher_detectsStaticArtTracksAndPrefersOfficialMv() {
        assertTrue(YouTubeOfficialVideoMatcher.looksAlreadyOfficialVideo("For A Reason (Official Video)", "Karan Aujla"))
        assertFalse(YouTubeOfficialVideoMatcher.looksAlreadyOfficialVideo("For A Reason", "Karan Aujla"))
        assertFalse(YouTubeOfficialVideoMatcher.looksAlreadyOfficialVideo("For A Reason (Official Video)", "Karan Aujla - Topic"))
        assertFalse(YouTubeOfficialVideoMatcher.looksAlreadyOfficialVideo("For A Reason (Official Audio)", "Karan Aujla"))

        assertTrue(YouTubeOfficialVideoMatcher.isLikelyStaticArtTrack("Karan Aujla - Topic", "", "For A Reason"))
        assertTrue(YouTubeOfficialVideoMatcher.isLikelyStaticArtTrack("Karan Aujla", "Auto-generated by YouTube", "For A Reason"))
        assertTrue(YouTubeOfficialVideoMatcher.isLikelyStaticArtTrack("Karan Aujla", "", "For A Reason (Official Audio)"))
        assertTrue(
            YouTubeOfficialVideoMatcher.isLikelyStaticArtTrack(
                uploaderName = "Karan Aujla",
                description = "",
                title = "For A Reason",
                bestVideoBitrateBps = 95_000,
                bestVideoHeight = 720
            )
        )
        assertFalse(
            YouTubeOfficialVideoMatcher.isLikelyStaticArtTrack(
                uploaderName = "Karan Aujla",
                description = "Official Music Video",
                title = "For A Reason (Official Video)",
                bestVideoBitrateBps = 1_400_000,
                bestVideoHeight = 720
            )
        )

        val artTrackId = "ART12345678"
        val officialMv = OnlineTrack(
            title = "For A Reason (Official Video) | Karan Aujla | Ikky",
            artist = "Karan Aujla",
            pageUrl = "https://www.youtube.com/watch?v=-YlmnPh-6rE",
            durationSeconds = 185L,
            thumbnailUrl = "",
            service = OnlineService.YOUTUBE_MUSIC,
            viewCount = 45_000_000L,
            resolvedVideoId = "-YlmnPh-6rE"
        )
        val topicTrack = officialMv.copy(
            title = "For A Reason",
            artist = "Karan Aujla - Topic",
            pageUrl = "https://www.youtube.com/watch?v=TOPIC123456",
            resolvedVideoId = "TOPIC123456"
        )
        val sameArtTrack = officialMv.copy(
            pageUrl = "https://www.youtube.com/watch?v=$artTrackId",
            resolvedVideoId = artTrackId
        )
        val lyricVideo = officialMv.copy(
            title = "For A Reason (Lyric Video)",
            pageUrl = "https://www.youtube.com/watch?v=LYRIC123456",
            resolvedVideoId = "LYRIC123456"
        )
        val shortsTeaser = officialMv.copy(
            title = "For A Reason Teaser #shorts",
            durationSeconds = 18L,
            pageUrl = "https://www.youtube.com/watch?v=SHORT123456",
            resolvedVideoId = "SHORT123456"
        )
        val unrelatedMv = officialMv.copy(
            title = "Tauba Tauba (Official Video) | Karan Aujla",
            pageUrl = "https://www.youtube.com/watch?v=OTHER123456",
            resolvedVideoId = "OTHER123456"
        )

        val mvScore = YouTubeOfficialVideoMatcher.scoreOfficialVideoCandidate("For A Reason", "Karan Aujla", officialMv, 180L, artTrackId)
        val topicScore = YouTubeOfficialVideoMatcher.scoreOfficialVideoCandidate("For A Reason", "Karan Aujla", topicTrack, 180L, artTrackId)
        val sameScore = YouTubeOfficialVideoMatcher.scoreOfficialVideoCandidate("For A Reason", "Karan Aujla", sameArtTrack, 180L, artTrackId)
        val lyricScore = YouTubeOfficialVideoMatcher.scoreOfficialVideoCandidate("For A Reason", "Karan Aujla", lyricVideo, 180L, artTrackId)
        val shortScore = YouTubeOfficialVideoMatcher.scoreOfficialVideoCandidate("For A Reason", "Karan Aujla", shortsTeaser, 180L, artTrackId)
        val unrelatedScore = YouTubeOfficialVideoMatcher.scoreOfficialVideoCandidate("For A Reason", "Karan Aujla", unrelatedMv, 180L, artTrackId)

        assertTrue("Expected official MV ($mvScore) to outscore topic ($topicScore)", mvScore > topicScore)
        assertTrue("Expected official MV ($mvScore) to outscore lyric ($lyricScore)", mvScore > lyricScore)
        assertTrue("Expected official MV ($mvScore) to outscore shorts ($shortScore)", mvScore > shortScore)
        assertEquals(-500, sameScore)

        assertTrue(YouTubeOfficialVideoMatcher.isAcceptableOfficialVideoMatch(mvScore, "For A Reason", officialMv.title, officialMv.artist))
        assertFalse(YouTubeOfficialVideoMatcher.isAcceptableOfficialVideoMatch(topicScore, "For A Reason", topicTrack.title, topicTrack.artist))
        assertFalse(YouTubeOfficialVideoMatcher.isAcceptableOfficialVideoMatch(lyricScore, "For A Reason", lyricVideo.title, lyricVideo.artist))
        assertFalse(YouTubeOfficialVideoMatcher.isAcceptableOfficialVideoMatch(unrelatedScore, "For A Reason", unrelatedMv.title, unrelatedMv.artist))
    }

    @Test
    fun browserShields_blocksRichMediaOverlaysAndAdSubdomains() {
        assertTrue(
            BrowserShieldsEngine.shouldBlockRequest(
                requestUrl = "https://s0.2mdn.net/sadbundle/12345/index.html",
                requestHost = "s0.2mdn.net",
                pageHost = "news-site.example",
                isMainFrame = false
            )
        )
        assertTrue(
            BrowserShieldsEngine.shouldBlockRequest(
                requestUrl = "https://ads.celtra.com/creative/ball.js",
                requestHost = "ads.celtra.com",
                pageHost = "news-site.example",
                isMainFrame = false
            )
        )
        assertTrue(
            BrowserShieldsEngine.shouldBlockRequest(
                requestUrl = "https://cdn.mcanvas.com/interactive/squash.js",
                requestHost = "cdn.mcanvas.com",
                pageHost = "news-site.example",
                isMainFrame = false
            )
        )
        assertTrue(
            BrowserShieldsEngine.shouldBlockRequest(
                requestUrl = "https://adserver.randomnews.org/serve.js",
                requestHost = "adserver.randomnews.org",
                pageHost = "news-site.example",
                isMainFrame = false
            )
        )
        assertTrue(
            BrowserShieldsEngine.shouldBlockRequest(
                requestUrl = "https://cdn.news-site.example/inimage/overlay.js",
                requestHost = "cdn.news-site.example",
                pageHost = "news-site.example",
                isMainFrame = false
            )
        )
        // Normal content images/pages must NOT be blocked
        assertFalse(
            BrowserShieldsEngine.shouldBlockRequest(
                requestUrl = "https://cdn.news-site.example/photos/movie-still-3.jpg",
                requestHost = "cdn.news-site.example",
                pageHost = "news-site.example",
                isMainFrame = false
            )
        )
        assertFalse(
            BrowserShieldsEngine.shouldBlockRequest(
                requestUrl = "https://news-site.example/sports/table-tennis-match",
                requestHost = "news-site.example",
                pageHost = "news-site.example",
                isMainFrame = true
            )
        )
    }

    @Test
    fun subtitlePositionModeAndPolicy_clampAndScaleNormalizedCoordinates() {
        assertEquals(SubtitlePositionMode.PRESET, SubtitlePositionMode.fromName(null))
        assertEquals(SubtitlePositionMode.PRESET, SubtitlePositionMode.fromName("INVALID"))
        assertEquals(SubtitlePositionMode.CUSTOM_DRAGGED, SubtitlePositionMode.fromName("CUSTOM_DRAGGED"))

        // Clamping past left/right/top/bottom safe bounds
        val (leftX, topY) = SubtitlePositionPolicy.clampTopLeftPx(
            rawX = -120f,
            rawY = 10f,
            containerW = 1080f,
            containerH = 720f,
            subtitleW = 280f,
            subtitleH = 80f,
            padPx = 24f,
            topBarPx = 96f,
            bottomBarPx = 112f
        )
        assertEquals(24f, leftX, 0.01f)
        assertEquals(120f, topY, 0.01f)

        val (rightX, bottomY) = SubtitlePositionPolicy.clampTopLeftPx(
            rawX = 2000f,
            rawY = 2000f,
            containerW = 1080f,
            containerH = 720f,
            subtitleW = 280f,
            subtitleH = 80f,
            padPx = 24f,
            topBarPx = 96f,
            bottomBarPx = 112f
        )
        assertEquals(776f, rightX, 0.01f)
        assertEquals(504f, bottomY, 0.01f)

        // Round-trip normalized scaling from landscape (1920x1080) to portrait (1080x1920)
        val (normX, normY) = SubtitlePositionPolicy.normalizedFromTopLeft(
            leftPx = 800f,
            topPx = 780f,
            containerW = 1920f,
            containerH = 1080f,
            subtitleW = 320f,
            subtitleH = 80f
        )
        assertEquals(0.5f, normX, 0.001f)
        assertEquals(820f / 1080f, normY, 0.001f)

        val (scaledX, scaledY) = SubtitlePositionPolicy.topLeftFromNormalized(
            normX = normX,
            normY = normY,
            containerW = 1080f,
            containerH = 1920f,
            subtitleW = 300f,
            subtitleH = 90f,
            padPx = 20f,
            topBarPx = 80f,
            bottomBarPx = 100f
        )
        assertEquals(390f, scaledX, 0.5f)
        assertEquals((820f / 1080f) * 1920f - 45f, scaledY, 0.5f)

        // Oversized subtitle gracefully pins to minX instead of throwing
        val (oversizedX, oversizedY) = SubtitlePositionPolicy.clampTopLeftPx(
            rawX = 500f,
            rawY = 400f,
            containerW = 200f,
            containerH = 180f,
            subtitleW = 350f,
            subtitleH = 120f,
            padPx = 16f,
            topBarPx = 40f,
            bottomBarPx = 40f
        )
        assertEquals(16f, oversizedX, 0.01f)
        assertEquals(56f, oversizedY, 0.01f)
    }

    @Test
    fun browserShields_detectsSuspiciousPopupAndRedirectUrls() {
        assertTrue(BrowserShieldsEngine.hasSuspiciousRedirectUrl("https://evil.example/afu.php?zoneid=12345"))
        assertTrue(BrowserShieldsEngine.hasSuspiciousRedirectUrl("https://redirect.example/popunder?ref=movie"))
        assertTrue(BrowserShieldsEngine.hasSuspiciousRedirectUrl("https://ad.example/go?clicktag=abc123"))
        assertFalse(BrowserShieldsEngine.hasSuspiciousRedirectUrl("https://example.com/movies/watch/1234"))
        assertFalse(BrowserShieldsEngine.hasSuspiciousRedirectUrl("https://news.example.org/sports/final-score"))
    }

    @Test
    fun savedSongIdPolicy_normalizesIdsUrlsAndMimeExtensions() {
        assertEquals("-YlmnPh-6rE", SavedSongIdPolicy.extractYouTubeId("  -YlmnPh-6rE  "))
        assertEquals(
            "-YlmnPh-6rE",
            SavedSongIdPolicy.extractYouTubeId("https://www.youtube.com/watch?v=-YlmnPh-6rE&t=1")
        )
        assertEquals("dQw4w9WgXcQ", SavedSongIdPolicy.extractYouTubeId("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals("abc123XYZ_-", SavedSongIdPolicy.extractYouTubeId("https://www.youtube.com/shorts/abc123XYZ_-?feature=share"))
        assertNull(SavedSongIdPolicy.extractYouTubeId("   "))

        assertEquals(
            "https://www.youtube.com/watch?v=-YlmnPh-6rE" to "-YlmnPh-6rE",
            SavedSongIdPolicy.normalizeInputToUrl("-YlmnPh-6rE")
        )
        val scPair = SavedSongIdPolicy.normalizeInputToUrl("https://soundcloud.com/artist/track")!!
        assertEquals("https://soundcloud.com/artist/track", scPair.first)
        assertEquals(16, scPair.second.length)
        assertEquals(scPair.second, SavedSongIdPolicy.stableTrackId("https://soundcloud.com/artist/track"))
        assertNull(SavedSongIdPolicy.normalizeInputToUrl("not a link or id"))

        assertEquals("m4a", SavedSongIdPolicy.extensionForMime("audio/mp4", ""))
        assertEquals("webm", SavedSongIdPolicy.extensionForMime("audio/webm; codecs=opus", ""))
        assertEquals("mp3", SavedSongIdPolicy.extensionForMime("audio/mpeg", ""))
        assertEquals("ogg", SavedSongIdPolicy.extensionForMime("application/ogg", ""))
        assertEquals("m4a", SavedSongIdPolicy.extensionForMime("", "https://cdn.example/song.m4a?token=1"))
    }

    @Test
    fun textWeightLevel_andShiftFontWeight_boostAndClampSafely() {
        assertEquals(TextWeightLevel.REGULAR, TextWeightLevel.fromName(null))
        assertEquals(TextWeightLevel.REGULAR, TextWeightLevel.fromName("UNKNOWN"))
        assertEquals(TextWeightLevel.SEMIBOLD, TextWeightLevel.fromName("SEMIBOLD"))
        assertEquals(TextWeightLevel.BOLD, TextWeightLevel.fromName("BOLD"))

        assertEquals(FontWeight.Normal, shiftFontWeight(FontWeight.Normal, 0))
        assertEquals(FontWeight.Medium, shiftFontWeight(FontWeight.Normal, 1))
        assertEquals(FontWeight.SemiBold, shiftFontWeight(FontWeight.Normal, 2))
        assertEquals(FontWeight.Bold, shiftFontWeight(FontWeight.Normal, 3))
        // Clamps safely at Black (900)
        assertEquals(FontWeight.Black, shiftFontWeight(FontWeight.Bold, 3))
        assertEquals(FontWeight.Medium, shiftFontWeight(null, 1))
    }

    @Test
    fun buildPlayedSongsList_deduplicatesAndCapsAtTen() {
        val online = (1..8).map { i ->
            OnlineTrack(
                title = "Track $i",
                artist = "Artist $i",
                pageUrl = "https://www.youtube.com/watch?v=TRACKID000$i",
                durationSeconds = 180L,
                thumbnailUrl = "",
                service = OnlineService.YOUTUBE_MUSIC
            )
        }
        val local = listOf(
            // Duplicate of online Track 1 (different casing/whitespace)
            TrackEntity(
                fingerprint = "fp_dup",
                contentUri = "content://dup",
                title = "track 1 ",
                artist = " artist 1",
                album = "A",
                lastPlayedMs = 999L
            ),
            // Never played (excluded)
            TrackEntity(
                fingerprint = "fp_unplayed",
                contentUri = "content://unplayed",
                title = "Never Played",
                artist = "Ghost",
                album = "A",
                lastPlayedMs = 0L
            )
        ) + (9..14).map { i ->
            TrackEntity(
                fingerprint = "fp_$i",
                contentUri = "content://$i",
                title = "Local $i",
                artist = "Artist $i",
                album = "A",
                lastPlayedMs = 1000L + i
            )
        }

        val played = buildPlayedSongsList(onlineRecent = online, localTracks = local, limit = 10)
        assertEquals(10, played.size)
        // First 8 are online tracks
        assertTrue(played[0] is PlaylistSongItem.Online)
        assertEquals("Track 1", played[0].title)
        // Remaining 2 are the most recently played local tracks (14 and 13), not the duplicate or unplayed track
        assertTrue(played[8] is PlaylistSongItem.Local)
        assertEquals("Local 14", played[8].title)
        assertEquals("Local 13", played[9].title)
        assertFalse(played.any { it.title == "Never Played" })
    }

    @Test
    fun buildLikedSongsList_mergesOnlineLikedAndLocalFavoritesWithoutDuplicates() {
        val onlineLiked = listOf(
            OnlineTrack(
                title = "Fav Online",
                artist = "Singer",
                pageUrl = "https://www.youtube.com/watch?v=FAVONLINE01",
                durationSeconds = 200L,
                thumbnailUrl = "",
                service = OnlineService.YOUTUBE_MUSIC
            ),
            OnlineTrack(
                title = "Fav Online Dup",
                artist = "Singer",
                pageUrl = "https://youtu.be/FAVONLINE01",
                durationSeconds = 200L,
                thumbnailUrl = "",
                service = OnlineService.YOUTUBE_MUSIC
            )
        )
        val localTracks = listOf(
            TrackEntity(
                fingerprint = "fp_fav_local",
                contentUri = "content://fav",
                title = "Fav Local",
                artist = "Local Artist",
                album = "B",
                isFavorite = true
            ),
            TrackEntity(
                fingerprint = "fp_not_fav",
                contentUri = "content://other",
                title = "Not Fav",
                artist = "Other",
                album = "B",
                isFavorite = false
            )
        )

        val liked = buildLikedSongsList(onlineLiked = onlineLiked, localTracks = localTracks)
        assertEquals(2, liked.size)
        assertEquals("Fav Online", liked[0].title)
        assertEquals("Fav Local", liked[1].title)
    }

    @Test
    fun shareMediaLinkParser_extractsUrlsDetectsPlatformsAndFormatsSizes() {
        assertEquals(
            "https://www.instagram.com/reel/Cx123ABC/?igsh=xyz",
            ShareMediaLinkParser.extractFirstUrl("Watch this reel! https://www.instagram.com/reel/Cx123ABC/?igsh=xyz.")
        )
        assertEquals(
            "https://youtu.be/-YlmnPh-6rE",
            ShareMediaLinkParser.extractFirstUrl("Song link (https://youtu.be/-YlmnPh-6rE)!")
        )
        assertNull(ShareMediaLinkParser.extractFirstUrl("no link here"))

        assertEquals(SharePlatform.YOUTUBE, ShareMediaLinkParser.detectPlatform("https://www.youtube.com/watch?v=-YlmnPh-6rE"))
        assertEquals(SharePlatform.YOUTUBE, ShareMediaLinkParser.detectPlatform("https://youtu.be/-YlmnPh-6rE"))
        assertEquals(SharePlatform.YOUTUBE_MUSIC, ShareMediaLinkParser.detectPlatform("https://music.youtube.com/watch?v=-YlmnPh-6rE"))
        assertEquals(SharePlatform.INSTAGRAM, ShareMediaLinkParser.detectPlatform("https://www.instagram.com/reel/ABC/"))
        assertEquals(SharePlatform.FACEBOOK, ShareMediaLinkParser.detectPlatform("https://fb.watch/abc123/"))
        assertEquals(SharePlatform.SOUNDCLOUD, ShareMediaLinkParser.detectPlatform("https://soundcloud.com/a/b"))
        assertEquals(SharePlatform.WEB, ShareMediaLinkParser.detectPlatform("https://example.org/video.mp4"))

        assertEquals("966.5 KB", ShareMediaLinkParser.formatFileSize((966.5 * 1024).toLong()))
        assertEquals("32.7 MB", ShareMediaLinkParser.formatFileSize((32.7 * 1024 * 1024).toLong()))
        assertEquals("https://www.youtube.com/watch?v=-YlmnPh-6rE", ShareMediaLinkParser.normalizeYouTubeUrl("https://youtu.be/-YlmnPh-6rE?t=4"))
        assertEquals("My Video Title", ShareMediaLinkParser.sanitizeFileName("My:Video/Title?*"))
    }

    @Test
    fun shareMediaHtmlExtractor_parsesOpenGraphAndSocialVideoJson() {
        val fbHtml = """
            <html><head>
            <meta property="og:title" content="Cool Clip | Facebook" />
            <meta property="og:image" content="https://scontent.fbcdn.net/thumb.jpg?a=1&amp;b=2" />
            </head><body>
            <script>{"playable_url_quality_hd":"https:\/\/video.fbcdn.net\/hd.mp4?t=1\u0026e=2","playable_url":"https:\/\/video.fbcdn.net\/sd.mp4"}</script>
            </body></html>
        """.trimIndent()
        val fbParsed = ShareMediaHtmlExtractor.parse(fbHtml, SharePlatform.FACEBOOK)
        assertEquals("Cool Clip", fbParsed.title)
        assertEquals(listOf("https://video.fbcdn.net/hd.mp4?t=1&e=2"), fbParsed.hdVideoUrls)
        assertEquals(listOf("https://video.fbcdn.net/sd.mp4"), fbParsed.sdVideoUrls)
        assertEquals(listOf("https://scontent.fbcdn.net/thumb.jpg?a=1&b=2"), fbParsed.imageUrls)

        val igHtml = """
            <html><head>
            <meta content="https://scontent.cdninstagram.com/post.jpg" property="og:image" />
            </head><body>
            <script>{"video_url":"https:\/\/scontent.cdninstagram.com\/reel.mp4?foo=1\u0026bar=2"}</script>
            </body></html>
        """.trimIndent()
        val igParsed = ShareMediaHtmlExtractor.parse(igHtml, SharePlatform.INSTAGRAM)
        assertEquals(listOf("https://scontent.cdninstagram.com/reel.mp4?foo=1&bar=2"), igParsed.hdVideoUrls)
        assertEquals(listOf("https://scontent.cdninstagram.com/post.jpg"), igParsed.imageUrls)
    }

    @Test
    fun galaNotificationRoutes_normalizesValidDestinationsAndRejectsUnknown() {
        assertEquals(GalaNotificationRoutes.DEST_VIDEOS, GalaNotificationRoutes.normalize("videos"))
        assertEquals(GalaNotificationRoutes.DEST_PLAYLISTS, GalaNotificationRoutes.normalize("  PLAYLISTS "))
        assertEquals(GalaNotificationRoutes.DEST_BROWSER, GalaNotificationRoutes.normalize("Browser"))
        assertEquals(GalaNotificationRoutes.DEST_BROWSER_DOWNLOADS, GalaNotificationRoutes.normalize("browser_downloads"))
        assertNull(GalaNotificationRoutes.normalize(null))
        assertNull(GalaNotificationRoutes.normalize(""))
        assertNull(GalaNotificationRoutes.normalize("SETTINGS"))
    }

    @Test
    fun downloadTelemetryPolicy_mapsFifteenStopSliderHalfPreloadAndFormatsSpeedEta() {
        assertEquals((0..15).toList(), DownloadTelemetryPolicy.PRELOAD_SLIDER_STOPS)
        assertEquals(15, DownloadTelemetryPolicy.MAX_PRELOAD_COUNT)
        assertEquals(0.5f, DownloadTelemetryPolicy.PRELOAD_AUDIO_FRACTION, 0.001f)
        assertEquals(0, DownloadTelemetryPolicy.preloadStopIndex(0))
        assertEquals(1, DownloadTelemetryPolicy.preloadStopIndex(1))
        assertEquals(7, DownloadTelemetryPolicy.preloadStopIndex(7))
        assertEquals(15, DownloadTelemetryPolicy.preloadStopIndex(15))
        assertEquals(15, DownloadTelemetryPolicy.preloadStopIndex(99))
        assertEquals(0, DownloadTelemetryPolicy.preloadStopIndex(-3))

        assertEquals(0, DownloadTelemetryPolicy.preloadCountForStop(0.1f))
        assertEquals(1, DownloadTelemetryPolicy.preloadCountForStop(0.9f))
        assertEquals(9, DownloadTelemetryPolicy.preloadCountForStop(9.2f))
        assertEquals(15, DownloadTelemetryPolicy.preloadCountForStop(20.0f))

        assertEquals("Off", DownloadTelemetryPolicy.preloadStopLabel(0))
        assertEquals("15", DownloadTelemetryPolicy.preloadStopLabel(15))

        // 50% audio preload byte calculation
        assertEquals(2_000_000L, DownloadTelemetryPolicy.computeHalfPreloadBytes(4_000_000L))
        assertEquals(1_800_000L, DownloadTelemetryPolicy.computeHalfPreloadBytes(-1L))
        assertEquals(1_800_000L, DownloadTelemetryPolicy.computeHalfPreloadBytes(0L))
        assertEquals(65_536L, DownloadTelemetryPolicy.computeHalfPreloadBytes(100_000L))
        assertEquals(30_000L, DownloadTelemetryPolicy.computeHalfPreloadBytes(30_000L))

        assertEquals(-1L, DownloadTelemetryPolicy.estimateEtaSeconds(100L, -1L, 50L))
        assertEquals(-1L, DownloadTelemetryPolicy.estimateEtaSeconds(100L, 1000L, 0L))
        assertEquals(0L, DownloadTelemetryPolicy.estimateEtaSeconds(1000L, 1000L, 50L))
        assertEquals(10L, DownloadTelemetryPolicy.estimateEtaSeconds(0L, 1000L, 100L))
        assertEquals(11L, DownloadTelemetryPolicy.estimateEtaSeconds(0L, 1001L, 100L))

        assertEquals("", DownloadTelemetryPolicy.formatSpeed(0L))
        assertEquals("512 B/s", DownloadTelemetryPolicy.formatSpeed(512L))
        assertEquals("100 KB/s", DownloadTelemetryPolicy.formatSpeed(102_400L))
        assertEquals("2.5 MB/s", DownloadTelemetryPolicy.formatSpeed((2.5 * 1024 * 1024).toLong()))

        assertEquals("", DownloadTelemetryPolicy.formatEta(-1L))
        assertEquals("Almost done", DownloadTelemetryPolicy.formatEta(0L))
        assertEquals("12s left", DownloadTelemetryPolicy.formatEta(12L))
        assertEquals("2m 5s left", DownloadTelemetryPolicy.formatEta(125L))
        assertEquals("1h 2m left", DownloadTelemetryPolicy.formatEta(3725L))

        assertEquals(
            "2.5 MB/s · 12s left",
            DownloadTelemetryPolicy.formatSpeedAndEta((2.5 * 1024 * 1024).toLong(), 12L)
        )
        assertEquals("12s left", DownloadTelemetryPolicy.formatSpeedAndEta(0L, 12L))
        assertEquals("", DownloadTelemetryPolicy.formatSpeedAndEta(0L, -1L))
    }
}
