package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private class FrameEdgeParticle(
    var perimeterT: Float,     // 0f..1f along the rounded square border
    var outDist: Float,        // 0f = on border, 1f = max travel outward
    var baseSpeed: Float,
    var radiusDp: Float,
    var isSpark: Boolean,
    var alpha: Float
)

private class VideoFrameSimState(particleCount: Int) {
    val particles = ArrayList<FrameEdgeParticle>(particleCount).apply {
        repeat(particleCount) { add(spawnParticle(scattered = true)) }
    }
    var particleSpeed: Float = 0.45f
    var smoothBass: Float = 0f
    var prevBass: Float = 0f
    var beatFlash: Float = 0f
    var lightningSeed: Int = 1

    fun spawnParticle(scattered: Boolean): FrameEdgeParticle {
        val spark = Random.nextFloat() < 0.62f
        return FrameEdgeParticle(
            perimeterT = Random.nextFloat(),
            outDist = if (scattered) Random.nextFloat() else Random.nextFloat() * 0.14f,
            baseSpeed = if (spark) 0.36f + Random.nextFloat() * 0.56f else 0.18f + Random.nextFloat() * 0.28f,
            radiusDp = if (spark) 1.3f + Random.nextFloat() * 2.0f else 3.2f + Random.nextFloat() * 5.2f,
            isSpark = spark,
            alpha = if (spark) 0.58f + Random.nextFloat() * 0.42f else 0.18f + Random.nextFloat() * 0.28f
        )
    }

    fun resetParticle(p: FrameEdgeParticle, scattered: Boolean) {
        val spark = Random.nextFloat() < 0.62f
        p.perimeterT = Random.nextFloat()
        p.outDist = if (scattered) Random.nextFloat() else Random.nextFloat() * 0.14f
        p.baseSpeed = if (spark) 0.36f + Random.nextFloat() * 0.56f else 0.18f + Random.nextFloat() * 0.28f
        p.radiusDp = if (spark) 1.3f + Random.nextFloat() * 2.0f else 3.2f + Random.nextFloat() * 5.2f
        p.isSpark = spark
        p.alpha = if (spark) 0.58f + Random.nextFloat() * 0.42f else 0.18f + Random.nextFloat() * 0.28f
    }
}

private class VideoFrameBrushCache {
    var lastCx = -1f
    var lastCy = -1f
    var lastRadius = -1f
    var lastColor = Color.Unspecified
    var haloBrush: Brush? = null
}

/**
 * Pure Jetpack Compose Canvas visualizer designed specifically to wrap around a 1:1 rounded
 * Video frame without obstructing the center video:
 * 1. Beat-reactive outer glow halo blooming behind the 1:1 edges on bass hits.
 * 2. Perimeter equalizer bars extending outward from all 4 edges, driven by live FFT bins.
 * 3. Outward-drifting bokeh orbs & ember sparks using beat-reactive speed-up / exponential
 *    speed-down physics (elongating into streaks on heavy beat hits and coasting to 0f when paused).
 * 4. Subtle edge-only accent flash / chakra arcs along the outer rim on heavy bass drops.
 */
@Composable
fun VideoFrameReactiveVisualizer(
    amplitude: Float,
    bassBeat: Float,
    fftBands: List<Float>,
    isPlaying: Boolean,
    accentColor: Color,
    secondaryColor: Color,
    isCrimsonEyeStyle: Boolean = false,
    frameInset: Dp = 20.dp,
    cornerRadius: Dp = 18.dp,
    glowIntensity: Float = 1.0f,
    idleParticleSpeed: Float = 0.45f,
    maxParticleSpeed: Float = 3.8f,
    particleDecayRate: Float = 2.2f,
    particleCount: Int = 44,
    modifier: Modifier = Modifier,
    fftBandsArray: FloatArray? = null
) {
    val sim = remember(particleCount) { VideoFrameSimState(particleCount) }
    val brushCache = remember { VideoFrameBrushCache() }
    val perimOut = remember { FloatArray(4) } // x, y, nx, ny
    var frameTick by remember { mutableLongStateOf(0L) }
    val arcPath = remember { Path() }

    val latestAmplitude by rememberUpdatedState(amplitude)
    val latestBassBeat by rememberUpdatedState(bassBeat)
    val latestFftBands by rememberUpdatedState(fftBands)
    val latestFftBandsArray by rememberUpdatedState(fftBandsArray)
    val latestIdleParticleSpeed by rememberUpdatedState(idleParticleSpeed)
    val latestMaxParticleSpeed by rememberUpdatedState(maxParticleSpeed)
    val latestParticleDecayRate by rememberUpdatedState(particleDecayRate)

    LaunchedEffect(isPlaying) {
        var lastNanos = 0L
        while (isActive) {
            var keepRunning = true
            withFrameNanos { now ->
                val dt = if (lastNanos == 0L) 0.016f
                else ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = now

                val bass = latestBassBeat.coerceIn(0f, 1f)
                val level = latestAmplitude.coerceIn(0f, 1f)
                val energy = (bass * 0.75f + level * 0.25f).coerceIn(0f, 1f)

                val hitDelta = (bass - sim.prevBass).coerceAtLeast(0f)
                sim.prevBass = bass
                val isBeatSpike = hitDelta > 0.09f && bass > 0.28f

                val followRate = if (bass > sim.smoothBass) 16f else 5f
                sim.smoothBass += (bass - sim.smoothBass) * (1f - exp(-followRate * dt))

                val idleSpeed = latestIdleParticleSpeed
                val maxSpeed = latestMaxParticleSpeed

                if (isPlaying) {
                    if (isBeatSpike) {
                        sim.beatFlash = (sim.beatFlash + hitDelta * 2.5f).coerceAtMost(1f)
                        sim.particleSpeed = (sim.particleSpeed + hitDelta * 5.4f).coerceAtMost(maxSpeed)
                        sim.lightningSeed = Random.nextInt(1, 100_000)
                    }
                    val targetSpeed = idleSpeed + energy * (maxSpeed - idleSpeed) * 0.55f
                    val rate = if (targetSpeed > sim.particleSpeed) 12f else latestParticleDecayRate
                    sim.particleSpeed += (targetSpeed - sim.particleSpeed) * (1f - exp(-rate * dt))
                } else {
                    val stopFactor = 1f - exp(-2.6f * dt)
                    sim.particleSpeed += (0f - sim.particleSpeed) * stopFactor
                    sim.smoothBass *= (1f - stopFactor)
                    if (sim.particleSpeed < 0.005f && sim.beatFlash < 0.005f && sim.smoothBass < 0.005f) {
                        sim.particleSpeed = 0f
                        sim.beatFlash = 0f
                        sim.smoothBass = 0f
                        keepRunning = false
                    }
                }

                sim.beatFlash *= exp(-4.8f * dt)

                for (i in sim.particles.indices) {
                    val p = sim.particles[i]
                    p.outDist += p.baseSpeed * sim.particleSpeed * dt
                    if (p.outDist > 1.0f) {
                        sim.resetParticle(p, scattered = false)
                    }
                }

                frameTick = now
            }
            if (!keepRunning) break
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        if (frameTick < 0L || size.minDimension <= 0f) return@Canvas

        val densityPx = density
        val insetPx = frameInset.toPx()
        val rectW = (size.width - insetPx * 2f).coerceAtLeast(10f)
        val rectH = (size.height - insetPx * 2f).coerceAtLeast(10f)
        val left = insetPx
        val top = insetPx
        val right = left + rectW
        val bottom = top + rectH
        val cx = left + rectW / 2f
        val cy = top + rectH / 2f
        val cornerPx = min(cornerRadius.toPx(), min(rectW, rectH) * 0.25f)

        val primaryGlow = if (isCrimsonEyeStyle) Color(0xFFFF1E3C) else accentColor
        val sparkColor = if (isCrimsonEyeStyle) Color(0xFFFF6D42) else secondaryColor
        val beatPulse = (sim.smoothBass * 0.55f + sim.beatFlash * 0.45f).coerceIn(0f, 1f)
        val glowScale = glowIntensity.coerceIn(0.2f, 2.0f)

        // 1. Beat-reactive outer glow halo blooming behind the 1:1 video edges
        val haloSpread = insetPx * (0.45f + beatPulse * 0.55f)
        val baseHaloR = max(rectW, rectH) * 0.72f + insetPx
        if (brushCache.lastCx != cx || brushCache.lastCy != cy ||
            brushCache.lastRadius != baseHaloR || brushCache.lastColor != primaryGlow
        ) {
            brushCache.lastCx = cx
            brushCache.lastCy = cy
            brushCache.lastRadius = baseHaloR
            brushCache.lastColor = primaryGlow
            brushCache.haloBrush = Brush.radialGradient(
                colors = listOf(
                    primaryGlow.copy(alpha = 0.58f),
                    primaryGlow.copy(alpha = 0.16f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = baseHaloR
            )
        }
        brushCache.haloBrush?.let { hBrush ->
            drawCircle(
                brush = hBrush,
                radius = max(rectW, rectH) * 0.72f + haloSpread,
                center = Offset(cx, cy),
                alpha = ((0.48f + beatPulse * 0.52f) * glowScale.coerceAtMost(1.3f)).coerceIn(0f, 1f)
            )
        }

        // Soft glowing rounded rectangle aura right behind the video perimeter
        drawRoundRect(
            color = primaryGlow.copy(alpha = (0.14f + beatPulse * 0.36f).coerceIn(0f, 0.65f)),
            topLeft = Offset(left - 2f * densityPx, top - 2f * densityPx),
            size = Size(rectW + 4f * densityPx, rectH + 4f * densityPx),
            cornerRadius = CornerRadius(cornerPx + 2f * densityPx, cornerPx + 2f * densityPx),
            style = Stroke(width = (5f + beatPulse * 9f) * densityPx * glowScale.coerceIn(0.5f, 1.3f))
        )

        // Zero-allocation helper mapping perimeter progress t (0..1) -> perimOut[x, y, nx, ny]
        fun fillPerimeterPoint(t: Float) {
            val wrapped = ((t % 1f) + 1f) % 1f
            val side = (wrapped * 4f).toInt().coerceIn(0, 3)
            val local = (wrapped * 4f) - side
            val pad = cornerPx * 0.55f
            when (side) {
                0 -> {
                    perimOut[0] = left + pad + local * (rectW - pad * 2f)
                    perimOut[1] = top
                    perimOut[2] = 0f
                    perimOut[3] = -1f
                }
                1 -> {
                    perimOut[0] = right
                    perimOut[1] = top + pad + local * (rectH - pad * 2f)
                    perimOut[2] = 1f
                    perimOut[3] = 0f
                }
                2 -> {
                    perimOut[0] = right - pad - local * (rectW - pad * 2f)
                    perimOut[1] = bottom
                    perimOut[2] = 0f
                    perimOut[3] = 1f
                }
                else -> {
                    perimOut[0] = left
                    perimOut[1] = bottom - pad - local * (rectH - pad * 2f)
                    perimOut[2] = -1f
                    perimOut[3] = 0f
                }
            }
        }

        // 2. Outward-drifting bokeh orbs & ember sparks (beat-speed physics + streaks)
        val travelMax = insetPx * 1.35f + 22f * densityPx
        val streakFactor = ((sim.particleSpeed - 1.05f).coerceAtLeast(0f) * 3.8f).coerceAtMost(14f)
        for (p in sim.particles) {
            fillPerimeterPoint(p.perimeterT)
            val bx = perimOut[0]
            val by = perimOut[1]
            val nx = perimOut[2]
            val ny = perimOut[3]
            val dist = p.outDist * travelMax
            val px = bx + nx * dist
            val py = by + ny * dist
            val fade = (1f - p.outDist).coerceIn(0f, 1f)
            val alpha = (p.alpha * fade * (0.72f + beatPulse * 0.5f)).coerceIn(0f, 1f)
            val rPx = p.radiusDp * densityPx * (1f + beatPulse * 0.22f)

            if (p.isSpark && streakFactor > 0.5f) {
                val tailLen = rPx * (1.2f + streakFactor * 0.55f)
                val x0 = px - nx * tailLen
                val y0 = py - ny * tailLen
                drawLine(
                    color = sparkColor.copy(alpha = alpha),
                    start = Offset(x0, y0),
                    end = Offset(px, py),
                    strokeWidth = (rPx * 0.85f).coerceAtLeast(1.4f),
                    cap = StrokeCap.Round
                )
            } else {
                drawCircle(
                    color = (if (p.isSpark) sparkColor else primaryGlow).copy(alpha = alpha),
                    radius = rPx,
                    center = Offset(px, py)
                )
            }
        }

        // 3. Perimeter FFT equalizer bars extending outward from all 4 edges
        val barsPerEdge = 16
        val totalBars = barsPerEdge * 4
        val maxBarLen = (insetPx * 0.88f).coerceAtLeast(14f * densityPx)
        val barWidth = (2.4f * densityPx)
        val bandsArr = latestFftBandsArray
        val bandsList = latestFftBands
        val bandCount = when {
            bandsArr != null && bandsArr.isNotEmpty() -> bandsArr.size
            else -> bandsList.size
        }
        for (i in 0 until totalBars) {
            val edgeIdx = i / barsPerEdge
            val inEdge = i % barsPerEdge
            val tEdge = (inEdge + 0.5f) / barsPerEdge
            val tPerim = (edgeIdx + tEdge) / 4f
            fillPerimeterPoint(tPerim)
            val bx = perimOut[0]
            val by = perimOut[1]
            val nx = perimOut[2]
            val ny = perimOut[3]
            val mirrorIdx = if (inEdge < barsPerEdge / 2) inEdge else (barsPerEdge - 1 - inEdge)
            val bandIdx = (mirrorIdx * 4 + edgeIdx) % max(1, bandCount)
            val bandVal = when {
                bandsArr != null && bandsArr.isNotEmpty() -> bandsArr[bandIdx].coerceIn(0f, 1f)
                bandsList.isNotEmpty() -> bandsList[bandIdx].coerceIn(0f, 1f)
                else -> beatPulse
            }
            val barLen = (3.5f * densityPx) + (bandVal * 0.85f + beatPulse * 0.25f) * maxBarLen
            val startOff = 2.5f * densityPx
            drawLine(
                color = primaryGlow.copy(alpha = (0.38f + bandVal * 0.62f).coerceIn(0f, 1f)),
                start = Offset(bx + nx * startOff, by + ny * startOff),
                end = Offset(bx + nx * (startOff + barLen), by + ny * (startOff + barLen)),
                strokeWidth = barWidth,
                cap = StrokeCap.Round
            )
        }

        // 4. Subtle edge-only accent rim flash & flickering bass arcs along outer rim (never covers center)
        drawRoundRect(
            color = Color.LerpCompat(primaryGlow, Color.White, sim.beatFlash * 0.45f)
                .copy(alpha = (0.36f + beatPulse * 0.58f).coerceIn(0f, 0.96f)),
            topLeft = Offset(left, top),
            size = Size(rectW, rectH),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
            style = Stroke(width = (1.1f + sim.beatFlash * 1.6f) * densityPx)
        )

        if (sim.beatFlash > 0.20f) {
            val rng = Random(sim.lightningSeed)
            val arcAlpha = sim.beatFlash.coerceIn(0f, 1f)
            repeat(4) { arcIdx ->
                val baseT = (arcIdx * 0.25f + rng.nextFloat() * 0.12f) % 1f
                arcPath.reset()
                for (s in 0..5) {
                    fillPerimeterPoint(baseT + s * 0.018f)
                    val jitter = if (s == 0 || s == 5) 0f else (rng.nextFloat() - 0.5f) * 9f * densityPx
                    val px = perimOut[0] + perimOut[2] * (4f * densityPx + kotlin.math.abs(jitter))
                    val py = perimOut[1] + perimOut[3] * (4f * densityPx + kotlin.math.abs(jitter))
                    if (s == 0) arcPath.moveTo(px, py) else arcPath.lineTo(px, py)
                }
                drawPath(
                    path = arcPath,
                    color = primaryGlow.copy(alpha = arcAlpha * 0.55f),
                    style = Stroke(width = 3.6f * densityPx, cap = StrokeCap.Round)
                )
                drawPath(
                    path = arcPath,
                    color = Color.White.copy(alpha = arcAlpha * 0.80f),
                    style = Stroke(width = 1.2f * densityPx, cap = StrokeCap.Round)
                )
            }
        }
    }
}

private fun Color.Companion.LerpCompat(a: Color, b: Color, t: Float): Color =
    androidx.compose.ui.graphics.lerp(a, b, t.coerceIn(0f, 1f))
