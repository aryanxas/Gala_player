package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.model.AtmosphereMode
import com.example.model.VisualizerFrame
import com.example.model.VisualizerStyle
import com.example.ui.theme.LocalGalaAtmosphere
import kotlin.math.PI
import kotlin.math.cos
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

    Canvas(modifier = modifier) {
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
            VisualizerStyle.WAVE -> drawMirrorWave(
                bands = bands,
                primary = atm.primary,
                lineBrush = lineBrush,
                topPath = pathA,
                bottomPath = pathB,
                fillPath = pathC,
                beatPulse = frame.beatPulse,
                glow = atm.glowPrimary,
                glowBoost = glowBoost,
                bounceMul = bounceMul,
                rms = frame.rmsEnergy
            )
            VisualizerStyle.HORIZON -> drawBeatHorizon(
                bands = bands,
                primary = atm.primary,
                lineBrush = lineBrush,
                horizonLineBrush = horizonLineBrush,
                crestPath = pathA,
                fillPath = pathB,
                beatPulse = frame.beatPulse,
                glow = atm.glowPrimary,
                glowBoost = glowBoost,
                bounceMul = bounceMul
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
            VisualizerStyle.NEON_MATRIX -> drawBeatHorizon(
                bands = frame.bands64,
                primary = atm.primary,
                lineBrush = lineBrush,
                horizonLineBrush = horizonLineBrush,
                crestPath = pathA,
                fillPath = pathB,
                beatPulse = frame.beatPulse,
                glow = atm.glowPrimary,
                glowBoost = glowBoost,
                bounceMul = bounceMul
            )
            VisualizerStyle.SHARINGAN,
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

private fun DrawScope.drawMirrorWave(
    bands: FloatArray,
    primary: Color,
    lineBrush: Brush,
    topPath: Path,
    bottomPath: Path,
    fillPath: Path,
    beatPulse: Float,
    glow: Color,
    glowBoost: Float,
    bounceMul: Float,
    rms: Float
) {
    if (bands.isEmpty()) return
    val midY = size.height / 2f
    val amp = size.height * 0.44f * (0.9f + beatPulse * 0.22f * bounceMul)
    topPath.reset()
    bottomPath.reset()
    fillPath.reset()
    val stepX = size.width / (bands.size - 1).coerceAtLeast(1)

    for (i in bands.indices) {
        val x = i * stepX
        val value = (bands[i] * amp).coerceAtLeast(2f)
        if (i == 0) {
            topPath.moveTo(x, midY - value)
            bottomPath.moveTo(x, midY + value)
            fillPath.moveTo(x, midY - value)
        } else {
            val prevX = (i - 1) * stepX
            val ctrlX = (prevX + x) / 2f
            val prevVal = (bands[i - 1] * amp).coerceAtLeast(2f)
            topPath.cubicTo(ctrlX, midY - prevVal, ctrlX, midY - value, x, midY - value)
            bottomPath.cubicTo(ctrlX, midY + prevVal, ctrlX, midY + value, x, midY + value)
            fillPath.cubicTo(ctrlX, midY - prevVal, ctrlX, midY - value, x, midY - value)
        }
    }
    for (i in bands.indices.reversed()) {
        val x = i * stepX
        val value = (bands[i] * amp).coerceAtLeast(2f)
        fillPath.lineTo(x, midY + value)
    }
    fillPath.close()

    drawPath(
        path = fillPath,
        color = glow.copy(alpha = ((0.14f + rms * 0.14f) * glowBoost).coerceAtMost(0.38f))
    )
    drawLine(
        color = primary.copy(alpha = 0.28f + rms * 0.25f),
        start = Offset(0f, midY),
        end = Offset(size.width, midY),
        strokeWidth = 1.dp.toPx()
    )
    drawPath(topPath, brush = lineBrush, style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round))
    drawPath(bottomPath, brush = lineBrush, alpha = 0.65f, style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round))
}

private fun DrawScope.drawBeatHorizon(
    bands: FloatArray,
    primary: Color,
    lineBrush: Brush,
    horizonLineBrush: Brush,
    crestPath: Path,
    fillPath: Path,
    beatPulse: Float,
    glow: Color,
    glowBoost: Float,
    bounceMul: Float
) {
    if (bands.isEmpty()) return
    val baseY = size.height * 0.78f
    val maxLift = size.height * 0.68f
    crestPath.reset()
    fillPath.reset()
    fillPath.moveTo(0f, baseY)
    val stepX = size.width / (bands.size - 1).coerceAtLeast(1)

    for (i in bands.indices) {
        val x = i * stepX
        val lift = (bands[i] * maxLift * (0.85f + beatPulse * 0.30f * bounceMul))
        val y = (baseY - lift).coerceAtLeast(2f)
        if (i == 0) {
            crestPath.moveTo(x, y)
            fillPath.lineTo(x, y)
        } else {
            val prevX = (i - 1) * stepX
            val prevY = (baseY - (bands[i - 1] * maxLift * (0.85f + beatPulse * 0.30f * bounceMul))).coerceAtLeast(2f)
            val ctrlX = (prevX + x) / 2f
            crestPath.cubicTo(ctrlX, prevY, ctrlX, y, x, y)
            fillPath.cubicTo(ctrlX, prevY, ctrlX, y, x, y)
        }
    }
    fillPath.lineTo(size.width, size.height)
    fillPath.lineTo(0f, size.height)
    fillPath.close()

    drawPath(
        path = fillPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                primary.copy(alpha = ((0.38f + beatPulse * 0.24f) * glowBoost).coerceAtMost(0.75f)),
                glow.copy(alpha = (0.14f * glowBoost).coerceAtMost(0.35f)),
                Color.Transparent
            ),
            startY = 0f,
            endY = size.height
        )
    )
    drawPath(
        path = crestPath,
        brush = lineBrush,
        style = Stroke(width = (2.4.dp.toPx() + beatPulse * 1.4.dp.toPx()), cap = StrokeCap.Round)
    )
    drawLine(
        brush = horizonLineBrush,
        start = Offset(0f, baseY),
        end = Offset(size.width, baseY),
        strokeWidth = (1.5.dp.toPx() + beatPulse * 1.5.dp.toPx()),
        cap = StrokeCap.Round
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
