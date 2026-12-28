package com.example.data.lyrics

import java.util.Locale

data class LyricsQueryCandidate(
    val title: String,
    val artist: String
)

/**
 * Pure-Kotlin cleaner that strips YouTube upload junk, soundtrack tags, label channels,
 * speed/reverb modifiers, and hashtags, then generates ranked `(title, artist)` candidate
 * pairs for lyrics search across multiple providers.
 */
object LyricsQueryCleaner {

    private val fileExtRegex = Regex(
        """\.(mp3|m4a|flac|wav|ogg|opus|aac|wma|webm|mp4)$""",
        RegexOption.IGNORE_CASE
    )
    private val hashtagRegex = Regex("""#\S+""")
    private val noiseBracketRegex = Regex(
        """[\(\[\{][^\)\]\}]*\b(official|video|audio|lyric(?:s|al)?|visualizer|visualiser|mv|m/v|hd|4k|8k|hq|320\s*kbps|128\s*kbps|kbps|explicit|clean|remaster(?:ed)?|feat\.?|ft\.?|featuring|prod\.?|produced\s+by|slowed|ultra\s*slowed|super\s*slowed|sped\s*up|speed\s*up|reverb(?:ed)?|nightcore|daycore|bass\s*boost(?:ed)?|8d|16d|3d|full\s*(?:song|video|audio|hd|track)|video\s*song|audio\s*only|status|whatsapp|ringtone|from\s+["'“”]?|bonus\s*track|radio\s*edit|extended|version|ver\.?)[^\)\]\}]*[\)\]\}]""",
        RegexOption.IGNORE_CASE
    )
    private val anyBracketRegex = Regex("""\([^)]*\)|\[[^\]]*\]|\{[^}]*\}""")
    private val trailingDashNoiseRegex = Regex(
        """\s*[-–—]\s*(?:official(?:\s+(?:music\s+)?(?:video|audio|lyric(?:s)?(?:\s+video)?|visualizer|mv|track))?|lyric(?:s|al)?(?:\s+video)?|visualizer|visualiser|audio(?:\s+only)?|video(?:\s+song)?|full\s*(?:song|video|audio|hd)|mv|m/v|hd|4k|8k|hq|slowed(?:\s*\+?\s*(?:and\s*)?reverb(?:ed)?)?|ultra\s+slowed|super\s+slowed|sped\s+up|speed\s+up|reverb(?:ed)?|nightcore|daycore|bass\s+boost(?:ed)?|8d(?:\s+audio)?|topic|radio\s+edit|remaster(?:ed)?(?:\s+\d{4})?|extended(?:\s+mix)?|explicit|clean|from\s+["'“”]?.*|prod\.?\s+.*|feat\.?\s+.*|ft\.?\s+.*)$""",
        RegexOption.IGNORE_CASE
    )
    private val trailingLooseNoiseRegex = Regex(
        """\s+\b(?:official\s+music\s+video|official\s+video|official\s+audio|official\s+lyric(?:s)?\s+video|official\s+visualizer|lyric(?:s|al)?\s+video|full\s+video\s+song|full\s+song|video\s+song|audio\s+only|music\s+video|4k\s+video|hd\s+video|8d\s+audio|bass\s+boosted|ultra\s+slowed|super\s+slowed|slowed\s*\+?\s*(?:and\s*)?reverb(?:ed)?|slowed\s+reverb|sped\s+up|speed\s+up|official|lyrical|lyrics|visualizer|mv|4k|hd|hq)\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val inlineFeatRegex = Regex(
        """\s+(?:feat\.?|ft\.?|featuring)\s+.+$""",
        RegexOption.IGNORE_CASE
    )
    private val artistSuffixRegex = Regex(
        """(?:\s*-\s*topic|\s+\b(?:vevo|official(?:\s+(?:music|channel|audio|india))?|music\s+channel|youtube\s+music|records|entertainment|films|studios?|music)\b)\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val multiArtistSplitRegex = Regex(
        """\s*(?:,|;|•|\||/|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bwith\b|&|\bx\b)\s*""",
        RegexOption.IGNORE_CASE
    )
    private val pipeSplitRegex = Regex("""[|｜]""")
    private val dashSplitRegex = Regex("""\s+[-–—]\s+""")
    private val multiSpaceRegex = Regex("""\s+""")
    private val nonAlnumRegex = Regex("""[^a-z0-9\s]""")

    private val genericOrLabelArtists = setOf(
        "unknown", "unknown artist", "various artists", "youtube music", "yt music",
        "soundcloud", "music", "official", "vevo", "audio", "online track",
        "t series", "tseries", "sony music", "sony music india", "sony music south",
        "think music", "think music india", "yrf", "yash raj films", "saregama",
        "saregama music", "saregama tamil", "lahari music", "zee music",
        "zee music company", "tips official", "tips music", "speed records",
        "times music", "aditya music", "junglee music", "dharma productions",
        "eros now", "shemaroo", "ishtar music", "panorama music", "vyrloriginals",
        "desimusicfactory", "desi music factory", "white hill music", "geet mp3",
        "jass records", "hybe labels", "smtown", "jyp entertainment", "yg entertainment",
        "colors", "lyric", "lyrics", "music video", "7clouds", "unique vibes",
        "latin hype", "monstercat", "trap nation", "ncs", "nocopyrightsounds"
    )

    private val albumNoiseSet = setOf(
        "unknown", "<unknown>", "unknown album", "music", "download",
        "yt music", "youtube music", "soundcloud", "online track"
    )

    fun cleanTitle(raw: String): String {
        if (raw.isBlank()) return ""
        var text = raw
            .replace(fileExtRegex, "")
            .replace('_', ' ')
            .replace(hashtagRegex, " ")
            .let { pipeSplitRegex.split(it).firstOrNull().orEmpty() }
            .trim()

        if (text.isBlank()) return ""

        // First strip known noisy brackets while keeping genuine subtitles like "(Part 2)" if needed
        text = noiseBracketRegex.replace(text, " ")
        text = peelTrailingNoise(text)

        return text.ifBlank {
            raw.replace(fileExtRegex, "")
                .replace('_', ' ')
                .replace(hashtagRegex, " ")
                .replace(multiSpaceRegex, " ")
                .trim(' ', '-', '–', '—', '·', '•', ':', ';', '"', '\'')
        }
    }

    fun stripAllBrackets(title: String): String {
        val stripped = anyBracketRegex.replace(title, " ")
            .replace(multiSpaceRegex, " ")
            .trim(' ', '-', '–', '—', '·', '•', ':', ';', '"', '\'')
        return if (normalizeAlphaNum(stripped).length >= 2) stripped else title
    }

    fun cleanArtist(raw: String): String {
        if (raw.isBlank()) return ""
        var text = raw
            .replace(hashtagRegex, " ")
            .let { pipeSplitRegex.split(it).firstOrNull().orEmpty() }
            .replace(noiseBracketRegex, " ")
            .trim()

        if (text.isBlank()) return ""

        // First check full artist before suffix stripping against known label channels
        val fullNorm = normalizeAlphaNum(text)
        if (fullNorm in genericOrLabelArtists) return ""

        var prev: String
        var guard = 0
        do {
            prev = text
            text = artistSuffixRegex.replace(text, "")
                .replace(anyBracketRegex, " ")
                .replace(multiSpaceRegex, " ")
                .trim(' ', '-', '–', '—', '·', '•', ',')
            guard++
        } while (text != prev && guard < 3)

        val firstPart = multiArtistSplitRegex.split(text)
            .map { it.trim(' ', '-', '–', '—', '·', '•', ',') }
            .firstOrNull { it.isNotBlank() }
            .orEmpty()

        val lowered = normalizeAlphaNum(firstPart)
        if (lowered.isBlank() || lowered in genericOrLabelArtists) return ""
        if (lowered == "unknown") return ""
        return firstPart
    }

    fun cleanAlbum(raw: String): String {
        val trimmed = raw.trim()
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower.isBlank() || lower in albumNoiseSet) return ""
        return trimmed
    }

    /**
     * Generates ranked, deduplicated `(title, artist)` candidates for lyrics lookup.
     * Handles YouTube patterns like:
     * - `"Artist - Song Title (Official Video) | Label"`
     * - `"Song Title (From \"Movie\") | Full Song | Artist"`
     * - `"Song Title - Slowed + Reverb #shorts"` with channel `"T-Series"`
     */
    fun buildCandidates(rawTitle: String, rawArtist: String): List<LyricsQueryCandidate> {
        val candidates = LinkedHashSet<LyricsQueryCandidate>()

        fun add(title: String, artist: String) {
            val t = title.replace(multiSpaceRegex, " ")
                .trim(' ', '-', '–', '—', '·', '•', ':', ';', '"', '\'')
            val a = artist.replace(multiSpaceRegex, " ")
                .trim(' ', '-', '–', '—', '·', '•', ':', ';', '"', '\'')
            if (normalizeAlphaNum(t).length >= 2) {
                candidates.add(LyricsQueryCandidate(title = t, artist = a))
            }
        }

        val cleanedTitle = cleanTitle(rawTitle)
        val noBracketTitle = stripAllBrackets(cleanedTitle)
        val noFeatTitle = inlineFeatRegex.replace(noBracketTitle, "").trim()
        val cleanedArtist = cleanArtist(rawArtist)

        // Check if rawTitle itself contains "Artist - Title" or "Title - Artist"
        val titleParts = dashSplitRegex.split(cleanedTitle).map { it.trim() }.filter { it.isNotBlank() }
        if (titleParts.size >= 2) {
            val left = stripAllBrackets(titleParts[0])
            val right = stripAllBrackets(titleParts.drop(1).joinToString(" - "))
            val normLeft = normalizeAlphaNum(left)
            val normRight = normalizeAlphaNum(right)
            val normArtist = normalizeAlphaNum(cleanedArtist)

            when {
                // Artist is explicitly on the left: "Arijit Singh - Tum Hi Ho"
                normArtist.isNotBlank() && (normLeft == normArtist || normLeft.contains(normArtist)) -> {
                    add(right, cleanedArtist)
                    add(inlineFeatRegex.replace(right, ""), cleanedArtist)
                }
                // Artist is explicitly on the right: "Tum Hi Ho - Arijit Singh"
                normArtist.isNotBlank() && (normRight == normArtist || normRight.contains(normArtist)) -> {
                    add(left, cleanedArtist)
                    add(inlineFeatRegex.replace(left, ""), cleanedArtist)
                }
                // Channel/artist is empty or was a label like T-Series: try both splits
                normArtist.isBlank() -> {
                    add(right, cleanArtist(left))
                    add(left, cleanArtist(right))
                    add(right, "")
                    add(left, "")
                }
                // Title has a movie/subtitle suffix after dash: "Kesariya - Brahmastra"
                else -> {
                    add(left, cleanedArtist)
                    add(right, cleanedArtist)
                }
            }
        }

        // Standard cleaned primary candidate
        add(cleanedTitle, cleanedArtist)
        if (noBracketTitle != cleanedTitle) {
            add(noBracketTitle, cleanedArtist)
        }
        if (noFeatTitle.isNotBlank() && noFeatTitle != noBracketTitle) {
            add(noFeatTitle, cleanedArtist)
        }

        // If title had pipes, sometimes the second segment before label holds the movie/artist
        val pipeParts = pipeSplitRegex.split(rawTitle.replace(fileExtRegex, ""))
            .map { peelTrailingNoise(noiseBracketRegex.replace(it.replace(hashtagRegex, " "), " ")) }
            .filter { normalizeAlphaNum(it).length >= 2 }
        if (pipeParts.size >= 2 && cleanedArtist.isBlank()) {
            val maybeArtist = cleanArtist(pipeParts[1])
            if (maybeArtist.isNotBlank()) {
                add(noBracketTitle, maybeArtist)
            }
        }

        // Title-only fallbacks when artist was noisy or mismatched
        if (cleanedArtist.isNotBlank()) {
            add(noBracketTitle, "")
            if (noFeatTitle.isNotBlank() && noFeatTitle != noBracketTitle) {
                add(noFeatTitle, "")
            }
        }

        return candidates.take(6).toList()
    }

    private fun peelTrailingNoise(input: String): String {
        var text = input
        var prev: String
        var guard = 0
        do {
            prev = text
            text = trailingDashNoiseRegex.replace(text, "")
            text = trailingLooseNoiseRegex.replace(text, "")
            text = text
                .replace(multiSpaceRegex, " ")
                .trim(' ', '-', '–', '—', '·', '•', ',', ':', ';', '"', '\'')
            guard++
        } while (text != prev && guard < 4)
        return text
    }

    internal fun normalizeAlphaNum(input: String): String {
        return input.lowercase(Locale.ROOT)
            .replace(nonAlnumRegex, " ")
            .replace(multiSpaceRegex, " ")
            .trim()
    }
}
