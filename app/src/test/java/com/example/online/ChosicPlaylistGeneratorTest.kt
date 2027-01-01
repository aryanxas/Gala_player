package com.example.online

import com.example.GalaApplication
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = GalaApplication::class)
class ChosicPlaylistGeneratorTest {

    @Test
    fun buildChosicAutomationJsUsesSafeQuotingBridgeAndGeometricDropdown() {
        val js = buildChosicAutomationJs(
            songTitle = "Don't Start Now",
            artistName = "Dua Lipa • YT Music"
        )

        // Safe JSONObject.quote escaping for apostrophes and cleaned "• YT Music" suffix
        assertTrue(js.contains("var SONG_TITLE = \"Don't Start Now\";"))
        assertTrue(js.contains("var ARTIST_NAME = \"Dua Lipa\";"))
        assertTrue(js.contains("window.ChosicBridge"))
        assertTrue(js.contains("onDirectFallback"))
        assertTrue(js.contains("installNetworkHooks"))
        assertTrue(js.contains("execCommand('insertText'"))
        assertTrue(js.contains("makeKeyEvent"))
        assertTrue(js.contains("snapshotBelowInput"))
        assertTrue(js.contains("realClick"))
        assertTrue(js.contains("findBestSuggestion"))
        assertTrue(js.contains("window.jQuery"))
        // Broken horizontal-offset filter removed
        assertFalse(js.contains("Math.abs(r.left - inRect.left)"))
        // Unescaped URLs and selectors for Chosic / Spotify / YouTube links
        assertTrue(js.contains("https://www.chosic.com/similar-songs/track/"))
        assertTrue(js.contains("a[href*=\"open.spotify.com/track\"]"))
        assertTrue(js.contains("a[href*=\"youtube.com/watch\"]"))
        assertFalse(js.contains("[open.spotify.com/track](https://open.spotify.com/track)"))
    }

    @Test
    fun hostFilteringAllowsChosicAndVerificationWhileBlockingTrackers() {
        assertTrue(ChosicPlaylistGenerator.isAllowedNavigationHost("www.chosic.com"))
        assertTrue(ChosicPlaylistGenerator.isAllowedNavigationHost("challenges.cloudflare.com"))
        assertTrue(ChosicPlaylistGenerator.isAllowedNavigationHost("www.recaptcha.net"))
        assertFalse(ChosicPlaylistGenerator.isAllowedNavigationHost("evil-example.com"))

        assertTrue(ChosicPlaylistGenerator.isBlockedResourceHost("www.googletagmanager.com"))
        assertTrue(ChosicPlaylistGenerator.isBlockedResourceHost("pagead2.googlesyndication.com"))
        assertFalse(ChosicPlaylistGenerator.isBlockedResourceHost("www.chosic.com"))
        assertFalse(ChosicPlaylistGenerator.isBlockedResourceHost("i.scdn.co"))
    }
}
