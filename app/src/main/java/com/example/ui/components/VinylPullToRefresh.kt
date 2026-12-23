package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.ui.theme.LocalGalaAtmosphere
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Cozy music-app pull-to-refresh container.
 * Pulling down gently reveals a minimalist vinyl disc peeking from behind the header,
 * snaps magnetically into place when past the trigger threshold, spins smoothly at
 * authentic 33⅓ RPM while syncing, and slides neatly back behind the header on finish.
 */
@Composable
fun VinylPullToRefreshContainer(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val triggerDistancePx = with(density) { 82.dp.toPx() }
    val restHeightPx = with(density) { 68.dp.toPx() }
    val maxPullPx = with(density) { 126.dp.toPx() }

    val pullOffset = remember { Animatable(0f) }
    var triggeredHaptic by remember { mutableStateOf(false) }
    var isLocalSpinActive by remember { mutableStateOf(false) }
    var refreshStartMs by remember { mutableStateOf(0L) }
    var discAngle by remember { mutableFloatStateOf(0f) }

    // Magnetic snap & graceful minimum spin duration so ultra-fast syncs feel smooth and intentional
    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            isLocalSpinActive = true
            refreshStartMs = System.currentTimeMillis()
            pullOffset.animateTo(
                targetValue = restHeightPx,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
            )
        } else if (isLocalSpinActive) {
            val elapsed = System.currentTimeMillis() - refreshStartMs
            val minSpinMs = 950L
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

    // Authentic 33⅓ RPM continuous spin while active (33.333 / 60 * 360 = 200°/sec)
    LaunchedEffect(isLocalSpinActive) {
        if (!isLocalSpinActive) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { ns ->
                if (lastNs != 0L) {
                    val deltaSec = (ns - lastNs) / 1_000_000_000f
                    discAngle = (discAngle + deltaSec * 200f) % 360f
                }
                lastNs = ns
            }
        }
    }

    val nestedScrollConnection = remember(isRefreshing, isLocalSpinActive) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (isRefreshing || isLocalSpinActive) return Offset.Zero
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
                if (isRefreshing || isLocalSpinActive) return Offset.Zero
                if (available.y > 0f) {
                    // Cozy soft elastic resistance curve
                    val current = pullOffset.value
                    val resistance = (1f - (current / (maxPullPx * 1.35f))).coerceIn(0.22f, 0.72f)
                    val next = (current + available.y * resistance).coerceIn(0f, maxPullPx)
                    if (!triggeredHaptic && next >= triggerDistancePx) {
                        triggeredHaptic = true
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    } else if (triggeredHaptic && next < triggerDistancePx * 0.88f) {
                        triggeredHaptic = false
                    }
                    val delta = next - current
                    if (delta > 0f) {
                        scope.launch {
                            pullOffset.snapTo(next)
                            discAngle = (discAngle + delta * 1.35f) % 360f
                        }
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (isRefreshing || isLocalSpinActive) return Velocity.Zero
                val current = pullOffset.value
                if (current >= triggerDistancePx) {
                    isLocalSpinActive = true
                    refreshStartMs = System.currentTimeMillis()
                    scope.launch {
                        pullOffset.animateTo(
                            targetValue = restHeightPx,
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
                        )
                    }
                    onRefresh()
                    // Safety auto-settle if parent does not flip isRefreshing immediately
                    scope.launch {
                        delay(2_200L)
                        if (!isRefreshing && isLocalSpinActive) {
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
    val revealProgress = (currentOffset / restHeightPx).coerceIn(0f, 1.3f)
    val armEngaged = isLocalSpinActive || currentOffset >= triggerDistancePx

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .nestedScroll(nestedScrollConnection)
    ) {
        // Minimalist 33 RPM Vinyl Disc tucked directly behind the header edge
        if (currentOffset > 1f || isLocalSpinActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(with(density) { (restHeightPx + 14.dp.toPx()).toDp() })
                    .graphicsLayer {
                        val slideRatio = revealProgress.coerceIn(0f, 1f)
                        translationY = (currentOffset - restHeightPx) * 0.88f - (1f - slideRatio) * 18f
                        alpha = slideRatio.coerceIn(0f, 1f)
                    }
                    .zIndex(0f),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    MinimalVinylDisc(
                        angleDegrees = discAngle,
                        armEngaged = armEngaged,
                        primaryColor = atm.primary,
                        glowColor = atm.glowPrimary,
                        modifier = Modifier.size(46.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        AnimatedVisibility(
                            visible = true,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            Text(
                                text = when {
                                    isLocalSpinActive -> "Syncing library…"
                                    currentOffset >= triggerDistancePx -> "Release to spin"
                                    else -> "Pull to sync"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (armEngaged) atm.primary else atm.textSecondary
                            )
                        }
                        Text(
                            text = if (isLocalSpinActive) "33⅓ RPM" else "Device storage",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                letterSpacing = 0.8.sp
                            ),
                            color = atm.textTertiary
                        )
                    }
                }
            }
        }

        // Scrollable Content slides smoothly down to reveal the vinyl disc
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = currentOffset }
                .zIndex(1f),
            content = content
        )
    }
}

@Composable
private fun MinimalVinylDisc(
    angleDegrees: Float,
    armEngaged: Boolean,
    primaryColor: Color,
    glowColor: Color,
    modifier: Modifier = Modifier
) {
    val armAngle by remember { mutableStateOf(Animatable(if (armEngaged) 18f else 0f)) }
    LaunchedEffect(armEngaged) {
        armAngle.animateTo(
            targetValue = if (armEngaged) 18f else 0f,
            animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow)
        )
    }

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.45f

        // Soft ambient cyan halo when engaged
        if (armEngaged) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glowColor.copy(alpha = 0.42f), Color.Transparent)
                ),
                radius = radius * 1.32f,
                center = center
            )
        }

        // Rotating vinyl platter
        rotate(degrees = angleDegrees, pivot = center) {
            // Deep obsidian vinyl body
            drawCircle(
                color = Color(0xFF0A0F14),
                radius = radius,
                center = center
            )

            // Crisp outer rim
            drawCircle(
                color = primaryColor.copy(alpha = if (armEngaged) 0.55f else 0.25f),
                radius = radius,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            // Delicate concentric record grooves
            for (step in listOf(0.84f, 0.73f, 0.62f, 0.51f)) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.11f),
                    radius = radius * step,
                    center = center,
                    style = Stroke(width = 0.6.dp.toPx())
                )
            }

            // Diagonal glossy vinyl light sheen arcs so 33 RPM spin is unmistakably readable
            val arcRect = Size(radius * 1.50f, radius * 1.50f)
            val arcTopLeft = Offset(center.x - radius * 0.75f, center.y - radius * 0.75f)
            drawArc(
                color = Color.White.copy(alpha = 0.22f),
                startAngle = -55f,
                sweepAngle = 36f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcRect,
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = primaryColor.copy(alpha = 0.28f),
                startAngle = 125f,
                sweepAngle = 36f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcRect,
                style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round)
            )

            // Minimalist solid cyan center label
            drawCircle(
                color = primaryColor,
                radius = radius * 0.36f,
                center = center
            )

            // Crisp rotating index dot on the label to track RPM visually
            val dotAngle = -PI / 4.0
            val dotR = radius * 0.22f
            drawCircle(
                color = Color(0xFF04080C),
                radius = 1.7.dp.toPx(),
                center = Offset(
                    x = center.x + (cos(dotAngle) * dotR).toFloat(),
                    y = center.y + (sin(dotAngle) * dotR).toFloat()
                )
            )

            // Tiny obsidian spindle hole
            drawCircle(
                color = Color(0xFF04080C),
                radius = radius * 0.11f,
                center = center
            )
        }

        // Cozy minimalist tonearm needle pivoting gently onto the groove while spinning
        val pivot = Offset(center.x + radius * 0.92f, center.y - radius * 0.85f)
        rotate(degrees = armAngle.value, pivot = pivot) {
            val tip = Offset(center.x + radius * 0.62f, center.y + radius * 0.18f)
            drawLine(
                color = if (armEngaged) Color.White else Color.White.copy(alpha = 0.55f),
                start = pivot,
                end = tip,
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = primaryColor,
                radius = 2.dp.toPx(),
                center = pivot
            )
        }
    }
}
