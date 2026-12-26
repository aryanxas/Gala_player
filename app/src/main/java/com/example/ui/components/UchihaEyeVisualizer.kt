package com.example.ui.components

import android.content.Context
import android.content.res.Configuration
import android.graphics.Matrix
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.VisualizerFrame
import com.example.model.VisualizerSettings
import com.example.model.VisualizerStyle
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.withGlassShadow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Signature palette matching Section 1.4 & 4.9
private val SharinganCore = Color(0xFFFF1A1A)
private val SharinganMid = Color(0xFFCC0000)
private val SharinganRim = Color(0xFF990000)
private val SharinganLimbal = Color(0xFF080808)
private val UchihaSclera = Color(0xFFF5F5FA)
private val RinneganCore = Color(0xFFF0E4FF)
private val RinneganLavender = Color(0xFFC69BFF)
private val RinneganRing = Color(0xFF1A1024)
private val RinneganBloom = Color(0xFFB44CFF)

enum class EyeLayoutMode(val label: String) {
    AUTO("Auto"),
    SINGLE("Single Eye"),
    DUAL("Dual Eyes")
}

enum class EyeSpinIntensity(val label: String, val speedMul: Float) {
    CALM("Calm", 0.55f),
    SYNC("Sync to BPM", 1.0f),
    AGGRESSIVE("Aggressive", 1.85f)
}

private data class EyeEmber(
    val angle: Float,
    val baseDist: Float,
    val speed: Float,
    val sizeFrac: Float,
    val phase: Float
)

/**
 * Checks once whether the user has dropped an optional hybrid Rinnegan Loop asset into
 * `app/src/main/assets/` (`rinnegan_eyes.webp`, `rinnegan_eyes.gif`, or `rinnegan_eyes.png`).
 */
private fun findBundledRinneganAsset(context: Context): String? = runCatching {
    val files = context.assets.list("")?.toSet().orEmpty()
    val candidate = listOf("rinnegan_eyes.webp", "rinnegan_eyes.gif", "rinnegan_eyes.png")
        .firstOrNull { it in files }
    candidate?.let { "file:///android_asset/$it" }
}.getOrNull()

/**
 * Procedural high-DPI OLED `#000000` Uchiha Eye Visualizer supporting:
 * - 3-Tomoe Sharingan (crimson radial iris, 120°-spaced comma tomoe, stationary glossy specular arc)
 * - Rinnegan (6 concentric rings spanning sclera, pale lavender-white fill, vivid violet bloom)
 * - Madara Beat-Drop Morph (expanding Rinnegan rings on drop with 7s cooldown + 220/260ms eyelid blink)
 * - Hybrid Rinnegan Loop preset (optional bundled asset with procedural fallback + beat pulse)
 * - Delta-time (dt) 60/90/120Hz animation loop that pauses cleanly in the background
 * - BPM-sync fallback when live PCM/FFT isn't available (zero RECORD_AUDIO permission required)
 */
@Composable
fun UchihaEyeVisualizer(
    style: VisualizerStyle,
    frame: VisualizerFrame,
    isPlaying: Boolean,
    bpm: Int?,
    settings: VisualizerSettings,
    layoutMode: EyeLayoutMode = EyeLayoutMode.AUTO,
    spinIntensity: EyeSpinIntensity = EyeSpinIntensity.SYNC,
    onTapMorphOrPlay: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (style == VisualizerStyle.SHARINGAN) {
        val bandsList = remember(frame) { frame.bands64.toList() }
        val speedMul = spinIntensity.speedMul.coerceIn(0.6f, 1.8f)
        SharinganVisualizer(
            amplitude = (frame.rmsEnergy * settings.sensitivity).coerceIn(0f, 1f),
            bassBeat = (max(frame.bassEnergy, frame.beatPulse) * settings.sensitivity).coerceIn(0f, 1f),
            fftBands = bandsList,
            isPlaying = isPlaying,
            modifier = modifier,
            idleTomoeSpeed = 20f * speedMul,
            maxTomoeSpeed = 280f * speedMul,
            idleParticleSpeed = 0.45f * speedMul,
            maxParticleSpeed = 3.6f * speedMul,
            tomoeDecayRate = 1.8f,
            particleDecayRate = 2.2f
        )
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val config = LocalConfiguration.current
    val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
    val showDual = when (layoutMode) {
        EyeLayoutMode.SINGLE -> false
        EyeLayoutMode.DUAL -> true
        EyeLayoutMode.AUTO -> isLandscape
    }

    val bundledAssetUri: String? = null

    // Reusable zero-allocation objects for the draw loop
    val eyePath = remember { Path() }
    val tomoePath = remember { Path() }
    val lashPath = remember { Path() }
    val embers = remember {
        val rng = Random(69420)
        Array(18) {
            EyeEmber(
                angle = rng.nextFloat() * (2f * PI.toFloat()),
                baseDist = 0.88f + rng.nextFloat() * 0.42f,
                speed = 0.14f + rng.nextFloat() * 0.34f,
                sizeFrac = 0.008f + rng.nextFloat() * 0.014f,
                phase = rng.nextFloat() * 10f
            )
        }
    }

    // Animation state updated inside frame loop (read strictly in draw phase where possible)
    var spinAngleRad by remember { mutableFloatStateOf(0f) }
    var elapsedSec by remember { mutableFloatStateOf(0f) }
    var effectivePulse by remember { mutableFloatStateOf(0f) }
    var effectiveBass by remember { mutableFloatStateOf(0f) }

    // Blink & Madara morph state machine
    // blinkAmount: 0f = open, 1f = completely shut
    var blinkAmount by remember { mutableFloatStateOf(0f) }
    var isRinneganActive by remember(style) { mutableStateOf(false) }
    var morphProgress by remember(style) { mutableFloatStateOf(0f) }
    var morphPhase by remember { mutableStateOf(0) } // 0=idle, 1=expanding, 2=holding, 3=closing, 4=opening
    var phaseTimer by remember { mutableFloatStateOf(0f) }
    var lastMorphMs by remember { mutableLongStateOf(0L) }
    var nextNaturalBlinkSec by remember { mutableFloatStateOf(6.5f) }
    var naturalBlinkTimer by remember { mutableFloatStateOf(0f) } // > 0 means blinking
    var manualTrigger by remember { mutableLongStateOf(0L) }

    val safeBpm = (bpm ?: 118).coerceIn(60, 185)
    val beatsPerSec = safeBpm / 60f

    // Single delta-time frame loop tuned for 60 / 90 / 120Hz phones
    LaunchedEffect(style, isPlaying, safeBpm, spinIntensity, lifecycleOwner) {
        var lastNs = 0L
        var prevManual = manualTrigger
        while (true) {
            withFrameNanos { ns ->
                if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    lastNs = ns
                    return@withFrameNanos
                }
                val dt = if (lastNs == 0L) 0.016f else ((ns - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNs = ns
                elapsedSec += dt

                // BPM-sync fallback when real PCM/FFT isn't active (e.g., cross-origin streams)
                val beatPhase = (elapsedSec * beatsPerSec) % 1f
                val synthBeat = if (isPlaying) {
                    val sharp = (1f - beatPhase * 2.4f).coerceIn(0f, 1f)
                    sharp * sharp
                } else {
                    0f
                }
                val rawPulse = if (frame.isLivePcm) frame.beatPulse else max(frame.beatPulse, synthBeat * 0.85f)
                val rawBass = if (frame.isLivePcm) frame.bassEnergy else max(frame.bassEnergy, synthBeat * 0.72f)
                val targetPulse = (rawPulse * settings.sensitivity).coerceIn(0f, 1.25f)
                val targetBass = (rawBass * settings.sensitivity).coerceIn(0f, 1.15f)
                val smooth = (1f - settings.damping * 0.65f).coerceIn(0.18f, 0.65f)
                effectivePulse += (targetPulse - effectivePulse) * min(1f, dt * 18f * smooth + 0.14f)
                effectiveBass += (targetBass - effectiveBass) * min(1f, dt * 14f * smooth + 0.12f)

                // Continuous delta-time tomoe spin (calm idle ~0.42 rad/s, accelerates with BPM & beat kick)
                val baseIdle = 0.42f * spinIntensity.speedMul
                val activeSpin = if (isPlaying) {
                    (0.9f + (safeBpm / 110f) * 1.15f + effectivePulse * 4.4f + effectiveBass * 2.1f) * spinIntensity.speedMul
                } else {
                    baseIdle * 0.55f
                }
                spinAngleRad = (spinAngleRad + activeSpin * dt) % (2f * PI.toFloat())

                // Handle manual tap-to-blink / tap-to-morph
                val manualFired = manualTrigger != prevManual
                if (manualFired) prevManual = manualTrigger

                val nowMs = ns / 1_000_000L
                when (style) {
                    VisualizerStyle.MADARA -> {
                        val dropTriggered = isPlaying &&
                            morphPhase == 0 &&
                            !isRinneganActive &&
                            (nowMs - lastMorphMs) > 7_000L &&
                            (effectivePulse > 0.78f && effectiveBass > 0.56f)

                        if (manualFired && morphPhase == 0) {
                            lastMorphMs = nowMs
                            if (!isRinneganActive) {
                                morphPhase = 1
                                phaseTimer = 0f
                            } else {
                                morphPhase = 3
                                phaseTimer = 0f
                            }
                        } else if (dropTriggered) {
                            lastMorphMs = nowMs
                            morphPhase = 1
                            phaseTimer = 0f
                        }

                        when (morphPhase) {
                            1 -> { // Expand concentric Rinnegan rings from pupil across sclera
                                phaseTimer += dt
                                val p = (phaseTimer / 0.48f).coerceIn(0f, 1f)
                                morphProgress = p
                                if (p >= 1f) {
                                    isRinneganActive = true
                                    morphPhase = 2
                                    phaseTimer = 0f
                                }
                            }
                            2 -> { // Hold violet Rinnegan during drop
                                phaseTimer += dt
                                morphProgress = 1f
                                if (phaseTimer >= 2.8f) {
                                    morphPhase = 3
                                    phaseTimer = 0f
                                }
                            }
                            3 -> { // Smooth eyelid blink shut (~220ms)
                                phaseTimer += dt
                                val p = (phaseTimer / 0.22f).coerceIn(0f, 1f)
                                blinkAmount = p * p
                                if (p >= 1f) {
                                    isRinneganActive = false
                                    morphProgress = 0f
                                    morphPhase = 4
                                    phaseTimer = 0f
                                }
                            }
                            4 -> { // Smooth eyelid blink back open (~260ms)
                                phaseTimer += dt
                                val p = (phaseTimer / 0.26f).coerceIn(0f, 1f)
                                blinkAmount = (1f - p) * (1f - p)
                                if (p >= 1f) {
                                    blinkAmount = 0f
                                    morphPhase = 0
                                }
                            }
                            else -> {
                                // Subtle occasional natural blink
                                if (manualFired) naturalBlinkTimer = 0.001f
                                if (elapsedSec >= nextNaturalBlinkSec) {
                                    naturalBlinkTimer = 0.001f
                                    nextNaturalBlinkSec = elapsedSec + 5.5f + Random.nextFloat() * 4.0f
                                }
                                if (naturalBlinkTimer > 0f) {
                                    naturalBlinkTimer += dt
                                    blinkAmount = when {
                                        naturalBlinkTimer < 0.14f -> (naturalBlinkTimer / 0.14f)
                                        naturalBlinkTimer < 0.30f -> (1f - (naturalBlinkTimer - 0.14f) / 0.16f).coerceIn(0f, 1f)
                                        else -> {
                                            naturalBlinkTimer = 0f
                                            0f
                                        }
                                    }
                                } else {
                                    blinkAmount = 0f
                                }
                            }
                        }
                    }
                    else -> {
                        isRinneganActive = false
                        morphProgress = 0f
                        morphPhase = 0
                        if (manualFired) naturalBlinkTimer = 0.001f
                        if (elapsedSec >= nextNaturalBlinkSec) {
                            naturalBlinkTimer = 0.001f
                            nextNaturalBlinkSec = elapsedSec + 6.5f + Random.nextFloat() * 4.5f
                        }
                        if (naturalBlinkTimer > 0f) {
                            naturalBlinkTimer += dt
                            blinkAmount = when {
                                naturalBlinkTimer < 0.14f -> (naturalBlinkTimer / 0.14f)
                                naturalBlinkTimer < 0.32f -> (1f - (naturalBlinkTimer - 0.14f) / 0.18f).coerceIn(0f, 1f)
                                else -> {
                                    naturalBlinkTimer = 0f
                                    0f
                                }
                            }
                        } else {
                            blinkAmount = 0f
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                manualTrigger = System.nanoTime()
                onTapMorphOrPlay?.invoke()
            }
            .testTag("uchiha_eye_visualizer"),
        contentAlignment = Alignment.Center
    ) {
        if (false && bundledAssetUri != null) {
            // Optional Hybrid Loop Preset: centered asset with beat-driven pulse + vignette & corner mask
            val pulseScale = if (isPlaying) 1f + effectivePulse * 0.06f * settings.bounce else 0.98f
            val glowAlpha = (if (isPlaying) 0.25f + effectiveBass * 0.42f else 0.10f) * settings.glow
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val r = size.minDimension * 0.56f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(RinneganBloom.copy(alpha = glowAlpha.coerceIn(0f, 0.65f)), Color.Transparent),
                            center = center,
                            radius = r
                        ),
                        radius = r,
                        center = center
                    )
                }
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(bundledAssetUri)
                        .crossfade(false)
                        .build(),
                    contentDescription = "Rinnegan Loop Visualizer",
                    contentScale = ContentScale.Fit,
                    alpha = if (isPlaying) 1f else 0.62f,
                    modifier = Modifier
                        .fillMaxSize(0.92f)
                        .clip(RoundedCornerShape(16.dp))
                )
                // Edge vignette + subtle bottom-right corner blend mask
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.58f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = 0.92f)
                            ),
                            center = center,
                            radius = size.maxDimension * 0.62f / pulseScale.coerceAtLeast(0.9f)
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.Black, Color.Transparent),
                            center = Offset(size.width * 0.94f, size.height * 0.92f),
                            radius = size.minDimension * 0.22f
                        )
                    )
                }
            }
        } else {
            // Pure procedural high-DPI OLED vector eye canvas
            Canvas(modifier = Modifier.fillMaxSize()) {
                val glowBoost = settings.glow.coerceIn(0.2f, 2.0f)
                val bounceMul = settings.bounce.coerceIn(0.3f, 2.0f)
                val isVioletPhase = morphProgress > 0.45f
                val activeBloomColor = if (isVioletPhase) RinneganBloom else SharinganCore

                // Subtle ambient OLED radial vignette behind eye(s)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            activeBloomColor.copy(
                                alpha = ((0.14f + effectiveBass * 0.24f + effectivePulse * 0.14f) * glowBoost)
                                    .coerceIn(0.06f, 0.52f)
                            ),
                            Color.Transparent
                        ),
                        center = center,
                        radius = size.minDimension * 0.68f
                    ),
                    radius = size.minDimension * 0.68f,
                    center = center
                )

                // Drifting ambient embers
                for (ember in embers) {
                    val a = ember.angle + elapsedSec * ember.speed * if (isPlaying) 1.35f else 0.35f
                    val drift = sin(elapsedSec * 1.4f + ember.phase) * 0.05f
                    val dist = (ember.baseDist + drift + effectivePulse * 0.06f) * (size.minDimension * 0.42f)
                    val ex = center.x + cos(a) * dist
                    val ey = center.y + sin(a) * dist
                    val eAlpha = ((0.18f + 0.32f * (0.5f + 0.5f * sin(elapsedSec * 2.2f + ember.phase))) *
                        if (isPlaying) 1f else 0.4f).coerceIn(0f, 0.65f)
                    drawCircle(
                        color = activeBloomColor.copy(alpha = eAlpha),
                        radius = size.minDimension * ember.sizeFrac * (1f + effectivePulse * 0.28f),
                        center = Offset(ex, ey)
                    )
                }

                // Circular radial FFT bars orbiting the eye halo
                val haloRadius = if (showDual) size.minDimension * 0.40f else size.minDimension * 0.35f
                drawOrbitalFftRing(
                    center = center,
                    baseR = haloRadius,
                    maxSpike = size.minDimension * (0.065f + 0.03f * bounceMul),
                    bands = frame.bands,
                    synthTime = elapsedSec,
                    isPlaying = isPlaying,
                    isLivePcm = frame.isLivePcm,
                    pulse = effectivePulse,
                    color = if (isVioletPhase) RinneganBloom else SharinganCore,
                    secondary = if (isVioletPhase) RinneganCore else Color(0xFFFF6B6B),
                    alphaScale = (0.55f + 0.35f * glowBoost).coerceIn(0.3f, 0.95f)
                )

                if (showDual) {
                    val eyeW = min(size.width * 0.39f, size.height * 0.64f)
                    val eyeH = eyeW * 0.46f
                    val gap = eyeW * 0.16f
                    drawSingleUchihaEye(
                        eyeCenter = Offset(center.x - eyeW * 0.5f - gap * 0.5f, center.y),
                        eyeW = eyeW,
                        eyeH = eyeH,
                        mirrored = false,
                        spinAngleRad = spinAngleRad,
                        blinkAmount = blinkAmount,
                        morphProgress = morphProgress,
                        beatPulse = effectivePulse * bounceMul,
                        isPlaying = isPlaying,
                        glowBoost = glowBoost,
                        eyePath = eyePath,
                        tomoePath = tomoePath,
                        lashPath = lashPath
                    )
                    drawSingleUchihaEye(
                        eyeCenter = Offset(center.x + eyeW * 0.5f + gap * 0.5f, center.y),
                        eyeW = eyeW,
                        eyeH = eyeH,
                        mirrored = true,
                        spinAngleRad = -spinAngleRad,
                        blinkAmount = blinkAmount,
                        morphProgress = morphProgress,
                        beatPulse = effectivePulse * bounceMul,
                        isPlaying = isPlaying,
                        glowBoost = glowBoost,
                        eyePath = eyePath,
                        tomoePath = tomoePath,
                        lashPath = lashPath
                    )
                } else {
                    val eyeW = min(size.width * 0.86f, size.height * 0.78f)
                    val eyeH = eyeW * 0.48f
                    drawSingleUchihaEye(
                        eyeCenter = center,
                        eyeW = eyeW,
                        eyeH = eyeH,
                        mirrored = false,
                        spinAngleRad = spinAngleRad,
                        blinkAmount = blinkAmount,
                        morphProgress = morphProgress,
                        beatPulse = effectivePulse * bounceMul,
                        isPlaying = isPlaying,
                        glowBoost = glowBoost,
                        eyePath = eyePath,
                        tomoePath = tomoePath,
                        lashPath = lashPath
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawOrbitalFftRing(
    center: Offset,
    baseR: Float,
    maxSpike: Float,
    bands: FloatArray,
    synthTime: Float,
    isPlaying: Boolean,
    isLivePcm: Boolean,
    pulse: Float,
    color: Color,
    secondary: Color,
    alphaScale: Float
) {
    val barCount = 48
    val strokeW = 2.4.dp.toPx()
    for (i in 0 until barCount) {
        val norm = i.toFloat() / barCount
        val mirrored = if (norm < 0.5f) norm * 2f else (1f - norm) * 2f
        val idx = (mirrored * bands.lastIndex).toInt().coerceIn(0, bands.lastIndex)
        val mag = if (isLivePcm) {
            bands[idx].coerceIn(0.05f, 1f)
        } else if (isPlaying) {
            val wave = 0.5f + 0.5f * sin(synthTime * 5.2f + i * 0.55f)
            (0.18f + wave * 0.36f + pulse * 0.48f).coerceIn(0.08f, 1f)
        } else {
            0.07f
        }
        val angle = norm * 2.0 * PI - PI / 2.0
        val len = mag * maxSpike + pulse * 6f
        val r0 = baseR
        val r1 = baseR + len
        val sx = center.x + (cos(angle) * r0).toFloat()
        val sy = center.y + (sin(angle) * r0).toFloat()
        val ex = center.x + (cos(angle) * r1).toFloat()
        val ey = center.y + (sin(angle) * r1).toFloat()
        drawLine(
            color = if (mag > 0.62f) secondary.copy(alpha = alphaScale * 0.85f) else color.copy(alpha = alphaScale * 0.68f),
            start = Offset(sx, sy),
            end = Offset(ex, ey),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawSingleUchihaEye(
    eyeCenter: Offset,
    eyeW: Float,
    eyeH: Float,
    mirrored: Boolean,
    spinAngleRad: Float,
    blinkAmount: Float,
    morphProgress: Float,
    beatPulse: Float,
    isPlaying: Boolean,
    glowBoost: Float,
    eyePath: Path,
    tomoePath: Path,
    lashPath: Path
) {
    val halfW = eyeW * 0.5f
    val openFactor = (1f - blinkAmount).coerceIn(0.015f, 1f)
    val curHalfH = eyeH * 0.5f * openFactor
    val dir = if (mirrored) -1f else 1f

    // Sharp angled Uchiha almond contour
    val innerX = eyeCenter.x - dir * halfW * 0.98f
    val innerY = eyeCenter.y + curHalfH * 0.14f
    val outerX = eyeCenter.x + dir * halfW * 1.02f
    val outerY = eyeCenter.y - curHalfH * 0.24f

    eyePath.reset()
    eyePath.moveTo(innerX, innerY)
    eyePath.cubicTo(
        eyeCenter.x - dir * halfW * 0.42f, eyeCenter.y - curHalfH * 1.18f,
        eyeCenter.x + dir * halfW * 0.46f, eyeCenter.y - curHalfH * 1.12f,
        outerX, outerY
    )
    eyePath.cubicTo(
        eyeCenter.x + dir * halfW * 0.48f, eyeCenter.y + curHalfH * 1.08f,
        eyeCenter.x - dir * halfW * 0.36f, eyeCenter.y + curHalfH * 1.14f,
        innerX, innerY
    )
    eyePath.close()

    // Sclera base + clipped interior
    val irisRadius = (eyeH * 0.46f) * (1f + beatPulse * 0.045f)
    val pupilRadius = irisRadius * (0.20f + beatPulse * 0.055f).coerceIn(0.18f, 0.30f)

    clipPath(eyePath) {
        // Sclera fill
        drawRect(
            color = UchihaSclera,
            topLeft = Offset(eyeCenter.x - halfW * 1.2f, eyeCenter.y - eyeH),
            size = Size(eyeW * 1.3f, eyeH * 2f)
        )

        // Rinnegan full-eye violet expansion when morphProgress > 0
        if (morphProgress > 0.01f) {
            val expandR = morphProgress * halfW * 1.25f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(RinneganCore, RinneganLavender, RinneganLavender.copy(alpha = 0.90f)),
                    center = eyeCenter,
                    radius = expandR.coerceAtLeast(1f)
                ),
                radius = expandR,
                center = eyeCenter
            )
            // 6 concentric Rinnegan ripple rings expanding across iris and sclera
            for (rIdx in 1..6) {
                val ringR = expandR * (rIdx / 6f)
                if (ringR > irisRadius * 0.22f) {
                    drawCircle(
                        color = RinneganRing.copy(alpha = (0.85f * morphProgress).coerceIn(0f, 0.92f)),
                        radius = ringR,
                        center = eyeCenter,
                        style = Stroke(width = (eyeH * 0.018f).coerceAtLeast(1.8f))
                    )
                }
            }
        }

        // Sharingan crimson iris (visible directly or peeking outside corners during morph)
        if (morphProgress < 0.96f) {
            val irisAlpha = (1f - morphProgress * 0.85f).coerceIn(0f, 1f)
            // Deep crimson radial iris
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        SharinganCore.copy(alpha = irisAlpha),
                        SharinganMid.copy(alpha = irisAlpha),
                        SharinganRim.copy(alpha = irisAlpha)
                    ),
                    center = eyeCenter,
                    radius = irisRadius
                ),
                radius = irisRadius,
                center = eyeCenter
            )
            // Outer dark limbal rim
            drawCircle(
                color = SharinganLimbal.copy(alpha = irisAlpha),
                radius = irisRadius,
                center = eyeCenter,
                style = Stroke(width = (irisRadius * 0.095f).coerceAtLeast(2.4f))
            )

            // Rotating inner ring + 3 crisp comma-shaped tomoe spaced exactly 120° apart
            val tomoeRingR = irisRadius * 0.56f
            val deg = Math.toDegrees(spinAngleRad.toDouble()).toFloat()
            rotate(degrees = deg, pivot = eyeCenter) {
                drawCircle(
                    color = SharinganLimbal.copy(alpha = 0.82f * irisAlpha),
                    radius = tomoeRingR,
                    center = eyeCenter,
                    style = Stroke(width = (irisRadius * 0.036f).coerceAtLeast(1.4f))
                )
                for (t in 0..2) {
                    val baseDeg = t * 120f
                    rotate(degrees = baseDeg, pivot = eyeCenter) {
                        val tx = eyeCenter.x
                        val ty = eyeCenter.y - tomoeRingR
                        val headR = irisRadius * 0.145f
                        drawCircle(
                            color = SharinganLimbal.copy(alpha = irisAlpha),
                            radius = headR,
                            center = Offset(tx, ty)
                        )
                        // Comma tail curving along the ring
                        tomoePath.reset()
                        tomoePath.moveTo(tx + headR * 0.15f, ty - headR * 0.92f)
                        tomoePath.cubicTo(
                            tx + headR * 1.45f, ty - headR * 0.65f,
                            tx + headR * 1.55f, ty + headR * 0.85f,
                            tx + headR * 0.55f, ty + headR * 1.35f
                        )
                        tomoePath.cubicTo(
                            tx + headR * 0.92f, ty + headR * 0.45f,
                            tx + headR * 0.72f, ty - headR * 0.05f,
                            tx + headR * 0.05f, ty + headR * 0.20f
                        )
                        tomoePath.close()
                        drawPath(tomoePath, color = SharinganLimbal.copy(alpha = irisAlpha))
                    }
                }
                // Subtle burst trail arcs on heavy beat kicks
                if (isPlaying && beatPulse > 0.35f) {
                    val trailAlpha = (beatPulse * 0.45f * irisAlpha).coerceAtMost(0.55f)
                    for (t in 0..2) {
                        drawArc(
                            color = Color.White.copy(alpha = trailAlpha * 0.65f),
                            startAngle = t * 120f - 118f,
                            sweepAngle = 30f,
                            useCenter = false,
                            topLeft = Offset(eyeCenter.x - tomoeRingR, eyeCenter.y - tomoeRingR),
                            size = Size(tomoeRingR * 2f, tomoeRingR * 2f),
                            style = Stroke(width = (irisRadius * 0.025f).coerceAtLeast(1.2f), cap = StrokeCap.Round)
                        )
                    }
                }
            }
        }

        // Kick-dilating central black pupil
        drawCircle(
            color = if (morphProgress > 0.5f) RinneganRing else SharinganLimbal,
            radius = if (morphProgress > 0.5f) pupilRadius * 0.82f else pupilRadius,
            center = eyeCenter
        )

        // Stationary glossy white specular arc (stays fixed while tomoe spin underneath)
        val specR = irisRadius * 0.74f
        drawArc(
            color = Color.White.copy(alpha = 0.58f),
            startAngle = -142f,
            sweepAngle = 46f,
            useCenter = false,
            topLeft = Offset(eyeCenter.x - specR, eyeCenter.y - specR),
            size = Size(specR * 2f, specR * 2f),
            style = Stroke(width = (irisRadius * 0.075f).coerceAtLeast(2f), cap = StrokeCap.Round)
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.78f),
            radius = (irisRadius * 0.09f).coerceAtLeast(2.2f),
            center = Offset(eyeCenter.x - irisRadius * 0.32f, eyeCenter.y - irisRadius * 0.34f)
        )

        // Inner upper eyelid shadow for depth
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Black.copy(alpha = 0.52f), Color.Transparent),
                startY = eyeCenter.y - curHalfH * 1.1f,
                endY = eyeCenter.y - curHalfH * 0.15f
            ),
            topLeft = Offset(eyeCenter.x - halfW * 1.2f, eyeCenter.y - curHalfH * 1.2f),
            size = Size(eyeW * 1.3f, curHalfH * 1.2f)
        )
    }

    // Crisp outer lash / eyelid contour lines
    val glowColor = if (morphProgress > 0.5f) RinneganBloom else SharinganCore
    if (glowBoost > 0.25f) {
        drawPath(
            path = eyePath,
            color = glowColor.copy(alpha = (0.26f + beatPulse * 0.25f).coerceIn(0.12f, 0.58f)),
            style = Stroke(width = (eyeH * 0.045f).coerceAtLeast(4f), join = StrokeJoin.Round)
        )
    }
    drawPath(
        path = eyePath,
        color = Color(0xFF040406),
        style = Stroke(width = (eyeH * 0.032f).coerceAtLeast(2.8f), join = StrokeJoin.Round)
    )
    // Sharp upper Uchiha lash wing
    lashPath.reset()
    lashPath.moveTo(innerX, innerY)
    lashPath.cubicTo(
        eyeCenter.x - dir * halfW * 0.42f, eyeCenter.y - curHalfH * 1.20f,
        eyeCenter.x + dir * halfW * 0.46f, eyeCenter.y - curHalfH * 1.14f,
        outerX + dir * halfW * 0.09f, outerY - eyeH * 0.06f * openFactor
    )
    drawPath(
        path = lashPath,
        color = Color(0xFF020204),
        style = Stroke(width = (eyeH * 0.055f).coerceAtLeast(3.8f), cap = StrokeCap.Round)
    )
}

/**
 * Auto-hiding Crystal Glass pill control strip for the Eye Visualizer presets,
 * layout mode (`Single` / `Dual`), and spin intensity (`Calm` / `Sync to BPM` / `Aggressive`).
 */
@Composable
fun EyeVisualizerControlBar(
    visible: Boolean,
    activeStyle: VisualizerStyle,
    layoutMode: EyeLayoutMode,
    spinIntensity: EyeSpinIntensity,
    onSelectStyle: (VisualizerStyle) -> Unit,
    onSelectLayout: (EyeLayoutMode) -> Unit,
    onSelectSpinIntensity: (EyeSpinIntensity) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassTokens.current
    val eyeStyles = remember {
        listOf(
            VisualizerStyle.SHARINGAN,
            VisualizerStyle.MADARA,
            VisualizerStyle.HALO
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Eye Style selector pills
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(glass.dockFill)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                eyeStyles.forEach { st ->
                    val selected = st == activeStyle
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (selected) {
                            glass.pillActiveFill
                        } else {
                            Color.Transparent
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) {
                                glass.activeRimTopColor
                            } else {
                                glass.rimBottomColor.copy(alpha = 0.45f)
                            }
                        ),
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable { onSelectStyle(st) }
                            .testTag("eye_style_${st.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Text(
                                text = st.displayName,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ).withGlassShadow(glass),
                                color = glass.textPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Layout + Spin intensity row
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(glass.dockFill)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(EyeLayoutMode.SINGLE, EyeLayoutMode.DUAL).forEach { mode ->
                    val selected = layoutMode == mode
                    SmallGlassOptionPill(
                        label = mode.label,
                        selected = selected,
                        onClick = { onSelectLayout(mode) },
                        testTag = "eye_layout_${mode.name.lowercase()}"
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                EyeSpinIntensity.entries.forEach { intensity ->
                    val selected = spinIntensity == intensity
                    SmallGlassOptionPill(
                        label = intensity.label,
                        selected = selected,
                        onClick = { onSelectSpinIntensity(intensity) },
                        testTag = "eye_spin_${intensity.name.lowercase()}"
                    )
                }
            }
        }
    }
}

@Composable
private fun SmallGlassOptionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val glass = LocalGlassTokens.current
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) glass.pillActiveFill else glass.pillUnselectedFill,
        border = BorderStroke(
            width = 0.8.dp,
            color = if (selected) glass.activeRimTopColor else glass.rimBottomColor.copy(alpha = 0.45f)
        ),
        modifier = Modifier
            .height(30.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ).withGlassShadow(glass),
                color = if (selected) glass.accentCyan else glass.textSecondary,
                maxLines = 1
            )
        }
    }
}
