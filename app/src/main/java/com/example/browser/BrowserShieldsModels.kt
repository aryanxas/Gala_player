package com.example.browser

import java.util.Locale
import kotlin.math.ceil

/**
 * Adjustable 4-mode aggressiveness tier for Gala Global Shields.
 * Defaults to [MAX] (strict) so aggressive movie/streaming sites stay clean while
 * letting users drop a single site down to [MEDIUM] or [LOW] if a video player breaks.
 */
enum class ShieldsLevel(
    val label: String,
    val shortDesc: String
) {
    LOW("Low", "Basic ad & tracker blocklist only"),
    MEDIUM("Medium", "Standard ads, trackers & unprompted pop-ups"),
    MAX("Max", "Strict overlays, pop-unders & cross-site redirects"),
    ULTRA("Ultra", "Lock-down: blocks unknown 3rd-party frames too");

    companion object {
        fun fromName(raw: String?): ShieldsLevel {
            val upper = raw?.trim()?.uppercase(Locale.ROOT) ?: return MAX
            return entries.firstOrNull { it.name == upper } ?: MAX
        }
    }
}

enum class BlockedReason(val label: String) {
    AD_TRACKER("Ad / Tracker"),
    POPUP("Pop-up"),
    REDIRECT("Redirect"),
    OVERLAY("Overlay"),
    THIRD_PARTY_FRAME("3rd-party frame")
}

data class BlockedEvent(
    val host: String,
    val reason: BlockedReason,
    val url: String = "",
    val timestampMs: Long = System.currentTimeMillis()
)

data class ClosedTabEntry(
    val id: String,
    val title: String,
    val url: String,
    val closedAtMs: Long = System.currentTimeMillis()
)

data class FindInPageState(
    val isOpen: Boolean = false,
    val query: String = "",
    val activeMatch: Int = 0,
    val totalMatches: Int = 0
)

enum class ReaderTheme(val label: String) {
    OBSIDIAN("Obsidian"),
    SEPIA("Sepia"),
    PAPER("Paper")
}

data class ReaderModeState(
    val isOpen: Boolean = false,
    val isLoading: Boolean = false,
    val title: String = "",
    val byline: String = "",
    val readingMinutes: Int = 0,
    val paragraphs: List<String> = emptyList(),
    val errorMessage: String? = null,
    val theme: ReaderTheme = ReaderTheme.OBSIDIAN,
    val fontSizeSp: Int = 17
)

/**
 * Pure-Kotlin helpers for Shields policy overrides, clean domain display,
 * media link detection, and Reader Mode reading-time estimates.
 */
object BrowserShieldsPolicy {

    fun parseSiteOverrides(raw: String?): Map<String, ShieldsLevel> {
        if (raw.isNullOrBlank()) return emptyMap()
        val out = LinkedHashMap<String, ShieldsLevel>()
        raw.split(';').forEach { entry ->
            val trimmed = entry.trim()
            if (trimmed.isEmpty()) return@forEach
            val idx = trimmed.indexOf('=')
            if (idx <= 0 || idx >= trimmed.lastIndex) return@forEach
            val host = BrowserShieldsEngine.normalizeHost(trimmed.substring(0, idx))
            val levelName = trimmed.substring(idx + 1).trim()
            if (host.isNotEmpty()) {
                val parsed = ShieldsLevel.entries.firstOrNull { it.name.equals(levelName, ignoreCase = true) }
                if (parsed != null) out[host] = parsed
            }
        }
        return out
    }

    fun encodeSiteOverrides(map: Map<String, ShieldsLevel>): String {
        if (map.isEmpty()) return ""
        return map.entries
            .mapNotNull { (host, level) ->
                val clean = BrowserShieldsEngine.normalizeHost(host)
                if (clean.isEmpty()) null else "$clean=${level.name}"
            }
            .sorted()
            .joinToString(";")
    }

    fun effectiveLevel(
        pageHost: String?,
        globalLevel: ShieldsLevel,
        siteOverrides: Map<String, ShieldsLevel>
    ): ShieldsLevel {
        val clean = BrowserShieldsEngine.normalizeHost(pageHost)
        if (clean.isEmpty()) return globalLevel
        return siteOverrides[clean] ?: globalLevel
    }

    /** Returns a clean domain-only label when unfocused (e.g. `youtube.com`), falling back to raw text. */
    fun displayDomain(url: String): String {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return ""
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return trimmed
        val host = BrowserShieldsEngine.normalizeHost(trimmed)
        return host.ifEmpty { trimmed }
    }

    private val MEDIA_EXTENSIONS = setOf(
        ".mp4", ".webm", ".mkv", ".mov", ".m4v",
        ".mp3", ".m4a", ".aac", ".flac", ".ogg", ".opus", ".wav"
    )

    fun isMediaFileUrl(url: String?): Boolean {
        val raw = url?.trim()?.lowercase(Locale.ROOT) ?: return false
        if (raw.isEmpty() || raw.startsWith("about:") || raw.startsWith("data:")) return false
        val pathOnly = raw.substringBefore('?').substringBefore('#')
        return MEDIA_EXTENSIONS.any { pathOnly.endsWith(it) }
    }

    fun isAudioOrVideoFileName(fileName: String?): Boolean {
        val lower = fileName?.trim()?.lowercase(Locale.ROOT) ?: return false
        return MEDIA_EXTENSIONS.any { lower.endsWith(it) }
    }

    fun estimateReadingMinutes(paragraphs: List<String>): Int {
        val words = paragraphs.sumOf { p ->
            p.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
        }
        if (words <= 0) return 0
        return ceil(words / 200.0).toInt().coerceAtLeast(1)
    }

    /** Keeps at most [maxItems] newest blocked events in a per-tab ring buffer. */
    fun appendBlockedEvent(
        existing: List<BlockedEvent>,
        event: BlockedEvent,
        maxItems: Int = 40
    ): List<BlockedEvent> {
        val updated = listOf(event) + existing
        return if (updated.size > maxItems) updated.take(maxItems) else updated
    }

    /** Keeps at most [maxItems] unique recently closed normal tabs. */
    fun pushClosedTab(
        existing: List<ClosedTabEntry>,
        entry: ClosedTabEntry,
        maxItems: Int = 15
    ): List<ClosedTabEntry> {
        if (entry.url.isBlank()) return existing
        val deduped = existing.filterNot { it.url == entry.url }
        val updated = listOf(entry) + deduped
        return if (updated.size > maxItems) updated.take(maxItems) else updated
    }
}
