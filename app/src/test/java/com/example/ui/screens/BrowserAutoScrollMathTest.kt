package com.example.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserAutoScrollMathTest {

    @Test
    fun topOfTrackMapsToMaxForwardSpeed() {
        assertEquals(3.0f, autoScrollFractionToSpeed(0.0f), 0.001f)
    }

    @Test
    fun upperZoneMapsSmoothlyFromMinToMax() {
        val nearNotch = autoScrollFractionToSpeed(AUTO_SCROLL_NEUTRAL_NOTCH - AUTO_SCROLL_NEUTRAL_DEADZONE - 0.001f)
        assertEquals(0.1f, nearNotch, 0.001f)

        val midUpper = autoScrollFractionToSpeed((AUTO_SCROLL_NEUTRAL_NOTCH - AUTO_SCROLL_NEUTRAL_DEADZONE) / 2f)
        assertTrue("Expected midpoint around 1.5x..1.6x, got $midUpper", midUpper in 1.5f..1.6f)
    }

    @Test
    fun neutralNotchBandSnapsToZero() {
        assertEquals(0.0f, autoScrollFractionToSpeed(0.75f), 0.001f)
        assertEquals(0.0f, autoScrollFractionToSpeed(0.72f), 0.001f)
        assertEquals(0.0f, autoScrollFractionToSpeed(0.78f), 0.001f)
    }

    @Test
    fun lowerZoneClampsToSingleReverseMode() {
        assertEquals(-1.0f, autoScrollFractionToSpeed(0.80f), 0.001f)
        assertEquals(-1.0f, autoScrollFractionToSpeed(0.92f), 0.001f)
        assertEquals(-1.0f, autoScrollFractionToSpeed(1.0f), 0.001f)
    }

    @Test
    fun formatsSpeedLabelsCorrectly() {
        assertEquals("-1x", formatAutoScrollSpeed(-1.0f))
        assertEquals("0x", formatAutoScrollSpeed(0.0f))
        assertEquals("0.8x", formatAutoScrollSpeed(0.8f))
        assertEquals("3.0x", formatAutoScrollSpeed(3.0f))
    }

    @Test
    fun fillFractionMatchesDirectionAndBounds() {
        assertEquals(-1.0f, autoScrollSpeedToFillFraction(-1.0f), 0.001f)
        assertEquals(0.0f, autoScrollSpeedToFillFraction(0.0f), 0.001f)
        assertTrue(autoScrollSpeedToFillFraction(0.1f) > 0f)
        assertEquals(1.0f, autoScrollSpeedToFillFraction(3.0f), 0.001f)
    }
}
