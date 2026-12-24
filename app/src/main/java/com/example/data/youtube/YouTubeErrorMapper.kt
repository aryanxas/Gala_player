package com.example.data.youtube

import kotlinx.coroutines.delay
import kotlin.math.min

/**
 * Pure, unit-testable helper for extraction health tracking, circuit breaker logic,
 * exponential backoff, CDN URL expiration checks, and user-friendly error mapping.
 */
object YouTubeErrorMapper {

    const val CDN_MAX_CACHE_AGE_MS = 4 * 60 * 60 * 1000L // 4 hours (CDN URLs expire ~6h)
    const val HOT_CACHE_TTL_MS = 10 * 60 * 1000L // 10 minutes
    const val EXOPLAYER_ERROR_IO_BAD_HTTP_STATUS = 2003

    private val botOrAuthMarkers = listOf(
        "login_required",
        "sign in to confirm",
        "sign in to watch",
        "not a bot",
        "age-restricted",
        "age restricted",
        "authentication required",
        "recaptcha",
        "verification",
        "http error 403",
        "403"
    )

    fun isBotOrAuthError(message: String?): Boolean {
        if (message.isNullOrBlank()) return false
        val lower = message.lowercase()
        return botOrAuthMarkers.any { lower.contains(it) }
    }

    fun isExpiredCdnError(errorCode: Int, message: String?): Boolean {
        if (errorCode == EXOPLAYER_ERROR_IO_BAD_HTTP_STATUS) return true
        if (message.isNullOrBlank()) return false
        val lower = message.lowercase()
        return lower.contains("403") ||
            lower.contains("410") ||
            lower.contains("bad_http_status") ||
            lower.contains("forbidden") ||
            lower.contains("expired")
    }

    fun isCacheExpired(
        extractedAtMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        maxAgeMs: Long = HOT_CACHE_TTL_MS
    ): Boolean {
        val age = nowMs - extractedAtMs
        return age < 0L || age >= maxAgeMs || age >= CDN_MAX_CACHE_AGE_MS
    }

    fun toFriendlyErrorMessage(
        rawMessage: String?,
        isLoginRequired: Boolean,
        isEmbedFallback: Boolean = false
    ): String {
        val lower = rawMessage.orEmpty().lowercase()
        return when {
            isEmbedFallback -> "This video can't be embedded — playing web fallback."
            lower.contains("timed out") || lower.contains("timeout") ->
                "Bot check — trying another engine…"
            isLoginRequired || isBotOrAuthError(rawMessage) ->
                "Sign-in may help for this track."
            lower.contains("unavailable") || lower.contains("removed") || lower.contains("private") ->
                "This track is unavailable on YouTube right now."
            lower.contains("no playable") ->
                "No playable stream found for this track."
            else -> "Couldn't load stream right now. Tap Retry to try again."
        }
    }

    suspend fun <T> retryWithBackoff(
        maxAttempts: Int = 2,
        initialDelayMs: Long = 250L,
        maxDelayMs: Long = 1_500L,
        shouldRetry: (T) -> Boolean,
        block: suspend (attempt: Int) -> T
    ): T {
        var currentDelay = initialDelayMs
        var lastResult = block(0)
        var attempt = 1
        while (attempt < maxAttempts && shouldRetry(lastResult)) {
            delay(currentDelay)
            currentDelay = min(currentDelay * 2, maxDelayMs)
            lastResult = block(attempt)
            attempt++
        }
        return lastResult
    }
}

/**
 * Thread-safe circuit breaker & per-video exponential backoff tracker for yt-dlp.
 * After [timeoutThreshold] consecutive timeouts/failures, opens the circuit for
 * [openDurationMs] (default 10 min) so extraction prefers NewPipe immediately.
 */
class ExtractionHealthTracker(
    private val timeoutThreshold: Int = 3,
    private val openDurationMs: Long = 10 * 60 * 1000L,
    private val baseVideoBackoffMs: Long = 5 * 60 * 1000L,
    private val maxVideoBackoffMs: Long = 30 * 60 * 1000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private data class VideoFailure(val count: Int, val retryAfterMs: Long)

    private val lock = Any()
    private var consecutiveTimeouts = 0
    private var circuitOpenUntilMs = 0L
    private val videoFailures = HashMap<String, VideoFailure>()

    fun isCircuitOpen(): Boolean = synchronized(lock) {
        val now = clockMs()
        if (circuitOpenUntilMs > now) return@synchronized true
        if (circuitOpenUntilMs != 0L && now >= circuitOpenUntilMs) {
            circuitOpenUntilMs = 0L
            consecutiveTimeouts = 0
        }
        false
    }

    fun shouldSkipVideo(videoId: String): Boolean = synchronized(lock) {
        val fail = videoFailures[videoId] ?: return@synchronized false
        val now = clockMs()
        if (now < fail.retryAfterMs) {
            true
        } else {
            false
        }
    }

    fun recordSuccess(videoId: String) {
        synchronized(lock) {
            consecutiveTimeouts = 0
            circuitOpenUntilMs = 0L
            videoFailures.remove(videoId)
        }
    }

    fun recordFailure(videoId: String, isTimeoutOrUnhealthy: Boolean) {
        synchronized(lock) {
            val now = clockMs()
            val prev = videoFailures[videoId]
            val nextCount = (prev?.count ?: 0) + 1
            val shift = (nextCount - 1).coerceIn(0, 4)
            val backoff = (baseVideoBackoffMs * (1L shl shift)).coerceAtMost(maxVideoBackoffMs)
            videoFailures[videoId] = VideoFailure(count = nextCount, retryAfterMs = now + backoff)

            if (isTimeoutOrUnhealthy) {
                consecutiveTimeouts++
                if (consecutiveTimeouts >= timeoutThreshold) {
                    circuitOpenUntilMs = now + openDurationMs
                }
            }
        }
    }

    fun reset() {
        synchronized(lock) {
            consecutiveTimeouts = 0
            circuitOpenUntilMs = 0L
            videoFailures.clear()
        }
    }
}
