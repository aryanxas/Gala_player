package com.example.online

/**
 * Rewrites low-resolution YouTube / Google Music thumbnail URLs into crisp high-resolution
 * square/standard URLs so full-screen Now Playing artwork and notifications stay sharp.
 */
object OnlineArtworkUtils {
    private val GOOGLE_WH_REGEX = Regex("""=w\d+-h\d+[^/?#]*""")
    private val GOOGLE_SIZE_REGEX = Regex("""=s\d+[^/?#]*""")
    private val YT_LOW_RES_THUMB_REGEX = Regex(
        """/(?:default|mqdefault|sd1|sd2|sd3|hq1|hq2|hq3|mq1|mq2|mq3)\.jpg(\?.*)?$""",
        RegexOption.IGNORE_CASE
    )
    private val YT_HQ_THUMB_REGEX = Regex(
        """/hqdefault\.jpg(\?.*)?$""",
        RegexOption.IGNORE_CASE
    )

    fun upgradeArtworkUrl(raw: String, targetSizePx: Int = 600): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        val lower = trimmed.lowercase()

        // YouTube Music / Google CDN square artwork (lh3.googleusercontent.com, yt3.ggpht.com, etc.)
        if (lower.contains("googleusercontent.com") || lower.contains("ggpht.com")) {
            val safeSize = targetSizePx.coerceIn(240, 1200)
            val sized = "=w$safeSize-h$safeSize-l90-rj"
            return when {
                GOOGLE_WH_REGEX.containsMatchIn(trimmed) -> GOOGLE_WH_REGEX.replace(trimmed, sized)
                GOOGLE_SIZE_REGEX.containsMatchIn(trimmed) -> GOOGLE_SIZE_REGEX.replace(trimmed, sized)
                else -> trimmed
            }
        }

        // Standard YouTube video thumbnails (i.ytimg.com / img.youtube.com)
        if (lower.contains("ytimg.com") || lower.contains("img.youtube.com")) {
            return when {
                YT_LOW_RES_THUMB_REGEX.containsMatchIn(trimmed) -> {
                    YT_LOW_RES_THUMB_REGEX.replace(trimmed) { match ->
                        "/hqdefault.jpg${match.groupValues.getOrElse(1) { "" }}"
                    }
                }
                YT_HQ_THUMB_REGEX.containsMatchIn(trimmed) && targetSizePx >= 600 -> {
                    YT_HQ_THUMB_REGEX.replace(trimmed) { match ->
                        "/sddefault.jpg${match.groupValues.getOrElse(1) { "" }}"
                    }
                }
                else -> trimmed
            }
        }

        // SoundCloud artwork (-large / -t200x200 / -t300x300 -> -t500x500)
        if (lower.contains("sndcdn.com")) {
            return trimmed
                .replace(Regex("""-(?:mini|tiny|small|badge|large|t67x67|t120x120|t200x200|t300x300)\.(jpg|jpeg|png)""", RegexOption.IGNORE_CASE)) { m ->
                    "-t500x500.${m.groupValues[1]}"
                }
        }

        return trimmed
    }
}
