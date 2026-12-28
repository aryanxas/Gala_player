package com.example.playback

import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.os.Build
import java.util.UUID
import com.example.data.local.EqPresetEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

data class EqHardwareState(
    val attachedSessionId: Int = 0,
    val isSupported: Boolean = true,
    val bandLabels: List<String> = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz"),
    val minLevelMb: Int = -1500,
    val maxLevelMb: Int = 1500,
    val statusNote: String? = null
)

class AudioEffectsController {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var currentSessionId: Int = 0
    private var effectsUnsupportedOnDevice: Boolean = isEmulatorWithoutAudioEffects()
    private val availableEffects: List<AudioEffect.Descriptor> by lazy {
        runCatching { AudioEffect.queryEffects()?.toList().orEmpty() }.getOrDefault(emptyList())
    }

    private val _hardwareState = MutableStateFlow(EqHardwareState())
    val hardwareState: StateFlow<EqHardwareState> = _hardwareState.asStateFlow()

    private val lock = Any()

    @Volatile
    private var cachedEnabled: Boolean = true
    private var cachedLevels: List<Int> = listOf(0, 0, 0, 0, 0)
    private var cachedBass: Int = 0
    private var cachedVirtualizer: Int = 0
    private var cachedReverb: Int = 0

    fun attachToSession(audioSessionId: Int) = synchronized(lock) {
        if (audioSessionId <= 0 || audioSessionId == currentSessionId) return@synchronized
        releaseLocked()
        currentSessionId = audioSessionId

        var supported = false
        var minMb = -1500
        var maxMb = 1500
        val labels = mutableListOf<String>()

        if (!effectsUnsupportedOnDevice && hasInsertEffect(AudioEffect.EFFECT_TYPE_EQUALIZER)) {
            try {
                equalizer = Equalizer(0, audioSessionId).also { eq ->
                    supported = true
                    val range = eq.bandLevelRange
                    minMb = range[0].toInt()
                    maxMb = range[1].toInt()
                    val numBands = eq.numberOfBands.toInt()
                    for (b in 0 until numBands) {
                        val hz = eq.getCenterFreq(b.toShort()) / 1000
                        labels.add(if (hz >= 1000) "${String.format("%.1f", hz / 1000.0)} kHz" else "$hz Hz")
                    }
                }
            } catch (_: Throwable) {
                equalizer = null
                // Transient route/session errors shouldn't permanently disable EQ for the whole process.
                // Skip BassBoost / Virtualizer only for this session attachment attempt.
            }
        }

        if (supported && !effectsUnsupportedOnDevice && hasInsertEffect(AudioEffect.EFFECT_TYPE_BASS_BOOST)) {
            try {
                bassBoost = BassBoost(0, audioSessionId)
            } catch (_: Throwable) {
                bassBoost = null
            }
        }

        if (supported && !effectsUnsupportedOnDevice && hasInsertEffect(AudioEffect.EFFECT_TYPE_VIRTUALIZER)) {
            try {
                virtualizer = Virtualizer(0, audioSessionId)
            } catch (_: Throwable) {
                virtualizer = null
            }
        }

        // Note: PresetReverb (UUID 47382d60-ddd8-11db-bf3a-0002a5d5c51b) is intentionally not
        // instantiated directly on non-zero playback sessions because Android's AudioFlinger
        // rejects it with status -38 / initCheck failed -3 on emulators and many AOSP builds.
        // The selected reverbPreset remains stored with each EQ preset.

        _hardwareState.value = EqHardwareState(
            attachedSessionId = audioSessionId,
            isSupported = supported,
            bandLabels = if (labels.isNotEmpty()) labels else listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz"),
            minLevelMb = minMb,
            maxLevelMb = maxMb,
            statusNote = if (supported) null else "Hardware EQ unavailable on this audio route; preset values are saved."
        )

        applyCurrentStateLocked()
    }

    fun applyPreset(preset: EqPresetEntity, enabled: Boolean) = synchronized(lock) {
        cachedEnabled = enabled
        cachedLevels = preset.parsedLevels()
        cachedBass = preset.bassBoostStrength.coerceIn(0, 1000)
        cachedVirtualizer = preset.virtualizerStrength.coerceIn(0, 1000)
        cachedReverb = preset.reverbPreset.coerceIn(0, 6)
        applyCurrentStateLocked()
    }

    fun updateParameters(
        enabled: Boolean,
        bandLevels: List<Int>,
        bassBoostStrength: Int,
        virtualizerStrength: Int,
        reverbPreset: Int
    ) = synchronized(lock) {
        cachedEnabled = enabled
        cachedLevels = bandLevels
        cachedBass = bassBoostStrength.coerceIn(0, 1000)
        cachedVirtualizer = virtualizerStrength.coerceIn(0, 1000)
        cachedReverb = reverbPreset.coerceIn(0, 6)
        applyCurrentStateLocked()
    }

    private fun applyCurrentStateLocked() {
        equalizer?.let { eq ->
            runCatching {
                eq.enabled = cachedEnabled
                val range = eq.bandLevelRange
                val min = range[0].toInt()
                val max = range[1].toInt()
                val bandCount = eq.numberOfBands.toInt()
                val levels = cachedLevels
                for (i in 0 until bandCount) {
                    val target = if (levels.isEmpty()) {
                        0
                    } else {
                        val mappedIdx = if (bandCount == levels.size) i else {
                            ((i.toFloat() / (bandCount - 1).coerceAtLeast(1)) * (levels.size - 1))
                                .roundToInt()
                                .coerceIn(0, levels.lastIndex)
                        }
                        levels.getOrElse(mappedIdx) { 0 }.coerceIn(min, max)
                    }
                    eq.setBandLevel(i.toShort(), target.toShort())
                }
            }
        }
        bassBoost?.let { bb ->
            runCatching {
                bb.enabled = cachedEnabled && cachedBass > 0
                if (bb.strengthSupported) bb.setStrength(cachedBass.toShort())
            }
        }
        virtualizer?.let { virt ->
            runCatching {
                virt.enabled = cachedEnabled && cachedVirtualizer > 0
                if (virt.strengthSupported) virt.setStrength(cachedVirtualizer.toShort())
            }
        }
    }

    fun release() = synchronized(lock) {
        releaseLocked()
    }

    private fun releaseLocked() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        currentSessionId = 0
    }

    private fun hasInsertEffect(effectType: UUID): Boolean {
        if (availableEffects.isEmpty()) return false
        return availableEffects.any { desc ->
            desc.type == effectType && !desc.connectMode.equals(AudioEffect.EFFECT_AUXILIARY, ignoreCase = true)
        }
    }

    private fun isEmulatorWithoutAudioEffects(): Boolean {
        val hw = Build.HARDWARE.lowercase()
        val prod = Build.PRODUCT.lowercase()
        val fp = Build.FINGERPRINT.lowercase()
        return hw.contains("goldfish") ||
            hw.contains("ranchu") ||
            hw.contains("cutf") ||
            prod.contains("sdk_gphone") ||
            prod.contains("emulator") ||
            fp.contains("generic")
    }
}
