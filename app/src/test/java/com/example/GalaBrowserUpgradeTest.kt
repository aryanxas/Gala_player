package com.example

import com.example.browser.BlockedEvent
import com.example.browser.BlockedReason
import com.example.browser.BrowserMediaSniffer
import com.example.browser.BrowserShieldsEngine
import com.example.browser.BrowserShieldsPolicy
import com.example.browser.ClosedTabEntry
import com.example.browser.ShieldsLevel
import com.example.browser.SniffedMediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GalaBrowserUpgradeTest {

    @Test
    fun shieldsLevelDefaultsToMaxOnUnknownInput() {
        assertEquals(ShieldsLevel.MAX, ShieldsLevel.fromName(null))
        assertEquals(ShieldsLevel.MAX, ShieldsLevel.fromName(""))
        assertEquals(ShieldsLevel.MAX, ShieldsLevel.fromName("unknown"))
        assertEquals(ShieldsLevel.LOW, ShieldsLevel.fromName("low"))
        assertEquals(ShieldsLevel.MEDIUM, ShieldsLevel.fromName("Medium"))
        assertEquals(ShieldsLevel.ULTRA, ShieldsLevel.fromName("ULTRA"))
    }

    @Test
    fun siteOverridesRoundTripAndEffectiveLevel() {
        val rawMap = mapOf(
            "example.com" to ShieldsLevel.ULTRA,
            "www.media.org" to ShieldsLevel.LOW
        )
        val encoded = BrowserShieldsPolicy.encodeSiteOverrides(rawMap)
        val decoded = BrowserShieldsPolicy.parseSiteOverrides(encoded)
        assertEquals(ShieldsLevel.ULTRA, decoded["example.com"])
        assertEquals(ShieldsLevel.LOW, decoded["media.org"])
        assertEquals(ShieldsLevel.LOW, BrowserShieldsPolicy.effectiveLevel("https://www.media.org/watch", ShieldsLevel.MAX, decoded))
        assertEquals(ShieldsLevel.MAX, BrowserShieldsPolicy.effectiveLevel("https://unlisted.net/", ShieldsLevel.MAX, decoded))
    }

    @Test
    fun displayDomainAndMediaExtensionsWork() {
        assertEquals("youtube.com", BrowserShieldsPolicy.displayDomain("https://www.youtube.com/watch?v=abc"))
        assertEquals("example.org", BrowserShieldsPolicy.displayDomain("http://example.org/page"))
        assertEquals("", BrowserShieldsPolicy.displayDomain(""))

        assertTrue(BrowserShieldsPolicy.isMediaFileUrl("https://cdn.example.com/movie.mp4?token=123"))
        assertTrue(BrowserShieldsPolicy.isMediaFileUrl("https://cdn.example.com/track.m4a"))
        assertFalse(BrowserShieldsPolicy.isMediaFileUrl("https://cdn.example.com/index.html"))
        assertTrue(BrowserShieldsPolicy.isAudioOrVideoFileName("clip.webm"))
        assertFalse(BrowserShieldsPolicy.isAudioOrVideoFileName("report.pdf"))
    }

    @Test
    fun readingMinutesAndRingBuffersRespectCaps() {
        val words = List(401) { "word" }.joinToString(" ")
        assertEquals(3, BrowserShieldsPolicy.estimateReadingMinutes(listOf(words)))
        assertEquals(0, BrowserShieldsPolicy.estimateReadingMinutes(emptyList()))

        var events = emptyList<BlockedEvent>()
        repeat(50) { i ->
            events = BrowserShieldsPolicy.appendBlockedEvent(
                events,
                BlockedEvent("ad$i.example.com", BlockedReason.AD_TRACKER)
            )
        }
        assertEquals(40, events.size)
        assertEquals("ad49.example.com", events.first().host)

        var closed = emptyList<ClosedTabEntry>()
        repeat(20) { i ->
            closed = BrowserShieldsPolicy.pushClosedTab(
                closed,
                ClosedTabEntry("id_$i", "Title $i", "https://site$i.example")
            )
        }
        assertEquals(15, closed.size)
        assertEquals("https://site19.example", closed.first().url)

        // Dedupe re-closed URL moves it to front without duplicating
        closed = BrowserShieldsPolicy.pushClosedTab(
            closed,
            ClosedTabEntry("id_dup", "Title 10 New", "https://site10.example")
        )
        assertEquals(15, closed.size)
        assertEquals("https://site10.example", closed.first().url)
    }

    @Test
    fun shieldsClassifyRespectsAllowlistAndUltraFrames() {
        // Core ad domain blocked on all modes unless allowlisted
        assertEquals(
            BlockedReason.AD_TRACKER,
            BrowserShieldsEngine.classifyBlockedRequest(
                requestUrl = "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
                requestHost = "pagead2.googlesyndication.com",
                pageHost = "news.example",
                isMainFrame = false,
                level = ShieldsLevel.LOW
            )
        )
        assertNull(
            BrowserShieldsEngine.classifyBlockedRequest(
                requestUrl = "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
                requestHost = "pagead2.googlesyndication.com",
                pageHost = "news.example",
                isMainFrame = false,
                level = ShieldsLevel.ULTRA,
                hostAllowlist = setOf("pagead2.googlesyndication.com")
            )
        )
        // Unknown 3rd-party iframe allowed in MAX, blocked in ULTRA
        assertNull(
            BrowserShieldsEngine.classifyBlockedRequest(
                requestUrl = "https://embed.unknowncdn.net/player",
                requestHost = "embed.unknowncdn.net",
                pageHost = "movie.example",
                isMainFrame = false,
                level = ShieldsLevel.MAX,
                isSubFrame = true
            )
        )
        assertEquals(
            BlockedReason.THIRD_PARTY_FRAME,
            BrowserShieldsEngine.classifyBlockedRequest(
                requestUrl = "https://embed.unknowncdn.net/player",
                requestHost = "embed.unknowncdn.net",
                pageHost = "movie.example",
                isMainFrame = false,
                level = ShieldsLevel.ULTRA,
                isSubFrame = true
            )
        )
    }

    @Test
    fun videoSnifferDetectsFormatsAndIgnoresSegmentsAndAds() {
        val mp4 = BrowserMediaSniffer.classifyMediaUrl("https://cdn.site.com/video/clip_720p.mp4?sig=abc")
        assertNotNull(mp4)
        assertEquals(SniffedMediaKind.VIDEO, mp4?.first)
        assertEquals("MP4", mp4?.second)

        val hls = BrowserMediaSniffer.classifyMediaUrl("https://stream.site.com/live/master.m3u8?token=xyz")
        assertEquals(SniffedMediaKind.HLS, hls?.first)

        val dash = BrowserMediaSniffer.classifyMediaUrl("https://stream.site.com/video/manifest.mpd")
        assertEquals(SniffedMediaKind.DASH, dash?.first)

        val audio = BrowserMediaSniffer.classifyMediaUrl("https://cdn.site.com/audio/song.m4a")
        assertEquals(SniffedMediaKind.AUDIO, audio?.first)

        // Segments, images, and ad hosts must be ignored
        assertNull(BrowserMediaSniffer.classifyMediaUrl("https://stream.site.com/chunk_001.ts"))
        assertNull(BrowserMediaSniffer.classifyMediaUrl("https://stream.site.com/seg-1.m4s"))
        assertNull(BrowserMediaSniffer.classifyMediaUrl("https://cdn.site.com/thumb.jpg"))
        assertNull(BrowserMediaSniffer.classifyMediaUrl("https://doubleclick.net/video/preroll.mp4"))

        // Social media downloader handoff detection
        assertTrue(BrowserMediaSniffer.isSupportedBySocialDownloader("https://www.instagram.com/reel/abc123/"))
        assertTrue(BrowserMediaSniffer.isSupportedBySocialDownloader("https://www.tiktok.com/@u/video/1"))
        assertTrue(BrowserMediaSniffer.isSupportedBySocialDownloader("https://youtu.be/dQw4w9WgXcQ"))
        assertFalse(BrowserMediaSniffer.isSupportedBySocialDownloader("https://example.org/blog"))

        // Merge prioritizes VIDEO over HLS and upgrades blank resolution hint
        val hlsItem = BrowserMediaSniffer.buildSniffedItem("https://cdn.site.com/master.m3u8", "Demo", "https://site.com")!!
        val mp4Item = BrowserMediaSniffer.buildSniffedItem("https://cdn.site.com/video_1080p.mp4", "Demo", "https://site.com")!!
        var merged = BrowserMediaSniffer.mergeUnique(emptyList(), hlsItem)
        merged = BrowserMediaSniffer.mergeUnique(merged, mp4Item)
        assertEquals(2, merged.size)
        assertEquals(SniffedMediaKind.VIDEO, merged.first().kind)
        assertEquals("1080P", merged.first().resolutionHint)
        assertTrue(BrowserMediaSniffer.suggestedFileName(mp4Item).endsWith(".mp4"))
        assertTrue(BrowserMediaSniffer.suggestedFileName(hlsItem).endsWith(".m3u8"))
    }
}
