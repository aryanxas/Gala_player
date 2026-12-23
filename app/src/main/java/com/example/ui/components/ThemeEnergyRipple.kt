package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.GalaAtmosphereColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class EnergyOriginMode {
    HOME_CAPSULE,
    NOW_PLAYING_DISC,
    MINI_THUMB
}

@Stable
class ThemeRippleController(private val scope: CoroutineScope) {
    var rootOriginInWindow: Offset = Offset.Zero

    var homeCapsuleCenter: Offset? by mutableStateOf(null)
    var nowPlayingDiscCenter: Offset? by mutableStateOf(null)
    var miniThumbCenter: Offset? by mutableStateOf(null)

    var activeOriginMode: EnergyOriginMode by mutableStateOf(EnergyOriginMode.HOME_CAPSULE)
        private set
    var activeOrigin: Offset? by mutableStateOf(null)
        private set

    var prevBgTop: Color by mutableStateOf(Color(0xFF0B1218))
        private set
    var prevBgBase: Color by mutableStateOf(Color(0xFF05070A))
        private set
    var newBgTop: Color by mutableStateOf(Color(0xFF0B1218))
        private set
    var newBgBase: Color by mutableStateOf(Color(0xFF05070A))
        private set
    var wavePrimary: Color by mutableStateOf(Color(0xFF00E5FF))
        private set
    var waveSecondary: Color by mutableStateOf(Color(0xFF22D3EE))
        private set

    val waveProgress = Animatable(1f)
    val originEnergySurge = Animatable(0f)

    private var waveJob: Job? = null
    private var pulseJob: Job? = null
    private var lastTrackFp: String? = null
    private var lastThemeSignature: String? = null

    fun resolveOrigin(mode: EnergyOriginMode, fallbackWidth: Float, fallbackHeight: Float): Offset {
        val raw = when (mode) {
            EnergyOriginMode.NOW_PLAYING_DISC -> nowPlayingDiscCenter ?: homeCapsuleCenter
            EnergyOriginMode.HOME_CAPSULE -> homeCapsuleCenter ?: miniThumbCenter
            EnergyOriginMode.MINI_THUMB -> miniThumbCenter ?: homeCapsuleCenter
        }
        return raw ?: when (mode) {
            EnergyOriginMode.NOW_PLAYING_DISC -> Offset(fallbackWidth * 0.5f, fallbackHeight * 0.36f)
            EnergyOriginMode.HOME_CAPSULE -> Offset(fallbackWidth * 0.24f, fallbackHeight * 0.08f)
            EnergyOriginMode.MINI_THUMB -> Offset(fallbackWidth * 0.14f, fallbackHeight * 0.80f)
        }
    }

    fun triggerTrackPulse(trackFingerprint: String?, originMode: EnergyOriginMode) {
        if (trackFingerprint.isNullOrBlank()) return
        if (lastTrackFp == null) {
            lastTrackFp = trackFingerprint
            return
        }
        if (lastTrackFp == trackFingerprint) return
        lastTrackFp = trackFingerprint
        activeOriginMode = originMode
        activeOrigin = when (originMode) {
            EnergyOriginMode.NOW_PLAYING_DISC -> nowPlayingDiscCenter
            EnergyOriginMode.HOME_CAPSULE -> homeCapsuleCenter
            EnergyOriginMode.MINI_THUMB -> miniThumbCenter
        }
        pulseJob?.cancel()
        pulseJob = scope.launch {
            originEnergySurge.snapTo(1f)
            originEnergySurge.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = 1_450,
                    easing = CubicBezierEasing(0.30f, 0.0f, 0.20f, 1.0f)
                )
            )
        }
    }

    fun onTargetThemeChanged(
        signature: String,
        targetPrimary: Color,
        targetSecondary: Color,
        targetBgTop: Color,
        targetBgBase: Color,
        originMode: EnergyOriginMode
    ) {
        if (lastThemeSignature == null) {
            lastThemeSignature = signature
            prevBgTop = targetBgTop
            prevBgBase = targetBgBase
            newBgTop = targetBgTop
            newBgBase = targetBgBase
            wavePrimary = targetPrimary
            waveSecondary = targetSecondary
            return
        }
        if (lastThemeSignature == signature) return

        val midP = waveProgress.value.coerceIn(0f, 1f)
        val oldTop = lerp(prevBgTop, newBgTop, midP)
        val oldBase = lerp(prevBgBase, newBgBase, midP)

        lastThemeSignature = signature
        prevBgTop = oldTop
        prevBgBase = oldBase
        newBgTop = targetBgTop
        newBgBase = targetBgBase
        wavePrimary = targetPrimary
        waveSecondary = targetSecondary
        activeOriginMode = originMode
        activeOrigin = when (originMode) {
            EnergyOriginMode.NOW_PLAYING_DISC -> nowPlayingDiscCenter
            EnergyOriginMode.HOME_CAPSULE -> homeCapsuleCenter
            EnergyOriginMode.MINI_THUMB -> miniThumbCenter
        }

        waveJob?.cancel()
        waveJob = scope.launch {
            waveProgress.snapTo(0f)
            launch {
                originEnergySurge.snapTo(1f)
                originEnergySurge.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = 1_550,
                        easing = CubicBezierEasing(0.30f, 0.0f, 0.20f, 1.0f)
                    )
                )
            }
            waveProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 1_350,
                    easing = CubicBezierEasing(0.38f, 0.0f, 0.18f, 1.0f)
                )
            )
        }
    }
}

val LocalThemeRippleController = staticCompositionLocalOf<ThemeRippleController?> { null }

@Composable
fun rememberThemeRippleController(): ThemeRippleController {
    val scope = rememberCoroutineScope()
    return remember(scope) { ThemeRippleController(scope) }
}

/**
 * Full-screen GPU-accelerated radial theme emergence backdrop.
 * When a song/theme changes, the new theme color sweeps seamlessly outward from
 * the black Home capsule or the Now Playing thumbnail disc.
 */
@Composable
fun ThemeEnergyBackdropCanvas(
    controller: ThemeRippleController,
    atm: GalaAtmosphereColors,
    originFilter: EnergyOriginMode? = null,
    modifier: Modifier = Modifier
) {
    val progress = controller.waveProgress.value
    val waveActive = progress < 0.999f && (originFilter == null || controller.activeOriginMode == originFilter)

    Canvas(modifier = modifier.fillMaxSize()) {
        if (!waveActive) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(atm.backgroundTop, atm.backgroundBase)
                )
            )
            return@Canvas
        }

        // Underlying previous theme
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(controller.prevBgTop, controller.prevBgBase)
            )
        )

        val origin = controller.resolveOrigin(
            mode = controller.activeOriginMode,
            fallbackWidth = size.width,
            fallbackHeight = size.height
        )
        val maxRadius = hypot(
            maxOf(origin.x, size.width - origin.x),
            maxOf(origin.y, size.height - origin.y)
        ) * 1.18f
        val currentRadius = (maxRadius * progress).coerceAtLeast(1f)

        // Smooth feathered radial flood expanding outward from the logo / disc
        val featheredRadius = (currentRadius * 1.24f).coerceAtLeast(1f)
        val innerColor = lerp(controller.newBgTop, controller.newBgBase, (progress * 0.42f).coerceIn(0f, 0.42f))
        val crestColor = lerp(controller.newBgBase, controller.wavePrimary, 0.24f * (1f - progress * 0.6f))
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to innerColor,
                0.56f to controller.newBgTop,
                0.76f to controller.newBgBase.copy(alpha = 0.94f),
                0.89f to crestColor.copy(alpha = (0.58f * (1f - progress * 0.35f)).coerceIn(0f, 1f)),
                1.0f to Color.Transparent,
                center = origin,
                radius = featheredRadius
            ),
            radius = featheredRadius,
            center = origin
        )
        // Soft full-screen settle blend during the final stretch so there is zero pop when finished
        if (progress > 0.72f) {
            val settleAlpha = ((progress - 0.72f) / 0.28f).coerceIn(0f, 1f)
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(controller.newBgTop, controller.newBgBase)
                ),
                alpha = settleAlpha
            )
        }
        // Luminous plasma crest kissing the edge of the emergence
        val rimAlpha = ((1f - progress) * (1f - progress * 0.25f) * 0.36f).coerceIn(0f, 0.36f)
        if (rimAlpha > 0.01f) {
            drawCircle(
                brush = Brush.radialGradient(
                    0.72f to Color.Transparent,
                    0.88f to controller.wavePrimary.copy(alpha = rimAlpha),
                    0.95f to controller.waveSecondary.copy(alpha = rimAlpha * 0.78f),
                    1.0f to Color.Transparent,
                    center = origin,
                    radius = (currentRadius * 1.06f).coerceAtLeast(1f)
                ),
                radius = (currentRadius * 1.06f).coerceAtLeast(1f),
                center = origin
            )
        }
    }
}

/**
 * Translucent foreground energy-flowing wave overlay rendered when the theme emerges.
 * Never intercepts touch events.
 */
@Composable
fun ThemeEnergyWaveOverlay(
    controller: ThemeRippleController,
    originFilter: EnergyOriginMode? = null,
    modifier: Modifier = Modifier
) {
    val progress = controller.waveProgress.value
    if (progress >= 0.999f) return
    if (originFilter != null && controller.activeOriginMode != originFilter) return

    Canvas(modifier = modifier.fillMaxSize()) {
        val origin = controller.resolveOrigin(
            mode = controller.activeOriginMode,
            fallbackWidth = size.width,
            fallbackHeight = size.height
        )
        val maxRadius = hypot(
            maxOf(origin.x, size.width - origin.x),
            maxOf(origin.y, size.height - origin.y)
        ) * 1.15f

        val p = progress.coerceIn(0f, 1f)
        val fade = ((1f - p) * (1f - p * 0.35f)).coerceIn(0f, 1f)
        val mainRadius = (maxRadius * p).coerceAtLeast(1f)
        val spinAngle = p * 210f

        // 1. Soft origin energy bloom flash right as it leaves the capsule / thumbnail
        if (p < 0.48f) {
            val burstAlpha = ((1f - p / 0.48f) * 0.52f).coerceIn(0f, 0.52f)
            val burstRadius = (120.dp.toPx() * (0.45f + p * 1.9f)).coerceAtLeast(1f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = burstAlpha * 0.45f),
                        controller.wavePrimary.copy(alpha = burstAlpha * 0.72f),
                        controller.waveSecondary.copy(alpha = burstAlpha * 0.28f),
                        Color.Transparent
                    ),
                    center = origin,
                    radius = burstRadius
                ),
                radius = burstRadius,
                center = origin,
                blendMode = BlendMode.Screen
            )
        }

        // 2. Leading luminous sweep-gradient energy outline ring
        val sweepBrush = Brush.sweepGradient(
            0.0f to controller.wavePrimary.copy(alpha = 0.08f * fade),
            0.22f to controller.wavePrimary.copy(alpha = 0.85f * fade),
            0.34f to Color.White.copy(alpha = 0.78f * fade),
            0.48f to controller.waveSecondary.copy(alpha = 0.80f * fade),
            0.70f to controller.wavePrimary.copy(alpha = 0.14f * fade),
            0.86f to controller.waveSecondary.copy(alpha = 0.68f * fade),
            1.0f to controller.wavePrimary.copy(alpha = 0.08f * fade),
            center = origin
        )
        withTransform({
            rotate(degrees = spinAngle, pivot = origin)
        }) {
            // Wide soft outer glow
            drawCircle(
                brush = sweepBrush,
                radius = mainRadius,
                center = origin,
                style = Stroke(width = (18.dp.toPx() * (0.5f + 0.5f * fade)).coerceAtLeast(2f)),
                blendMode = BlendMode.Screen
            )
            // Razor-crisp flowing core line
            drawCircle(
                brush = sweepBrush,
                radius = mainRadius,
                center = origin,
                style = Stroke(width = (2.6.dp.toPx() * (0.4f + 0.6f * fade)).coerceAtLeast(0.8f)),
                blendMode = BlendMode.Screen
            )
        }

        // 3. Secondary organic liquid-wave harmonic ripple trailing behind
        val trailP = ((p - 0.11f) / 0.89f).coerceIn(0f, 1f)
        if (trailP > 0.01f && trailP < 0.99f) {
            val trailFade = ((1f - trailP) * 0.62f).coerceIn(0f, 0.62f)
            val baseTrailR = (maxRadius * trailP).coerceAtLeast(1f)
            val amp = 10.dp.toPx() * (1f - trailP) * sin(trailP * PI).toFloat()
            val phase = trailP * 7.5f
            val path = Path()
            val steps = 84
            for (i in 0..steps) {
                val theta = (i.toFloat() / steps) * (2f * PI.toFloat())
                val wobble = sin(theta * 7f + phase) * amp + cos(theta * 4f - phase * 1.2f) * (amp * 0.45f)
                val r = (baseTrailR + wobble).coerceAtLeast(1f)
                val x = origin.x + cos(theta) * r
                val y = origin.y + sin(theta) * r
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(
                path = path,
                color = controller.waveSecondary.copy(alpha = trailFade * 0.72f),
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
                blendMode = BlendMode.Screen
            )
        }
    }
}

/**
 * Animated rotating energy-flowing outline hugging the black Gala Player capsule.
 * Subtly glimmers at rest and surges brilliantly whenever a song/theme emerges from it.
 */
@Composable
fun EnergyCapsuleBorderOverlay(
    primary: Color,
    secondary: Color,
    surge: Float,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "capsuleEnergy")
    val angle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4_800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "capsuleEnergyAngle"
    )
    val matrix = remember { android.graphics.Matrix() }

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val corner = CornerRadius(cy, cy)
        val s = surge.coerceIn(0f, 1f)
        val baseAlpha = (0.30f + s * 0.70f).coerceIn(0.30f, 1f)
        val strokeW = 1.2.dp.toPx() + s * 1.65.dp.toPx()

        val cTransparent = android.graphics.Color.TRANSPARENT
        val cPriSoft = primary.copy(alpha = 0.14f * baseAlpha).let {
            android.graphics.Color.argb((it.alpha * 255).toInt(), (it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt())
        }
        val cPriBright = primary.copy(alpha = 0.92f * baseAlpha).let {
            android.graphics.Color.argb((it.alpha * 255).toInt(), (it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt())
        }
        val cWhite = Color.White.copy(alpha = (0.42f + 0.58f * s) * baseAlpha).let {
            android.graphics.Color.argb((it.alpha * 255).toInt(), 255, 255, 255)
        }
        val cSecBright = secondary.copy(alpha = 0.85f * baseAlpha).let {
            android.graphics.Color.argb((it.alpha * 255).toInt(), (it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt())
        }

        val shader = android.graphics.SweepGradient(
            cx,
            cy,
            intArrayOf(cPriSoft, cPriBright, cWhite, cSecBright, cTransparent, cSecBright, cPriBright, cPriSoft),
            floatArrayOf(0.0f, 0.18f, 0.27f, 0.38f, 0.58f, 0.76f, 0.89f, 1.0f)
        )
        matrix.reset()
        matrix.setRotate(angle + s * 220f, cx, cy)
        shader.setLocalMatrix(matrix)
        val brush = androidx.compose.ui.graphics.ShaderBrush(shader)

        if (s > 0.04f) {
            drawRoundRect(
                brush = brush,
                topLeft = Offset.Zero,
                size = Size(size.width, size.height),
                cornerRadius = corner,
                style = Stroke(width = strokeW + 5.dp.toPx() * s),
                alpha = (s * 0.48f).coerceIn(0f, 0.48f),
                blendMode = BlendMode.Screen
            )
        }
        drawRoundRect(
            brush = brush,
            topLeft = Offset.Zero,
            size = Size(size.width, size.height),
            cornerRadius = corner,
            style = Stroke(width = strokeW)
        )
    }
}

/**
 * Animated energy-flowing liquid outline hugging the circular Now Playing album art rim.
 * Calm subtle orbit during playback, luminous energetic surge when changing songs.
 */
@Composable
fun EnergyDiscOutlineOverlay(
    primary: Color,
    secondary: Color,
    surge: Float,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "discEnergy")
    val angle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isPlaying) 4_200 else 8_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "discEnergyAngle"
    )
    var lastSurge by remember { mutableFloatStateOf(0f) }
    lastSurge = surge

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = (size.minDimension / 2f) - 1.dp.toPx()
        val s = lastSurge.coerceIn(0f, 1f)
        val activeAlpha = ((if (isPlaying) 0.42f else 0.18f) + s * 0.58f).coerceIn(0f, 1f)
        val strokeW = 1.6.dp.toPx() + s * 2.4.dp.toPx()

        val brush = Brush.sweepGradient(
            0.0f to Color.Transparent,
            0.20f to primary.copy(alpha = 0.85f * activeAlpha),
            0.30f to Color.White.copy(alpha = (0.35f + 0.65f * s) * activeAlpha),
            0.44f to secondary.copy(alpha = 0.82f * activeAlpha),
            0.66f to Color.Transparent,
            0.84f to primary.copy(alpha = 0.62f * activeAlpha),
            1.0f to Color.Transparent,
            center = center
        )

        withTransform({
            rotate(degrees = angle + s * 160f, pivot = center)
        }) {
            if (s > 0.04f) {
                drawCircle(
                    brush = brush,
                    radius = radius + 2.dp.toPx() * s,
                    center = center,
                    style = Stroke(width = strokeW + 7.dp.toPx() * s),
                    alpha = (s * 0.50f).coerceIn(0f, 0.50f),
                    blendMode = BlendMode.Screen
                )
            }
            drawCircle(
                brush = brush,
                radius = radius,
                center = center,
                style = Stroke(width = strokeW),
                blendMode = BlendMode.Screen
            )
        }
    }
}
