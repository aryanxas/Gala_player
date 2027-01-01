package com.example.video

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class DoubleTapZone {
    LEFT_REWIND,
    CENTER_TOGGLE,
    RIGHT_FORWARD
}

enum class SeekDirection {
    BACKWARD,
    FORWARD
}

enum class DynamicHudKind {
    VOLUME,
    BRIGHTNESS
}

/**
 * Pure-Kotlin gesture hit-zone and seek-accumulation logic for the video player.
 */
object VideoGesturePolicy {
    const val LEFT_ZONE_RATIO = 0.34f
    const val RIGHT_ZONE_RATIO = 0.66f

    /**
     * Splits the player viewport into three generous tap zones:
     * - Left 34%: Rewind
     * - Middle 32%: Play / Pause toggle (on double-tap when controls are hidden)
     * - Right 34%: Forward
     */
    fun resolveDoubleTapZone(tapX: Float, widthPx: Float): DoubleTapZone {
        if (widthPx <= 0f) return DoubleTapZone.CENTER_TOGGLE
        val ratio = (tapX / widthPx).coerceIn(0f, 1f)
        return when {
            ratio < LEFT_ZONE_RATIO -> DoubleTapZone.LEFT_REWIND
            ratio > RIGHT_ZONE_RATIO -> DoubleTapZone.RIGHT_FORWARD
            else -> DoubleTapZone.CENTER_TOGGLE
        }
    }

    /**
     * Accumulates consecutive double-tap seek deltas seamlessly (e.g. +10s -> +20s -> +30s)
     * while resetting cleanly when direction flips or after the indicator fades out.
     */
    fun accumulateSeek(
        currentDirection: SeekDirection?,
        currentTotalSeconds: Int,
        nextDirection: SeekDirection,
        stepSeconds: Int,
        isCurrentlyActive: Boolean
    ): Pair<SeekDirection, Int> {
        val safeStep = stepSeconds.coerceAtLeast(1)
        return if (isCurrentlyActive && currentDirection == nextDirection && currentTotalSeconds > 0) {
            nextDirection to (currentTotalSeconds + safeStep)
        } else {
            nextDirection to safeStep
        }
    }
}

data class DoubleTapSeekState(
    val direction: SeekDirection = SeekDirection.FORWARD,
    val totalSeconds: Int = 10,
    val pulseId: Long = 0L,
    val visible: Boolean = false,
    val tapOffset: Offset = Offset.Zero
)

data class CenterBurstState(
    val isPlaying: Boolean = true,
    val pulseId: Long = 0L,
    val visible: Boolean = false
)

data class DynamicIslandHudState(
    val kind: DynamicHudKind = DynamicHudKind.VOLUME,
    val fraction: Float = 0.5f,
    val percent: Int = 50,
    val visible: Boolean = false,
    val pulseId: Long = 0L,
    val overscrollPush: Float = 0f,
    val boostPct: Int = 100,
    val isIncreasePulse: Boolean = false
)

/**
 * Silky, non-stuttering directional seek ripple overlay with flowing triple chevrons,
 * expanding tap-point glow, and spring-animated accumulating seconds counter (+10s -> +20s -> +30s).
 */
@Composable
fun DoubleTapSeekOverlay(
    state: DoubleTapSeekState,
    modifier: Modifier = Modifier
) {
    // Persistent alpha animatable prevents teardown/restart flicker during rapid multi-taps
    val overlayAlpha = remember { Animatable(0f) }
    val rippleProgress = remember { Animatable(1f) }
    val badgeBounce = remember { Animatable(1f) }

    LaunchedEffect(state.visible) {
        if (state.visible) {
            overlayAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing)
            )
        } else {
            overlayAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
            )
        }
    }

    LaunchedEffect(state.pulseId) {
        if (state.pulseId <= 0L) return@LaunchedEffect
        launch {
            rippleProgress.snapTo(0f)
            rippleProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
            )
        }
        launch {
            badgeBounce.snapTo(0.86f)
            badgeBounce.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.52f,
                    stiffness = 460f
                )
            )
        }
    }

    val isForward = state.direction == SeekDirection.FORWARD
    val waveTransition = rememberInfiniteTransition(label = "seekChevronWave")
    val wavePhase by waveTransition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 680, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "seekWavePhase"
    )

    if (overlayAlpha.value <= 0.005f && !state.visible) return

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha.value }
            .testTag(if (isForward) "vp_seek_overlay_forward" else "vp_seek_overlay_backward")
    ) {
        // Curved radial glow & expanding ripple ring on the active half
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val center = Offset(
                x = if (isForward) w * 0.80f else w * 0.20f,
                y = h * 0.50f
            )
            val scrimRadius = maxOf(w * 0.52f, h * 0.72f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.16f),
                        Color.Black.copy(alpha = 0.28f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = scrimRadius
                ),
                radius = scrimRadius,
                center = center
            )

            // Smooth expanding ripple from the user's tap point (or default zone center)
            val rp = rippleProgress.value
            if (rp < 0.999f) {
                val tapOrigin = if (state.tapOffset != Offset.Zero) state.tapOffset else center
                val rippleAlpha = (1f - rp) * 0.28f
                val maxR = minOf(w * 0.42f, h * 0.56f)
                val r = 24f + maxR * rp
                drawCircle(
                    color = Color.White.copy(alpha = rippleAlpha),
                    radius = r,
                    center = tapOrigin
                )
            }
        }

        // Flowing triple-chevron cluster + smooth rolling seconds counter
        Column(
            modifier = Modifier
                .align(if (isForward) Alignment.CenterEnd else Alignment.CenterStart)
                .fillMaxWidth(0.42f)
                .graphicsLayer {
                    scaleX = badgeBounce.value
                    scaleY = badgeBounce.value
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy((-12).dp)
            ) {
                val indices = if (isForward) listOf(0, 1, 2) else listOf(2, 1, 0)
                indices.forEach { waveIdx ->
                    val dist = abs(((wavePhase - waveIdx + 3f) % 3f).let { if (it > 1.5f) 3f - it else it })
                    val chevronAlpha = (1f - (dist / 1.45f)).coerceIn(0.22f, 1f)
                    val shift = (if (isForward) 1f else -1f) * (1f - chevronAlpha) * 4f
                    Icon(
                        imageVector = if (isForward) Icons.Rounded.ChevronRight else Icons.Rounded.ChevronLeft,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = chevronAlpha),
                        modifier = Modifier
                            .size(38.dp)
                            .graphicsLayer {
                                translationX = shift
                                val s = 0.88f + chevronAlpha * 0.16f
                                scaleX = s
                                scaleY = s
                            }
                    )
                }
            }

            AnimatedContent(
                targetState = state.totalSeconds,
                transitionSpec = {
                    (fadeIn(tween(150)) + slideInVertically(tween(180)) { if (isForward) it / 3 else -it / 3 })
                        .togetherWith(fadeOut(tween(110)) + slideOutVertically(tween(140)) { if (isForward) -it / 4 else it / 4 })
                        .using(SizeTransform(clip = false))
                },
                label = "seekSecondsRoll"
            ) { secs ->
                Text(
                    text = if (isForward) "+${secs} seconds" else "-${secs} seconds",
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        letterSpacing = 0.2.sp,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }
    }
}

/**
 * Sleek center Play/Pause ripple burst shown when double-tapping the middle zone
 * while video controls are hidden.
 */
@Composable
fun CenterPlayPauseBurstOverlay(
    state: CenterBurstState,
    modifier: Modifier = Modifier
) {
    val alpha = remember { Animatable(0f) }
    val scale = remember { Animatable(0.75f) }

    LaunchedEffect(state.visible, state.pulseId) {
        if (state.visible && state.pulseId > 0L) {
            launch {
                alpha.snapTo(0f)
                alpha.animateTo(1f, tween(110, easing = FastOutSlowInEasing))
            }
            launch {
                scale.snapTo(0.68f)
                scale.animateTo(
                    targetValue = 1.0f,
                    animationSpec = spring(
                        dampingRatio = 0.56f,
                        stiffness = 380f
                    )
                )
            }
        } else {
            launch {
                alpha.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
            }
            launch {
                scale.animateTo(1.18f, tween(220, easing = FastOutSlowInEasing))
            }
        }
    }

    if (alpha.value <= 0.005f && !state.visible) return

    Box(
        modifier = modifier
            .size(96.dp)
            .graphicsLayer {
                this.alpha = alpha.value
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(CircleShape)
            .background(Color(0xB80A0D14))
            .border(1.2.dp, Color.White.copy(alpha = 0.26f), CircleShape)
            .testTag("vp_center_toggle_burst"),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (state.isPlaying) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
            contentDescription = if (state.isPlaying) "Playing" else "Paused",
            tint = Color.White,
            modifier = Modifier.size(48.dp)
        )
    }
}

/**
 * Modern iPhone Dynamic Island-style floating top volume & brightness pill.
 * Expands with spring bounce physics, elastic overscroll stretch at 0%/100%,
 * icon pop feedback, and a silky luminous capsule progress bar.
 */
@Composable
fun DynamicIslandMediaHud(
    state: DynamicIslandHudState,
    modifier: Modifier = Modifier
) {
    val isVolume = state.kind == DynamicHudKind.VOLUME
    val isBoosted = isVolume && state.boostPct > 100

    // Visibility fade & vertical slide spring
    val visibilityAlpha by animateFloatAsState(
        targetValue = if (state.visible) 1f else 0f,
        animationSpec = if (state.visible) {
            tween(durationMillis = 150, easing = FastOutSlowInEasing)
        } else {
            tween(durationMillis = 260, easing = FastOutSlowInEasing)
        },
        label = "islandAlpha"
    )
    val slideY by animateDpAsState(
        targetValue = if (state.visible) 0.dp else (-28).dp,
        animationSpec = spring(
            dampingRatio = if (state.visible) 0.58f else Spring.DampingRatioNoBouncy,
            stiffness = if (state.visible) 340f else 420f
        ),
        label = "islandSlideY"
    )

    // Dynamic Island horizontal expansion with bouncy iOS overshoot
    val targetWidth = when {
        !state.visible -> 124.dp
        state.percent >= 100 || isBoosted -> 282.dp
        else -> 264.dp
    }
    val pillWidth by animateDpAsState(
        targetValue = targetWidth,
        animationSpec = spring(
            dampingRatio = 0.52f,
            stiffness = 340f
        ),
        label = "islandWidth"
    )
    val pillHeight by animateDpAsState(
        targetValue = if (state.visible) 46.dp else 32.dp,
        animationSpec = spring(
            dampingRatio = 0.58f,
            stiffness = 360f
        ),
        label = "islandHeight"
    )

    // Smooth capsule fill bar
    val animatedFraction by animateFloatAsState(
        targetValue = state.fraction.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 380f
        ),
        label = "islandFill"
    )

    // Rubber-band overscroll when pushing past 100% or below 0%
    val overscrollAnim by animateFloatAsState(
        targetValue = state.overscrollPush.coerceIn(-1f, 1f),
        animationSpec = spring(
            dampingRatio = 0.45f,
            stiffness = 360f
        ),
        label = "islandOverscroll"
    )

    // Per-step spring bounce pulse when volume/brightness increases or changes
    val bounceScaleX = remember { Animatable(1f) }
    val bounceScaleY = remember { Animatable(1f) }
    val iconPop = remember { Animatable(1f) }

    LaunchedEffect(state.pulseId) {
        if (state.pulseId <= 0L) return@LaunchedEffect
        val boost = if (state.isIncreasePulse) 1f else 0.6f
        launch {
            bounceScaleX.snapTo(1f + 0.055f * boost)
            bounceScaleX.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.42f, stiffness = 400f)
            )
        }
        launch {
            bounceScaleY.snapTo(1f + 0.085f * boost)
            bounceScaleY.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.44f, stiffness = 420f)
            )
        }
        launch {
            iconPop.snapTo(if (state.isIncreasePulse) 1.24f else 0.86f)
            iconPop.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.46f, stiffness = 460f)
            )
        }
    }

    if (visibilityAlpha <= 0.005f && !state.visible) return

    val rubberStretchX = 1f + abs(overscrollAnim) * 0.07f
    val rubberSquashY = 1f - abs(overscrollAnim) * 0.04f
    val rubberShiftY = -overscrollAnim * 5f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(top = 10.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Surface(
            shape = CircleShape,
            color = Color(0xF2090B10),
            modifier = Modifier
                .width(pillWidth)
                .height(pillHeight)
                .graphicsLayer {
                    alpha = visibilityAlpha
                    translationY = slideY.toPx() + rubberShiftY
                    scaleX = bounceScaleX.value * rubberStretchX
                    scaleY = bounceScaleY.value * rubberSquashY
                }
                .shadow(
                    elevation = 18.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.7f),
                    spotColor = if (isBoosted) Color(0xFFF59E0B).copy(alpha = 0.35f)
                    else if (isVolume) Color(0xFF60A5FA).copy(alpha = 0.32f)
                    else Color(0xFFFBBF24).copy(alpha = 0.28f)
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.26f),
                            Color.White.copy(alpha = 0.07f)
                        )
                    ),
                    shape = CircleShape
                )
                .testTag(if (isVolume) "vp_dynamic_volume_hud" else "vp_dynamic_brightness_hud")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val hudIcon = when {
                    !isVolume -> Icons.Rounded.Brightness6
                    state.percent <= 0 -> Icons.Rounded.VolumeOff
                    state.percent < 45 -> Icons.Rounded.VolumeDown
                    else -> Icons.Rounded.VolumeUp
                }
                val accentColor = when {
                    !isVolume -> Color(0xFFFDE68A)
                    isBoosted -> Color(0xFFFBBF24)
                    state.percent <= 0 -> Color.White.copy(alpha = 0.55f)
                    else -> Color.White
                }
                Icon(
                    imageVector = hudIcon,
                    contentDescription = if (isVolume) "Volume" else "Brightness",
                    tint = accentColor,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer {
                            scaleX = iconPop.value
                            scaleY = iconPop.value
                        }
                )

                // Capsule fill bar with subtle glowing sheen
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(9.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .drawBehind {
                            val fillW = (size.width * animatedFraction).coerceIn(0f, size.width)
                            if (fillW > 0f) {
                                val gradColors = when {
                                    !isVolume -> listOf(Color(0xFFF59E0B), Color(0xFFFEF08A))
                                    isBoosted -> listOf(Color(0xFFF59E0B), Color(0xFFFDE047))
                                    else -> listOf(Color(0xFF93C5FD), Color.White)
                                }
                                drawRoundRect(
                                    brush = Brush.horizontalGradient(
                                        colors = gradColors,
                                        startX = 0f,
                                        endX = fillW.coerceAtLeast(1f)
                                    ),
                                    topLeft = Offset.Zero,
                                    size = Size(fillW, size.height),
                                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                                )
                                // Crisp top gloss highlight like iOS capsule bars
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.36f),
                                    topLeft = Offset(1f, 0.5f),
                                    size = Size((fillW - 2f).coerceAtLeast(0f), size.height * 0.34f),
                                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                                )
                            }
                        }
                )

                val readout = if (isBoosted) "${state.boostPct}%" else "${state.percent}%"
                Text(
                    text = readout,
                    color = accentColor,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1
                )
            }
        }
    }
}
