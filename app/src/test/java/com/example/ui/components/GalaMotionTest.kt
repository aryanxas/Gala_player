package com.example.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GalaMotionTest {

    private val curves = mapOf(
        "FLUID_EASE" to GalaMotion.FLUID_EASE_POINTS,
        "SHARED_AXIS" to GalaMotion.SHARED_AXIS_POINTS,
        "EMPHASIZED_DECEL" to GalaMotion.EMPHASIZED_DECEL_POINTS,
        "EMPHASIZED_ACCEL" to GalaMotion.EMPHASIZED_ACCEL_POINTS,
        "STANDARD_CUBIC" to GalaMotion.STANDARD_CUBIC_POINTS,
        "TACTILE_POP" to GalaMotion.TACTILE_POP_POINTS
    )

    @Test
    fun controlPointsHaveValidHorizontalDomain() {
        curves.forEach { (name, pts) ->
            assertEquals("$name should have 4 control values", 4, pts.size)
            assertTrue("$name x1 out of [0, 1]: ${pts[0]}", pts[0] in 0f..1f)
            assertTrue("$name x2 out of [0, 1]: ${pts[2]}", pts[2] in 0f..1f)
        }
    }

    @Test
    fun cubicBezierEndpointsAndClampingHold() {
        curves.forEach { (name, pts) ->
            val start = GalaMotion.evaluateCubicBezier(pts[0], pts[1], pts[2], pts[3], 0f)
            val end = GalaMotion.evaluateCubicBezier(pts[0], pts[1], pts[2], pts[3], 1f)
            val below = GalaMotion.evaluateCubicBezier(pts[0], pts[1], pts[2], pts[3], -0.5f)
            val above = GalaMotion.evaluateCubicBezier(pts[0], pts[1], pts[2], pts[3], 1.5f)
            assertEquals("$name at 0", 0f, start, 0.0005f)
            assertEquals("$name at 1", 1f, end, 0.0005f)
            assertEquals("$name clamped below 0", 0f, below, 0.0005f)
            assertEquals("$name clamped above 1", 1f, above, 0.0005f)
        }
    }

    @Test
    fun nonOvershootCurvesAreMonotonicAndBounded() {
        val nonOvershoot = curves.filterKeys { it != "TACTILE_POP" }
        nonOvershoot.forEach { (name, pts) ->
            var prev = -0.001f
            for (i in 0..40) {
                val x = i / 40f
                val y = GalaMotion.evaluateCubicBezier(pts[0], pts[1], pts[2], pts[3], x)
                assertTrue("$name should stay in [0, 1], got $y at $x", y in -0.001f..1.001f)
                assertTrue("$name should be monotonic, dropped from $prev to $y at $x", y >= prev - 0.001f)
                prev = y
            }
        }
    }

    @Test
    fun tactilePopOvershootsSubtlyThenSettles() {
        val pts = GalaMotion.TACTILE_POP_POINTS
        var maxY = 0f
        for (i in 0..40) {
            val x = i / 40f
            val y = GalaMotion.evaluateCubicBezier(pts[0], pts[1], pts[2], pts[3], x)
            if (y > maxY) maxY = y
        }
        assertTrue("Expected subtle overshoot above 1.0, got $maxY", maxY > 1.01f && maxY < 1.25f)
        assertEquals(1f, GalaMotion.evaluateCubicBezier(pts[0], pts[1], pts[2], pts[3], 1f), 0.0005f)
    }

    @Test
    fun decelerateCurvesStartFasterThanAccelerateCurves() {
        val decel = GalaMotion.EMPHASIZED_DECEL_POINTS
        val accel = GalaMotion.EMPHASIZED_ACCEL_POINTS
        val earlyDecel = GalaMotion.evaluateCubicBezier(decel[0], decel[1], decel[2], decel[3], 0.25f)
        val earlyAccel = GalaMotion.evaluateCubicBezier(accel[0], accel[1], accel[2], accel[3], 0.25f)
        assertTrue("Decel ($earlyDecel) should progress faster early than accel ($earlyAccel)", earlyDecel > earlyAccel)
    }
}
