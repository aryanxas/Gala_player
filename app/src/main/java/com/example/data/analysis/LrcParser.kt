package com.example.data.analysis

import com.example.model.LyricLine
import kotlin.math.max

object LrcParser {
    private val lineTimeRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val offsetTagRegex = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)

    fun parse(rawLrc: String): Pair<List<LyricLine>, Long> {
        if (rawLrc.isBlank()) return emptyList<LyricLine>() to 0L
        var embeddedOffsetMs = 0L
        val entries = mutableListOf<LyricLine>()

        rawLrc.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach

            offsetTagRegex.find(trimmed)?.let { match ->
                embeddedOffsetMs = match.groupValues[1].toLongOrNull() ?: 0L
                return@forEach
            }

            val matches = lineTimeRegex.findAll(trimmed).toList()
            if (matches.isEmpty()) {
                // Skip standard ID tags like [ti:], [ar:], [al:], [by:]
                if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) {
                    // Unsynced plain text line fallback (assign synthetic sequential markers later if all unsynced)
                    entries.add(LyricLine(timeMs = -1L, text = trimmed))
                }
                return@forEach
            }

            val text = lineTimeRegex.replace(trimmed, "").trim()
            matches.forEach { m ->
                val minutes = m.groupValues[1].toLongOrNull() ?: 0L
                val seconds = m.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = m.groupValues[3]
                val millis = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val timeMs = minutes * 60_000L + seconds * 1_000L + millis
                entries.add(LyricLine(timeMs = timeMs, text = if (text.isEmpty()) "♪" else text))
            }
        }

        val hasSyncedLines = entries.any { it.timeMs >= 0L }
        val result = if (hasSyncedLines) {
            entries.filter { it.timeMs >= 0L }.sortedBy { it.timeMs }
        } else {
            // Plain text lyrics: space evenly only as display lines marked with timeMs = -1
            entries
        }
        return result to embeddedOffsetMs
    }

    fun isSynced(lines: List<LyricLine>): Boolean = lines.any { it.timeMs >= 0L }

    fun findActiveIndex(lines: List<LyricLine>, positionMs: Long, offsetMs: Long): Int {
        if (lines.isEmpty() || !isSynced(lines)) return -1
        val adjusted = max(0L, positionMs - offsetMs)
        var low = 0
        var high = lines.lastIndex
        var answer = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeMs <= adjusted) {
                answer = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return answer
    }
}
