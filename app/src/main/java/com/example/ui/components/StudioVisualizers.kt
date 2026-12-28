package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.local.TrackEntity
import com.example.model.VisualizerFrame
import com.example.model.VisualizerSettings
import com.example.ui.theme.OutfitFontFamily
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private data class FogParticle(
    val xSeed: Float,
    val ySeed: Float,
    val radiusFrac: Float,
    val speed: Float,
    val alpha: Float
)

private data class MatrixStreak(
    val xFrac: Float,
    val yOffset: Float,
    val lengthFrac: Float,
    val speed: Float,
    val widthDp: Float,
    val alpha: Float
)

@Composable
private fun rememberStudioClock(active: Boolean): FloatState {
    val lifecycleOwner = LocalLifecycleOwner.current
    val clockSec = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(active, lifecycleOwner) {
        if (!active) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { ns ->
                if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    lastNs = ns
                    return@withFrameNanos
                }
                if (lastNs != 0L) {
                    val dt = ((ns - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    clockSec.floatValue = (clockSec.floatValue + dt) % 1000f
                }
                lastNs = ns
            }
        }
    }
    return clockSec
}

/**
 * Preset 1: Angled 3D Perspective Wall & ECG Oscilloscope
 * Renders a dark charcoal slate wall with drifting fog particles, a perspective-tilted plane
 * hosting the circular album avatar halo ring connected straight into a live ECG waveform,
 * bold italic track typography above, and a sleek pill progress bar below.
 */
@Composable
fun WallEcg3dVisualizer(
    track: TrackEntity,
    frame: VisualizerFrame,
    isPlaying: Boolean,
    progressFraction: Float,
    accent: Color,
    secondaryAccent: Color,
    settings: VisualizerSettings,
    discRotation: Float,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    val clockState = rememberStudioClock(active = isPlaying)
    val fogParticles = remember {
        val rng = Random(42)
        List(14) {
            FogParticle(
                xSeed = rng.nextFloat(),
                ySeed = rng.nextFloat(),
                radiusFrac = 0.16f + rng.nextFloat() * 0.24f,
                speed = 0.012f + rng.nextFloat() * 0.025f,
                alpha = 0.03f + rng.nextFloat() * 0.05f
            )
        }
    }
    val fogUnitBrush = remember {
        Brush.radialGradient(
            colors = listOf(Color(0xFFDCE8F2), Color.Transparent),
            center = Offset.Zero,
            radius = 1f
        )
    }
    val beat = (frame.beatPulse * settings.bounce).coerceIn(0f, 1.4f)
    val glowAlpha = (0.35f * settings.glow).coerceIn(0.12f, 0.65f)
    val ecgPath = remember { Path() }
    val wallGradient = remember {
        Brush.linearGradient(
            colors = listOf(Color(0xFF14181F), Color(0xFF0A0D12), Color(0xFF11151B))
        )
    }
    val ringBrush = remember(secondaryAccent, accent) {
        Brush.sweepGradient(listOf(secondaryAccent, accent, Color.White, accent))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
            .background(wallGradient)
    ) {
        // Textured slate wall + drifting translucent smoke/fog
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // Subtle architectural wall seams
            val seamColor = Color.White.copy(alpha = 0.032f)
            val cols = 4
            for (c in 1 until cols) {
                val x = w * (c.toFloat() / cols)
                drawLine(seamColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
            }
            val rows = 3
            for (r in 1 until rows) {
                val y = h * (r.toFloat() / rows)
                drawLine(seamColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
            }
            // Ambient accent wash behind the 3D plane
            drawCircle(
                color = accent.copy(alpha = 0.10f + beat * 0.08f),
                radius = w * 0.52f,
                center = Offset(w * 0.35f, h * 0.50f)
            )
            val clock = clockState.value
            // Drifting fog puffs using single cached unit radialGradient
            for (p in fogParticles) {
                val px = ((p.xSeed + clock * p.speed) % 1.3f - 0.15f) * w
                val py = (p.ySeed + sin(clock * 0.35f + p.xSeed * 6f) * 0.04f) * h
                val r = min(w, h) * p.radiusFrac
                withTransform({
                    translate(left = px, top = py)
                    scale(scaleX = r, scaleY = r, pivot = Offset.Zero)
                }) {
                    drawCircle(
                        brush = fogUnitBrush,
                        radius = 1f,
                        center = Offset.Zero,
                        alpha = p.alpha
                    )
                }
            }
        }

        // Angled 3D perspective studio wall plane
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .graphicsLayer {
                    rotationY = -14f
                    rotationX = 6f
                    cameraDistance = 12f * density
                },
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left circular avatar halo ring
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .graphicsLayer {
                            val s = 1f + beat * 0.045f
                            scaleX = s
                            scaleY = s
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val r = size.minDimension * 0.45f
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val ringStroke = (3.dp + (beat * 3.5f).dp).toPx()
                        // Outer glow bloom expanding on beat
                        drawArc(
                            color = accent.copy(alpha = (glowAlpha + beat * 0.2f).coerceAtMost(0.75f)),
                            startAngle = -145f,
                            sweepAngle = 290f,
                            useCenter = false,
                            topLeft = Offset(c.x - r, c.y - r),
                            size = Size(r * 2f, r * 2f),
                            style = Stroke(width = ringStroke + (8.dp.toPx() * (0.6f + beat * 0.5f)), cap = StrokeCap.Round)
                        )
                        // Sharp partial-arc ring
                        drawArc(
                            brush = ringBrush,
                            startAngle = -145f,
                            sweepAngle = 290f,
                            useCenter = false,
                            topLeft = Offset(c.x - r, c.y - r),
                            size = Size(r * 2f, r * 2f),
                            style = Stroke(width = ringStroke, cap = StrokeCap.Round)
                        )
                    }
                    TrackArtwork(
                        albumId = track.albumId,
                        title = track.title,
                        isCircle = true,
                        ringColor = accent.copy(alpha = 0.72f),
                        fingerprint = track.fingerprint,
                        modifier = Modifier
                            .size(88.dp)
                            .graphicsLayer { rotationZ = discRotation }
                    )
                }

                // Right ECG oscilloscope + metadata + pill progress bar seamlessly attached to ring
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .offset(x = (-10).dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.padding(start = 12.dp)) {
                        Text(
                            text = track.title,
                            fontFamily = OutfitFontFamily,
                            fontWeight = FontWeight.Black,
                            fontStyle = FontStyle.Italic,
                            fontSize = 19.sp,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = track.artist,
                            fontFamily = OutfitFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontStyle = FontStyle.Italic,
                            fontSize = 13.sp,
                            color = accent.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // High-res ECG / oscilloscope line driven directly by PCM waveform
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(74.dp)
                    ) {
                        val w = size.width
                        val midY = size.height / 2f
                        val wave = frame.waveform
                        ecgPath.reset()
                        ecgPath.moveTo(0f, midY)
                        if (wave.size >= 2) {
                            val count = wave.size
                            val stepX = w / (count - 1)
                            val baseAmp = size.height * 0.42f * (0.85f + beat * 0.42f)

                            for (i in 0 until count) {
                                val x = i * stepX
                                val norm = i.toFloat() / (count - 1)
                                // Sharp beat-triggered ECG spike centered slightly left of middle
                                val dist = abs(norm - 0.38f)
                                val ecgSpike = when {
                                    dist < 0.03f -> (1f - dist / 0.03f) * -0.92f * (0.3f + beat)
                                    dist in 0.03f..0.06f -> ((dist - 0.03f) / 0.03f) * 0.52f * beat
                                    else -> 0f
                                }
                                val env = sin(norm * PI).toFloat().coerceAtLeast(0.15f)
                                val sample = (wave[i] * env + ecgSpike).coerceIn(-1.15f, 1.15f)
                                val y = (midY + sample * baseAmp).coerceIn(2f, size.height - 2f)
                                ecgPath.lineTo(x, y)
                            }
                        } else {
                            ecgPath.lineTo(w, midY)
                        }

                        // Soft wide outer glow (10.dp, 35% alpha)
                        drawPath(
                            path = ecgPath,
                            color = accent.copy(alpha = glowAlpha),
                            style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        // Mid halo
                        drawPath(
                            path = ecgPath,
                            color = accent.copy(alpha = 0.72f),
                            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        // White-hot inner core stroke (2.dp)
                        drawPath(
                            path = ecgPath,
                            color = Color.White,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    // Sleek rounded pill progress bar on the same 3D plane
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 6.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.14f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progressFraction.coerceIn(0.02f, 1f))
                                .clip(RoundedCornerShape(50))
                                .background(Brush.horizontalGradient(listOf(secondaryAccent, accent, Color.White)))
                        )
                    }
                }
            }
        }
    }
}

/**
 * Preset 2: Neon Matrix & Liquid Floor Waveform
 * Falling vertical digital rain streaks pulsing with treble energy, framed square cover art
 * with luminous border and backlight glow, wide cubic Bezier oscilloscope across lower third,
 * and vertically flipped wet-floor reflection with scanline ripples on kick drum hits.
 */
@Composable
fun NeonMatrixLiquidFloorVisualizer(
    track: TrackEntity,
    frame: VisualizerFrame,
    isPlaying: Boolean,
    progressFraction: Float,
    accent: Color,
    secondaryAccent: Color,
    settings: VisualizerSettings,
    modifier: Modifier = Modifier
) {
    val clockState = rememberStudioClock(active = isPlaying)
    val streaks = remember {
        val rng = Random(99)
        List(26) {
            MatrixStreak(
                xFrac = rng.nextFloat(),
                yOffset = rng.nextFloat(),
                lengthFrac = 0.14f + rng.nextFloat() * 0.28f,
                speed = 0.22f + rng.nextFloat() * 0.55f,
                widthDp = if (it % 5 == 0) 2.6f else 1.2f,
                alpha = 0.14f + rng.nextFloat() * 0.34f
            )
        }
    }
    val beat = (frame.beatPulse * settings.bounce).coerceIn(0f, 1.3f)
    val treble = frame.trebleEnergy.coerceIn(0f, 1f)
    val wavePath = remember { Path() }
    val reflectPath = remember { Path() }
    val waveStrokeBrush = remember(secondaryAccent, accent) {
        Brush.horizontalGradient(listOf(secondaryAccent, accent, Color.White, accent, secondaryAccent))
    }
    val baseLineBrush = remember(accent) {
        Brush.horizontalGradient(listOf(Color.Transparent, accent.copy(alpha = 0.85f), Color.Transparent))
    }
    val coverBackGlow = remember(accent) {
        Brush.radialGradient(listOf(accent.copy(alpha = 0.58f), Color.Transparent))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF04070B).copy(alpha = 0.46f))
    ) {
        // Backdrop digital rain beams pulsing with mid-high energy (no per-streak Shader allocs)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val clock = clockState.value
            val speedBoost = 0.75f + treble * 1.45f
            val alphaBoost = (0.7f + treble * 0.65f) * settings.glow.coerceIn(0.4f, 1.4f)

            for (s in streaks) {
                val x = s.xFrac * w
                val headY = (((s.yOffset + clock * s.speed * speedBoost) % 1.35f) - 0.2f) * h
                val len = h * s.lengthFrac
                val streakAlpha = (s.alpha * alphaBoost).coerceIn(0.05f, 0.72f)
                val sw = s.widthDp.dp.toPx()
                // Soft tail + brighter leading head avoids 26 verticalGradient allocations/frame
                drawLine(
                    color = accent.copy(alpha = streakAlpha * 0.40f),
                    start = Offset(x, headY - len),
                    end = Offset(x, headY - len * 0.35f),
                    strokeWidth = sw,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = accent.copy(alpha = streakAlpha),
                    start = Offset(x, headY - len * 0.35f),
                    end = Offset(x, headY),
                    strokeWidth = sw,
                    cap = StrokeCap.Round
                )
            }
            // Subtle horizon floor darkening
            drawRect(
                color = Color(0xFF030508).copy(alpha = 0.48f),
                topLeft = Offset(0f, h * 0.58f),
                size = Size(w, h * 0.42f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Centered square cover art with crisp 1.5.dp luminous border & backlight glow
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1.3f)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(1f)
                ) {
                    // Ambient backlight glow behind square cover
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.06f
                                scaleY = 1.06f
                                alpha = (0.58f + beat * 0.42f).coerceIn(0f, 1f)
                            }
                            .background(coverBackGlow)
                    )
                    TrackArtwork(
                        albumId = track.albumId,
                        title = track.title,
                        isCircle = false,
                        fingerprint = track.fingerprint,
                        modifier = Modifier
                            .fillMaxSize(0.88f)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.5.dp, accent.copy(alpha = 0.88f), RoundedCornerShape(14.dp))
                    )
                }

                // Minimal rounded seek bar + artist & title underneath
                Box(
                    modifier = Modifier
                        .width(172.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.16f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progressFraction.coerceIn(0.02f, 1f))
                            .clip(RoundedCornerShape(50))
                            .background(accent)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = track.title,
                        fontFamily = OutfitFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = track.artist,
                        fontFamily = OutfitFontFamily,
                        fontSize = 12.sp,
                        color = accent.copy(alpha = 0.82f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Lower third: Continuous cubic Bezier oscilloscope + flipped wet liquid floor reflection
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.75f)
            ) {
                val w = size.width
                val h = size.height
                val baseY = h * 0.56f
                val maxAmp = h * 0.44f * (0.85f + beat * 0.35f)
                val wave = frame.waveform
                val bands64 = frame.bands64
                wavePath.reset()
                if (wave.size >= 2 && bands64.isNotEmpty()) {
                    val count = wave.size
                    val stepX = w / (count - 1)
                    var prevX = 0f
                    var prevY = baseY
                    for (i in 0 until count) {
                        val x = i * stepX
                        val norm = i.toFloat() / (count - 1)
                        val centerWindow = sin(norm * PI).toFloat().let { it * it }
                        val bandIdx = (i * bands64.lastIndex / count).coerceIn(0, bands64.lastIndex)
                        val y = (baseY - abs(wave[i]) * maxAmp * (0.35f + centerWindow * 1.15f) - bands64[bandIdx] * h * 0.14f * centerWindow)
                            .coerceIn(4f, baseY)
                        if (i == 0) {
                            wavePath.moveTo(x, y)
                        } else {
                            val ctrlX = (prevX + x) * 0.5f
                            wavePath.cubicTo(ctrlX, prevY, ctrlX, y, x, y)
                        }
                        prevX = x
                        prevY = y
                    }
                } else {
                    wavePath.moveTo(0f, baseY)
                    wavePath.lineTo(w, baseY)
                }

                // Glow + crisp primary oscilloscope curve
                drawPath(
                    path = wavePath,
                    color = accent.copy(alpha = 0.32f * settings.glow.coerceIn(0.4f, 1.4f)),
                    style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                )
                drawPath(
                    path = wavePath,
                    brush = waveStrokeBrush,
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                )

                // Wet liquid floor reflection (vertically flipped, scaleY = -0.65f, alpha fade + scanline ripples)
                withTransform({
                    translate(left = 0f, top = baseY)
                    scale(scaleX = 1f, scaleY = -0.65f, pivot = Offset.Zero)
                    translate(left = 0f, top = -baseY)
                }) {
                    reflectPath.reset()
                    reflectPath.addPath(wavePath)
                    drawPath(
                        path = reflectPath,
                        color = accent.copy(alpha = 0.34f),
                        style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Baseline shimmer + expanding kick-drum scanline ripples
                drawLine(
                    brush = baseLineBrush,
                    start = Offset(0f, baseY),
                    end = Offset(w, baseY),
                    strokeWidth = 1.4.dp.toPx()
                )
                val clock = clockState.value
                val rippleHalfSpan = w * (0.18f + ((clock * 0.9f) % 1f) * 0.32f)
                val rippleAlpha = (beat * 0.45f).coerceIn(0.06f, 0.48f)
                val rx0 = (w / 2f - rippleHalfSpan).coerceAtLeast(0f)
                val rx1 = (w / 2f + rippleHalfSpan).coerceAtMost(w)
                for (row in 1..4) {
                    val ry = baseY + row * (h - baseY) / 4.8f
                    drawLine(
                        color = accent.copy(alpha = rippleAlpha / row),
                        start = Offset(rx0, ry),
                        end = Offset(rx1, ry),
                        strokeWidth = 1.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

/**
 * Preset 3: Iris Beat-Pulse Radial ("Blink On Beat")
 * Procedural monochrome macro eye with luminous glowing iris, 64-bin circular radial spectrum
 * inside the iris around the pupil, organic eyelid blink every 6–10s or during quiet breaks,
 * and a compact bottom-left corner vinyl sleeve card with rotating peeking vinyl disc.
 */
@Composable
fun IrisBeatPulseVisualizer(
    track: TrackEntity,
    frame: VisualizerFrame,
    isPlaying: Boolean,
    progressFraction: Float,
    accent: Color,
    settings: VisualizerSettings,
    discRotation: Float,
    modifier: Modifier = Modifier
) {
    val clockState = rememberStudioClock(active = isPlaying)
    val blinkAnim = remember { Animatable(0f) } // 0 = open, 1 = closed
    var lastQuietBlinkMs by remember { mutableStateOf(0L) }
    val latestRms by rememberUpdatedState(frame.rmsEnergy)

    // Natural blink every 6–10 seconds (only while playing)
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        val rng = Random(7)
        while (true) {
            delay(6000L + rng.nextLong(4000L))
            blinkAnim.animateTo(1f, animationSpec = tween(110, easing = FastOutSlowInEasing))
            delay(45L)
            blinkAnim.animateTo(0f, animationSpec = tween(180, easing = FastOutSlowInEasing))
        }
    }

    // Subtle organic blink on quiet musical breaks (poll instead of restarting 60x/s)
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        while (true) {
            delay(350L)
            val now = System.currentTimeMillis()
            if (latestRms < 0.08f && now - lastQuietBlinkMs > 5500L && blinkAnim.value < 0.1f) {
                lastQuietBlinkMs = now
                blinkAnim.animateTo(0.85f, animationSpec = tween(130, easing = FastOutSlowInEasing))
                blinkAnim.animateTo(0f, animationSpec = tween(210, easing = FastOutSlowInEasing))
            }
        }
    }

    val beat = (frame.beatPulse * settings.bounce).coerceIn(0f, 1.35f)
    val blink = blinkAnim.value
    val eyePath = remember { Path() }
    val lashPath = remember { Path() }
    val bgBrush = remember {
        Brush.radialGradient(
            colors = listOf(Color(0xFF171A20), Color(0xFF07090C), Color(0xFF030406))
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
            .background(bgBrush)
    ) {
        // Centerpiece cybernetic macro eye + 64-bin radial iris spectrum
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            val clock = clockState.value
            val cx = w * 0.50f
            val cy = h * 0.42f
            val eyeHalfW = w * 0.42f
            val openFactor = (1f - blink * 0.96f).coerceIn(0.04f, 1f)
            val eyeHalfH = h * 0.21f * openFactor
            val irisR = min(w, h) * 0.215f

            // Almond eye clip shape
            eyePath.reset()
            eyePath.moveTo(cx - eyeHalfW, cy)
            eyePath.quadraticTo(cx, cy - eyeHalfH * 1.48f, cx + eyeHalfW, cy)
            eyePath.quadraticTo(cx, cy + eyeHalfH * 1.48f, cx - eyeHalfW, cy)
            eyePath.close()

            // Outer monochrome brow shadow & specular contour
            drawPath(
                path = eyePath,
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFD5DCE2), Color(0xFF9EA6B0), Color(0xFF3E444D)),
                    center = Offset(cx, cy),
                    radius = eyeHalfW
                )
            )

            clipPath(eyePath) {
                // Luminous glowing iris core
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.85f),
                            accent,
                            accent.copy(alpha = 0.45f),
                            Color(0xFF080A0D)
                        ),
                        center = Offset(cx, cy),
                        radius = irisR * (1.0f + beat * 0.08f)
                    ),
                    radius = irisR * (1.05f + beat * 0.08f),
                    center = Offset(cx, cy)
                )

                // Expanding concentric light ripples across iris
                for (k in 0 until 3) {
                    val phase = (clock * 0.85f + k * 0.33f) % 1f
                    val r = irisR * (0.42f + phase * 0.62f)
                    drawCircle(
                        color = Color.White.copy(alpha = ((1f - phase) * (0.22f + beat * 0.28f)).coerceAtMost(0.45f)),
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }

                // 64-bin circular radial spectrum ring inside the iris around dark pupil
                val pupilR = irisR * (0.37f + beat * 0.05f)
                val bands64 = frame.bands64
                if (bands64.isNotEmpty()) {
                    val maxSpike = irisR * 0.42f
                    val count = bands64.size.coerceAtMost(64)
                    for (i in 0 until count) {
                        val angle = (i / count.toDouble()) * 2.0 * PI - PI / 2.0
                        val mag = bands64[i].coerceIn(0.08f, 1f)
                        val innerR = pupilR + 2.dp.toPx() - mag * 3.dp.toPx()
                        val outerR = pupilR + 4.dp.toPx() + mag * maxSpike * (0.85f + beat * 0.38f)
                        val ca = cos(angle).toFloat()
                        val sa = sin(angle).toFloat()
                        drawLine(
                            color = if (i % 4 == 0) Color.White.copy(alpha = 0.92f) else accent.copy(alpha = 0.95f),
                            start = Offset(cx + ca * innerR, cy + sa * innerR),
                            end = Offset(cx + ca * outerR, cy + sa * outerR),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }

                // Dark pupil center + glossy catchlight reflection
                drawCircle(color = Color(0xFF030406), radius = pupilR, center = Offset(cx, cy))
                drawCircle(
                    color = Color.White.copy(alpha = 0.86f),
                    radius = pupilR * 0.24f,
                    center = Offset(cx - pupilR * 0.36f, cy - pupilR * 0.38f)
                )
            }

            // Crisp monochrome eyelid rim strokes
            drawPath(
                path = eyePath,
                color = Color.White.copy(alpha = 0.38f),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )
            // Subtle lash line glow along top lid
            lashPath.reset()
            lashPath.moveTo(cx - eyeHalfW, cy)
            lashPath.quadraticTo(cx, cy - eyeHalfH * 1.48f, cx + eyeHalfW, cy)
            drawPath(
                path = lashPath,
                color = accent.copy(alpha = 0.42f * settings.glow.coerceIn(0.4f, 1.4f)),
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // Bottom-left compact corner vinyl sleeve card with rotating peeking vinyl disc
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(86.dp)
                    .height(62.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                // Rotating black vinyl disc peeking out from the right edge of the sleeve
                Canvas(
                    modifier = Modifier
                        .size(56.dp)
                        .offset(x = 28.dp)
                        .graphicsLayer { rotationZ = discRotation }
                ) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val r = size.minDimension / 2f
                    drawCircle(color = Color(0xFF0B0C10), radius = r, center = c)
                    drawCircle(color = Color(0xFF232730), radius = r * 0.78f, center = c, style = Stroke(width = 1.dp.toPx()))
                    drawCircle(color = Color(0xFF232730), radius = r * 0.58f, center = c, style = Stroke(width = 1.dp.toPx()))
                    drawCircle(color = accent.copy(alpha = 0.85f), radius = r * 0.30f, center = c)
                    drawCircle(color = Color(0xFF050608), radius = r * 0.08f, center = c)
                    // Specular vinyl glint so rotation is unmistakable
                    drawArc(
                        color = Color.White.copy(alpha = 0.25f),
                        startAngle = -35f,
                        sweepAngle = 55f,
                        useCenter = false,
                        topLeft = Offset(c.x - r * 0.85f, c.y - r * 0.85f),
                        size = Size(r * 1.7f, r * 1.7f),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                // Compact square album sleeve thumbnail
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF101318),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                    shadowElevation = 8.dp,
                    modifier = Modifier.size(58.dp)
                ) {
                    TrackArtwork(
                        albumId = track.albumId,
                        title = track.title,
                        isCircle = false,
                        fingerprint = track.fingerprint,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = track.title,
                    fontFamily = OutfitFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    fontFamily = OutfitFontFamily,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.68f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.16f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progressFraction.coerceIn(0.02f, 1f))
                            .clip(RoundedCornerShape(50))
                            .background(accent)
                    )
                }
            }
        }
    }
}
