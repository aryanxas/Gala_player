package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

private class SharinganParticle(
    var angleRad: Float,
    var distRatio: Float,   // 0f = iris edge, ~1.5f = outer fade edge
    var baseSpeed: Float,
    var radiusDp: Float,
    var isSpark: Boolean,
    var alpha: Float
)

private class SharinganSimState(particleCount: Int) {
    val particles = ArrayList<SharinganParticle>(particleCount).apply {
        repeat(particleCount) { add(randomParticle(startScattered = true)) }
    }

    var tomoeRotationDeg: Float = 0f
    var tomoeVelocity: Float = 18f        // deg/sec
    var particleSpeed: Float = 0.45f      // multiplier
    var beatFlash: Float = 0f             // 0f..1f transient pulse
    var smoothBass: Float = 0f
    var prevBass: Float = 0f
    var lightningSeed: Int = 1

    fun randomParticle(startScattered: Boolean): SharinganParticle {
        val spark = Random.nextFloat() < 0.6f
        return SharinganParticle(
            angleRad = Random.nextFloat() * (2f * PI.toFloat()),
            distRatio = if (startScattered) Random.nextFloat() * 1.45f else Random.nextFloat() * 0.22f,
            baseSpeed = if (spark) 0.35f + Random.nextFloat() * 0.55f else 0.16f + Random.nextFloat() * 0.26f,
            radiusDp = if (spark) 1.2f + Random.nextFloat() * 2.1f else 3.5f + Random.nextFloat() * 6.5f,
            isSpark = spark,
            alpha = if (spark) 0.55f + Random.nextFloat() * 0.45f else 0.18f + Random.nextFloat() * 0.28f
        )
    }

    fun resetParticle(p: SharinganParticle, startScattered: Boolean) {
        val spark = Random.nextFloat() < 0.6f
        p.angleRad = Random.nextFloat() * (2f * PI.toFloat())
        p.distRatio = if (startScattered) Random.nextFloat() * 1.45f else Random.nextFloat() * 0.22f
        p.baseSpeed = if (spark) 0.35f + Random.nextFloat() * 0.55f else 0.16f + Random.nextFloat() * 0.26f
        p.radiusDp = if (spark) 1.2f + Random.nextFloat() * 2.1f else 3.5f + Random.nextFloat() * 6.5f
        p.isSpark = spark
        p.alpha = if (spark) 0.55f + Random.nextFloat() * 0.45f else 0.18f + Random.nextFloat() * 0.28f
    }
}

private class SharinganBrushCache {
    var lastCenter: Offset = Offset.Unspecified
    var lastMinDim: Float = -1f
    var lastAccent: Color = Color.Unspecified
    var bgGlow: Brush? = null
    var sclera: Brush? = null
    var irisGlow: Brush? = null
    var irisFill: Brush? = null
    var lidShadow: Brush? = null
    var lastEyeHalfH: Float = -1f
}

@Composable
fun SharinganVisualizer(
    amplitude: Float,                 // Overall normalized audio level: 0f..1f
    bassBeat: Float,                  // Normalized low-frequency / bass energy: 0f..1f
    fftBands: List<Float>,            // Spectrum bars (e.g. 32..64 values): 0f..1f
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    accentColor: Color = Color(0xFFFF1E3C),
    idleTomoeSpeed: Float = 20f,      // Slow quiet spin (deg/sec)
    maxTomoeSpeed: Float = 280f,      // Peak spin on heavy beat (deg/sec)
    idleParticleSpeed: Float = 0.45f, // Calm drift speed multiplier
    maxParticleSpeed: Float = 3.6f,   // Peak burst speed on beat
    tomoeDecayRate: Float = 1.8f,     // Higher = speeds down faster after beat
    particleDecayRate: Float = 2.2f,  // Higher = particles slow down faster
    particleCount: Int = 56,
    fftBandsArray: FloatArray? = null
) {
    val sim = remember(particleCount) { SharinganSimState(particleCount) }
    val brushCache = remember { SharinganBrushCache() }
    var frameTick by remember { mutableLongStateOf(0L) }

    val latestAmplitude by rememberUpdatedState(amplitude)
    val latestBassBeat by rememberUpdatedState(bassBeat)
    val latestFftBands by rememberUpdatedState(fftBands)
    val latestFftBandsArray by rememberUpdatedState(fftBandsArray)
    val latestIdleTomoeSpeed by rememberUpdatedState(idleTomoeSpeed)
    val latestMaxTomoeSpeed by rememberUpdatedState(maxTomoeSpeed)
    val latestIdleParticleSpeed by rememberUpdatedState(idleParticleSpeed)
    val latestMaxParticleSpeed by rememberUpdatedState(maxParticleSpeed)
    val latestTomoeDecayRate by rememberUpdatedState(tomoeDecayRate)
    val latestParticleDecayRate by rememberUpdatedState(particleDecayRate)

    // Reusable paths to avoid allocations in draw loop
    val eyePath = remember { Path() }
    val tomoePath = remember { Path() }
    val boltPath = remember { Path() }

    LaunchedEffect(isPlaying) {
        var lastNanos = 0L
        while (isActive) {
            var keepRunning = true
            withFrameNanos { now ->
                val dt = if (lastNanos == 0L) 0.016f
                else ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = now

                val bass = latestBassBeat.coerceIn(0f, 1f)
                val level = latestAmplitude.coerceIn(0f, 1f)
                val energy = (bass * 0.75f + level * 0.25f).coerceIn(0f, 1f)

                val hitDelta = (bass - sim.prevBass).coerceAtLeast(0f)
                sim.prevBass = bass
                val isBeatSpike = hitDelta > 0.10f && bass > 0.30f

                val bassFollowRate = if (bass > sim.smoothBass) 16f else 5f
                sim.smoothBass += (bass - sim.smoothBass) * (1f - exp(-bassFollowRate * dt))

                val idleTomoe = latestIdleTomoeSpeed
                val maxTomoe = latestMaxTomoeSpeed
                val idleParticle = latestIdleParticleSpeed
                val maxParticle = latestMaxParticleSpeed

                if (isPlaying) {
                    if (isBeatSpike) {
                        sim.beatFlash = (sim.beatFlash + hitDelta * 2.4f).coerceAtMost(1f)
                        sim.tomoeVelocity = (sim.tomoeVelocity + hitDelta * 420f).coerceAtMost(maxTomoe)
                        sim.particleSpeed = (sim.particleSpeed + hitDelta * 5.2f).coerceAtMost(maxParticle)
                        sim.lightningSeed = Random.nextInt(1, 100_000)
                    }

                    val targetTomoe = idleTomoe + energy * (maxTomoe - idleTomoe) * 0.6f
                    val targetParticle = idleParticle + energy * (maxParticle - idleParticle) * 0.55f

                    val tRate = if (targetTomoe > sim.tomoeVelocity) 10f else latestTomoeDecayRate
                    val pRate = if (targetParticle > sim.particleSpeed) 12f else latestParticleDecayRate

                    sim.tomoeVelocity += (targetTomoe - sim.tomoeVelocity) * (1f - exp(-tRate * dt))
                    sim.particleSpeed += (targetParticle - sim.particleSpeed) * (1f - exp(-pRate * dt))
                } else {
                    val stopFactor = 1f - exp(-2.5f * dt)
                    sim.tomoeVelocity += (0f - sim.tomoeVelocity) * stopFactor
                    sim.particleSpeed += (0f - sim.particleSpeed) * stopFactor
                    sim.smoothBass *= (1f - stopFactor)
                    if (sim.tomoeVelocity < 0.08f && sim.particleSpeed < 0.005f &&
                        sim.beatFlash < 0.005f && sim.smoothBass < 0.005f
                    ) {
                        sim.tomoeVelocity = 0f
                        sim.particleSpeed = 0f
                        sim.beatFlash = 0f
                        sim.smoothBass = 0f
                        keepRunning = false
                    }
                }

                sim.beatFlash *= exp(-4.8f * dt)
                sim.tomoeRotationDeg = (sim.tomoeRotationDeg + sim.tomoeVelocity * dt) % 360f

                for (i in sim.particles.indices) {
                    val p = sim.particles[i]
                    p.distRatio += p.baseSpeed * sim.particleSpeed * dt
                    p.angleRad += (sim.tomoeVelocity * 0.0005f) * dt
                    if (p.distRatio > 1.55f) {
                        sim.resetParticle(p, startScattered = false)
                    }
                }

                frameTick = now
            }
            if (!keepRunning) break
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        // Read frameTick strictly inside Draw phase to avoid full recompositions
        if (frameTick < 0L || size.minDimension <= 0f) return@Canvas

        val minDim = size.minDimension
        val center = Offset(size.width / 2f, size.height / 2f)
        val densityPx = density
        val beatPulse = (sim.smoothBass * 0.55f + sim.beatFlash * 0.45f).coerceIn(0f, 1f)

        val baseIrisR = minDim * 0.14f
        val irisR = baseIrisR * (1f + beatPulse * 0.055f)
        val ringR = minDim * 0.365f
        val eyeHalfW = minDim * 0.34f
        val eyeHalfH = minDim * 0.175f * (1f + beatPulse * 0.03f)

        if (brushCache.lastCenter != center || brushCache.lastMinDim != minDim || brushCache.lastAccent != accentColor) {
            brushCache.lastCenter = center
            brushCache.lastMinDim = minDim
            brushCache.lastAccent = accentColor
            brushCache.bgGlow = Brush.radialGradient(
                colors = listOf(accentColor.copy(alpha = 0.48f), Color(0xFF55030E).copy(alpha = 0.45f), Color.Transparent),
                center = center,
                radius = minDim * 0.64f
            )
            brushCache.sclera = Brush.radialGradient(
                colors = listOf(Color(0xFFF3ECEE), Color(0xFFD2BEC2), Color(0xFF70454C)),
                center = center,
                radius = eyeHalfW * 1.1f
            )
            brushCache.irisGlow = Brush.radialGradient(
                colors = listOf(accentColor.copy(alpha = 0.55f), Color.Transparent),
                center = center,
                radius = baseIrisR * 1.50f
            )
            brushCache.irisFill = Brush.radialGradient(
                colors = listOf(Color(0xFFFF3040), Color(0xFFC80014), Color(0xFF450008)),
                center = center,
                radius = baseIrisR * 1.05f
            )
            brushCache.lastEyeHalfH = -1f
        }
        if (kotlin.math.abs(brushCache.lastEyeHalfH - eyeHalfH) > 2f) {
            brushCache.lastEyeHalfH = eyeHalfH
            brushCache.lidShadow = Brush.verticalGradient(
                colors = listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent),
                startY = center.y - eyeHalfH,
                endY = center.y - eyeHalfH * 0.15f
            )
        }

        // 1. Dark atmospheric crimson backdrop glow
        drawRect(color = Color(0xFF0A0103))
        brushCache.bgGlow?.let { bgBrush ->
            drawCircle(
                brush = bgBrush,
                radius = minDim * 0.66f,
                center = center,
                alpha = (0.55f + beatPulse * 0.45f).coerceIn(0f, 1f)
            )
        }

        // 2. Ambient crimson bokeh orbs & ember sparks (speed-reactive)
        val maxParticleTravel = minDim * 0.52f
        val streakFactor = ((sim.particleSpeed - 1.1f).coerceAtLeast(0f) * 3.8f).coerceAtMost(14f)

        for (p in sim.particles) {
            val r = baseIrisR * 0.9f + p.distRatio * maxParticleTravel
            val x = center.x + cos(p.angleRad) * r
            val y = center.y + sin(p.angleRad) * r
            val fade = (1f - (p.distRatio / 1.55f)).coerceIn(0f, 1f)
            val a = (p.alpha * fade * (0.75f + beatPulse * 0.45f)).coerceIn(0f, 1f)
            val pxSize = p.radiusDp * densityPx * (1f + beatPulse * 0.25f)

            if (p.isSpark && streakFactor > 0.5f) {
                // Elongate spark outward when particle speed spikes on beats
                val tailLen = pxSize * (1.2f + streakFactor * 0.55f)
                val x0 = center.x + cos(p.angleRad) * (r - tailLen)
                val y0 = center.y + sin(p.angleRad) * (r - tailLen)
                drawLine(
                    color = Color(0xFFFF6D42).copy(alpha = a),
                    start = Offset(x0, y0),
                    end = Offset(x, y),
                    strokeWidth = (pxSize * 0.85f).coerceAtLeast(1.5f),
                    cap = StrokeCap.Round
                )
            } else {
                drawCircle(
                    color = if (p.isSpark) Color(0xFFFF7A45).copy(alpha = a)
                    else accentColor.copy(alpha = a),
                    radius = pxSize,
                    center = Offset(x, y)
                )
            }
        }

        // 3. Circular radial audio-reactive equalizer tick ring
        val tickCount = 64
        val bandsArr = latestFftBandsArray
        val bandsList = latestFftBands
        for (i in 0 until tickCount) {
            val angleDeg = i * (360f / tickCount)
            val angleRad = (angleDeg - 90f) * (PI.toFloat() / 180f)
            val band = when {
                bandsArr != null && bandsArr.isNotEmpty() -> bandsArr[i % bandsArr.size].coerceIn(0f, 1f)
                bandsList.isNotEmpty() -> bandsList[i % bandsList.size].coerceIn(0f, 1f)
                else -> beatPulse
            }
            val isMajor = i % 4 == 0
            val baseLen = if (isMajor) minDim * 0.022f else minDim * 0.01f
            val dynamicLen = baseLen + band * minDim * 0.085f + beatPulse * minDim * 0.015f

            val start = Offset(
                center.x + cos(angleRad) * ringR,
                center.y + sin(angleRad) * ringR
            )
            val end = Offset(
                center.x + cos(angleRad) * (ringR + dynamicLen),
                center.y + sin(angleRad) * (ringR + dynamicLen)
            )
            drawLine(
                color = Color(0xFFFF4A60).copy(alpha = 0.35f + band * 0.65f),
                start = start,
                end = end,
                strokeWidth = if (isMajor) 2.2f * densityPx else 1.3f * densityPx,
                cap = StrokeCap.Round
            )
        }
        drawCircle(
            color = accentColor.copy(alpha = 0.32f + beatPulse * 0.38f),
            radius = ringR,
            center = center,
            style = Stroke(width = 1.2f * densityPx)
        )

        // 4. Flickering crimson lightning/chakra arcs on strong beat hits
        if (sim.beatFlash > 0.18f || sim.smoothBass > 0.55f) {
            val boltAlpha = maxOf(sim.beatFlash, sim.smoothBass * 0.6f).coerceIn(0f, 1f)
            val rng = Random(sim.lightningSeed)
            repeat(3) { arcIdx ->
                boltPath.reset()
                val a = (arcIdx * 120f + sim.tomoeRotationDeg * 0.4f) * (PI.toFloat() / 180f)
                val segs = 5
                for (s in 0..segs) {
                    val t = s.toFloat() / segs
                    val r = irisR * 0.9f + t * (ringR - irisR * 0.85f)
                    val jitter = if (s == 0 || s == segs) 0f else (rng.nextFloat() - 0.5f) * 0.24f
                    val px = center.x + cos(a + jitter) * r
                    val py = center.y + sin(a + jitter) * r
                    if (s == 0) boltPath.moveTo(px, py) else boltPath.lineTo(px, py)
                }
                drawPath(
                    path = boltPath,
                    color = accentColor.copy(alpha = boltAlpha * 0.45f),
                    style = Stroke(width = 4.5f * densityPx, cap = StrokeCap.Round)
                )
                drawPath(
                    path = boltPath,
                    color = Color(0xFFFFC1C8).copy(alpha = boltAlpha * 0.85f),
                    style = Stroke(width = 1.5f * densityPx, cap = StrokeCap.Round)
                )
            }
        }

        // 5. Realistic almond Sharingan eye clipped cleanly
        eyePath.reset()
        eyePath.moveTo(center.x - eyeHalfW, center.y)
        eyePath.cubicTo(
            center.x - eyeHalfW * 0.45f, center.y - eyeHalfH * 1.15f,
            center.x + eyeHalfW * 0.45f, center.y - eyeHalfH * 1.15f,
            center.x + eyeHalfW, center.y
        )
        eyePath.cubicTo(
            center.x + eyeHalfW * 0.45f, center.y + eyeHalfH * 1.15f,
            center.x - eyeHalfW * 0.45f, center.y + eyeHalfH * 1.15f,
            center.x - eyeHalfW, center.y
        )
        eyePath.close()

        clipPath(eyePath) {
            // Shaded sclera
            brushCache.sclera?.let { drawRect(brush = it) }

            // Outer iris glow
            brushCache.irisGlow?.let {
                drawCircle(brush = it, radius = irisR * 1.45f, center = center)
            }

            // Layered crimson iris
            brushCache.irisFill?.let {
                drawCircle(brush = it, radius = irisR, center = center)
            }

            // Subtle radial iris fibres
            val fibreCount = 36
            for (f in 0 until fibreCount) {
                val fa = f * (360f / fibreCount) * (PI.toFloat() / 180f)
                drawLine(
                    color = Color(0xFF1F0004).copy(alpha = 0.35f),
                    start = Offset(center.x + cos(fa) * irisR * 0.25f, center.y + sin(fa) * irisR * 0.25f),
                    end = Offset(center.x + cos(fa) * irisR * 0.94f, center.y + sin(fa) * irisR * 0.94f),
                    strokeWidth = 1f * densityPx
                )
            }

            // Dark limbal ring
            drawCircle(
                color = Color(0xFF120002),
                radius = irisR,
                center = center,
                style = Stroke(width = irisR * 0.09f)
            )

            // Inner black ring connecting the 3 tomoe
            val tomoeRingR = irisR * 0.57f
            drawCircle(
                color = Color(0xFF120002),
                radius = tomoeRingR,
                center = center,
                style = Stroke(width = irisR * 0.038f)
            )

            // Three rotating curved tomoe (speed synced to beat + decay)
            val headR = irisR * 0.145f
            for (i in 0..2) {
                rotate(degrees = sim.tomoeRotationDeg + i * 120f, pivot = center) {
                    val headCenter = Offset(center.x, center.y - tomoeRingR)
                    drawCircle(
                        color = Color(0xFF0A0000),
                        radius = headR,
                        center = headCenter
                    )
                    tomoePath.reset()
                    tomoePath.moveTo(headCenter.x, headCenter.y - headR)
                    tomoePath.cubicTo(
                        headCenter.x + headR * 1.9f, headCenter.y - headR * 0.5f,
                        headCenter.x + headR * 2.15f, headCenter.y + headR * 1.7f,
                        headCenter.x + headR * 0.5f, headCenter.y + headR * 2.35f
                    )
                    tomoePath.cubicTo(
                        headCenter.x + headR * 1.1f, headCenter.y + headR * 1.25f,
                        headCenter.x + headR * 0.72f, headCenter.y + headR * 0.35f,
                        headCenter.x - headR * 0.25f, headCenter.y + headR * 0.88f
                    )
                    tomoePath.close()
                    drawPath(tomoePath, color = Color(0xFF0A0000))
                }
            }

            // Sharp pupil
            drawCircle(
                color = Color(0xFF050000),
                radius = irisR * 0.22f,
                center = center
            )

            // Specular catchlights
            drawCircle(
                color = Color.White.copy(alpha = 0.85f),
                radius = irisR * 0.13f,
                center = Offset(center.x - irisR * 0.32f, center.y - irisR * 0.34f)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.5f),
                radius = irisR * 0.055f,
                center = Offset(center.x - irisR * 0.14f, center.y - irisR * 0.46f)
            )

            // Soft upper eyelid shadow for depth
            brushCache.lidShadow?.let { drawRect(brush = it) }
        }

        // Crisp outer eyelid contour
        drawPath(
            path = eyePath,
            color = Color(0xFF140204),
            style = Stroke(width = 3.2f * densityPx, cap = StrokeCap.Round)
        )
    }
}
