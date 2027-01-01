package com.example.playback

/**
 * User-configurable actions for single/double/triple tap on Bluetooth earbuds or wired headsets.
 */
enum class EarbudTapAction(val label: String, val shortLabel: String) {
    PLAY_PAUSE("Play / Pause", "Play/Pause"),
    PAUSE_STOP("Pause / Stop", "Pause/Stop"),
    NEXT("Next Track", "Next"),
    PREVIOUS("Previous Track", "Previous"),
    SEEK_FORWARD_10S("Forward 10s", "+10s"),
    SEEK_BACK_10S("Rewind 10s", "-10s"),
    NONE("Disabled", "Off");

    companion object {
        fun fromStorage(raw: String?, default: EarbudTapAction): EarbudTapAction {
            if (raw.isNullOrBlank()) return default
            return entries.firstOrNull { it.name == raw } ?: default
        }
    }
}

/**
 * Configuration for rapid multi-tap media button presses (KEYCODE_HEADSETHOOK and optionally
 * rapid KEYCODE_MEDIA_PLAY_PAUSE presses from earbuds that send play/pause for multi-tap).
 */
data class EarbudControlsConfig(
    val singleTap: EarbudTapAction = EarbudTapAction.PLAY_PAUSE,
    val doubleTap: EarbudTapAction = EarbudTapAction.PAUSE_STOP,
    val tripleTap: EarbudTapAction = EarbudTapAction.NEXT,
    val multiTapWindowMs: Long = DEFAULT_MULTI_TAP_WINDOW_MS
) {
    fun actionForTapCount(tapCount: Int): EarbudTapAction = when {
        tapCount <= 1 -> singleTap
        tapCount == 2 -> doubleTap
        else -> tripleTap
    }

    companion object {
        const val DEFAULT_MULTI_TAP_WINDOW_MS = 550L
    }
}

/**
 * Pure-Kotlin helper that maps a tap count inside the debounce window to the configured action.
 */
class EarbudTapTracker(
    private val windowMs: Long = EarbudControlsConfig.DEFAULT_MULTI_TAP_WINDOW_MS
) {
    private var tapCount: Int = 0
    private var lastTapTimeMs: Long = 0L

    fun recordTap(nowMs: Long): Int {
        tapCount = if (lastTapTimeMs > 0L && (nowMs - lastTapTimeMs) <= windowMs) {
            (tapCount + 1).coerceAtMost(3)
        } else {
            1
        }
        lastTapTimeMs = nowMs
        return tapCount
    }

    fun consumeCount(): Int {
        val count = tapCount
        tapCount = 0
        lastTapTimeMs = 0L
        return count
    }

    fun reset() {
        tapCount = 0
        lastTapTimeMs = 0L
    }
}
