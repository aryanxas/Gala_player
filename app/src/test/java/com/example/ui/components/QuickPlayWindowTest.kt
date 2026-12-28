package com.example.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class QuickPlayWindowTest {

    @Test
    fun emptyPoolReturnsZeroWindow() {
        val window = computeQuickPlayWindow(
            totalSize = 0,
            anchorIndex = 0,
            leftCount = QUICK_PLAY_SIDE_COUNT,
            rightCount = QUICK_PLAY_SIDE_COUNT
        )
        assertEquals(0, window.start)
        assertEquals(0, window.endExclusive)
        assertEquals(0, window.centerOffset)
    }

    @Test
    fun initialWindowShowsFiveEachSide() {
        val window = computeQuickPlayWindow(
            totalSize = 25,
            anchorIndex = QUICK_PLAY_SIDE_COUNT,
            leftCount = QUICK_PLAY_SIDE_COUNT,
            rightCount = QUICK_PLAY_SIDE_COUNT
        )
        assertEquals(0, window.start)
        assertEquals(11, window.endExclusive)
        assertEquals(5, window.centerOffset)
    }

    @Test
    fun expandingRightLoadsFiveMore() {
        val window = computeQuickPlayWindow(
            totalSize = 25,
            anchorIndex = QUICK_PLAY_SIDE_COUNT,
            leftCount = QUICK_PLAY_SIDE_COUNT,
            rightCount = QUICK_PLAY_SIDE_COUNT + QUICK_PLAY_LOAD_STEP
        )
        assertEquals(0, window.start)
        assertEquals(16, window.endExclusive)
        assertEquals(5, window.centerOffset)
    }

    @Test
    fun anchoredInMiddleShowsFiveEachSide() {
        val window = computeQuickPlayWindow(
            totalSize = 25,
            anchorIndex = 10,
            leftCount = QUICK_PLAY_SIDE_COUNT,
            rightCount = QUICK_PLAY_SIDE_COUNT
        )
        assertEquals(5, window.start)
        assertEquals(16, window.endExclusive)
        assertEquals(5, window.centerOffset)
    }

    @Test
    fun smallPoolClampsCleanly() {
        val window = computeQuickPlayWindow(
            totalSize = 4,
            anchorIndex = 2,
            leftCount = QUICK_PLAY_SIDE_COUNT,
            rightCount = QUICK_PLAY_SIDE_COUNT
        )
        assertEquals(0, window.start)
        assertEquals(4, window.endExclusive)
        assertEquals(2, window.centerOffset)
    }
}
