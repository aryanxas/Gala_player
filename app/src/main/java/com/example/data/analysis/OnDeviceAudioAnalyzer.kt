package com.example.data.analysis

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import com.example.model.AudioAnalysisResult
import com.example.model.MoodTag
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Real on-device DSP audio analyzer.
 * Decodes representative PCM windows via MediaExtractor + MediaCodec and computes:
 * - Tempo (BPM) via onset-energy flux and lag autocorrelation across 60..185 BPM
 * - Energy (0.0..1.0) via normalized RMS loudness & dynamic punch
 * - Spectral brightness proxy via zero-crossing rate -> MoodTag classification
 *
 * Returns null when a file cannot be decoded so Gala Player never fabricates fake tags.
 */
class OnDeviceAudioAnalyzer(private val context: Context) {

    suspend fun analyze(uriString: String, durationMs: Long): AudioAnalysisResult? = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            val uri = Uri.parse(uriString)
            extractor.setDataSource(context, uri, null)

            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(i)
                val mime = candidate.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = candidate
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) return@withContext null

            val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext null
            extractor.selectTrack(audioTrackIndex)

            var sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
            } else 44100
            var channelCount = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else 2
            var pcmEncoding = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                format.containsKey(MediaFormat.KEY_PCM_ENCODING)
            ) {
                format.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                AudioFormat.ENCODING_PCM_16BIT
            }

            // Seek into the body of the track (skip silent intros) for up to 24 seconds
            val seekTargetUs = if (durationMs > 45_000L) {
                (durationMs * 1000L * 0.25).toLong()
            } else 0L
            if (seekTargetUs > 0L) {
                extractor.seekTo(seekTargetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            }

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            var windowSamples = max(512, (sampleRate * 0.025).toInt()) // 25ms frame -> 40 fps envelope
            val maxFrames = 960 // ~24 seconds of envelope frames
            val frameEnergies = FloatArray(maxFrames)
            var frameCount = 0

            var sampleAccumSq = 0.0
            var sampleAccumCount = 0
            var zeroCrossings = 0
            var prevSample = 0f
            var totalRmsSum = 0.0
            var totalZcrSum = 0.0
            var peakSample = 0f

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var decodeSteps = 0

            while (isActive && frameCount < maxFrames && decodeSteps < 4500) {
                decodeSteps++
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000L)
                    if (inIndex >= 0) {
                        val inBuf = codec.getInputBuffer(inIndex)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(
                                    inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(
                                    inIndex, 0, sampleSize, extractor.sampleTime, 0
                                )
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val outFmt = codec.outputFormat
                    if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8000)
                        windowSamples = max(512, (sampleRate * 0.025).toInt())
                    }
                    if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                        outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)
                    ) {
                        pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    }
                } else if (outIndex >= 0) {
                    val outBuf = codec.getOutputBuffer(outIndex)
                    if (outBuf != null && bufferInfo.size > 0) {
                        outBuf.order(ByteOrder.LITTLE_ENDIAN)
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        val bytesPerSample = when (pcmEncoding) {
                            AudioFormat.ENCODING_PCM_FLOAT -> 4
                            AudioFormat.ENCODING_PCM_8BIT -> 1
                            else -> 2
                        }
                        if (pcmEncoding == AudioFormat.ENCODING_PCM_16BIT ||
                            pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT ||
                            pcmEncoding == AudioFormat.ENCODING_PCM_8BIT
                        ) {
                            val totalSamples = bufferInfo.size / bytesPerSample
                            var i = 0
                            while (i < totalSamples && frameCount < maxFrames) {
                                var mono = 0f
                                var ch = 0
                                while (ch < channelCount && i < totalSamples) {
                                    mono += when (pcmEncoding) {
                                        AudioFormat.ENCODING_PCM_FLOAT -> outBuf.float.coerceIn(-1f, 1f)
                                        AudioFormat.ENCODING_PCM_8BIT -> ((outBuf.get().toInt() and 0xFF) - 128) / 128f
                                        else -> outBuf.short / 32768f
                                    }
                                    ch++
                                    i++
                                }
                                if (ch == 0) break
                                mono /= ch
                                val absVal = abs(mono)
                                if (absVal > peakSample) peakSample = absVal
                                sampleAccumSq += (mono * mono).toDouble()
                                if ((mono >= 0f && prevSample < 0f) || (mono < 0f && prevSample >= 0f)) {
                                    zeroCrossings++
                                }
                                prevSample = mono
                                sampleAccumCount++

                                if (sampleAccumCount >= windowSamples) {
                                    val rms = sqrt(sampleAccumSq / sampleAccumCount).toFloat()
                                    val zcr = zeroCrossings.toFloat() / sampleAccumCount.toFloat()
                                    frameEnergies[frameCount++] = rms
                                    totalRmsSum += rms
                                    totalZcrSum += zcr
                                    sampleAccumSq = 0.0
                                    sampleAccumCount = 0
                                    zeroCrossings = 0
                                }
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                } else if (outIndex == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone) {
                    break
                }
            }

            if (!isActive || frameCount < 160) return@withContext null // Too short for reliable tempo estimate

            val meanRms = (totalRmsSum / frameCount).toFloat()
            val meanZcr = (totalZcrSum / frameCount).toFloat()
            val brightness = (meanZcr * 4.5f).coerceIn(0f, 1f)

            // Normalized energy combines loudness RMS + dynamic crest factor
            val energy = ((meanRms * 3.1f) * 0.72f + (peakSample * 0.28f)).coerceIn(0.05f, 1f)

            // Positive onset energy flux envelope
            val flux = FloatArray(frameCount)
            for (i in 1 until frameCount) {
                flux[i] = max(0f, frameEnergies[i] - frameEnergies[i - 1])
            }
            // Smooth lightly
            val smoothFlux = FloatArray(frameCount)
            for (i in 1 until frameCount - 1) {
                smoothFlux[i] = (flux[i - 1] + 2f * flux[i] + flux[i + 1]) * 0.25f
            }

            // Autocorrelation across BPM range 60..185 (at 40 frames/sec)
            val fps = sampleRate.toFloat() / windowSamples.toFloat()
            val minLag = max(8, (fps * 60f / 185f).toInt())
            val maxLag = min(frameCount / 2, (fps * 60f / 60f).toInt())
            if (maxLag <= minLag) return@withContext null

            var bestLag = minLag
            var bestScore = -1.0
            for (lag in minLag..maxLag) {
                var corr = 0.0
                val limit = frameCount - lag
                var j = 0
                while (j < limit) {
                    corr += smoothFlux[j] * smoothFlux[j + lag]
                    j++
                }
                val normalized = corr / limit.toDouble()
                // Perceptual tempo prior centered gently around ~118 BPM to reduce half/double-time errors
                val candidateBpm = (fps * 60f) / lag.toFloat()
                val prior = 1.0 - 0.14 * abs(candidateBpm - 118f) / 65f
                val weighted = normalized * prior.coerceAtLeast(0.75)
                if (weighted > bestScore) {
                    bestScore = weighted
                    bestLag = lag
                }
            }

            var bpm = ((fps * 60f) / bestLag.toFloat()).roundToInt()
            // Normalize extreme octave estimates
            while (bpm < 68) bpm *= 2
            while (bpm > 180) bpm /= 2
            bpm = bpm.coerceIn(60, 185)

            val mood = classifyMood(bpm, energy, brightness)
            AudioAnalysisResult(
                bpm = bpm,
                energy = energy,
                mood = mood,
                spectralBrightness = brightness
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        } finally {
            try {
                codec?.stop()
            } catch (_: Throwable) {
            }
            try {
                codec?.release()
            } catch (_: Throwable) {
            }
            try {
                extractor.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun classifyMood(bpm: Int, energy: Float, brightness: Float): MoodTag = when {
        energy >= 0.72f && bpm >= 132 -> MoodTag.INTENSE
        energy >= 0.56f && bpm >= 116 -> MoodTag.ENERGETIC
        energy <= 0.34f && bpm < 96 -> MoodTag.CALM
        energy <= 0.48f && bpm in 86..112 && brightness < 0.42f -> MoodTag.CHILL
        bpm in 76..108 && energy in 0.32f..0.62f -> MoodTag.FOCUSED
        else -> MoodTag.WARM
    }
}
