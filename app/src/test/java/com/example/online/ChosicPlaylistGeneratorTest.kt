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
    fun buildAutomationJsEmbedsMultipleQueryVariantsAndGuardsDoubleClick() {
        val variants = listOf("Starboy The Weeknd", "Starboy", "The Weeknd")
        val js = ChosicPlaylistGenerator.buildAutomationJs(
            seedQuery = "Starboy The Weeknd",
            fallbackTitleQuery = "Starboy",
            targetSize = 100,
            queryVariants = variants
        )

        assertTrue(js.contains("var QUERY_VARIANTS = [\"Starboy The Weeknd\",\"Starboy\",\"The Weeknd\"]"))
        assertTrue(js.contains("preGenerateCount"))
        assertTrue(js.contains("dismissConsentBannerIfNeeded()"))
        // fireClick should dispatch pointer/mouse down/up and only call el.click() once (not both in loop and after)
        assertFalse(js.contains("['pointerdown', 'mousedown', 'pointerup', 'mouseup', 'click']"))
        assertTrue(js.contains("['pointerdown', 'mousedown', 'pointerup', 'mouseup']"))
        assertTrue(js.contains("if (innerTarget && innerTarget !== top && isVisible(innerTarget))"))
        assertTrue(js.contains("window.jQuery"))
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
