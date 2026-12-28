package com.example.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

internal const val AUTO_SCROLL_MIN_FORWARD = 0.1f
internal const val AUTO_SCROLL_MAX_FORWARD = 3.0f
internal const val AUTO_SCROLL_REVERSE = -1.0f
internal const val AUTO_SCROLL_NEUTRAL_NOTCH = 0.75f
internal const val AUTO_SCROLL_NEUTRAL_DEADZONE = 0.035f

private val AutoScrollPillBg = Color(0xFF12171D).copy(alpha = 0.90f)
private val AutoScrollPillBorder = Color.White.copy(alpha = 0.15f)
private val AutoScrollCyan = Color(0xFF29C5F6)
private val AutoScrollTrackBg = Color.White.copy(alpha = 0.12f)
private const val AUTO_SCROLL_IDLE_DIM_MS = 2_600L

/**
 * Converts a normalized vertical pointer position (`0f` = top, `1f` = bottom)
 * into a quantized auto-scroll speed:
 * - Upper ~75% (`0f .. notch - deadzone`): `3.0x` down to `0.1x`
 * - Neutral notch band (`notch ± deadzone`): `0f` (`0x`)
 * - Lower ~25% (`notch + deadzone .. 1f`): single discrete reverse mode `-1.0f` (`-1x`)
 */
internal fun autoScrollFractionToSpeed(fractionFromTop: Float): Float {
    val f = fractionFromTop.coerceIn(0f, 1f)
    val posBottom = AUTO_SCROLL_NEUTRAL_NOTCH - AUTO_SCROLL_NEUTRAL_DEADZONE
    val negTop = AUTO_SCROLL_NEUTRAL_NOTCH + AUTO_SCROLL_NEUTRAL_DEADZONE
    return when {
        f > negTop -> AUTO_SCROLL_REVERSE
        f >= posBottom -> 0f
        else -> {
            val t = ((posBottom - f) / posBottom).coerceIn(0f, 1f)
            val raw = AUTO_SCROLL_MIN_FORWARD + t * (AUTO_SCROLL_MAX_FORWARD - AUTO_SCROLL_MIN_FORWARD)
            (round(raw * 10f) / 10f).coerceIn(AUTO_SCROLL_MIN_FORWARD, AUTO_SCROLL_MAX_FORWARD)
        }
    }
}

/**
 * Converts speed multiplier into fill ratio for the bi-directional vertical slider:
 * - `speed > 0`: `0.04f .. 1f` upward from the neutral notch
 * - `speed == 0`: `0f`
 * - `speed < 0`: `-1f` (fills the entire lower reverse segment)
 */
internal fun autoScrollSpeedToFillFraction(speed: Float): Float {
    return when {
        speed < -0.05f -> -1f
        abs(speed) <= 0.05f -> 0f
        else -> {
            val norm = ((speed - AUTO_SCROLL_MIN_FORWARD) /
                (AUTO_SCROLL_MAX_FORWARD - AUTO_SCROLL_MIN_FORWARD)).coerceIn(0f, 1f)
            0.05f + norm * 0.95f
        }
    }
}

internal fun formatAutoScrollSpeed(speed: Float): String {
    return when {
        speed < -0.05f -> "-1x"
        abs(speed) <= 0.05f -> "0x"
        else -> String.format(Locale.US, "%.1fx", speed.coerceIn(AUTO_SCROLL_MIN_FORWARD, AUTO_SCROLL_MAX_FORWARD))
    }
}

private fun speedZone(speed: Float): Int = when {
    speed < -0.05f -> -1
    abs(speed) <= 0.05f -> 0
    else -> 1
}

/**
 * Sleek vertical volume-style auto-scroll pill docked to the right edge of the reader.
 * Features:
 * - Dark translucent capsule (`#12171D` @ 90%) with 1dp light border (`rgba(255,255,255,0.15)`)
 * - Crisp bold speed readout at top (`0.8x`, `0x`, `-1x`)
 * - Bi-directional track: upper 75% forward (`0.1x..3.0x`), neutral `0x` notch, lower 25% reverse (`-1x`)
 * - Play/Pause toggle preserving speed + cyan Close (`X`) button
 * - Smooth drag/tap, haptic & visual snap at zero, and idle auto-dimming during active reading
 */
@Composable
internal fun VerticalAutoScrollPill(
    speed: Float,
    paused: Boolean,
    onSpeedChange: (Float) -> Unit,
    onTogglePause: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val latestSpeed by rememberUpdatedState(speed)
    val latestOnSpeedChange by rememberUpdatedState(onSpeedChange)
    var isDragging by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var isIdleDimmed by remember { mutableStateOf(false) }
    var notchPulseTarget by remember { mutableFloatStateOf(0f) }
    var lastZone by remember { mutableIntStateOf(speedZone(speed)) }

    // Keep opacity full while paused, stopped at 0x, or interacting; gently dim while actively reading.
    val isActivelyReading = !paused && abs(speed) > 0.05f
    LaunchedEffect(interactionTick, isDragging, isActivelyReading) {
        isIdleDimmed = false
        if (!isDragging && isActivelyReading) {
            delay(AUTO_SCROLL_IDLE_DIM_MS)
            isIdleDimmed = true
        }
    }

    // Pulse neutral notch briefly whenever crossing into/out of 0x or -1x.
    LaunchedEffect(speed) {
        val nextZone = speedZone(speed)
        if (nextZone != lastZone) {
            if (nextZone == 0 || lastZone == 0 || nextZone != lastZone) {
                notchPulseTarget = 1f
                delay(180)
                notchPulseTarget = 0f
            }
            lastZone = nextZone
        }
    }

    val pillAlpha by animateFloatAsState(
        targetValue = if (isIdleDimmed) 0.42f else 1.0f,
        animationSpec = tween(durationMillis = if (isIdleDimmed) 380 else 120),
        label = "autoScrollPillAlpha"
    )

    val rawFill = autoScrollSpeedToFillFraction(speed)
    val animatedFill by animateFloatAsState(
        targetValue = rawFill,
        animationSpec = if (isDragging) {
            spring(dampingRatio = 1f, stiffness = Spring.StiffnessHigh)
        } else {
            spring(dampingRatio = 0.78f, stiffness = 520f)
        },
        label = "autoScrollFill"
    )

    val notchPulse by animateFloatAsState(
        targetValue = notchPulseTarget,
        animationSpec = tween(durationMillis = 160),
        label = "autoScrollNotchPulse"
    )

    val isZero = abs(speed) <= 0.05f
    val isReverse = speed < -0.05f
    val speedLabel = formatAutoScrollSpeed(speed)

    Surface(
        modifier = modifier
            .width(52.dp)
            .graphicsLayer { alpha = pillAlpha }
            .testTag("auto_scroll_pill"),
        shape = RoundedCornerShape(999.dp),
        color = AutoScrollPillBg,
        border = BorderStroke(width = 1.dp, color = AutoScrollPillBorder),
        shadowElevation = 14.dp
    ) {
        Column(
            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top speed readout
            Text(
                text = speedLabel,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = (-0.2).sp,
                    fontFeatureSettings = "tnum"
                ),
                color = if (paused) Color.White.copy(alpha = 0.65f) else Color.White,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .testTag("auto_scroll_speed_label")
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Bi-directional vertical volume-style slider track
            Box(
                modifier = Modifier
                    .width(48.dp)
                    .height(176.dp)
                    .semantics {
                        contentDescription = "Auto-scroll speed slider, $speedLabel"
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            current = speed.coerceIn(AUTO_SCROLL_REVERSE, AUTO_SCROLL_MAX_FORWARD),
                            range = AUTO_SCROLL_REVERSE..AUTO_SCROLL_MAX_FORWARD
                        )
                    }
                    .testTag("auto_scroll_track")
                    .pointerInput(Unit) {
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val verticalPad = 6.dp.toPx()
                        val usableH = (h - verticalPad * 2f).coerceAtLeast(1f)
                        var currentZone = speedZone(latestSpeed)

                        fun applyY(yPx: Float) {
                            val fraction = ((yPx - verticalPad) / usableH).coerceIn(0f, 1f)
                            val nextSpeed = autoScrollFractionToSpeed(fraction)
                            val nextZone = speedZone(nextSpeed)
                            if (nextZone != currentZone) {
                                // Subtle detent tick when snapping across zero or into reverse (-1x).
                                if (nextZone == 0 || currentZone == 0 || (nextZone == -1 && currentZone == 1)) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                                currentZone = nextZone
                            }
                            latestOnSpeedChange(nextSpeed)
                        }

                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            isDragging = true
                            interactionTick++
                            currentZone = speedZone(latestSpeed)
                            applyY(down.position.y)
                            down.consume()

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                applyY(change.position.y)
                                change.consume()
                            }
                            isDragging = false
                            interactionTick++
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val vPad = 6.dp.toPx()
                    val usableHeight = (size.height - vPad * 2f).coerceAtLeast(1f)
                    val centerX = size.width / 2f
                    val trackWidth = 10.dp.toPx()
                    val trackLeft = centerX - trackWidth / 2f
                    val trackRadius = CornerRadius(trackWidth / 2f, trackWidth / 2f)
                    val notchY = vPad + usableHeight * AUTO_SCROLL_NEUTRAL_NOTCH
                    val trackBottom = vPad + usableHeight

                    // Base track capsule
                    drawRoundRect(
                        color = AutoScrollTrackBg,
                        topLeft = Offset(trackLeft, vPad),
                        size = Size(trackWidth, usableHeight),
                        cornerRadius = trackRadius
                    )

                    val activeTint = if (paused) AutoScrollCyan.copy(alpha = 0.42f) else AutoScrollCyan
                    val glowTint = if (paused) AutoScrollCyan.copy(alpha = 0.14f) else AutoScrollCyan.copy(alpha = 0.34f)
                    val fill = animatedFill

                    if (fill > 0.005f) {
                        // Positive forward scroll zone (fills upward from neutral notch)
                        val maxPosHeight = (notchY - vPad).coerceAtLeast(1f)
                        val fillHeight = (maxPosHeight * fill.coerceIn(0f, 1f)).coerceAtLeast(4.dp.toPx())
                        val fillTop = (notchY - fillHeight).coerceAtLeast(vPad)

                        // Soft cyan glow behind filled segment
                        val glowWidth = trackWidth + 8.dp.toPx()
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(glowTint, glowTint.copy(alpha = 0.08f)),
                                startY = fillTop,
                                endY = notchY
                            ),
                            topLeft = Offset(centerX - glowWidth / 2f, fillTop - 2.dp.toPx()),
                            size = Size(glowWidth, fillHeight + 3.dp.toPx()),
                            cornerRadius = CornerRadius(glowWidth / 2f, glowWidth / 2f)
                        )

                        // Crisp glowing cyan core bar
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    activeTint,
                                    activeTint.copy(alpha = if (paused) 0.38f else 0.78f)
                                ),
                                startY = fillTop,
                                endY = notchY
                            ),
                            topLeft = Offset(trackLeft, fillTop),
                            size = Size(trackWidth, fillHeight),
                            cornerRadius = trackRadius
                        )

                        // Bright leading cap pill at current speed level
                        if (!paused) {
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.85f),
                                topLeft = Offset(centerX - 3.dp.toPx(), fillTop + 2.dp.toPx()),
                                size = Size(6.dp.toPx(), 2.dp.toPx()),
                                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                            )
                        }
                    } else if (fill < -0.005f) {
                        // Single discrete negative reverse scroll zone (-1x) below neutral notch
                        val negStrength = abs(fill).coerceIn(0f, 1f)
                        val fullNegHeight = (trackBottom - notchY).coerceAtLeast(1f)
                        val fillHeight = (fullNegHeight * negStrength).coerceAtLeast(4.dp.toPx())
                        val fillEnd = (notchY + fillHeight).coerceAtMost(trackBottom)
                        val reverseCore = if (paused) AutoScrollCyan.copy(alpha = 0.36f) else Color(0xFF1BB7EA)
                        val glowWidth = trackWidth + 8.dp.toPx()

                        drawRoundRect(
                            color = glowTint.copy(alpha = glowTint.alpha * 0.9f),
                            topLeft = Offset(centerX - glowWidth / 2f, notchY - 1.dp.toPx()),
                            size = Size(glowWidth, (fillEnd - notchY) + 3.dp.toPx()),
                            cornerRadius = CornerRadius(glowWidth / 2f, glowWidth / 2f)
                        )
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    reverseCore.copy(alpha = if (paused) 0.34f else 0.82f),
                                    activeTint
                                ),
                                startY = notchY,
                                endY = fillEnd
                            ),
                            topLeft = Offset(trackLeft, notchY),
                            size = Size(trackWidth, (fillEnd - notchY).coerceAtLeast(1f)),
                            cornerRadius = trackRadius
                        )
                    }

                    // Zero / Neutral horizontal divider notch (snaps & glows on cross)
                    val notchHalfWidth = (trackWidth / 2f) + 6.dp.toPx() + (notchPulse * 2.5.dp.toPx())
                    val notchColor = when {
                        isZero || notchPulse > 0.1f -> AutoScrollCyan
                        isReverse -> Color.White.copy(alpha = 0.78f)
                        else -> Color.White.copy(alpha = 0.65f)
                    }
                    if (notchPulse > 0.05f || isZero) {
                        drawLine(
                            color = AutoScrollCyan.copy(alpha = 0.38f + notchPulse * 0.42f),
                            start = Offset(centerX - notchHalfWidth - 1.dp.toPx(), notchY),
                            end = Offset(centerX + notchHalfWidth + 1.dp.toPx(), notchY),
                            strokeWidth = (4.5f + notchPulse * 2f).dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    drawLine(
                        color = notchColor,
                        start = Offset(centerX - notchHalfWidth, notchY),
                        end = Offset(centerX + notchHalfWidth, notchY),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Play / Pause toggle (48dp touch target, preserves selected speed)
            IconButton(
                onClick = {
                    interactionTick++
                    onTogglePause()
                },
                modifier = Modifier.testTag("auto_scroll_play_pause_button")
            ) {
                Icon(
                    imageVector = if (paused || isZero) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = if (paused) "Resume auto scroll" else "Pause auto scroll",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }

            // Cyan Close button at bottom (48dp touch target)
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("auto_scroll_close_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close auto scroll",
                    tint = AutoScrollCyan,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
