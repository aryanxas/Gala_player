package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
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

    Canvas(modifier = modifier) {
        val bands = frame.bands
        when (style) {
            VisualizerStyle.BARS -> drawSpectrumBars(
                bands = bands,
                primary = atm.primary,
                secondary = atm.secondary,
                beatPulse = frame.beatPulse,
                glow = atm.glowPrimary,
                glowBoost = glowBoost,
                bounceMul = bounceMul,
                isPlaying = isPlaying
            )
            VisualizerStyle.WAVE -> drawMirrorWave(
                bands = bands,
                primary = atm.primary,
                secondary = atm.secondary,
                beatPulse = frame.beatPulse,
                glow = atm.glowPrimary,
                glowBoost = glowBoost,
                bounceMul = bounceMul,
                rms = frame.rmsEnergy
            )
            VisualizerStyle.HORIZON -> drawBeatHorizon(
                bands = bands,
                primary = atm.primary,
                secondary = atm.secondary,
                beatPulse = frame.beatPulse,
                glow = atm.glowPrimary,
                glowBoost = glowBoost,
                bounceMul = bounceMul
            )
            VisualizerStyle.HALO -> drawRadialHalo(
                bands = bands,
                primary = atm.primary,
                secondary = atm.secondary,
                beatPulse = frame.beatPulse,
                bassEnergy = frame.bassEnergy,
                glow = atm.glowPrimary,
                glowBoost = glowBoost,
                bounceMul = bounceMul
            )
            VisualizerStyle.WALL_ECG_3D -> drawMirrorWave(
                bands = frame.bands64,
                primary = atm.primary,
                secondary = atm.secondary,
                beatPulse = frame.beatPulse,
                glow = atm.glowPrimary,
                glowBoost = glowBoost,
                bounceMul = bounceMul,
                rms = frame.rmsEnergy
            )
            VisualizerStyle.NEON_MATRIX -> drawBeatHorizon(
                bands = frame.bands64,
                primary = atm.primary,
                secondary = atm.secondary,
                beatPulse = frame.beatPulse,
                glow = atm.glowPrimary,
                glowBoost = glowBoost,
                bounceMul = bounceMul
            )
            VisualizerStyle.IRIS_PULSE -> drawRadialHalo(
                bands = frame.bands64,
                primary = atm.primary,
                secondary = atm.secondary,
                beatPulse = frame.beatPulse,
                bassEnergy = frame.bassEnergy,
                glow = atm.glowPrimary,
                glowBoost = glowBoost,
                bounceMul = bounceMul
            )
        }
    }
}

private fun DrawScope.drawSpectrumBars(
    bands: FloatArray,
    primary: Color,
    secondary: Color,
    beatPulse: Float,
    glow: Color,
    glowBoost: Float,
    bounceMul: Float,
    isPlaying: Boolean
) {
    val barCount = bands.size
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
            brush = Brush.verticalGradient(
                colors = listOf(Color.White.copy(alpha = (0.35f + beatPulse * 0.35f).coerceAtMost(0.75f)), primary, secondary),
                startY = top,
                endY = baseY
            ),
            topLeft = Offset(x, top),
            size = Size(barW, barH),
            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
        )
    }
}

private fun DrawScope.drawMirrorWave(
    bands: FloatArray,
    primary: Color,
    secondary: Color,
    beatPulse: Float,
    glow: Color,
    glowBoost: Float,
    bounceMul: Float,
    rms: Float
) {
    val midY = size.height / 2f
    val amp = size.height * 0.44f * (0.9f + beatPulse * 0.22f * bounceMul)
    val topPath = Path()
    val bottomPath = Path()
    val fillPath = Path()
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
    val brush = Brush.horizontalGradient(listOf(secondary, primary, Color.White.copy(alpha = 0.85f), primary, secondary))
    drawPath(topPath, brush = brush, style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round))
    drawPath(bottomPath, brush = brush, alpha = 0.65f, style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round))
}

private fun DrawScope.drawBeatHorizon(
    bands: FloatArray,
    primary: Color,
    secondary: Color,
    beatPulse: Float,
    glow: Color,
    glowBoost: Float,
    bounceMul: Float
) {
    val baseY = size.height * 0.78f
    val maxLift = size.height * 0.68f
    val crestPath = Path()
    val fillPath = Path().apply { moveTo(0f, baseY) }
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
        brush = Brush.horizontalGradient(listOf(secondary, primary, Color.White.copy(alpha = 0.85f), primary, secondary)),
        style = Stroke(width = (2.4.dp.toPx() + beatPulse * 1.4.dp.toPx()), cap = StrokeCap.Round)
    )
    drawLine(
        brush = Brush.horizontalGradient(listOf(Color.Transparent, primary.copy(alpha = 0.7f), secondary.copy(alpha = 0.7f), Color.Transparent)),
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
    beatPulse: Float,
    bassEnergy: Float,
    glow: Color,
    glowBoost: Float,
    bounceMul: Float
) {
    val center = Offset(size.width / 2f, size.height / 2f)
    val baseR = size.minDimension * 0.365f + beatPulse * size.minDimension * 0.018f * bounceMul
    val maxSpike = size.minDimension * 0.135f * (0.85f + 0.25f * bounceMul)

    // Breathing obsidian-cyan outer glow
    if (glowBoost > 0.2f) {
        drawCircle(
            brush = Brush.radialGradient(
                listOf(
                    glow.copy(alpha = ((0.28f + bassEnergy * 0.24f + beatPulse * 0.22f) * glowBoost).coerceAtMost(0.68f)),
                    Color.Transparent
                )
            ),
            radius = baseR + maxSpike * (0.95f + beatPulse * 0.50f * bounceMul),
            center = center
        )
    }

    // Crisp inner cyan track ring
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
        val spikeLen = mag * maxSpike + beatPulse * 9f * bounceMul
        val start = Offset(
            center.x + (cos(angle) * baseR).toFloat(),
            center.y + (sin(angle) * baseR).toFloat()
        )
        val end = Offset(
            center.x + (cos(angle) * (baseR + spikeLen)).toFloat(),
            center.y + (sin(angle) * (baseR + spikeLen)).toFloat()
        )
        drawLine(
            brush = Brush.linearGradient(
                listOf(primary, secondary, Color.White.copy(alpha = (mag * 0.65f).coerceAtMost(0.75f))),
                start = start,
                end = end
            ),
            start = start,
            end = end,
            strokeWidth = 2.6.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}
