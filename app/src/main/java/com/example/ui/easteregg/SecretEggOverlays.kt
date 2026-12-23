package com.example.ui.easteregg

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.VisualizerFrame
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Renders the active secret visual-only cosmic / DJ takeover overlay.
 * Zero sound effects and zero vibrations are ever emitted here.
 */
@Composable
fun SecretEggOverlayHost(
    controller: SecretEggController,
    visualizerFrame: VisualizerFrame,
    trackTitle: String?,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    onTogglePlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val mode = controller.activeMode
    val isActive = mode != SecretEggMode.NONE

    BackHandler(enabled = isActive && mode != SecretEggMode.PROTOCOL_69) {
        controller.clear()
    }

    AnimatedVisibility(
        visible = isActive,
        enter = fadeIn(tween(320)),
        exit = fadeOut(tween(260)),
        modifier = modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (mode) {
                SecretEggMode.SUPERNOVA -> SupernovaOverlay(
                    visualizerFrame = visualizerFrame,
                    triggerCount = controller.triggerCount
                )
                SecretEggMode.DJ_BOOTH -> DjBoothLaserOverlay(
                    visualizerFrame = visualizerFrame
                )
                SecretEggMode.COSMOS_WARP -> HyperspaceWarpOverlay(
                    visualizerFrame = visualizerFrame,
                    isPlaying = isPlaying
                )
                SecretEggMode.PROTOCOL_69 -> Protocol69Overlay(
                    visualizerFrame = visualizerFrame,
                    triggerCount = controller.triggerCount
                )
                SecretEggMode.SCRATCH_DECK -> CosmicScratchDeckOverlay(
                    visualizerFrame = visualizerFrame,
                    trackTitle = trackTitle,
                    isPlaying = isPlaying,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    onTogglePlayPause = onTogglePlayPause,
                    onSeek = onSeek
                )
                SecretEggMode.NONE -> Unit
            }

            // Minimal unobtrusive exit button in top-right corner (hidden for THE 69 Effect, controlled in Studio)
            if (mode != SecretEggMode.PROTOCOL_69) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.52f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(top = 10.dp, end = 12.dp)
                        .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                ) {
                    IconButton(
                        onClick = { controller.clear() },
                        modifier = Modifier.testTag("secret_egg_exit_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Exit visual mode",
                            tint = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

private data class StarSeed(
    val x: Float,
    val y: Float,
    val radius: Float,
    val speed: Float,
    val phase: Float,
    val isCyan: Boolean
)

private data class WarpRay(
    val angle: Float,
    val offset: Float,
    val speed: Float,
    val width: Float,
    val isPrimary: Boolean
)

@Composable
private fun SupernovaOverlay(
    visualizerFrame: VisualizerFrame,
    triggerCount: Int
) {
    val stars = remember {
        val rng = Random(2026)
        List(72) {
            StarSeed(
                x = rng.nextFloat(),
                y = rng.nextFloat(),
                radius = 1.1f + rng.nextFloat() * 2.6f,
                speed = 0.006f + rng.nextFloat() * 0.018f,
                phase = rng.nextFloat() * 6.28f,
                isCyan = rng.nextFloat() > 0.45f
            )
        }
    }
    val shockwave = remember { Animatable(0f) }
    LaunchedEffect(triggerCount) {
        shockwave.snapTo(0f)
        shockwave.animateTo(1f, animationSpec = tween(1400))
    }

    var timeSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            timeSec += ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
            last = now
        }
    }

    val bass = visualizerFrame.bassEnergy
    val beat = visualizerFrame.beatPulse

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val center = Offset(w * 0.5f, h * 0.42f)

        // Breathing ultraviolet & cyan aurora clouds
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF8B5CF6).copy(alpha = 0.22f + bass * 0.16f),
                    Color.Transparent
                ),
                center = Offset(w * 0.25f + sin(timeSec * 0.4f) * 40f, h * 0.28f),
                radius = w * 0.85f
            ),
            radius = w * 0.85f,
            center = Offset(w * 0.25f + sin(timeSec * 0.4f) * 40f, h * 0.28f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF00E5FF).copy(alpha = 0.16f + beat * 0.14f),
                    Color.Transparent
                ),
                center = Offset(w * 0.78f + cos(timeSec * 0.35f) * 35f, h * 0.62f),
                radius = w * 0.75f
            ),
            radius = w * 0.75f,
            center = Offset(w * 0.78f + cos(timeSec * 0.35f) * 35f, h * 0.62f)
        )

        // Drifting starfield
        stars.forEach { s ->
            val sx = ((s.x + timeSec * s.speed * 0.35f) % 1f) * w
            val sy = ((s.y - timeSec * s.speed) % 1f + 1f) % 1f * h
            val twinkle = 0.35f + 0.65f * ((sin(timeSec * 2.2f + s.phase) + 1f) * 0.5f)
            val tint = if (s.isCyan) Color(0xFF00E5FF) else Color(0xFFD8B4FE)
            drawCircle(
                color = tint.copy(alpha = twinkle * (0.45f + beat * 0.3f)),
                radius = s.radius * (1f + beat * 0.35f),
                center = Offset(sx, sy)
            )
        }

        // Expanding nebula shockwave on activation
        val sw = shockwave.value
        if (sw in 0.01f..0.99f) {
            val maxR = maxOf(w, h) * 0.85f
            drawCircle(
                color = Color(0xFF00E5FF).copy(alpha = (1f - sw) * 0.45f),
                radius = sw * maxR,
                center = center,
                style = Stroke(width = (1f - sw) * 16f + 2f)
            )
        }
    }
}

@Composable
private fun DjBoothLaserOverlay(
    visualizerFrame: VisualizerFrame
) {
    var timeSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            timeSec += ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
            last = now
        }
    }

    val beat = visualizerFrame.beatPulse
    val bass = visualizerFrame.bassEnergy

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Dual sweeping magenta & cyan laser beams from upper corners
        val leftOrigin = Offset(0f, 0f)
        val rightOrigin = Offset(w, 0f)
        val beamCount = 4
        for (i in 0 until beamCount) {
            val phase = i * 0.85f
            val leftAngle = 0.22f + 0.55f * ((sin(timeSec * (1.2f + i * 0.22f) + phase) + 1f) * 0.5f)
            val rightAngle = PI.toFloat() - leftAngle - 0.1f
            val length = maxOf(w, h) * 1.25f

            val lEnd = Offset(leftOrigin.x + cos(leftAngle) * length, leftOrigin.y + sin(leftAngle) * length)
            val rEnd = Offset(rightOrigin.x + cos(rightAngle) * length, rightOrigin.y + sin(rightAngle) * length)

            val alpha = (0.08f + beat * 0.18f + bass * 0.08f).coerceIn(0.05f, 0.34f)
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFFF2E93).copy(alpha = alpha), Color.Transparent),
                    start = leftOrigin,
                    end = lEnd
                ),
                start = leftOrigin,
                end = lEnd,
                strokeWidth = 3f + beat * 5f,
                cap = StrokeCap.Round
            )
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF00F0FF).copy(alpha = alpha), Color.Transparent),
                    start = rightOrigin,
                    end = rEnd
                ),
                start = rightOrigin,
                end = rEnd,
                strokeWidth = 3f + beat * 5f,
                cap = StrokeCap.Round
            )
        }

        // Pulsing club frame glow synced to live kick hits
        val rimAlpha = (0.10f + beat * 0.42f).coerceIn(0.08f, 0.56f)
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFFFF2E93).copy(alpha = rimAlpha),
                    Color(0xFF00F0FF).copy(alpha = rimAlpha)
                )
            ),
            topLeft = Offset(6f, 6f),
            size = Size(w - 12f, h - 12f),
            cornerRadius = CornerRadius(42f, 42f),
            style = Stroke(width = 3f + beat * 6f)
        )
    }
}

@Composable
private fun HyperspaceWarpOverlay(
    visualizerFrame: VisualizerFrame,
    isPlaying: Boolean
) {
    val rays = remember {
        val rng = Random(6900)
        List(90) {
            WarpRay(
                angle = rng.nextFloat() * 2f * PI.toFloat(),
                offset = rng.nextFloat(),
                speed = 0.42f + rng.nextFloat() * 0.95f,
                width = 1.4f + rng.nextFloat() * 2.2f,
                isPrimary = rng.nextBoolean()
            )
        }
    }

    var timeSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            timeSec += ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
            last = now
        }
    }

    val speedBoost = if (isPlaying) 1.0f + visualizerFrame.bassEnergy * 1.4f + visualizerFrame.beatPulse * 0.8f else 0.55f

    Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val maxDist = kotlin.math.hypot(cx.toDouble(), cy.toDouble()).toFloat()

        // Deep central nebula core glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF38BDF8).copy(alpha = 0.22f + visualizerFrame.beatPulse * 0.14f),
                    Color(0xFF818CF8).copy(alpha = 0.08f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = maxDist * 0.55f
            ),
            radius = maxDist * 0.55f,
            center = Offset(cx, cy)
        )

        rays.forEach { ray ->
            val p = (ray.offset + timeSec * ray.speed * speedBoost * 0.45f) % 1f
            val tailP = (p - 0.12f * speedBoost.coerceAtMost(1.8f)).coerceAtLeast(0f)
            val r0 = tailP * tailP * maxDist
            val r1 = p * p * maxDist
            val start = Offset(cx + cos(ray.angle) * r0, cy + sin(ray.angle) * r0)
            val end = Offset(cx + cos(ray.angle) * r1, cy + sin(ray.angle) * r1)
            val color = if (ray.isPrimary) Color(0xFF38BDF8) else Color(0xFFC4B5FD)
            drawLine(
                color = color.copy(alpha = (p * 0.72f).coerceIn(0.06f, 0.75f)),
                start = start,
                end = end,
                strokeWidth = ray.width * (0.6f + p * 1.2f),
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun Protocol69Overlay(
    visualizerFrame: VisualizerFrame,
    triggerCount: Int
) {
    val atm = com.example.ui.theme.LocalGalaAtmosphere.current
    val primaryColor = atm.primary
    val secondaryColor = atm.secondary
    val sparks = remember {
        val rng = Random(69)
        List(44) {
            StarSeed(
                x = rng.nextFloat(),
                y = rng.nextFloat(),
                radius = 1.4f + rng.nextFloat() * 2.4f,
                speed = 0.01f + rng.nextFloat() * 0.02f,
                phase = rng.nextFloat() * 6.28f,
                isCyan = rng.nextFloat() > 0.55f
            )
        }
    }
    val burst = remember { Animatable(0f) }
    LaunchedEffect(triggerCount) {
        burst.snapTo(0f)
        burst.animateTo(1f, animationSpec = tween(1350))
    }

    var timeSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            timeSec += ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
            last = now
        }
    }

    val beat = visualizerFrame.beatPulse

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val center = Offset(w * 0.5f, h * 0.5f)
        val maxR = maxOf(w, h) * 0.9f

        // Expanding shockwave rings tinted to active image palette
        val b = burst.value
        if (b in 0.01f..0.99f) {
            drawCircle(
                color = primaryColor.copy(alpha = (1f - b) * 0.65f),
                radius = b * maxR,
                center = center,
                style = Stroke(width = (1f - b) * 18f + 2f)
            )
            val b2 = (b - 0.14f).coerceIn(0f, 1f)
            if (b2 > 0f) {
                drawCircle(
                    color = secondaryColor.copy(alpha = (1f - b2) * 0.45f),
                    radius = b2 * maxR * 0.92f,
                    center = center,
                    style = Stroke(width = (1f - b2) * 10f + 1.5f)
                )
            }
        }

        // Drifting sparks matching active image theme
        sparks.forEach { s ->
            val sx = s.x * w
            val sy = ((s.y - timeSec * s.speed) % 1f + 1f) % 1f * h
            val twinkle = 0.28f + 0.72f * ((sin(timeSec * 2.8f + s.phase) + 1f) * 0.5f)
            val color = if (s.isCyan) secondaryColor else primaryColor
            drawCircle(
                color = color.copy(alpha = twinkle * (0.5f + beat * 0.35f)),
                radius = s.radius * (1f + beat * 0.25f),
                center = Offset(sx, sy)
            )
        }

        // Sleek hairline corner brackets tinted to active image primary color
        val pad = 28f
        val arm = 36f
        val stroke = 2.6f + beat * 2f
        val cornerColor = primaryColor.copy(alpha = 0.38f + beat * 0.32f)
        val path = Path().apply {
            moveTo(pad, pad + arm); lineTo(pad, pad); lineTo(pad + arm, pad)
            moveTo(w - pad - arm, pad); lineTo(w - pad, pad); lineTo(w - pad, pad + arm)
            moveTo(pad, h - pad - arm); lineTo(pad, h - pad); lineTo(pad + arm, h - pad)
            moveTo(w - pad - arm, h - pad); lineTo(w - pad, h - pad); lineTo(w - pad, h - pad - arm)
        }
        drawPath(path, color = cornerColor, style = Stroke(width = stroke, cap = StrokeCap.Round))
    }
}

@Composable
private fun CosmicScratchDeckOverlay(
    visualizerFrame: VisualizerFrame,
    trackTitle: String?,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    onTogglePlayPause: () -> Unit,
    onSeek: (Long) -> Unit
) {
    var rotationDeg by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var lastTouchAngle by remember { mutableFloatStateOf(0f) }
    var scrubPreviewMs by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(isPlaying, isDragging) {
        if (!isPlaying || isDragging) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
            last = now
            rotationDeg = (rotationDeg + dt * 38f) % 360f
        }
    }

    val safeDuration = durationMs.coerceAtLeast(1000L)
    val displayPos = scrubPreviewMs ?: positionMs.coerceIn(0L, safeDuration)
    val beat = visualizerFrame.beatPulse

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF0E1624).copy(alpha = 0.94f), Color(0xFF050509).copy(alpha = 0.97f))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(28.dp)
        ) {
            // Interactive cosmic vinyl turntable platter
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.78f)
                    .aspectRatio(1f)
                    .pointerInput(safeDuration, positionMs) {
                        val center = Offset(size.width * 0.5f, size.height * 0.5f)
                        detectDragGestures(
                            onDragStart = { offset ->
                                isDragging = true
                                lastTouchAngle = atan2(offset.y - center.y, offset.x - center.x)
                                scrubPreviewMs = positionMs.coerceIn(0L, safeDuration)
                            },
                            onDragEnd = {
                                scrubPreviewMs?.let { onSeek(it) }
                                scrubPreviewMs = null
                                isDragging = false
                            },
                            onDragCancel = {
                                scrubPreviewMs = null
                                isDragging = false
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val angle = atan2(change.position.y - center.y, change.position.x - center.x)
                                var delta = angle - lastTouchAngle
                                if (delta > PI) delta -= (2.0 * PI).toFloat()
                                if (delta < -PI) delta += (2.0 * PI).toFloat()
                                lastTouchAngle = angle
                                rotationDeg = (rotationDeg + Math.toDegrees(delta.toDouble()).toFloat()) % 360f
                                val scrubDeltaMs = (delta / (2f * PI.toFloat()) * 18_000f).toLong()
                                val next = ((scrubPreviewMs ?: positionMs) + scrubDeltaMs).coerceIn(0L, safeDuration)
                                scrubPreviewMs = next
                                onSeek(next)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val c = Offset(size.width * 0.5f, size.height * 0.5f)
                    val r = size.minDimension * 0.46f

                    // Outer beat-reactive strobe rim
                    drawCircle(
                        brush = Brush.sweepGradient(
                            colors = listOf(Color(0xFF22D3EE), Color(0xFFF43F5E), Color(0xFF22D3EE))
                        ),
                        radius = r + 10f + beat * 8f,
                        center = c,
                        style = Stroke(width = 3.5f + beat * 4f)
                    )

                    // Spinning vinyl platter body & cosmic grooves
                    rotate(rotationDeg, pivot = c) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xFF141826), Color(0xFF090A0F), Color(0xFF050508)),
                                center = c,
                                radius = r
                            ),
                            radius = r,
                            center = c
                        )
                        for (g in 1..6) {
                            val gr = r * (0.42f + g * 0.085f)
                            drawCircle(
                                color = Color.White.copy(alpha = if (g % 2 == 0) 0.09f else 0.04f),
                                radius = gr,
                                center = c,
                                style = Stroke(width = 1.2f)
                            )
                        }
                        // Glowing angular index needle line
                        drawLine(
                            color = Color(0xFF22D3EE).copy(alpha = 0.85f),
                            start = Offset(c.x + r * 0.30f, c.y),
                            end = Offset(c.x + r * 0.94f, c.y),
                            strokeWidth = 3.2f,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = Color(0xFFF43F5E).copy(alpha = 0.7f),
                            start = Offset(c.x - r * 0.30f, c.y),
                            end = Offset(c.x - r * 0.85f, c.y),
                            strokeWidth = 2.2f,
                            cap = StrokeCap.Round
                        )
                    }
                }

                // Play/Pause spindle button
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(Color(0xFF22D3EE), Color(0xFFF43F5E)))
                        )
                        .clickable(onClick = onTogglePlayPause)
                        .testTag("scratch_deck_play_pause"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color(0xFF06080D),
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            Text(
                text = trackTitle ?: "No track playing",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = Color(0xFFF2FAFF),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${formatMs(displayPos)} / ${formatMs(safeDuration)}",
                style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.sp),
                color = Color(0xFF22D3EE)
            )
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return "%d:%02d".format(m, s)
}
