package com.example.share

import java.util.Locale

/**
 * Shared navigation extras used by download notifications so tapping any notification
 * opens the exact screen inside Gala Player.
 */
object GalaNotificationRoutes {
    const val EXTRA_NAVIGATE_DESTINATION = "com.asofficial.galaplayer.EXTRA_NAVIGATE_DESTINATION"
    const val DEST_VIDEOS = "VIDEOS"
    const val DEST_PLAYLISTS = "PLAYLISTS"
    const val DEST_BROWSER = "BROWSER"
    const val DEST_BROWSER_DOWNLOADS = "BROWSER_DOWNLOADS"

    val VALID_DESTINATIONS = setOf(DEST_VIDEOS, DEST_PLAYLISTS, DEST_BROWSER, DEST_BROWSER_DOWNLOADS)

    fun normalize(raw: String?): String? {
        val upper = raw?.trim()?.uppercase(Locale.US) ?: return null
        return upper.takeIf { it in VALID_DESTINATIONS }
    }
}

/**
 * Pure-Kotlin telemetry & formatting helpers for download speed, ETA/time remaining,
 * and the 4-stop Playlists preload slider.
 */
object DownloadTelemetryPolicy {
    const val MAX_PRELOAD_COUNT: Int = 15
    const val PRELOAD_AUDIO_FRACTION: Float = 0.5f
    const val DEFAULT_HALF_PRELOAD_FALLBACK_BYTES: Long = 1_800_000L

    val PRELOAD_SLIDER_STOPS: List<Int> = (0..MAX_PRELOAD_COUNT).toList()

    fun preloadStopIndex(count: Int): Int = count.coerceIn(0, MAX_PRELOAD_COUNT)

    fun preloadCountForStop(sliderValue: Float): Int =
        kotlin.math.round(sliderValue).toInt().coerceIn(0, MAX_PRELOAD_COUNT)

    fun preloadStopLabel(count: Int): String = if (count <= 0) "Off" else "$count"

    fun computeHalfPreloadBytes(
        totalBytes: Long,
        fraction: Float = PRELOAD_AUDIO_FRACTION,
        fallbackBytes: Long = DEFAULT_HALF_PRELOAD_FALLBACK_BYTES
    ): Long {
        if (totalBytes <= 0L) return fallbackBytes
        val safeFraction = fraction.coerceIn(0.1f, 1.0f)
        val raw = (totalBytes.toDouble() * safeFraction.toDouble()).toLong()
        return raw.coerceAtLeast(minOf(totalBytes, 64L * 1024L))
    }

    fun estimateEtaSeconds(downloadedBytes: Long, totalBytes: Long, speedBytesPerSec: Long): Long {
        if (totalBytes <= 0L || speedBytesPerSec <= 0L) return -1L
        val remaining = (totalBytes - downloadedBytes).coerceAtLeast(0L)
        if (remaining == 0L) return 0L
        return (remaining + speedBytesPerSec - 1L) / speedBytesPerSec
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return ""
        val kb = bytesPerSec / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB/s", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB/s", kb)
            else -> "$bytesPerSec B/s"
        }
    }

    fun formatEta(etaSeconds: Long): String {
        if (etaSeconds < 0L) return ""
        if (etaSeconds == 0L) return "Almost done"
        val h = etaSeconds / 3600L
        val m = (etaSeconds % 3600L) / 60L
        val s = etaSeconds % 60L
        return when {
            h > 0L -> "${h}h ${m}m left"
            m > 0L -> "${m}m ${s}s left"
            else -> "${s}s left"
        }
    }

    fun formatSpeedAndEta(speedBytesPerSec: Long, etaSeconds: Long): String {
        val speed = formatSpeed(speedBytesPerSec)
        val eta = formatEta(etaSeconds)
        return listOf(speed, eta).filter { it.isNotBlank() }.joinToString(" · ")
    }
}

data class ActiveDownloadMetric(
    val id: String,
    val title: String,
    val progress: Float = 0f,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long = -1L,
    val label: String = "Downloading…"
)
