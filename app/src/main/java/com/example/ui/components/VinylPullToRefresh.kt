package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.model.AtmosphereMode
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.LocalGlassTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Overlay-only pull-to-refresh container.
 * Content remains completely stationary while ONLY the sleek floating glass reload pill
 * (spinning orbital vinyl ring + subtle label) glides smoothly down from under the top bar.
 */
@Composable
fun VinylPullToRefreshContainer(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
    refreshingLabel: String = "Refreshing…",
    pullLabel: String = "Pull to refresh",
    releaseLabel: String = "Release to refresh",
    content: @Composable BoxScope.() -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    val glassTokens = LocalGlassTokens.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val triggerDistancePx = with(density) { 78.dp.toPx() }
    val restOffsetPx = with(density) { 64.dp.toPx() }
    val maxPullPx = with(density) { 116.dp.toPx() }

    val pullOffset = remember { Animatable(0f) }
    val latestIsRefreshing by androidx.compose.runtime.rememberUpdatedState(isRefreshing)
    var triggeredHaptic by remember { mutableStateOf(false) }
    var isLocalSpinActive by remember { mutableStateOf(false) }
    var refreshStartMs by remember { mutableStateOf(0L) }
    var spinAngle by remember { mutableFloatStateOf(0f) }
    var orbitPhase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            isLocalSpinActive = true
            refreshStartMs = System.currentTimeMillis()
            pullOffset.animateTo(
                targetValue = restOffsetPx,
                animationSpec = spring(dampingRatio = 0.70f, stiffness = Spring.StiffnessMediumLow)
            )
        } else if (isLocalSpinActive) {
            val elapsed = System.currentTimeMillis() - refreshStartMs
            val minSpinMs = 780L
            if (elapsed < minSpinMs) {
                delay(minSpinMs - elapsed)
            }
            isLocalSpinActive = false
            triggeredHaptic = false
            pullOffset.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow)
            )
        } else if (pullOffset.value > 0f) {
            triggeredHaptic = false
            pullOffset.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow)
            )
        }
    }

    LaunchedEffect(isLocalSpinActive) {
        if (!isLocalSpinActive) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { ns ->
                if (lastNs != 0L) {
                    val dt = (ns - lastNs) / 1_000_000_000f
                    spinAngle = (spinAngle + dt * 320f) % 360f
                    orbitPhase = (orbitPhase + dt * 2.4f) % (2f * PI.toFloat())
                }
                lastNs = ns
            }
        }
    }

    val nestedScrollConnection = remember(isLocalSpinActive) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (latestIsRefreshing || isLocalSpinActive) return Offset.Zero
                if (available.y < 0f && pullOffset.value > 0f) {
                    val newOffset = (pullOffset.value + available.y).coerceAtLeast(0f)
                    val consumedY = newOffset - pullOffset.value
                    scope.launch { pullOffset.snapTo(newOffset) }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (latestIsRefreshing || isLocalSpinActive) return Offset.Zero
                if (available.y > 0f) {
                    val current = pullOffset.value
                    val resistance = (1f - (current / (maxPullPx * 1.32f))).coerceIn(0.20f, 0.72f)
                    val next = (current + available.y * resistance).coerceIn(0f, maxPullPx)
                    if (!triggeredHaptic && next >= triggerDistancePx) {
                        triggeredHaptic = true
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    } else if (triggeredHaptic && next < triggerDistancePx * 0.86f) {
                        triggeredHaptic = false
                    }
                    val delta = next - current
                    if (delta > 0f) {
                        scope.launch {
                            pullOffset.snapTo(next)
                            spinAngle = (spinAngle + delta * 2.1f) % 360f
                            orbitPhase = (orbitPhase + delta * 0.045f) % (2f * PI.toFloat())
                        }
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (latestIsRefreshing || isLocalSpinActive) return Velocity.Zero
                val current = pullOffset.value
                if (current >= triggerDistancePx) {
                    isLocalSpinActive = true
                    refreshStartMs = System.currentTimeMillis()
                    scope.launch {
                        pullOffset.animateTo(
                            targetValue = restOffsetPx,
                            animationSpec = spring(dampingRatio = 0.70f, stiffness = Spring.StiffnessMediumLow)
                        )
                    }
                    onRefresh()
                    scope.launch {
                        delay(2_200L)
                        if (!latestIsRefreshing && isLocalSpinActive) {
                            isLocalSpinActive = false
                            triggeredHaptic = false
                            pullOffset.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow)
                            )
                        }
                    }
                    return available
                } else if (current > 0f) {
                    triggeredHaptic = false
                    scope.launch {
                        pullOffset.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow)
                        )
                    }
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    val currentOffset = pullOffset.value
    val progress = (currentOffset / triggerDistancePx).coerceIn(0f, 1.25f)
    val engaged = isLocalSpinActive || currentOffset >= triggerDistancePx
    val pillShape = RoundedCornerShape(50)
    val pillFill = lerpColor(
        glassTokens.bottomNavFill.copy(alpha = 1f),
        atm.primary,
        if (atm.mode == AtmosphereMode.OLED_NEON) 0.12f else 0.16f
    ).copy(alpha = (glassTokens.bottomNavFill.alpha + 0.18f).coerceIn(0.46f, 0.86f))

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .nestedScroll(nestedScrollConnection)
    ) {
        // Stationary scrolling content (does NOT shift down)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(0f),
            content = content
        )

        // ONLY the sleek frosted glass reload animation glides smoothly down
        if (currentOffset > 2f || isLocalSpinActive) {
            val topInsetPx = with(density) { topInset.toPx() }
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(2f)
                    .graphicsLayer {
                        val slide = progress.coerceIn(0f, 1f)
                        val overscrollBounce = ((currentOffset - restOffsetPx).coerceAtLeast(0f)) * 0.42f
                        translationY = topInsetPx - 48.dp.toPx() + (restOffsetPx * slide) + overscrollBounce
                        val s = 0.72f + (0.28f * slide)
                        scaleX = s
                        scaleY = s
                        alpha = (slide * 1.15f).coerceIn(0f, 1f)
                    }
                    .clip(pillShape)
                    .background(pillFill, pillShape)
                    .border(
                        width = 0.9.dp,
                        brush = Brush.verticalGradient(
                            listOf(
                                if (engaged) atm.primary.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.28f),
                                Color.White.copy(alpha = 0.10f)
                            )
                        ),
                        shape = pillShape
                    )
                    .padding(start = 10.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                OrbitalReloadGlyph(
                    angleDegrees = spinAngle,
                    orbitPhase = orbitPhase,
                    progress = progress.coerceIn(0f, 1f),
                    engaged = engaged,
                    isSpinning = isLocalSpinActive,
                    primaryColor = atm.primary,
                    glowColor = atm.glowPrimary,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = when {
                        isLocalSpinActive -> refreshingLabel
                        engaged -> releaseLabel
                        else -> pullLabel
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        letterSpacing = 0.2.sp
                    ),
                    color = if (engaged) atm.primary else glassTokens.textPrimary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun OrbitalReloadGlyph(
    angleDegrees: Float,
    orbitPhase: Float,
    progress: Float,
    engaged: Boolean,
    isSpinning: Boolean,
    primaryColor: Color,
    glowColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outerR = size.minDimension * 0.44f
        val innerR = size.minDimension * 0.22f

        if (engaged || isSpinning) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glowColor.copy(alpha = 0.38f), Color.Transparent),
                    center = center,
                    radius = outerR * 1.38f
                ),
                radius = outerR * 1.38f,
                center = center
            )
        }

        // Subtle track ring
        drawCircle(
            color = Color.White.copy(alpha = 0.14f),
            radius = outerR,
            center = center,
            style = Stroke(width = 2.dp.toPx())
        )

        // Sweeping progress / spinning dual arcs
        val arcSize = Size(outerR * 2f, outerR * 2f)
        val arcTopLeft = Offset(center.x - outerR, center.y - outerR)
        val sweep = if (isSpinning) 108f else (36f + progress * 220f).coerceAtMost(290f)
        rotate(degrees = angleDegrees, pivot = center) {
            drawArc(
                color = primaryColor,
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
            )
            if (isSpinning) {
                drawArc(
                    color = primaryColor.copy(alpha = 0.42f),
                    startAngle = 90f,
                    sweepAngle = 72f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            // Bright orbiting spark dot
            val rad = (-90f + sweep) * (PI / 180.0)
            drawCircle(
                color = Color.White,
                radius = 2.0.dp.toPx(),
                center = Offset(
                    x = center.x + (cos(rad) * outerR).toFloat(),
                    y = center.y + (sin(rad) * outerR).toFloat()
                )
            )
        }

        // Center pulsing vinyl core dot
        val pulse = if (isSpinning) 1f + sin(orbitPhase) * 0.16f else (0.72f + progress * 0.28f)
        drawCircle(
            color = if (engaged) primaryColor else Color.White.copy(alpha = 0.72f),
            radius = innerR * pulse,
            center = center
        )
        drawCircle(
            color = Color(0xFF060A10),
            radius = innerR * 0.38f,
            center = center
        )
    }
}
