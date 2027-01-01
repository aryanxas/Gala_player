package com.example

import com.example.browser.BrowserShieldsEngine
import com.example.model.VisualizerStyle
import com.example.online.AsQueueState
import com.example.online.HomeFeedMode
import com.example.online.OnlineArtworkUtils
import com.example.online.OnlineUiState
import com.example.playback.EarbudControlsConfig
import com.example.playback.EarbudTapAction
import com.example.playback.EarbudTapTracker
import com.example.ui.theme.LauncherIconStyle
import com.example.video.ExternalSubtitleParser
import com.example.video.SubtitleBgMode
import com.example.video.SubtitleColorPreset
import com.example.video.SubtitlePosition
import com.example.video.SubtitleSize
import com.example.video.VaultAutoLockMode
import com.example.video.VaultCooldownPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
