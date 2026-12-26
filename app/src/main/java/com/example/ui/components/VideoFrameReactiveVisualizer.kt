package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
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
    modifier: Modifier = Modifier
) {
    val sim = remember(particleCount) { VideoFrameSimState(particleCount) }
    var frameTick by remember { mutableLongStateOf(0L) }
    val arcPath = remember { Path() }

    LaunchedEffect(isPlaying, idleParticleSpeed, maxParticleSpeed, particleDecayRate) {
        var lastNanos = 0L
        while (isActive) {
            withFrameNanos { now ->
                val dt = if (lastNanos == 0L) 0.016f
                else ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = now

                val bass = bassBeat.coerceIn(0f, 1f)
                val level = amplitude.coerceIn(0f, 1f)
                val energy = (bass * 0.75f + level * 0.25f).coerceIn(0f, 1f)

                val hitDelta = (bass - sim.prevBass).coerceAtLeast(0f)
                sim.prevBass = bass
                val isBeatSpike = hitDelta > 0.09f && bass > 0.28f

                val followRate = if (bass > sim.smoothBass) 16f else 5f
                sim.smoothBass += (bass - sim.smoothBass) * (1f - exp(-followRate * dt))

                if (isPlaying) {
                    if (isBeatSpike) {
                        sim.beatFlash = (sim.beatFlash + hitDelta * 2.5f).coerceAtMost(1f)
                        sim.particleSpeed = (sim.particleSpeed + hitDelta * 5.4f).coerceAtMost(maxParticleSpeed)
                        sim.lightningSeed = Random.nextInt(1, 100_000)
                    }
                    val targetSpeed = idleParticleSpeed + energy * (maxParticleSpeed - idleParticleSpeed) * 0.55f
                    val rate = if (targetSpeed > sim.particleSpeed) 12f else particleDecayRate
                    sim.particleSpeed += (targetSpeed - sim.particleSpeed) * (1f - exp(-rate * dt))
                } else {
                    val stopFactor = 1f - exp(-2.6f * dt)
                    sim.particleSpeed += (0f - sim.particleSpeed) * stopFactor
                }

                sim.beatFlash *= exp(-4.8f * dt)

                for (i in sim.particles.indices) {
                    val p = sim.particles[i]
                    p.outDist += p.baseSpeed * sim.particleSpeed * dt
                    if (p.outDist > 1.0f) {
                        sim.particles[i] = sim.spawnParticle(scattered = false)
                    }
                }

                frameTick = now
            }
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
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primaryGlow.copy(alpha = (0.28f + beatPulse * 0.30f) * glowScale.coerceAtMost(1.3f)),
                    primaryGlow.copy(alpha = 0.08f * glowScale.coerceAtMost(1.2f)),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = max(rectW, rectH) * 0.62f + haloSpread
            ),
            radius = max(rectW, rectH) * 0.72f + haloSpread,
            center = Offset(cx, cy)
        )

        // Soft glowing rounded rectangle aura right behind the video perimeter
        drawRoundRect(
            color = primaryGlow.copy(alpha = (0.14f + beatPulse * 0.36f).coerceIn(0f, 0.65f)),
            topLeft = Offset(left - 2f * densityPx, top - 2f * densityPx),
            size = Size(rectW + 4f * densityPx, rectH + 4f * densityPx),
            cornerRadius = CornerRadius(cornerPx + 2f * densityPx, cornerPx + 2f * densityPx),
            style = Stroke(width = (5f + beatPulse * 9f) * densityPx * glowScale.coerceIn(0.5f, 1.3f))
        )

        // Helper mapping perimeter progress t (0..1) -> point + outward unit normal
        fun perimeterPoint(t: Float): Triple<Float, Float, Offset> {
            val wrapped = ((t % 1f) + 1f) % 1f
            val side = (wrapped * 4f).toInt().coerceIn(0, 3)
            val local = (wrapped * 4f) - side
            val pad = cornerPx * 0.55f
            return when (side) {
                0 -> { // Top edge
                    val x = left + pad + local * (rectW - pad * 2f)
                    Triple(x, top, Offset(0f, -1f))
                }
                1 -> { // Right edge
                    val y = top + pad + local * (rectH - pad * 2f)
                    Triple(right, y, Offset(1f, 0f))
                }
                2 -> { // Bottom edge
                    val x = right - pad - local * (rectW - pad * 2f)
                    Triple(x, bottom, Offset(0f, 1f))
                }
                else -> { // Left edge
                    val y = bottom - pad - local * (rectH - pad * 2f)
                    Triple(left, y, Offset(-1f, 0f))
                }
            }
        }

        // 2. Outward-drifting bokeh orbs & ember sparks (beat-speed physics + streaks)
        val travelMax = insetPx * 1.35f + 22f * densityPx
        val streakFactor = ((sim.particleSpeed - 1.05f).coerceAtLeast(0f) * 3.8f).coerceAtMost(14f)
        for (p in sim.particles) {
            val (bx, by, normal) = perimeterPoint(p.perimeterT)
            val dist = p.outDist * travelMax
            val px = bx + normal.x * dist
            val py = by + normal.y * dist
            val fade = (1f - p.outDist).coerceIn(0f, 1f)
            val alpha = (p.alpha * fade * (0.72f + beatPulse * 0.5f)).coerceIn(0f, 1f)
            val rPx = p.radiusDp * densityPx * (1f + beatPulse * 0.22f)

            if (p.isSpark && streakFactor > 0.5f) {
                val tailLen = rPx * (1.2f + streakFactor * 0.55f)
                val x0 = px - normal.x * tailLen
                val y0 = py - normal.y * tailLen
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
        for (i in 0 until totalBars) {
            val edgeIdx = i / barsPerEdge
            val inEdge = i % barsPerEdge
            val tEdge = (inEdge + 0.5f) / barsPerEdge
            val tPerim = (edgeIdx + tEdge) / 4f
            val (bx, by, normal) = perimeterPoint(tPerim)
            // Mirror FFT bins smoothly across each edge for balanced visual symmetry
            val mirrorIdx = if (inEdge < barsPerEdge / 2) inEdge else (barsPerEdge - 1 - inEdge)
            val bandIdx = (mirrorIdx * 4 + edgeIdx) % max(1, fftBands.size)
            val bandVal = if (fftBands.isNotEmpty()) {
                fftBands[bandIdx].coerceIn(0f, 1f)
            } else {
                beatPulse
            }
            val barLen = (3.5f * densityPx) + (bandVal * 0.85f + beatPulse * 0.25f) * maxBarLen
            val startOff = 2.5f * densityPx
            drawLine(
                color = primaryGlow.copy(alpha = (0.38f + bandVal * 0.62f).coerceIn(0f, 1f)),
                start = Offset(bx + normal.x * startOff, by + normal.y * startOff),
                end = Offset(bx + normal.x * (startOff + barLen), by + normal.y * (startOff + barLen)),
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
                    val (bx, by, normal) = perimeterPoint(baseT + s * 0.018f)
                    val jitter = if (s == 0 || s == 5) 0f else (rng.nextFloat() - 0.5f) * 9f * densityPx
                    val px = bx + normal.x * (4f * densityPx + kotlin.math.abs(jitter))
                    val py = by + normal.y * (4f * densityPx + kotlin.math.abs(jitter))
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
