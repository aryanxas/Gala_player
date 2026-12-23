package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.local.TrackEntity
import com.example.model.VisualizerFrame
import com.example.ui.theme.LocalGalaAtmosphere
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val HOLD_DELAY_BEFORE_RING_MS = 140L
private const val HOLD_TRANSFORM_DURATION_MS = 1860 // 140 + 1860 = exact 2000ms hold

/**
 * Compact draggable circular song thumbnail shown in Browser mode.
 * - Bounces smoothly to the real audio beat when playing
 * - Drag anywhere across the browser viewport
 * - Quick tap expands into the horizontal mini-player bar with play/pause
 * - Hold for 2 seconds also morphs into the horizontal mini-player bar
 */
@Composable
fun BrowserBeatPlayerCircle(
    track: TrackEntity,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    visualizerFrame: VisualizerFrame,
    offsetX: Float,
    offsetY: Float,
    circleSize: Dp = 58.dp,
    onDragBy: (Offset) -> Unit,
    onTapExpandBar: () -> Unit,
    onHoldTransformToBar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val holdProgress = remember { Animatable(0f) }

    val playbackProgress = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    // Bouncy beat-driven scale pulse + subtle breathing halo
    val beatPulse = if (isPlaying) visualizerFrame.beatPulse.coerceIn(0f, 1.5f) else 0f
    val artScale by animateFloatAsState(
        targetValue = 1f + beatPulse * 0.14f,
        animationSpec = spring(
            dampingRatio = 0.44f,
            stiffness = 480f
        ),
        label = "browserBeatScale"
    )
    val haloScale by animateFloatAsState(
        targetValue = 1f + beatPulse * 0.28f,
        animationSpec = spring(
            dampingRatio = 0.50f,
            stiffness = 380f
        ),
        label = "browserBeatHaloScale"
    )
    val haloAlpha by animateFloatAsState(
        targetValue = if (isPlaying) (0.20f + beatPulse * 0.30f).coerceIn(0f, 0.55f) else 0f,
        animationSpec = tween(durationMillis = 120),
        label = "browserBeatHaloAlpha"
    )

    Box(
        modifier = modifier
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .size(circleSize)
            .pointerInput(track.fingerprint) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var movedPastSlop = false
                    var holdCompleted = false
                    var totalDrag = Offset.Zero

                    val holdJob = scope.launch {
                        holdProgress.snapTo(0f)
                        delay(HOLD_DELAY_BEFORE_RING_MS)
                        holdProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = HOLD_TRANSFORM_DURATION_MS,
                                easing = LinearEasing
                            )
                        )
                        holdCompleted = true
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onHoldTransformToBar()
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val delta = change.positionChange()
                        totalDrag += delta
                        if (!movedPastSlop && totalDrag.getDistance() > touchSlop) {
                            movedPastSlop = true
                            holdJob.cancel()
                            scope.launch { holdProgress.snapTo(0f) }
                        }
                        if (movedPastSlop && !holdCompleted) {
                            change.consume()
                            onDragBy(delta)
                        }
                    }

                    holdJob.cancel()
                    scope.launch { holdProgress.snapTo(0f) }
                    if (!movedPastSlop && !holdCompleted) {
                        onTapExpandBar()
                    }
                }
            }
            .testTag("browser_beat_player_circle"),
        contentAlignment = Alignment.Center
    ) {
        // Outer reactive beat halo
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = haloScale
                    scaleY = haloScale
                    alpha = haloAlpha
                }
                .clip(CircleShape)
                .background(atm.primary)
        )

        // Inner bouncing thumbnail disc
        Surface(
            shape = CircleShape,
            color = Color(0xFF101318),
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp)
                .graphicsLayer {
                    scaleX = artScale
                    scaleY = artScale
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .border(
                        width = 1.dp,
                        color = if (isPlaying) atm.primary.copy(alpha = 0.7f) else atm.hairline,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                TrackArtwork(
                    albumId = track.albumId,
                    title = track.title,
                    cornerRadius = 32.dp,
                    fingerprint = track.fingerprint,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            }
        }

        // Playback progress rim + 2-second hold morph ring
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = artScale
                    scaleY = artScale
                }
        ) {
            val strokePx = 2.5.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)

            // Subtle track progress arc
            if (playbackProgress > 0f) {
                drawArc(
                    color = atm.primary.copy(alpha = 0.85f),
                    startAngle = -90f,
                    sweepAngle = 360f * playbackProgress,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }

            // 2-second hold-to-expand morph ring
            val hold = holdProgress.value
            if (hold > 0.01f) {
                val holdStroke = 3.5.dp.toPx()
                drawArc(
                    color = Color.White.copy(alpha = 0.92f),
                    startAngle = -90f,
                    sweepAngle = 360f * hold,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = holdStroke, cap = StrokeCap.Round)
                )
            }
        }
    }
}

/**
 * Expanded mini-player bar shown inside Browser mode when transformed from the circle.
 * Press & hold anywhere on the bar for 2 seconds to contract back into the bouncing circle.
 */
@Composable
fun BrowserHoldToCollapseMiniBar(
    track: TrackEntity,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    visualizerFrame: VisualizerFrame,
    onExpandNowPlaying: () -> Unit,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onHoldCollapseToCircle: () -> Unit,
    swipeToChangeEnabled: Boolean = true,
    onSkipPrevious: () -> Unit = {}
) {
    val atm = LocalGalaAtmosphere.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val holdProgress = remember { Animatable(0f) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(track.fingerprint) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var moved = false
                    var holdCompleted = false
                    var totalDrag = Offset.Zero

                    val holdJob = scope.launch {
                        holdProgress.snapTo(0f)
                        delay(HOLD_DELAY_BEFORE_RING_MS)
                        holdProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = HOLD_TRANSFORM_DURATION_MS,
                                easing = LinearEasing
                            )
                        )
                        holdCompleted = true
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onHoldCollapseToCircle()
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        totalDrag += change.positionChange()
                        if (!moved && totalDrag.getDistance() > touchSlop) {
                            moved = true
                            holdJob.cancel()
                            scope.launch { holdProgress.snapTo(0f) }
                        }
                    }

                    holdJob.cancel()
                    scope.launch { holdProgress.snapTo(0f) }
                    if (holdCompleted) {
                        down.consume()
                    }
                }
            }
    ) {
        FloatingMiniPlayer(
            track = track,
            isPlaying = isPlaying,
            positionMs = positionMs,
            durationMs = durationMs,
            visualizerFrame = visualizerFrame,
            onExpand = onExpandNowPlaying,
            onPlayPause = onPlayPause,
            onSkipNext = onSkipNext,
            onToggleFavorite = onToggleFavorite,
            swipeToChangeEnabled = swipeToChangeEnabled,
            onSkipPrevious = onSkipPrevious
        )

        // Slim morph progress bar across top edge during 2-second hold
        if (holdProgress.value > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 18.dp)
                    .fillMaxWidth(holdProgress.value)
                    .height(3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(atm.primary)
            )
        }
    }
}
