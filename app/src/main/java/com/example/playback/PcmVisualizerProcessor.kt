package com.example.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.example.model.VisualizerFrame
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Taps live decoded PCM frames inside ExoPlayer's AudioSink (zero RECORD_AUDIO permission needed).
 * Supports both 16-bit integer and 32-bit float PCM streams.
 * Computes a Hann-windowed 1024-point FFT mapped to 64 perceptual log-spaced bands (20Hz–20kHz),
 * paired 32-band legacy array, spring-damped peak-hold values, 128-sample raw PCM waveform,
 * RMS loudness, adaptive bass/treble energy, and crisp beat-onset pulse at ~60 fps.
 * All DSP scratch arrays are preallocated once to avoid per-frame GC churn.
 */
@UnstableApi
class PcmVisualizerProcessor : BaseAudioProcessor() {

    private val _frames = MutableStateFlow(VisualizerFrame())
    val frames: StateFlow<VisualizerFrame> = _frames.asStateFlow()

    @Volatile
    var sensitivity: Float = 1.25f

    @Volatile
    var bounce: Float = 1.15f

    @Volatile
    var damping: Float = 0.62f

    private val fftSize = 1024
    private val bandCount64 = 64
    private val waveSize = 128
    private val stateLock = Any()
    private val ringBuffer = FloatArray(fftSize)
    private var ringIndex = 0
    private val real = DoubleArray(fftSize)
    private val imag = DoubleArray(fftSize)
    private val hann = DoubleArray(fftSize) { i ->
        0.5 * (1.0 - cos(2.0 * PI * i / (fftSize - 1)))
    }
    private val smoothBands64 = FloatArray(bandCount64)
    private val peakHold64 = FloatArray(bandCount64)
    private val peakVel64 = FloatArray(bandCount64)
    private val smoothBands32 = FloatArray(32)
    private val waveformOut = FloatArray(waveSize)

    private var avgBass = 0.08f
    private var prevBass = 0f
    private var smoothBeat = 0f
    private var smoothTreble = 0f
    private var lastEmitNs = 0L

    // Precomputed perceptual log-spaced bin boundaries across 1..(fftSize/2 - 1)
    private val bandStarts = IntArray(bandCount64)
    private val bandEnds = IntArray(bandCount64)

    init {
        val half = fftSize / 2
        val minBin = 1.0
        val maxBin = (half - 1).toDouble()
        for (b in 0 until bandCount64) {
            val f0 = minBin * (maxBin / minBin).pow(b / bandCount64.toDouble())
            val f1 = minBin * (maxBin / minBin).pow((b + 1) / bandCount64.toDouble())
            val start = f0.toInt().coerceIn(1, half - 1)
            val end = max(start + 1, f1.toInt().coerceIn(2, half))
            bandStarts[b] = start
            bandEnds[b] = end
        }
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return if (
            inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        ) {
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        val hasCollectors = _frames.subscriptionCount.value > 0
        val duplicate = if (hasCollectors) inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN) else null
        outputBuffer.put(inputBuffer)
        outputBuffer.flip()

        if (!hasCollectors || duplicate == null) return

        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val bytesPerSample = if (isFloat) 4 else 2
        val sampleCount = duplicate.remaining() / bytesPerSample
        var i = 0
        var sumSq = 0.0
        var monoCount = 0

        synchronized(stateLock) {
            while (i < sampleCount) {
                var mono = 0f
                var ch = 0
                while (ch < channels && i < sampleCount) {
                    mono += if (isFloat) {
                        duplicate.float.coerceIn(-1f, 1f)
                    } else {
                        duplicate.short / 32768f
                    }
                    ch++
                    i++
                }
                if (ch > 0) {
                    mono /= ch
                    ringBuffer[ringIndex] = mono
                    ringIndex = (ringIndex + 1) % fftSize
                    sumSq += (mono * mono).toDouble()
                    monoCount++
                }
            }

            val nowNs = System.nanoTime()
            if (monoCount > 0 && nowNs - lastEmitNs >= 16_000_000L) { // ~60 fps
                lastEmitNs = nowNs
                val rms = sqrt(sumSq / monoCount).toFloat()
                computeAndEmit(rms)
            }
        }
    }

    fun decayToSilence() {
        val frame: VisualizerFrame? = synchronized(stateLock) {
            val decay = damping.coerceIn(0.45f, 0.90f)
            var anyActive = false
            for (i in 0 until bandCount64) {
                smoothBands64[i] *= decay
                if (smoothBands64[i] > 0.008f) anyActive = true else smoothBands64[i] = 0f
                peakHold64[i] = max(smoothBands64[i], peakHold64[i] * 0.94f)
                peakVel64[i] = 0f
            }
            for (i in 0 until 32) {
                smoothBands32[i] = (smoothBands64[i * 2] + smoothBands64[i * 2 + 1]) * 0.5f
            }
            for (i in 0 until waveSize) {
                waveformOut[i] *= decay
            }
            smoothBeat *= decay
            smoothTreble *= decay
            prevBass *= decay
            when {
                anyActive || smoothBeat > 0.01f -> VisualizerFrame(
                    bands = smoothBands32.copyOf(),
                    bands64 = smoothBands64.copyOf(),
                    peakHold64 = peakHold64.copyOf(),
                    waveform = waveformOut.copyOf(),
                    bassEnergy = prevBass,
                    trebleEnergy = smoothTreble,
                    rmsEnergy = 0f,
                    beatPulse = smoothBeat,
                    isLivePcm = false
                )
                _frames.value.isLivePcm || _frames.value.beatPulse > 0f -> VisualizerFrame()
                else -> null
            }
        }
        if (frame != null) {
            _frames.value = frame
        }
    }

    private fun computeAndEmit(rms: Float) {
        val gain = sensitivity.coerceIn(0.4f, 2.5f)
        val bounceMul = bounce.coerceIn(0.2f, 2.0f)
        val releaseKeep = damping.coerceIn(0.15f, 0.90f)
        val attackMix = (1.0f - releaseKeep * 0.45f).coerceIn(0.35f, 0.92f)

        val stride = fftSize / waveSize // 8 samples per waveform point
        for (w in 0 until waveSize) {
            val baseIdx = (ringIndex + w * stride) % fftSize
            waveformOut[w] = (ringBuffer[baseIdx] * gain * 1.45f).coerceIn(-1f, 1f)
        }

        for (i in 0 until fftSize) {
            val sample = ringBuffer[(ringIndex + i) % fftSize]
            real[i] = sample * hann[i]
            imag[i] = 0.0
        }
        fft(real, imag)

        val normFactor = fftSize * 0.14
        val curveExp = (1.12f - (bounceMul - 1f) * 0.18f).coerceIn(0.75f, 1.35f)
        for (b in 0 until bandCount64) {
            val startBin = bandStarts[b]
            val endBin = bandEnds[b]
            var magSum = 0.0
            for (k in startBin until endBin) {
                magSum += sqrt(real[k] * real[k] + imag[k] * imag[k])
            }
            val avgMag = (magSum / (endBin - startBin)) / normFactor
            // Balanced perceptual tilt so sub-bass punches and brilliance sparkles
            val freqTilt = 0.90 + b * 0.052
            val raw = (ln(1.0 + avgMag * freqTilt * 4.0 * gain) / 1.65).toFloat()
            val target = raw.coerceIn(0f, 1.35f).pow(curveExp).coerceIn(0f, 1f)

            val prev = smoothBands64[b]
            val next = if (target > prev) {
                prev * (1f - attackMix) + target * attackMix
            } else {
                prev * releaseKeep + target * (1f - releaseKeep)
            }
            smoothBands64[b] = next

            // Spring-damped peak-hold value
            if (next >= peakHold64[b]) {
                peakHold64[b] = next
                peakVel64[b] = 0f
            } else {
                val force = (next - peakHold64[b]) * 0.06f
                peakVel64[b] = (peakVel64[b] + force) * 0.80f
                peakHold64[b] = (peakHold64[b] + peakVel64[b]).coerceIn(next, 1f)
            }
        }

        // Derive legacy 32-band spectrum from paired averages
        for (i in 0 until 32) {
            smoothBands32[i] = (smoothBands64[i * 2] + smoothBands64[i * 2 + 1]) * 0.5f
        }

        // Sub-bass + kick drum energy (first 10 log bands ~20–250Hz)
        var bassSum = 0f
        for (b in 0 until 10) {
            val weight = 1.30f - b * 0.07f
            bassSum += smoothBands64[b] * weight
        }
        val bass = (bassSum / 9.85f).coerceIn(0f, 1f)

        // Mid-to-high presence & brilliance energy (bands 26..58 ~800Hz–16kHz)
        var trebleSum = 0f
        for (b in 26 until 58) {
            trebleSum += smoothBands64[b]
        }
        val rawTreble = (trebleSum / 32f).coerceIn(0f, 1f)
        smoothTreble = smoothTreble * 0.72f + rawTreble * 0.28f

        // Adaptive running average catches beats accurately across quiet AND loud masters
        avgBass = avgBass * 0.94f + bass * 0.06f
        val delta = max(0f, bass - prevBass)
        val crest = max(0f, bass - avgBass * 1.04f)
        prevBass = prevBass * (0.35f + releaseKeep * 0.35f) + bass * (0.65f - releaseKeep * 0.35f)

        val onsetEnergy = (delta * 3.8f + crest * 2.4f) * gain * bounceMul
        val beatDecay = (0.58f + releaseKeep * 0.30f).coerceIn(0.55f, 0.88f)
        smoothBeat = max(smoothBeat * beatDecay, onsetEnergy.coerceIn(0f, 1f))

        _frames.value = VisualizerFrame(
            bands = smoothBands32.copyOf(),
            bands64 = smoothBands64.copyOf(),
            peakHold64 = peakHold64.copyOf(),
            waveform = waveformOut.copyOf(),
            bassEnergy = bass,
            trebleEnergy = smoothTreble,
            rmsEnergy = (rms * 3.4f * gain).coerceIn(0f, 1f),
            beatPulse = smoothBeat.coerceIn(0f, 1f),
            isLivePcm = true
        )
    }

    private fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val halfLen = len shr 1
            val angle = -2.0 * PI / len
            val wLenRe = cos(angle)
            val wLenIm = sin(angle)
            var i = 0
            while (i < n) {
                var wRe = 1.0
                var wIm = 0.0
                for (k in 0 until halfLen) {
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    val vRe = re[i + k + halfLen] * wRe - im[i + k + halfLen] * wIm
                    val vIm = re[i + k + halfLen] * wIm + im[i + k + halfLen] * wRe
                    re[i + k] = uRe + vRe
                    im[i + k] = uIm + vIm
                    re[i + k + halfLen] = uRe - vRe
                    im[i + k + halfLen] = uIm - vIm
                    val nextRe = wRe * wLenRe - wIm * wLenIm
                    wIm = wRe * wLenIm + wIm * wLenRe
                    wRe = nextRe
                }
                i += len
            }
            len = len shl 1
        }
    }

    override fun onReset() {
        ringBuffer.fill(0f)
        ringIndex = 0
        peakHold64.fill(0f)
        peakVel64.fill(0f)
        avgBass = 0.08f
        decayToSilence()
    }
}
