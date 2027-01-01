package com.example

import com.example.video.DoubleTapZone
import com.example.video.SeekDirection
import com.example.video.VideoGesturePolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoGesturePolicyTest {

    @Test
    fun resolveDoubleTapZone_splitsIntoThreeGenerousZones() {
        val width = 1000f
        assertEquals(DoubleTapZone.LEFT_REWIND, VideoGesturePolicy.resolveDoubleTapZone(0f, width))
        assertEquals(DoubleTapZone.LEFT_REWIND, VideoGesturePolicy.resolveDoubleTapZone(339f, width))
        assertEquals(DoubleTapZone.CENTER_TOGGLE, VideoGesturePolicy.resolveDoubleTapZone(340f, width))
        assertEquals(DoubleTapZone.CENTER_TOGGLE, VideoGesturePolicy.resolveDoubleTapZone(500f, width))
        assertEquals(DoubleTapZone.CENTER_TOGGLE, VideoGesturePolicy.resolveDoubleTapZone(660f, width))
        assertEquals(DoubleTapZone.RIGHT_FORWARD, VideoGesturePolicy.resolveDoubleTapZone(661f, width))
        assertEquals(DoubleTapZone.RIGHT_FORWARD, VideoGesturePolicy.resolveDoubleTapZone(1000f, width))
    }

    @Test
    fun resolveDoubleTapZone_handlesDegenerateWidthsAndOutOfBounds() {
        assertEquals(DoubleTapZone.CENTER_TOGGLE, VideoGesturePolicy.resolveDoubleTapZone(100f, 0f))
        assertEquals(DoubleTapZone.CENTER_TOGGLE, VideoGesturePolicy.resolveDoubleTapZone(100f, -50f))
        assertEquals(DoubleTapZone.LEFT_REWIND, VideoGesturePolicy.resolveDoubleTapZone(-20f, 1000f))
        assertEquals(DoubleTapZone.RIGHT_FORWARD, VideoGesturePolicy.resolveDoubleTapZone(1500f, 1000f))
    }

    @Test
    fun accumulateSeek_addsConsecutiveSameDirectionTaps() {
        val first = VideoGesturePolicy.accumulateSeek(
            currentDirection = SeekDirection.FORWARD,
            currentTotalSeconds = 0,
            nextDirection = SeekDirection.FORWARD,
            stepSeconds = 10,
            isCurrentlyActive = false
        )
        assertEquals(SeekDirection.FORWARD to 10, first)

        val second = VideoGesturePolicy.accumulateSeek(
            currentDirection = first.first,
            currentTotalSeconds = first.second,
            nextDirection = SeekDirection.FORWARD,
            stepSeconds = 10,
            isCurrentlyActive = true
        )
        assertEquals(SeekDirection.FORWARD to 20, second)

        val third = VideoGesturePolicy.accumulateSeek(
            currentDirection = second.first,
            currentTotalSeconds = second.second,
            nextDirection = SeekDirection.FORWARD,
            stepSeconds = 10,
            isCurrentlyActive = true
        )
        assertEquals(SeekDirection.FORWARD to 30, third)
    }

    @Test
    fun accumulateSeek_resetsOnDirectionFlipOrInactiveOverlay() {
        val flipped = VideoGesturePolicy.accumulateSeek(
            currentDirection = SeekDirection.FORWARD,
            currentTotalSeconds = 20,
            nextDirection = SeekDirection.BACKWARD,
            stepSeconds = 10,
            isCurrentlyActive = true
        )
        assertEquals(SeekDirection.BACKWARD to 10, flipped)

        val afterFade = VideoGesturePolicy.accumulateSeek(
            currentDirection = SeekDirection.BACKWARD,
            currentTotalSeconds = 30,
            nextDirection = SeekDirection.BACKWARD,
            stepSeconds = 10,
            isCurrentlyActive = false
        )
        assertEquals(SeekDirection.BACKWARD to 10, afterFade)
    }
}
