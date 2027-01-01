package com.example.video

/**
 * Pure-Kotlin Private Vault auto-lock timeout options and escalating failed-attempt cooldown policy.
 */
enum class VaultAutoLockMode(val label: String, val timeoutMs: Long) {
    IMMEDIATE("Immediately", 0L),
    ONE_MIN("After 1 min", 60_000L),
    FIVE_MIN("After 5 min", 5 * 60_000L);

    companion object {
        fun fromName(raw: String?): VaultAutoLockMode =
            entries.firstOrNull { it.name == raw } ?: IMMEDIATE
    }
}

object VaultCooldownPolicy {
    const val FAILURE_THRESHOLD = 5

    /**
     * Returns cooldown duration in milliseconds after [failedAttempts] consecutive failures,
     * or `0L` while still below [FAILURE_THRESHOLD].
     */
    fun cooldownDurationMs(failedAttempts: Int): Long = when {
        failedAttempts < FAILURE_THRESHOLD -> 0L
        failedAttempts == FAILURE_THRESHOLD -> 15_000L
        failedAttempts == FAILURE_THRESHOLD + 1 -> 30_000L
        failedAttempts == FAILURE_THRESHOLD + 2 -> 60_000L
        else -> 120_000L
    }

    fun remainingCooldownMs(lockoutUntilEpochMs: Long, nowEpochMs: Long): Long =
        (lockoutUntilEpochMs - nowEpochMs).coerceAtLeast(0L)

    fun formatCooldownSeconds(remainingMs: Long): String {
        val secs = ((remainingMs + 999L) / 1000L).coerceAtLeast(1L)
        return if (secs >= 60L) {
            val mins = secs / 60L
            val rem = secs % 60L
            if (rem == 0L) "${mins}m" else "${mins}m ${rem}s"
        } else {
            "${secs}s"
        }
    }
}
