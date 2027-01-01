package com.example.video

/**
 * Pure-Kotlin SRT and WebVTT subtitle parser with real-time offset lookup.
 * Allows instant sync nudging (-10s..+10s) without rebuilding ExoPlayer's media source.
 */
data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

object ExternalSubtitleParser {

    private val TIME_RANGE_REGEX = Regex(
        """(\d{1,2}:)?\d{1,2}:\d{2}[,.]\d{1,3}\s*-->\s*(\d{1,2}:)?\d{1,2}:\d{2}[,.]\d{1,3}"""
    )
    private val TAG_REGEX = Regex("""<[^>]+>""")
    private val BRACE_STYLE_REGEX = Regex("""\{[^}]+\}""")

    fun parse(rawContent: String): List<SubtitleCue> {
        val cleaned = rawContent
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        if (cleaned.isBlank()) return emptyList()

        val blocks = cleaned.split(Regex("""\n{2,}"""))
        val cues = ArrayList<SubtitleCue>(blocks.size)

        for (block in blocks) {
            val lines = block.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
            if (lines.isEmpty()) continue
            val first = lines.first().trim()
            if (first.startsWith("WEBVTT", ignoreCase = true) ||
                first.startsWith("NOTE", ignoreCase = true) ||
                first.startsWith("STYLE", ignoreCase = true)
            ) {
                continue
            }

            val timeLineIndex = lines.indexOfFirst { it.contains("-->") && TIME_RANGE_REGEX.containsMatchIn(it) }
            if (timeLineIndex == -1 || timeLineIndex >= lines.lastIndex) continue

            val timeParts = lines[timeLineIndex].split("-->")
            if (timeParts.size < 2) continue

            val startMs = parseTimestampMs(timeParts[0].trim()) ?: continue
            val endToken = timeParts[1].trim().substringBefore(' ').substringBefore('\t')
            val endMs = parseTimestampMs(endToken) ?: continue
            if (endMs <= startMs) continue

            val text = lines
                .drop(timeLineIndex + 1)
                .map { line ->
                    line.replace(TAG_REGEX, "")
                        .replace(BRACE_STYLE_REGEX, "")
                        .trim()
                }
                .filter { it.isNotEmpty() }
                .joinToString("\n")

            if (text.isNotEmpty()) {
                cues.add(SubtitleCue(startMs = startMs, endMs = endMs, text = text))
            }
        }

        return cues.sortedBy { it.startMs }
    }

    internal fun parseTimestampMs(raw: String): Long? {
        val normalized = raw.trim().replace(',', '.')
        val parts = normalized.split(':')
        if (parts.size !in 2..3) return null
        return runCatching {
            val hours: Long
            val minutes: Long
            val secPart: String
            if (parts.size == 3) {
                hours = parts[0].toLong()
                minutes = parts[1].toLong()
                secPart = parts[2]
            } else {
                hours = 0L
                minutes = parts[0].toLong()
                secPart = parts[1]
            }
            val secSplit = secPart.split('.')
            val seconds = secSplit[0].toLong()
            val millis = if (secSplit.size > 1) {
                secSplit[1].padEnd(3, '0').take(3).toLong()
            } else {
                0L
            }
            if (hours < 0 || minutes !in 0..59 || seconds !in 0..59 || millis !in 0..999) {
                return null
            }
            ((hours * 3600L) + (minutes * 60L) + seconds) * 1000L + millis
        }.getOrNull()
    }

    /**
     * Binary-search lookup for all active cue lines at [positionMs] shifted by [offsetMs].
     * Positive [offsetMs] delays subtitles; negative [offsetMs] displays them earlier.
     */
    fun activeCueLinesAt(
        cues: List<SubtitleCue>,
        positionMs: Long,
        offsetMs: Long = 0L
    ): List<String> {
        if (cues.isEmpty()) return emptyList()
        val adjustedMs = positionMs - offsetMs
        // Find insertion point for adjustedMs using cue startMs
        var low = 0
        var high = cues.lastIndex
        var candidate = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (cues[mid].startMs <= adjustedMs) {
                candidate = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        if (candidate < 0) return emptyList()

        // Scan backwards briefly to handle overlapping cues cleanly
        val lines = ArrayList<String>(2)
        val floor = (candidate - 4).coerceAtLeast(0)
        for (i in floor..candidate) {
            val cue = cues[i]
            if (adjustedMs in cue.startMs..cue.endMs) {
                lines.addAll(cue.text.lines())
            }
        }
        return lines
    }
}
