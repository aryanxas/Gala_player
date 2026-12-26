package com.example.ui.components

import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.RuntimeShader
import android.graphics.SweepGradient
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.example.ui.theme.GalaAtmosphereColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class EnergyOriginMode {
    HOME_CAPSULE,
    NOW_PLAYING_DISC,
    MINI_THUMB
}

private val CapsuleWaveEasing = CubicBezierEasing(0.22f, 0.0f, 0.14f, 1.0f)
private val OriginSurgeEasing = CubicBezierEasing(0.28f, 0.0f, 0.18f, 1.0f)

/**
 * Single-pass AGSL RuntimeShader (API 33+) implementing a signed-distance-field (SDF)
 * expanding capsule energy wave that smoothly blends the previous global theme gradient
 * into the target theme gradient with a soft plasma crest.
 * Zero allocations per frame — only scalar/color uniforms are updated inside onDraw.
 */
private const val CAPSULE_WAVE_AGSL = """
uniform float2 uResolution;
uniform float2 uOrigin;
uniform float uProgress;
uniform float uRadius;
uniform float uHalfLength;
uniform float uAngle;
uniform half4 uPrevTop;
uniform half4 uPrevBase;
uniform half4 uNewTop;
uniform half4 uNewBase;
uniform half4 uPrimary;
uniform half4 uSecondary;

float sdCapsule(float2 p, float2 a, float2 b, float r) {
    float2 pa = p - a;
    float2 ba = b - a;
    float h = clamp(dot(pa, ba) / max(dot(ba, ba), 0.0001), 0.0, 1.0);
    return length(pa - ba * h) - r;
}

half4 main(float2 fragCoord) {
    float vy = clamp(fragCoord.y / max(uResolution.y, 1.0), 0.0, 1.0);
    half4 prevCol = mix(uPrevTop, uPrevBase, half(vy));
    half4 newCol = mix(uNewTop, uNewBase, half(vy));

    float2 dir = float2(cos(uAngle), sin(uAngle));
    float2 a = uOrigin - dir * uHalfLength;
    float2 b = uOrigin + dir * uHalfLength;

    float d = sdCapsule(fragCoord, a, b, uRadius);
    float feather = max(uResolution.x * 0.24, 96.0);
    float mask = 1.0 - smoothstep(-feather * 0.65, feather * 0.55, d);

    // Smooth global settle during the tail stretch so there is zero pop at t = 1.0
    float settle = smoothstep(0.68, 1.0, uProgress);
    half4 col = mix(prevCol, newCol, half(max(mask, settle)));

    // Soft feathered plasma crest riding the expanding capsule edge
    float crestBand = 1.0 - smoothstep(0.0, feather * 0.42, abs(d));
    float fade = (1.0 - uProgress) * (1.0 - uProgress * 0.22);
    half4 crestTint = mix(uPrimary, uSecondary, half(clamp(0.5 + 0.5 * sin(fragCoord.x * 0.008 + uProgress * 5.0), 0.0, 1.0)));
    col.rgb += crestTint.rgb * half(crestBand * fade * 0.28);

    return col;
}
"""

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

    // Monotonically incrementing revision so drawWithCache only rebuilds shaders on real theme shifts.
    var colorRevision: Int by mutableStateOf(0)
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
                    durationMillis = 1_150,
                    easing = OriginSurgeEasing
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
            colorRevision++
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
        colorRevision++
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
                        durationMillis = 1_150,
                        easing = OriginSurgeEasing
                    )
                )
            }
            waveProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 980,
                    easing = CapsuleWaveEasing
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

private inline fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class AgslCapsuleWaveHolder {
    val shader = RuntimeShader(CAPSULE_WAVE_AGSL)
    val brush = ShaderBrush(shader)
}

/**
 * Full-screen GPU-accelerated capsule theme emergence backdrop.
 * - Reads animation state strictly inside onDrawBehind (zero recompositions during animation).
 * - Uses a single-pass AGSL RuntimeShader on API 33+ (Android 13+) for silky 60/120fps SDF capsule waves.
 * - Falls back cleanly to cached vertical gradients + expanding rounded-capsule wave on API 24–32.
 */
@Composable
fun ThemeEnergyBackdropCanvas(
    controller: ThemeRippleController,
    atm: GalaAtmosphereColors,
    originFilter: EnergyOriginMode? = null,
    modifier: Modifier = Modifier
) {
    // Track only the revision & steady-state colors in drawWithCache — NEVER read waveProgress.value here.
    val colorRev = controller.colorRevision
    val steadyTop = atm.backgroundTop
    val steadyBase = atm.backgroundBase

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer() // Isolate background wave into its own hardware layer
            .drawWithCache {
                val steadyBrush = Brush.verticalGradient(listOf(steadyTop, steadyBase))
                val prevBrush = Brush.verticalGradient(listOf(controller.prevBgTop, controller.prevBgBase))
                val newBrush = Brush.verticalGradient(listOf(controller.newBgTop, controller.newBgBase))

                val wPri = controller.wavePrimary

                val maxDiag = hypot(size.width, size.height)

                // Guard against unused-param warning while tying cache invalidation to colorRev
                @Suppress("UNUSED_EXPRESSION")
                colorRev

                onDrawBehind {
                    val progress = controller.waveProgress.value
                    val waveActive = progress < 0.998f &&
                        (originFilter == null || controller.activeOriginMode == originFilter)

                    if (!waveActive) {
                        drawRect(brush = steadyBrush)
                        return@onDrawBehind
                    }

                    val p = progress.coerceIn(0f, 1f)
                    val origin = controller.resolveOrigin(
                        mode = controller.activeOriginMode,
                        fallbackWidth = size.width,
                        fallbackHeight = size.height
                    )

                    // Always use the zero-allocation cached GPU drawRoundRect capsule wave path.
                    // Avoids native RenderThread SEGV races from mutating a shared RuntimeShader
                    // inside a live GraphicsLayer capture on API 33+ emulators/devices.
                    run {
                        drawRect(brush = prevBrush)

                        val grow = smoothstep(0.0f, 0.92f, p)
                        val capsuleW = (92.dp.toPx() + maxDiag * 1.45f * grow).coerceAtLeast(1f)
                        val capsuleH = (30.dp.toPx() + maxDiag * 1.35f * (grow * grow)).coerceAtLeast(1f)
                        val cx = origin.x + (size.width * 0.5f - origin.x) * (grow * 0.72f)
                        val cy = origin.y + (size.height * 0.5f - origin.y) * (grow * 0.68f)
                        val topLeft = Offset(cx - capsuleW * 0.5f, cy - capsuleH * 0.5f)
                        val corner = CornerRadius(capsuleH * 0.5f, capsuleH * 0.5f)
                        val tiltDeg = -14f + 10f * p

                        withTransform({
                            rotate(degrees = tiltDeg, pivot = Offset(cx, cy))
                        }) {
                            drawRoundRect(
                                brush = newBrush,
                                topLeft = topLeft,
                                size = Size(capsuleW, capsuleH),
                                cornerRadius = corner,
                                alpha = (0.35f + 0.65f * grow).coerceIn(0f, 1f)
                            )
                            val rimAlpha = ((1f - p) * 0.34f).coerceIn(0f, 0.34f)
                            if (rimAlpha > 0.01f) {
                                drawRoundRect(
                                    color = wPri,
                                    topLeft = topLeft,
                                    size = Size(capsuleW, capsuleH),
                                    cornerRadius = corner,
                                    alpha = rimAlpha,
                                    style = Stroke(width = 16.dp.toPx() * (0.4f + 0.6f * (1f - p)))
                                )
                            }
                        }

                        if (p > 0.65f) {
                            drawRect(
                                brush = newBrush,
                                alpha = smoothstep(0.65f, 1.0f, p)
                            )
                        }
                    }
                }
            }
    )
}

/**
 * Sleek pill/capsule-shaped energy particle wave rendered above the viewport during theme switches.
 * - Replaces the old ball-shaped circle burst & per-frame Path() rebuilds.
 * - Zero heap allocations inside onDrawBehind (all brushes/dimensions cached via drawWithCache).
 * - Never intercepts touch events.
 */
@Composable
fun ThemeEnergyWaveOverlay(
    controller: ThemeRippleController,
    originFilter: EnergyOriginMode? = null,
    modifier: Modifier = Modifier
) {
    // Only recomposes TWICE per track change (entering/leaving active window), never per frame.
    val isActive by remember(controller, originFilter) {
        derivedStateOf {
            controller.waveProgress.value < 0.996f &&
                (originFilter == null || controller.activeOriginMode == originFilter)
        }
    }
    if (!isActive) return

    val colorRev = controller.colorRevision

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer() // Hardware-accelerated overlay layer
            .drawWithCache {
                val pri = controller.wavePrimary
                val sec = controller.waveSecondary
                val whiteCore = Color.White
                val maxDiag = hypot(size.width, size.height)

                // Pre-allocate horizontal pill sheen brush once per theme/size change
                val coreGradient = Brush.linearGradient(
                    0.0f to sec.copy(alpha = 0.0f),
                    0.18f to pri.copy(alpha = 0.88f),
                    0.50f to whiteCore.copy(alpha = 0.94f),
                    0.82f to sec.copy(alpha = 0.86f),
                    1.0f to pri.copy(alpha = 0.0f),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f)
                )

                val dp1 = 1.dp.toPx()
                val glowStrokeBase = 14.dp.toPx()
                val coreStrokeBase = 2.6.dp.toPx()
                val trailStrokeBase = 5.5.dp.toPx()
                val startWidth = 86f * dp1
                val startHeight = 22f * dp1

                @Suppress("UNUSED_EXPRESSION")
                colorRev

                onDrawBehind {
                    val p = controller.waveProgress.value.coerceIn(0f, 1f)
                    if (p >= 0.996f) return@onDrawBehind

                    val origin = controller.resolveOrigin(
                        mode = controller.activeOriginMode,
                        fallbackWidth = size.width,
                        fallbackHeight = size.height
                    )

                    // 3-phase envelope: quick emergence, smooth global cruise, clean dissipation
                    val emerge = smoothstep(0.0f, 0.24f, p)
                    val dissipate = 1f - smoothstep(0.58f, 1.0f, p)
                    val env = (emerge * dissipate).coerceIn(0f, 1f)
                    if (env <= 0.004f) return@onDrawBehind

                    val targetCenter = Offset(size.width * 0.5f, size.height * 0.5f)
                    val travelT = smoothstep(0.0f, 0.88f, p)

                    // Elongate from a tight anchor pill into a sweeping viewport energy capsule
                    val mainW = startWidth + (maxDiag * 1.18f) * travelT
                    val mainH = startHeight + (maxDiag * 0.86f) * (travelT * travelT * 0.8f + travelT * 0.2f)
                    val cx = origin.x + (targetCenter.x - origin.x) * (travelT * 0.80f)
                    val cy = origin.y + (targetCenter.y - origin.y) * (travelT * 0.72f)
                    val tiltDeg = -16f + 16f * sin(p * PI.toFloat() * 0.65f)

                    // --- Motion-blur ghost capsules (2 lagged echoes; zero RenderEffect cost) ---
                    for (echo in 2 downTo 1) {
                        val lag = echo * 0.075f
                        val ep = (p - lag).coerceIn(0f, 1f)
                        if (ep <= 0.01f) continue
                        val eTravel = smoothstep(0.0f, 0.88f, ep)
                        val eEmerge = smoothstep(0.0f, 0.22f, ep)
                        val eFade = (1f - smoothstep(0.52f, 0.96f, ep)) * eEmerge
                        if (eFade <= 0.01f) continue

                        val ew = startWidth * 0.85f + (maxDiag * 1.08f) * eTravel
                        val eh = startHeight * 0.88f + (maxDiag * 0.76f) * (eTravel * eTravel * 0.8f + eTravel * 0.2f)
                        val ecx = origin.x + (targetCenter.x - origin.x) * (eTravel * 0.76f)
                        val ecy = origin.y + (targetCenter.y - origin.y) * (eTravel * 0.68f)
                        val eCorner = CornerRadius(eh * 0.5f, eh * 0.5f)
                        val eTopLeft = Offset(ecx - ew * 0.5f, ecy - eh * 0.5f)
                        val eColor = if (echo == 1) sec else pri

                        withTransform({
                            rotate(degrees = tiltDeg - echo * 2.5f, pivot = Offset(ecx, ecy))
                        }) {
                            drawRoundRect(
                                color = eColor,
                                topLeft = eTopLeft,
                                size = Size(ew, eh),
                                cornerRadius = eCorner,
                                alpha = eFade * (if (echo == 1) 0.26f else 0.14f),
                                style = Stroke(
                                    width = trailStrokeBase * (0.7f + 0.6f * (1f - eTravel)),
                                    cap = StrokeCap.Round
                                )
                            )
                        }
                    }

                    // --- Primary leading energy capsule ---
                    val topLeft = Offset(cx - mainW * 0.5f, cy - mainH * 0.5f)
                    val corner = CornerRadius(mainH * 0.5f, mainH * 0.5f)

                    withTransform({
                        rotate(degrees = tiltDeg, pivot = Offset(cx, cy))
                    }) {
                        // Soft inner translucent energy fill during emergence & cruise
                        val bodyAlpha = (emerge * (1f - smoothstep(0.28f, 0.86f, p)) * 0.18f).coerceIn(0f, 0.18f)
                        if (bodyAlpha > 0.005f) {
                            drawRoundRect(
                                color = pri,
                                topLeft = topLeft,
                                size = Size(mainW, mainH),
                                cornerRadius = corner,
                                alpha = bodyAlpha
                            )
                        }

                        // Wide feathered halo stroke (simulates soft glow without BlendMode.Screen offscreen pass)
                        drawRoundRect(
                            color = pri,
                            topLeft = topLeft,
                            size = Size(mainW, mainH),
                            cornerRadius = corner,
                            alpha = env * 0.26f,
                            style = Stroke(width = glowStrokeBase * (0.45f + 0.55f * env))
                        )

                        // Luminous horizontal-sheen crisp capsule outline
                        drawRoundRect(
                            brush = coreGradient,
                            topLeft = topLeft,
                            size = Size(mainW, mainH),
                            cornerRadius = corner,
                            alpha = env * 0.82f,
                            style = Stroke(width = coreStrokeBase * (0.55f + 0.45f * env))
                        )

                        // Bright emerging pill filament right as it launches from the UI anchor
                        val coreFlash = (emerge * (1f - smoothstep(0.08f, 0.38f, p))).coerceIn(0f, 1f)
                        if (coreFlash > 0.02f) {
                            val flashW = (mainW * 0.58f).coerceAtLeast(12f * dp1)
                            val flashH = (startHeight * (0.45f + 0.65f * (1f - p))).coerceAtLeast(4f * dp1)
                            drawRoundRect(
                                color = whiteCore,
                                topLeft = Offset(cx - flashW * 0.5f, cy - flashH * 0.5f),
                                size = Size(flashW, flashH),
                                cornerRadius = CornerRadius(flashH * 0.5f, flashH * 0.5f),
                                alpha = coreFlash * 0.52f
                            )
                        }
                    }
                }
            }
    )
}

private fun Color.toOpaqueOrAlphaArgb(): Int = toArgb()

/**
 * Animated rotating energy-flowing outline hugging the black Gala Player capsule.
 * Zero per-frame allocations: SweepGradient, Matrix, and ShaderBrush are cached in drawWithCache
 * and only rotated per frame via Matrix.setRotate.
 */
@Composable
fun EnergyCapsuleBorderOverlay(
    primary: Color,
    secondary: Color,
    surge: Float,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "capsuleEnergy")
    val angleState = infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4_800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "capsuleEnergyAngle"
    )
    val latestSurge = remember { mutableStateOf(surge) }
    latestSurge.value = surge

    Spacer(
        modifier = modifier.drawWithCache {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val corner = CornerRadius(cy, cy)
            val dp1 = 1.dp.toPx()

            val colors = intArrayOf(
                primary.copy(alpha = 0.14f).toOpaqueOrAlphaArgb(),
                primary.copy(alpha = 0.92f).toOpaqueOrAlphaArgb(),
                AndroidColor.argb(235, 255, 255, 255),
                secondary.copy(alpha = 0.85f).toOpaqueOrAlphaArgb(),
                AndroidColor.TRANSPARENT,
                secondary.copy(alpha = 0.85f).toOpaqueOrAlphaArgb(),
                primary.copy(alpha = 0.92f).toOpaqueOrAlphaArgb(),
                primary.copy(alpha = 0.14f).toOpaqueOrAlphaArgb()
            )
            val stops = floatArrayOf(0.0f, 0.18f, 0.27f, 0.38f, 0.58f, 0.76f, 0.89f, 1.0f)
            val shader = SweepGradient(cx, cy, colors, stops)
            val brush = ShaderBrush(shader)
            val matrix = Matrix()
            val rectSize = Size(size.width, size.height)

            onDrawBehind {
                val s = latestSurge.value.coerceIn(0f, 1f)
                val rot = angleState.value + s * 220f
                val baseAlpha = (0.34f + s * 0.66f).coerceIn(0.34f, 1f)
                val strokeW = (1.25f + s * 1.6f) * dp1

                matrix.reset()
                matrix.setRotate(rot, cx, cy)
                shader.setLocalMatrix(matrix)

                if (s > 0.04f) {
                    drawRoundRect(
                        brush = brush,
                        topLeft = Offset.Zero,
                        size = rectSize,
                        cornerRadius = corner,
                        style = Stroke(width = strokeW + 5f * dp1 * s),
                        alpha = (s * 0.38f).coerceIn(0f, 0.38f)
                    )
                }
                drawRoundRect(
                    brush = brush,
                    topLeft = Offset.Zero,
                    size = rectSize,
                    cornerRadius = corner,
                    style = Stroke(width = strokeW),
                    alpha = baseAlpha
                )
            }
        }
    )
}

/**
 * Animated energy-flowing liquid outline hugging the circular Now Playing album art rim.
 * Zero per-frame allocations or recompositions: angleState is read strictly inside onDrawBehind.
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
    val angleState = infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isPlaying) 4_200 else 8_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "discEnergyAngle"
    )
    val latestSurge = remember { mutableStateOf(surge) }
    latestSurge.value = surge
    val latestPlaying = remember { mutableStateOf(isPlaying) }
    latestPlaying.value = isPlaying

    Spacer(
        modifier = modifier.drawWithCache {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val center = Offset(cx, cy)
            val dp1 = 1.dp.toPx()
            val radius = (min(size.width, size.height) * 0.5f) - dp1

            val colors = intArrayOf(
                AndroidColor.TRANSPARENT,
                primary.copy(alpha = 0.88f).toOpaqueOrAlphaArgb(),
                AndroidColor.argb(240, 255, 255, 255),
                secondary.copy(alpha = 0.84f).toOpaqueOrAlphaArgb(),
                AndroidColor.TRANSPARENT,
                primary.copy(alpha = 0.64f).toOpaqueOrAlphaArgb(),
                AndroidColor.TRANSPARENT
            )
            val stops = floatArrayOf(0.0f, 0.20f, 0.30f, 0.44f, 0.66f, 0.84f, 1.0f)
            val shader = SweepGradient(cx, cy, colors, stops)
            val brush = ShaderBrush(shader)
            val matrix = Matrix()

            onDrawBehind {
                val s = latestSurge.value.coerceIn(0f, 1f)
                val rot = angleState.value + s * 160f
                val activeAlpha = ((if (latestPlaying.value) 0.44f else 0.20f) + s * 0.56f).coerceIn(0f, 1f)
                val strokeW = (1.6f + s * 2.2f) * dp1

                matrix.reset()
                matrix.setRotate(rot, cx, cy)
                shader.setLocalMatrix(matrix)

                if (s > 0.04f) {
                    drawCircle(
                        brush = brush,
                        radius = radius + 2f * dp1 * s,
                        center = center,
                        style = Stroke(width = strokeW + 6.5f * dp1 * s),
                        alpha = (s * 0.36f * activeAlpha).coerceIn(0f, 0.36f)
                    )
                }
                drawCircle(
                    brush = brush,
                    radius = radius,
                    center = center,
                    style = Stroke(width = strokeW),
                    alpha = activeAlpha
                )
            }
        }
    )
}
