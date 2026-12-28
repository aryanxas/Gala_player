package com.example.feedback

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Generates ultra-clean, soft futuristic glass ticks and chimes as small mono 16-bit WAV files
 * in cache storage once per version, avoiding extra bundled assets and loading directly into
 * SoundPool for zero-latency playback with zero music focus interruption.
 */
object GlassSoundSynthesizer {

    private const val SAMPLE_RATE = 44100
    private const val DIR_NAME = "gala_sfx_v1"

    data class SoundFiles(
        val button: File,
        val tab: File,
        val toggleOn: File,
        val toggleOff: File,
        val tick: File,
        val trackNext: File,
        val trackPrev: File
    )

    fun ensureGenerated(context: Context): SoundFiles {
        val dir = File(context.cacheDir, DIR_NAME).apply { mkdirs() }
        return SoundFiles(
            button = ensureWav(File(dir, "glass_button.wav")) { synthesizeButton() },
            tab = ensureWav(File(dir, "glass_tab.wav")) { synthesizeTab() },
            toggleOn = ensureWav(File(dir, "glass_toggle_on.wav")) { synthesizeToggle(ascending = true) },
            toggleOff = ensureWav(File(dir, "glass_toggle_off.wav")) { synthesizeToggle(ascending = false) },
            tick = ensureWav(File(dir, "glass_tick.wav")) { synthesizeTick() },
            trackNext = ensureWav(File(dir, "glass_track_next.wav")) { synthesizeTrackChime(ascending = true) },
            trackPrev = ensureWav(File(dir, "glass_track_prev.wav")) { synthesizeTrackChime(ascending = false) }
        )
    }

    private fun ensureWav(file: File, generator: () -> ShortArray): File {
        if (file.exists() && file.length() > 44L) return file
        val samples = generator()
        writeWav(file, samples)
        return file
    }

    // Delicate ~38ms crystalline glass tap
    private fun synthesizeButton(): ShortArray {
        val count = (SAMPLE_RATE * 0.040).toInt()
        return ShortArray(count) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val env = smoothAttack(t, 0.0022) * exp(-t * 95.0)
            val freq = 1860.0 - 420.0 * (t / 0.040)
            val core = sin(2.0 * PI * freq * t)
            val shimmer = 0.28 * sin(2.0 * PI * (freq * 2.02) * t) * exp(-t * 150.0)
            val v = (core + shimmer) * env * 0.36
            (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
    }

    // Airy ~68ms dual-harmonic glass shimmer for tab switching
    private fun synthesizeTab(): ShortArray {
        val count = (SAMPLE_RATE * 0.068).toInt()
        return ShortArray(count) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val env1 = smoothAttack(t, 0.003) * exp(-t * 62.0)
            val env2 = smoothAttack(t - 0.010, 0.004) * exp(-maxOf(0.0, t - 0.010) * 52.0)
            val f1 = sin(2.0 * PI * 1320.0 * t) * env1
            val f2 = if (t > 0.010) sin(2.0 * PI * 1975.5 * (t - 0.010)) * env2 * 0.52 else 0.0
            val over = sin(2.0 * PI * 3951.0 * t) * env1 * 0.10
            val v = (f1 + f2 + over) * 0.28
            (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
    }

    // Crisp ~44ms ascending or descending glass blip for toggles
    private fun synthesizeToggle(ascending: Boolean): ShortArray {
        val count = (SAMPLE_RATE * 0.045).toInt()
        val fStart = if (ascending) 1180.0 else 1720.0
        val fEnd = if (ascending) 1780.0 else 1120.0
        var phase = 0.0
        return ShortArray(count) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val p = (t / 0.045).coerceIn(0.0, 1.0)
            val freq = fStart + (fEnd - fStart) * p
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = smoothAttack(t, 0.002) * exp(-t * 82.0)
            val body = sin(phase)
            val air = 0.20 * sin(phase * 2.0) * exp(-t * 140.0)
            val v = (body + air) * env * 0.32
            (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
    }

    // Ultra-subtle ~24ms precision detent tick for sliders
    private fun synthesizeTick(): ShortArray {
        val count = (SAMPLE_RATE * 0.024).toInt()
        return ShortArray(count) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val env = smoothAttack(t, 0.0014) * exp(-t * 155.0)
            val v = (sin(2.0 * PI * 2240.0 * t) + 0.18 * sin(2.0 * PI * 3360.0 * t)) * env * 0.21
            (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
    }

    // Soft ~120ms two-note glass chime for track next/previous or swipes
    private fun synthesizeTrackChime(ascending: Boolean): ShortArray {
        val count = (SAMPLE_RATE * 0.125).toInt()
        val f1 = if (ascending) 1046.5 else 1567.98 // C6 / G6
        val f2 = if (ascending) 1567.98 else 1046.5
        val delay = 0.032
        return ShortArray(count) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val note1 = sin(2.0 * PI * f1 * t) * smoothAttack(t, 0.003) * exp(-t * 36.0)
            val t2 = t - delay
            val note2 = if (t2 > 0.0) {
                (sin(2.0 * PI * f2 * t2) + 0.22 * sin(2.0 * PI * (f2 * 2.0) * t2) * exp(-t2 * 60.0)) *
                    smoothAttack(t2, 0.003) * exp(-t2 * 28.0)
            } else 0.0
            val v = (note1 * 0.65 + note2 * 0.85) * 0.26
            (v.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun smoothAttack(t: Double, attackSec: Double): Double {
        if (t <= 0.0) return 0.0
        if (t >= attackSec) return 1.0
        return t / attackSec
    }

    private fun writeWav(file: File, pcm: ShortArray) {
        val dataSize = pcm.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1) // AudioFormat PCM
            putShort(1) // Mono
            putInt(SAMPLE_RATE)
            putInt(SAMPLE_RATE * 2) // ByteRate
            putShort(2) // BlockAlign
            putShort(16) // BitsPerSample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()

        val pcmBytes = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (sample in pcm) pcmBytes.putShort(sample)

        val tmpFile = File(file.parentFile, "${file.name}.tmp")
        FileOutputStream(tmpFile).use { out ->
            out.write(header)
            out.write(pcmBytes.array())
            out.fd.sync()
        }
        if (!tmpFile.renameTo(file)) {
            tmpFile.copyTo(file, overwrite = true)
            tmpFile.delete()
        }
    }
}
