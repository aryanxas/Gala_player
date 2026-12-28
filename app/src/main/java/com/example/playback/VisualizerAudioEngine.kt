package com.example.playback

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.VisualizerFrame
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Shared 60fps audio-reactive signal engine for the Multi-Visualizer Studio.
 * - Prefers live decoded PCM frames from ExoPlayer's zero-permission [PcmVisualizerProcessor].
 * - Optionally attaches Android [Visualizer] on the active audioSessionId ONLY when
 *   RECORD_AUDIO permission is already granted (never forces permission prompts or crashes).
 * - Gracefully falls back to realistic multi-band harmonic motion when paused, silent,
 *   or when no live session is active.
 * - Automatically pauses all polling/render loops when the app goes to background or screen off.
 */
@Composable
fun rememberStudioVisualizerFrame(
    liveFrame: VisualizerFrame,
    isPlaying: Boolean,
    audioSessionId: Int,
    sensitivity: Float = 1.25f,
    bpm: Int? = null
): State<VisualizerFrame> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isForeground by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isForeground = when (event) {
                Lifecycle.Event.ON_RESUME, Lifecycle.Event.ON_START -> true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> false
                else -> isForeground
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val latestSensitivity by rememberUpdatedState(sensitivity)
    val latestLiveFrame by rememberUpdatedState(liveFrame)

    val outputState = remember { mutableStateOf(liveFrame) }
    val simBands64 = remember { FloatArray(64) }
    val simPeak64 = remember { FloatArray(64) }
    val simBands32 = remember { FloatArray(32) }
    val simWave = remember { FloatArray(128) }
    val fxFrame = remember { mutableStateOf<VisualizerFrame?>(null) }

    // Forward live PCM frames via SideEffect without restarting any coroutine loop
    SideEffect {
        if (isForeground && liveFrame.isLivePcm) {
            outputState.value = liveFrame
        }
    }

    // Optional safe android.media.audiofx.Visualizer tap only when RECORD_AUDIO is granted
    DisposableEffect(audioSessionId, isForeground, isPlaying, liveFrame.isLivePcm) {
        val hasRecordPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasRecordPerm || !isForeground || !isPlaying || audioSessionId <= 0 || liveFrame.isLivePcm) {
            fxFrame.value = null
            return@DisposableEffect onDispose {}
        }

        val fxWave = FloatArray(128)
        val fxBands64 = FloatArray(64)
        val fxPeak64 = FloatArray(64)
        val fxBands32 = FloatArray(32)
        val visualizer = runCatching {
            Visualizer(audioSessionId).apply {
                captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(1024)
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, rate: Int) {
                            if (waveform == null || waveform.isEmpty()) return
                            val sens = latestSensitivity
                            val step = max(1, waveform.size / 128)
                            var sumSq = 0f
                            for (i in 0 until 128) {
                                val raw = ((waveform[(i * step).coerceAtMost(waveform.lastIndex)].toInt() and 0xFF) - 128) / 128f
                                fxWave[i] = (raw * sens).coerceIn(-1f, 1f)
                                sumSq += raw * raw
                            }
                            val rms = sqrt(sumSq / 128f).coerceIn(0f, 1f)
                            var bassSum = 0f
                            for (b in 0 until 8) bassSum += fxBands64[b]
                            var trebleSum = 0f
                            for (b in 24..56) trebleSum += fxBands64[b]
                            val bass = bassSum / 8f
                            val treble = trebleSum / 33f
                            val captured = VisualizerFrame(
                                bands = fxBands32.copyOf(),
                                bands64 = fxBands64.copyOf(),
                                peakHold64 = fxPeak64.copyOf(),
                                waveform = fxWave.copyOf(),
                                bassEnergy = bass,
                                trebleEnergy = treble,
                                rmsEnergy = rms,
                                beatPulse = (bass * 1.15f).coerceIn(0f, 1f),
                                isLivePcm = true
                            )
                            fxFrame.value = captured
                            if (!latestLiveFrame.isLivePcm) {
                                outputState.value = captured
                            }
                        }

                        override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, rate: Int) {
                            if (fft == null || fft.size < 4) return
                            val sens = latestSensitivity
                            val bins = fft.size / 2
                            for (b in 0 until 64) {
                                val idx = ((b + 1) * bins / 68).coerceIn(1, bins - 1)
                                val re = fft[idx * 2].toFloat()
                                val im = fft[idx * 2 + 1].toFloat()
                                val mag = (sqrt(re * re + im * im) / 90f * sens).coerceIn(0f, 1f)
                                fxBands64[b] = fxBands64[b] * 0.55f + mag * 0.45f
                                fxPeak64[b] = max(fxBands64[b], fxPeak64[b] * 0.94f)
                            }
                            for (i in 0 until 32) {
                                fxBands32[i] = (fxBands64[i * 2] + fxBands64[i * 2 + 1]) * 0.5f
                            }
                        }
                    },
                    Visualizer.getMaxCaptureRate() / 2,
                    true,
                    true
                )
                enabled = true
            }
        }.getOrNull()

        onDispose {
            runCatching {
                visualizer?.enabled = false
                visualizer?.release()
            }
            fxFrame.value = null
        }
    }

    // Lifecycle-safe ambient fallback generator (never restarts on 60Hz liveFrame/fxFrame emissions)
    val hasLiveSource = liveFrame.isLivePcm || fxFrame.value != null
    LaunchedEffect(isForeground, isPlaying, hasLiveSource, bpm) {
        if (!isForeground || hasLiveSource) return@LaunchedEffect

        // Smooth ambient tempo-synced motion when paused, awaiting live PCM buffers, or in WebView/IFrame playback
        val beatFreqHz = ((bpm?.takeIf { it in 55..210 } ?: 115) / 60.0)
        var phase = (System.nanoTime() / 1_000_000_000.0) % 100.0
        val energyScale = if (isPlaying) 0.62f else 0.14f
        if (!isPlaying) {
            // Emit one calm idle frame instead of spinning a 60fps loop while paused
            for (b in 0 until 64) {
                val value = (0.08f * (1f - (b / 63f) * 0.55f)).coerceIn(0.02f, 0.2f)
                simBands64[b] = value
                simPeak64[b] = value
            }
            for (i in 0 until 32) {
                simBands32[i] = (simBands64[i * 2] + simBands64[i * 2 + 1]) * 0.5f
            }
            simWave.fill(0f)
            outputState.value = VisualizerFrame(
                bands = simBands32.copyOf(),
                bands64 = simBands64.copyOf(),
                peakHold64 = simPeak64.copyOf(),
                waveform = simWave.copyOf(),
                bassEnergy = 0.06f,
                trebleEnergy = 0.04f,
                rmsEnergy = 0.06f,
                beatPulse = 0.03f,
                isLivePcm = false
            )
            return@LaunchedEffect
        }
        while (true) {
            phase += 0.016
            val beatWave = max(0.0, sin(phase * 2.0 * PI * beatFreqHz)).let { it * it * it }.toFloat()
            val beatPulse = (beatWave * energyScale * 1.15f).coerceIn(0f, 1f)
            var bassSum = 0f
            var trebleSum = 0f
            for (b in 0 until 64) {
                val n = b / 63f
                val env = (1f - n * 0.55f)
                val harm = (
                    0.48 +
                        0.30 * sin(phase * (2.6 + n * 5.2) + b * 0.35) +
                        0.22 * cos(phase * (1.4 + n * 3.1) - b * 0.21)
                    ).toFloat().coerceIn(0.05f, 1f)
                val value = (harm * env * energyScale * (0.78f + beatPulse * 0.38f)).coerceIn(0f, 1f)
                simBands64[b] = value
                simPeak64[b] = max(value, simPeak64[b] * 0.96f)
                if (b < 10) bassSum += value
                if (b in 26..57) trebleSum += value
            }
            for (i in 0 until 32) {
                simBands32[i] = (simBands64[i * 2] + simBands64[i * 2 + 1]) * 0.5f
            }
            for (w in 0 until 128) {
                val t = w / 127.0
                val d = abs(t - 0.5)
                val spike = beatPulse * 0.55f * (1f - (d * 10f).toFloat()).coerceIn(0f, 1f)
                val wave = (
                    sin(t * 14.0 + phase * 6.5) * 0.45 +
                        sin(t * 28.0 - phase * 9.2) * 0.25 +
                        cos(t * 7.0 + phase * 3.8) * 0.20
                    ).toFloat() * energyScale * 0.7f
                simWave[w] = (wave + spike).coerceIn(-1f, 1f)
            }
            outputState.value = VisualizerFrame(
                bands = simBands32.copyOf(),
                bands64 = simBands64.copyOf(),
                peakHold64 = simPeak64.copyOf(),
                waveform = simWave.copyOf(),
                bassEnergy = (bassSum / 10f).coerceIn(0f, 1f),
                trebleEnergy = (trebleSum / 32f).coerceIn(0f, 1f),
                rmsEnergy = energyScale * 0.65f,
                beatPulse = beatPulse,
                isLivePcm = false
            )
            delay(16L)
        }
    }

    return outputState
}
