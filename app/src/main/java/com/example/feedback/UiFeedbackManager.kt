package com.example.feedback

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.data.preferences.GalaPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Coordinates soft futuristic glass UI sound effects (zero audio-focus theft via SoundPool)
 * and crisp tactile haptic feedback across Gala Player, respecting persisted Studio preferences.
 */
class UiFeedbackManager(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val vibrator: Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Exception) {
        null
    }

    private val hasVibrator: Boolean = try {
        vibrator?.hasVibrator() == true
    } catch (_: Exception) {
        false
    }

    private val hasAmplitudeControl: Boolean = try {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && (vibrator?.hasAmplitudeControl() == true)
    } catch (_: Exception) {
        false
    }

    private val poolLock = Any()
    @Volatile private var released = false
    private var soundPool: SoundPool? = null
    @Volatile private var soundButton = 0
    @Volatile private var soundTab = 0
    @Volatile private var soundToggleOn = 0
    @Volatile private var soundToggleOff = 0
    @Volatile private var soundTick = 0
    @Volatile private var soundTrackNext = 0
    @Volatile private var soundTrackPrev = 0
    @Volatile private var soundsReady = false
    private val loadedSampleIds = HashSet<Int>()

    @Volatile private var currentPrefs = GalaPreferences()
    @Volatile private var lastSliderTickMs = 0L
    @Volatile private var lastPreviewPulseMs = 0L
    @Volatile private var lastButtonMs = 0L

    init {
        initSoundPoolAsync()
    }

    private fun initSoundPoolAsync() {
        scope.launch {
            runCatching {
                val files = GlassSoundSynthesizer.ensureGenerated(appContext)
                if (released) return@launch
                val pool = SoundPool.Builder()
                    .setMaxStreams(4)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .build()
                pool.setOnLoadCompleteListener { _, sampleId, status ->
                    if (status == 0) {
                        synchronized(poolLock) {
                            if (!released) {
                                loadedSampleIds.add(sampleId)
                                if (loadedSampleIds.isNotEmpty()) {
                                    soundsReady = true
                                }
                            }
                        }
                    }
                }
                synchronized(poolLock) {
                    if (released) {
                        pool.release()
                        return@launch
                    }
                    soundPool = pool
                    soundButton = pool.load(files.button.absolutePath, 1)
                    soundTab = pool.load(files.tab.absolutePath, 1)
                    soundToggleOn = pool.load(files.toggleOn.absolutePath, 1)
                    soundToggleOff = pool.load(files.toggleOff.absolutePath, 1)
                    soundTick = pool.load(files.tick.absolutePath, 1)
                    soundTrackNext = pool.load(files.trackNext.absolutePath, 1)
                    soundTrackPrev = pool.load(files.trackPrev.absolutePath, 1)
                }
            }
        }
    }

    fun updatePreferences(preferences: GalaPreferences) {
        currentPrefs = preferences
    }

    fun buttonTap() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastButtonMs < 28L) return
        lastButtonMs = now
        val p = currentPrefs
        if (p.soundEffectsEnabled && p.soundOnButtons) {
            playSound(soundButton, 0.55f)
        }
        if (p.hapticsEnabled && p.hapticOnButtons) {
            vibratePulse(durationMs = 14L, amplitude = 92)
        }
    }

    fun tabSwitch() {
        val p = currentPrefs
        if (p.soundEffectsEnabled && p.soundOnTabs) {
            playSound(soundTab, 0.58f)
        }
        if (p.hapticsEnabled && p.hapticOnTabs) {
            vibratePulse(durationMs = 18L, amplitude = 115)
        }
    }

    fun toggleChanged(checked: Boolean) {
        val p = currentPrefs
        if (p.soundEffectsEnabled && p.soundOnTogglesSliders) {
            playSound(if (checked) soundToggleOn else soundToggleOff, 0.56f)
        }
        if (p.hapticsEnabled && p.hapticOnTogglesSliders) {
            vibratePulse(durationMs = if (checked) 16L else 11L, amplitude = if (checked) 130 else 75)
        }
    }

    fun sliderTick() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastSliderTickMs < 55L) return
        lastSliderTickMs = now
        val p = currentPrefs
        if (p.soundEffectsEnabled && p.soundOnTogglesSliders) {
            playSound(soundTick, 0.36f)
        }
        if (p.hapticsEnabled && p.hapticOnTogglesSliders) {
            vibratePulse(durationMs = 8L, amplitude = 58)
        }
    }

    fun trackChange(forward: Boolean = true) {
        val p = currentPrefs
        if (p.soundEffectsEnabled && p.soundOnTrackChange) {
            playSound(if (forward) soundTrackNext else soundTrackPrev, 0.62f)
        }
        if (p.hapticsEnabled && p.hapticOnTrackChange) {
            vibratePulse(durationMs = 22L, amplitude = 145)
        }
    }

    /** Crisp confirmation when user flips the Sound master toggle ON. */
    fun confirmSoundMasterOn() {
        playSound(soundToggleOn, 0.65f)
    }

    /** Crisp confirmation when user flips the Haptics master toggle ON. */
    fun confirmHapticsMasterOn() {
        vibratePulse(durationMs = 24L, amplitude = 165)
    }

    private fun playSound(soundId: Int, volume: Float) {
        if (!soundsReady || released || soundId == 0) return
        val pool = synchronized(poolLock) {
            if (released || soundId !in loadedSampleIds) null else soundPool
        } ?: return
        runCatching {
            pool.play(soundId, volume, volume, 1, 0, 1.0f)
        }
    }

    private fun vibratePulse(durationMs: Long, amplitude: Int) {
        if (!hasVibrator) return
        val v = vibrator ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = if (hasAmplitudeControl) {
                    amplitude.coerceIn(1, 255)
                } else {
                    VibrationEffect.DEFAULT_AMPLITUDE
                }
                v.vibrate(VibrationEffect.createOneShot(durationMs, amp))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(durationMs)
            }
        }
    }

    fun release() {
        synchronized(poolLock) {
            released = true
            soundsReady = false
            loadedSampleIds.clear()
            runCatching { soundPool?.release() }
            soundPool = null
        }
        scope.cancel()
    }
}

val LocalUiFeedback = staticCompositionLocalOf<UiFeedbackManager?> { null }
