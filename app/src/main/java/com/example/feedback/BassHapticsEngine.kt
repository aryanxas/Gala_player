package com.example.feedback

import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import androidx.media3.common.util.UnstableApi
import com.example.data.preferences.GalaPreferences
import com.example.playback.PcmVisualizerProcessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Drives bass-synced device vibration directly from PcmVisualizerProcessor's live FFT bass
 * onset pulse (no RECORD_AUDIO permission needed).
 *
 * Strictly enforces the user's screen-state rule:
 *   - Active when app is in foreground (open)
 *   - Active when app is in background AND screen is OFF
 *   - Suppressed when app is in background AND screen is ON (multitasking in another app)
 */
@UnstableApi
class BassHapticsEngine(
    context: Context,
    private val visualizerProcessor: PcmVisualizerProcessor,
    private val feedbackManager: UiFeedbackManager
) {
    private val powerManager: PowerManager? =
        context.applicationContext.getSystemService(PowerManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile private var isAppForeground = false
    @Volatile private var isPlaying = false
    @Volatile private var currentPrefs = GalaPreferences()

    private var prevBeatPulse = 0f
    private var lastPulseMs = 0L

    init {
        scope.launch {
            visualizerProcessor.frames.collect { frame ->
                if (!frame.isLivePcm || !isPlaying) {
                    prevBeatPulse = 0f
                    return@collect
                }
                val prefs = currentPrefs
                if (!prefs.hapticsEnabled || !prefs.hapticOnBassBeat) {
                    prevBeatPulse = frame.beatPulse
                    return@collect
                }
                val screenOn = try {
                    powerManager?.isInteractive ?: true
                } catch (_: Exception) {
                    true
                }
                val allowedByVisibility = isAppForeground || !screenOn
                if (!allowedByVisibility) {
                    prevBeatPulse = frame.beatPulse
                    return@collect
                }

                val now = SystemClock.elapsedRealtime()
                val beat = frame.beatPulse
                val bass = frame.bassEnergy
                val risingEdge = (beat - prevBeatPulse) > 0.085f
                val aboveThreshold = beat >= 0.44f && bass >= 0.18f
                val cooledDown = (now - lastPulseMs) >= 120L

                if (risingEdge && aboveThreshold && cooledDown) {
                    lastPulseMs = now
                    val strength = (beat * 0.65f + bass * 0.55f).coerceIn(0.30f, 1.0f)
                    feedbackManager.bassHit(strength)
                }
                prevBeatPulse = beat
            }
        }
    }

    fun updatePreferences(preferences: GalaPreferences) {
        currentPrefs = preferences
    }

    fun setAppForeground(foreground: Boolean) {
        isAppForeground = foreground
    }

    fun setPlaying(playing: Boolean) {
        isPlaying = playing
        if (!playing) prevBeatPulse = 0f
    }

    fun release() {
        scope.cancel()
    }
}
