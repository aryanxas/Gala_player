package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.example.model.AtmosphereMode
import com.example.model.VisualizerFrame
import com.example.model.VisualizerStyle
import com.example.ui.theme.LocalGalaAtmosphere
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

@Composable
fun BeatVisualizer(
    frame: VisualizerFrame,
    style: VisualizerStyle,
    isPlaying: Boolean,
    bounce: Float = 1.15f,
    glowIntensity: Float = 1.0f,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val baseGlow = if (atm.mode == AtmosphereMode.OLED_NEON) 1.35f else 1.0f
    val glowBoost = (baseGlow * glowIntensity).coerceIn(0.15f, 2.2f)
    val bounceMul = bounce.coerceIn(0.2f, 2.0f)

    val pathA = remember { Path() }
    val pathB = remember { Path() }
    val pathC = remember { Path() }
    val lineBrush = remember(atm.primary, atm.secondary) {
        Brush.horizontalGradient(listOf(atm.secondary, atm.primary, Color.White.copy(alpha = 0.85f), atm.primary, atm.secondary))
    }
    val barBrush = remember(atm.primary, atm.secondary) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.65f), atm.primary, atm.secondary))
    }
    val horizonLineBrush = remember(atm.primary, atm.secondary) {
        Brush.horizontalGradient(listOf(Color.Transparent, atm.primary.copy(alpha = 0.7f), atm.secondary.copy(alpha = 0.7f), Color.Transparent))
    }
    val haloGlowBrush = remember(atm.glowPrimary) {
        Brush.radialGradient(listOf(atm.glowPrimary, Color.Transparent))
    }

    val ribbonEdgeMask = remember {
        Brush.horizontalGradient(
            0.0f to Color.Transparent,
            0.05f to Color.White,
            0.95f to Color.White,
            1.0f to Color.Transparent
        )
    }

    val ribbonPhase = if (style == VisualizerStyle.RIBBON && isPlaying) {
        val transition = rememberInfiniteTransition(label = "ribbonWavePhase")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = (PI * 2.0).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "ribbonPhaseValue"
        )
        animated
    } else {
        0f
    }

    Canvas(
        modifier = modifier.graphicsLayer {
            // Offscreen buffer enables clean 5% left/right DstIn alpha fade mask
            compositingStrategy = CompositingStrategy.Offscreen
        }
    ) {
        val bands = frame.bands
        when (style) {
            VisualizerStyle.BARS -> drawSpectrumBars(
                bands = bands,
                primary = atm.primary,
                barBrush = barBrush,
                beatPulse = frame.beatPulse,
                glow = atm.glowPrimary,
                glowBoost = glowBoost,
                bounceMul = bounceMul,
                isPlaying = isPlaying
            )
            VisualizerStyle.RIBBON -> drawSymmetricRibbonWave(
                bands = if (frame.bands64.isNotEmpty()) frame.bands64 else bands,
                topPath = pathA,
                bottomPath = pathB,
                fillPath = pathC,
                edgeMaskBrush = ribbonEdgeMask,
                beatPulse = frame.beatPulse,
                bassEnergy = frame.bassEnergy,
                rms = frame.rmsEnergy,
                glowBoost = glowBoost,
                bounceMul = bounceMul,
                isPlaying = isPlaying,
                phase = ribbonPhase
            )
            VisualizerStyle.HALO -> drawRadialHalo(
                bands = bands,
                primary = atm.primary,
                secondary = atm.secondary,
                haloGlowBrush = haloGlowBrush,
                beatPulse = frame.beatPulse,
                bassEnergy = frame.bassEnergy,
                glowBoost = glowBoost,
                bounceMul = bounceMul
            )
            VisualizerStyle.FULL_SIMPLE -> Unit
            VisualizerStyle.MADARA -> drawRadialHalo(
                bands = frame.bands64,
                primary = Color(0xFFFF1A1A),
                secondary = Color(0xFF990000),
                haloGlowBrush = null,
                beatPulse = frame.beatPulse,
                bassEnergy = frame.bassEnergy,
                glowBoost = glowBoost,
                bounceMul = bounceMul
            )
        }
    }
}

private fun DrawScope.drawSpectrumBars(
    bands: FloatArray,
    primary: Color,
    barBrush: Brush,
    beatPulse: Float,
    glow: Color,
    glowBoost: Float,
    bounceMul: Float,
    isPlaying: Boolean
) {
    val barCount = bands.size
    if (barCount == 0) return
    val gap = 3.2.dp.toPx()
    val totalGap = gap * (barCount - 1)
    val barW = ((size.width - totalGap) / barCount).coerceAtLeast(2f)
    val baseY = size.height * 0.90f
    val maxH = size.height * 0.80f

    for (i in 0 until barCount) {
        val raw = if (isPlaying) bands[i].coerceIn(0.05f, 1f) else (bands[i] * 0.45f).coerceAtLeast(0.04f)
        val punched = (raw * (0.92f + beatPulse * 0.24f * bounceMul)).coerceIn(0.04f, 1f)
        val barH = (maxH * punched).coerceAtLeast(3.dp.toPx())
        val x = i * (barW + gap)
        val top = (baseY - barH).coerceAtLeast(0f)

        if (punched > 0.20f && glowBoost > 0.25f) {
            drawRoundRect(
                color = glow.copy(alpha = (punched * 0.26f * glowBoost).coerceAtMost(0.55f)),
                topLeft = Offset(x - 1.5f, top - 2f),
                size = Size(barW + 3f, barH + 4f),
                cornerRadius = CornerRadius(barW, barW)
            )
        }

        drawRoundRect(
            brush = barBrush,
            topLeft = Offset(x, top),
            size = Size(barW, barH),
            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
        )
        // Bright peak cap accent without allocating a Shader per bar
        drawRoundRect(
            color = Color.White.copy(alpha = (0.28f + beatPulse * 0.35f).coerceAtMost(0.75f)),
            topLeft = Offset(x, top),
            size = Size(barW, (barW * 0.9f).coerceAtMost(barH)),
            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
        )
    }
}

private fun DrawScope.drawSymmetricRibbonWave(
    bands: FloatArray,
    topPath: Path,
    bottomPath: Path,
    fillPath: Path,
    edgeMaskBrush: Brush,
    beatPulse: Float,
    bassEnergy: Float,
    rms: Float,
    glowBoost: Float,
    bounceMul: Float,
    isPlaying: Boolean,
    phase: Float
) {
    val w = size.width
    val h = size.height
    if (w <= 1f || h <= 1f) return

    val midY = h * 0.5f
    val centerX = w * 0.5f
    val halfSamples = 20
    val totalSamples = halfSamples * 2 + 1
    val stepX = w / (totalSamples - 1)
    val maxAmp = h * 0.44f

    val energyScale = if (isPlaying) {
        (0.18f + rms * 0.88f + beatPulse * 0.34f * bounceMul).coerceIn(0.04f, 1.35f)
    } else {
        0.0f
    }

    // Build exact right-half profile (index 0 = exact center bass peak -> index halfSamples = flat edge)
    val rightAmpPrimary = FloatArray(halfSamples + 1)
    val rightAmpEcho = FloatArray(halfSamples + 1)
    val srcLen = bands.size.coerceAtLeast(1)

    for (k in 0..halfSamples) {
        val t = k.toFloat() / halfSamples.toFloat() // 0 at center, 1 at edge
        // Smooth bell envelope tapering energy down to 0 at edges
        val envelope = cos(t * (PI.toFloat() * 0.5f)).pow(1.65f)

        val freqIdx = (t * (srcLen - 1)).toInt().coerceIn(0, srcLen - 1)
        val prevIdx = (freqIdx - 1).coerceIn(0, srcLen - 1)
        val nextIdx = (freqIdx + 1).coerceIn(0, srcLen - 1)
        val smoothedBand = (bands[prevIdx] * 0.25f + bands[freqIdx] * 0.5f + bands[nextIdx] * 0.25f)

        // Anchor bass & primary beat strongly at the exact horizontal center
        val centerBassBoost = (1f - t).pow(2.4f) * (bassEnergy * 0.65f + beatPulse * 0.55f)
        val ripple = sin(t * 7.2f - phase * 1.4f) * 0.08f * envelope * rms
        val primaryRaw = (smoothedBand * 0.82f + centerBassBoost + ripple).coerceAtLeast(0f)

        rightAmpPrimary[k] = if (isPlaying) {
            (primaryRaw * envelope * maxAmp * energyScale).coerceIn(0f, maxAmp)
        } else {
            0f
        }

        // Secondary slightly wider, gentler phase echo wave behind primary
        val echoEnvelope = cos(t * (PI.toFloat() * 0.5f)).pow(1.18f)
        val echoIdx = ((t * 0.82f) * (srcLen - 1)).toInt().coerceIn(0, srcLen - 1)
        val echoRipple = sin(t * 5.2f - phase * 0.95f + 1.1f) * 0.10f * echoEnvelope * rms
        val echoRaw = (bands[echoIdx] * 0.68f + centerBassBoost * 0.72f + echoRipple).coerceAtLeast(0f)
        rightAmpEcho[k] = if (isPlaying) {
            (echoRaw * echoEnvelope * maxAmp * energyScale * 0.92f).coerceIn(0f, maxAmp * 0.98f)
        } else {
            0f
        }
    }

    // Mirror horizontally: left half (0..halfSamples-1) is exact reflection of right half
    val fullPrimary = FloatArray(totalSamples)
    val fullEcho = FloatArray(totalSamples)
    for (i in 0 until totalSamples) {
        val distFromCenter = kotlin.math.abs(i - halfSamples)
        fullPrimary[i] = rightAmpPrimary[distFromCenter]
        fullEcho[i] = rightAmpEcho[distFromCenter]
    }
    // Slight 3-tap final smoothing pass for liquid organic spline transitions
    val smoothPrimary = FloatArray(totalSamples)
    val smoothEcho = FloatArray(totalSamples)
    for (i in 0 until totalSamples) {
        val pL = fullPrimary[(i - 1).coerceAtLeast(0)]
        val pC = fullPrimary[i]
        val pR = fullPrimary[(i + 1).coerceAtMost(totalSamples - 1)]
        smoothPrimary[i] = pL * 0.22f + pC * 0.56f + pR * 0.22f

        val eL = fullEcho[(i - 1).coerceAtLeast(0)]
        val eC = fullEcho[i]
        val eR = fullEcho[(i + 1).coerceAtMost(totalSamples - 1)]
        smoothEcho[i] = eL * 0.24f + eC * 0.52f + eR * 0.24f
    }
    // Exact symmetry guarantee and flat edge anchor
    smoothPrimary[0] = 0f
    smoothPrimary[totalSamples - 1] = 0f
    smoothEcho[0] = 0f
    smoothEcho[totalSamples - 1] = 0f

    val peakPrimary = smoothPrimary.maxOrNull() ?: 0f
    val peakEcho = smoothEcho.maxOrNull() ?: 0f

    fun buildMirroredRibbonPaths(amps: FloatArray) {
        topPath.reset()
        bottomPath.reset()
        fillPath.reset()

        val n = amps.size
        // High-tension Catmull-Rom -> cubic Bezier spline control points
        val tension = 0.28f
        topPath.moveTo(0f, midY - amps[0])
        bottomPath.moveTo(0f, midY + amps[0])
        fillPath.moveTo(0f, midY - amps[0])

        for (i in 0 until n - 1) {
            val x0 = (i - 1).coerceAtLeast(0) * stepX
            val x1 = i * stepX
            val x2 = (i + 1) * stepX
            val x3 = (i + 2).coerceAtMost(n - 1) * stepX

            val a0 = amps[(i - 1).coerceAtLeast(0)]
            val a1 = amps[i]
            val a2 = amps[i + 1]
            val a3 = amps[(i + 2).coerceAtMost(n - 1)]

            val c1x = x1 + (x2 - x0) * tension * 0.5f
            val c2x = x2 - (x3 - x1) * tension * 0.5f
            val c1Amp = (a1 + (a2 - a0) * tension * 0.5f).coerceAtLeast(0f)
            val c2Amp = (a2 - (a3 - a1) * tension * 0.5f).coerceAtLeast(0f)

            topPath.cubicTo(c1x, midY - c1Amp, c2x, midY - c2Amp, x2, midY - a2)
            bottomPath.cubicTo(c1x, midY + c1Amp, c2x, midY + c2Amp, x2, midY + a2)
            fillPath.cubicTo(c1x, midY - c1Amp, c2x, midY - c2Amp, x2, midY - a2)
        }

        // Return along mirrored lower contour to form closed organic ribbon
        for (i in n - 1 downTo 1) {
            val x0 = (i + 1).coerceAtMost(n - 1) * stepX
            val x1 = i * stepX
            val x2 = (i - 1) * stepX
            val x3 = (i - 2).coerceAtLeast(0) * stepX

            val a0 = amps[(i + 1).coerceAtMost(n - 1)]
            val a1 = amps[i]
            val a2 = amps[i - 1]
            val a3 = amps[(i - 2).coerceAtLeast(0)]

            val c1x = x1 + (x2 - x0) * tension * 0.5f
            val c2x = x2 - (x3 - x1) * tension * 0.5f
            val c1Amp = (a1 + (a2 - a0) * tension * 0.5f).coerceAtLeast(0f)
            val c2Amp = (a2 - (a3 - a1) * tension * 0.5f).coerceAtLeast(0f)

            fillPath.cubicTo(c1x, midY + c1Amp, c2x, midY + c2Amp, x2, midY + a2)
        }
        fillPath.close()
    }

    // 1. Secondary wider echo ribbon behind primary wave (opacity ~0.35)
    if (peakEcho > 1.0f) {
        buildMirroredRibbonPaths(smoothEcho)
        val echoFill = Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = 0.08f),
            0.5f to Color.White.copy(alpha = 0.02f),
            1.0f to Color.White.copy(alpha = 0.08f),
            startY = (midY - peakEcho).coerceAtLeast(0f),
            endY = (midY + peakEcho).coerceAtMost(h)
        )
        drawPath(path = fillPath, brush = echoFill)
        drawPath(
            path = topPath,
            color = Color.White.copy(alpha = 0.35f),
            style = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = bottomPath,
            color = Color.White.copy(alpha = 0.35f),
            style = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }

    // 2. Primary four-way symmetrical ribbon wave
    buildMirroredRibbonPaths(smoothPrimary)
    if (peakPrimary > 0.75f) {
        val fillTop = (midY - peakPrimary).coerceAtLeast(0f)
        val fillBottom = (midY + peakPrimary).coerceAtMost(h)
        val glassFill = Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = 0.22f),
            0.5f to Color.White.copy(alpha = 0.04f),
            1.0f to Color.White.copy(alpha = 0.22f),
            startY = fillTop,
            endY = fillBottom
        )
        drawPath(path = fillPath, brush = glassFill)

        // Subtle outer soft glow under luminous white stroke
        val glowAlpha = (0.20f * glowBoost).coerceIn(0.08f, 0.36f)
        drawPath(
            path = topPath,
            color = Color.White.copy(alpha = glowAlpha),
            style = Stroke(width = 5.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = bottomPath,
            color = Color.White.copy(alpha = glowAlpha),
            style = Stroke(width = 5.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Crisp luminous white top & bottom contour strokes (~1.75dp / 0.85 alpha)
        drawPath(
            path = topPath,
            color = Color.White.copy(alpha = 0.85f),
            style = Stroke(width = 1.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = bottomPath,
            color = Color.White.copy(alpha = 0.85f),
            style = Stroke(width = 1.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }

    // 3. Sleek luminous horizontal center baseline (stays glowing even when silent/idle)
    val baseGlowAlpha = if (isPlaying) 0.16f + beatPulse * 0.12f else 0.18f
    drawLine(
        color = Color.White.copy(alpha = baseGlowAlpha.coerceAtMost(0.32f)),
        start = Offset(0f, midY),
        end = Offset(w, midY),
        strokeWidth = 4.dp.toPx(),
        cap = StrokeCap.Round
    )
    drawLine(
        color = Color.White.copy(alpha = if (isPlaying) 0.50f else 0.65f),
        start = Offset(0f, midY),
        end = Offset(w, midY),
        strokeWidth = 1.2.dp.toPx(),
        cap = StrokeCap.Round
    )
    // Subtle center energy node
    if (isPlaying && beatPulse > 0.08f) {
        drawCircle(
            color = Color.White.copy(alpha = (0.16f * beatPulse * glowBoost).coerceAtMost(0.35f)),
            radius = (4.dp.toPx() + beatPulse * 6.dp.toPx()),
            center = Offset(centerX, midY)
        )
    }

    // 4. Tapered 5% horizontal fade-in/fade-out edge mask so baseline dissolves seamlessly
    drawRect(
        brush = edgeMaskBrush,
        size = size,
        blendMode = BlendMode.DstIn
    )
}

private fun DrawScope.drawRadialHalo(
    bands: FloatArray,
    primary: Color,
    secondary: Color,
    haloGlowBrush: Brush?,
    beatPulse: Float,
    bassEnergy: Float,
    glowBoost: Float,
    bounceMul: Float
) {
    if (bands.isEmpty()) return
    val center = Offset(size.width / 2f, size.height / 2f)
    val baseR = size.minDimension * 0.365f + beatPulse * size.minDimension * 0.018f * bounceMul
    val maxSpike = size.minDimension * 0.135f * (0.85f + 0.25f * bounceMul)
    val strokeW = 2.6.dp.toPx()

    // Breathing obsidian-cyan outer glow
    if (glowBoost > 0.2f) {
        val glowAlpha = ((0.28f + bassEnergy * 0.24f + beatPulse * 0.22f) * glowBoost).coerceAtMost(0.68f)
        val glowR = baseR + maxSpike * (0.95f + beatPulse * 0.50f * bounceMul)
        if (haloGlowBrush != null) {
            drawCircle(
                brush = haloGlowBrush,
                radius = glowR,
                center = center,
                alpha = glowAlpha
            )
        } else {
            drawCircle(
                color = primary.copy(alpha = glowAlpha * 0.38f),
                radius = glowR,
                center = center
            )
        }
    }

    // Crisp inner track ring
    drawCircle(
        color = primary.copy(alpha = (0.38f + beatPulse * 0.35f).coerceAtMost(0.85f)),
        radius = baseR - 2.dp.toPx(),
        center = center,
        style = Stroke(width = 1.6.dp.toPx())
    )

    val spokes = 60
    for (i in 0 until spokes) {
        val norm = i.toFloat() / spokes
        val mirrored = if (norm < 0.5f) norm * 2f else (1f - norm) * 2f
        val bandIdx = (mirrored * bands.lastIndex).toInt().coerceIn(0, bands.lastIndex)
        val mag = bands[bandIdx].coerceIn(0.06f, 1f)
        val angle = norm * 2.0 * PI - PI / 2.0
        val ca = cos(angle).toFloat()
        val sa = sin(angle).toFloat()
        val spikeLen = mag * maxSpike + beatPulse * 9f * bounceMul
        val endR = baseR + spikeLen
        val start = Offset(center.x + ca * baseR, center.y + sa * baseR)
        val end = Offset(center.x + ca * endR, center.y + sa * endR)
        drawLine(
            color = if (i % 2 == 0) primary else secondary,
            start = start,
            end = end,
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
        if (mag > 0.35f) {
            drawCircle(
                color = Color.White.copy(alpha = (mag * 0.65f).coerceAtMost(0.75f)),
                radius = strokeW * 0.55f,
                center = end
            )
        }
    }
}
