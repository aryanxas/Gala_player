package com.example.online

import com.squareup.moshi.JsonReader
import okio.Buffer
import java.util.Locale
import kotlin.math.abs

enum class QueueSource(val shortLabel: String) {
    YT("YT"),
    AS("AS")
}

data class ChosicTrackCandidate(
    val title: String,
    val artist: String,
    val coverUrl: String = "",
    val youtubeVideoId: String = ""
)

sealed class ChosicFetchResult {
    data class Success(
        val tracks: List<OnlineTrack>,
        val seedMatchedLabel: String = ""
    ) : ChosicFetchResult()

    data class CaptchaRequired(
        val message: String
    ) : ChosicFetchResult()

    data class Timeout(
        val message: String,
        val debugInfo: String = ""
    ) : ChosicFetchResult()

    data class Error(
        val message: String,
        val debugInfo: String = ""
    ) : ChosicFetchResult()
}

data class AsQueueState(
    val seedCacheKey: String = "",
    val seedTitle: String = "",
    val seedArtist: String = "",
    val seedQuery: String = "",
    val seedMatchedLabel: String = "",
    val tracks: List<OnlineTrack> = emptyList(),
    val activeTrackKey: String? = null,
    val isGenerating: Boolean = false,
    val progressStage: String = "",
    val errorMessage: String? = null,
    val errorDebugInfo: String? = null,
    val isCaptchaError: Boolean = false,
    val isFromCache: Boolean = false,
    val resolvingTrackKey: String? = null,
    val preResolvingKeys: Set<String> = emptySet(),
    val failedTrackErrors: Map<String, String> = emptyMap(),
    val showInteractiveFallback: Boolean = false,
    val isRadioFallback: Boolean = false
)

/**
 * Pure-Kotlin utilities for cleaning Chosic seed queries, parsing and deduplicating
 * Chosic generated track lists, generating stable track keys, and scoring lazy YT Music matches.
 */
object ChosicSeedCleaner {

    const val MAX_AS_TRACKS = 100
    const val CHOSIC_URL_PREFIX = "chosic://track/"

    private val BRACKET_CONTENT_REGEX = Regex("""\([^)]*\)|\[[^\]]*\]|\{[^}]*\}""")
    private val NOISE_BRACKET_REGEX = Regex(
        """[\(\[\{][^\)\]\}]*\b(official|video|audio|lyric|lyrics|lyrical|visualizer|visualiser|mv|m/v|hd|4k|hq|slowed|ultra\s*slowed|super\s*slowed|sped\s*up|speed\s*up|reverb|reverbed|nightcore|daycore|bass\s*boosted|feat\.?|ft\.?|featuring|prod\.?|remix|edit|version|ver\.?|remaster(?:ed)?|radio\s*edit|extended|clean|explicit|full\s*song|full\s*video|status|whatsapp|8d|16d|live|acoustic|from\s+["'“”])[^\)\]\}]*[\)\]\}]""",
        RegexOption.IGNORE_CASE
    )
    private val TRAILING_DASH_NOISE_REGEX = Regex(
        """\s*[-–—]\s*(?:official(?:\s+(?:music\s+)?(?:video|audio|visualizer|mv|track))?|lyric(?:s|al)?(?:\s+video)?|visualizer|visualiser|audio|video|mv|m/v|hd|4k|hq|ultra\s+slowed|super\s+slowed|slowed(?:\s*\+?\s*(?:and\s*)?reverb(?:ed)?)?|sped\s+up|speed\s+up|reverb(?:ed)?|nightcore|daycore|bass\s+boosted|topic|radio\s+edit|remaster(?:ed)?(?:\s+\d{4})?|extended(?:\s+mix)?|full\s+song|explicit|clean|version).*$""",
        RegexOption.IGNORE_CASE
    )
    private val TRAILING_LOOSE_NOISE_REGEX = Regex(
        """\s+\b(?:official\s+music\s+video|official\s+video|official\s+audio|official\s+lyric(?:s)?\s+video|official\s+visualizer|lyric(?:s)?\s+video|ultra\s+slowed|super\s+slowed|slowed\s*\+?\s*(?:and\s*)?reverb(?:ed)?|sped\s+up|speed\s+up|music\s+video|audio\s+only|full\s+song|4k\s+video|hd\s+video|official|lyrics|visualizer|mv|4k|hd|hq)\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val ARTIST_SUFFIX_REGEX = Regex(
        """(?:\s*-\s*topic|\s+\b(?:vevo|official(?:\s+(?:music|channel|audio))?|music\s+channel|youtube\s+music)\b)\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val MULTI_ARTIST_SPLIT_REGEX = Regex(
        """\s*(?:,|;|•|\||/|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bwith\b|\bx\b)\s*""",
        RegexOption.IGNORE_CASE
    )
    private val VARIANT_NOISE_WORDS_REGEX = Regex(
        """\b(ultra|super|mega|hyper|extra|slowed|slow|sped|speed|up|fast|reverb|reverbed|8d|16d|bass|boosted|boost|remix|rmx|edit|vip|flip|bootleg|extended|ext|loop|looped|instrumental|karaoke|acapella|nightcore|daycore|live|acoustic|cover|demo|version|ver|mix|mashup|radio|official|audio|video|music|lyrics|lyric|lyrical|visualizer|visualiser|hd|4k|hq|feat|ft|featuring|prod|pt|part|vol|remaster|remastered|clean|explicit|mv)\b"""
    )
    private val NON_ALNUM_REGEX = Regex("""[^a-z0-9\s]""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val GENERIC_ARTIST_LABELS = setOf(
        "unknown", "unknown artist", "various artists", "youtube music", "soundcloud", "music", "official", "vevo"
    )
    private val TRAILING_YEAR_TAG_REGEX = Regex("""\s*[•·\-–—]\s*(?:19|20)\d{2}\s*$""")
    private val UI_JUNK_TITLES = setOf(
        "preview", "play", "play on spotify", "save", "export", "customize",
        "generate", "generate playlist", "reset", "load more", "sign in", "login",
        "title", "song", "artist", "track", "go premium", "related artists", "related genres",
        "popular", "deep cuts", "similar by", "mood", "filter", "last generated", "login with spotify"
    )
    private val SPECIAL_MODIFIER_WORDS = listOf(
        "slowed", "sped up", "speed up", "reverb", "nightcore", "daycore",
        "remix", "acoustic", "live", "instrumental", "karaoke", "cover", "8d", "bass boosted"
    )
    private val NON_MUSIC_PENALTY_REGEX = Regex(
        """\b(trailer|teaser|interview|podcast|reaction|review|gameplay|tutorial|walkthrough|shorts?|ringtone|1\s*hour|hour\s*loop|compilation|jukebox|full\s*album|mashup\s*mix)\b""",
        RegexOption.IGNORE_CASE
    )

    fun cleanTrackTitle(rawTitle: String): String {
        var text = rawTitle
            .replace("｜", "|")
            .substringBefore("|")
            .trim()
        if (text.isBlank()) return rawTitle.trim()

        // Strip quoted suffix like: Song Title "Official Video"
        val withoutNoiseBrackets = NOISE_BRACKET_REGEX.replace(text, " ")
        val withoutAllBrackets = BRACKET_CONTENT_REGEX.replace(text, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()

        text = if (withoutAllBrackets.replace(NON_ALNUM_REGEX, "").trim().length >= 2) {
            withoutAllBrackets
        } else {
            withoutNoiseBrackets
        }

        // Iteratively peel trailing dash/loose noise tags
        var prev: String
        var guard = 0
        do {
            prev = text
            text = TRAILING_DASH_NOISE_REGEX.replace(text, "")
            text = TRAILING_LOOSE_NOISE_REGEX.replace(text, "")
            text = text
                .replace(MULTI_SPACE_REGEX, " ")
                .trim(' ', '-', '–', '—', '•', ',', ':', ';', '"', '\'')
            guard++
        } while (text != prev && guard < 4)

        return text.ifBlank {
            rawTitle
                .replace("｜", "|")
                .substringBefore("|")
                .let { NOISE_BRACKET_REGEX.replace(it, " ") }
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
                .ifBlank { rawTitle.trim() }
        }
    }

    fun cleanPrimaryArtist(rawArtist: String): String {
        var text = rawArtist
            .replace("｜", "|")
            .substringBefore("|")
            .trim()
        if (text.isBlank()) return ""

        var prev: String
        var guard = 0
        do {
            prev = text
            text = ARTIST_SUFFIX_REGEX.replace(text, "")
                .replace(BRACKET_CONTENT_REGEX, " ")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim(' ', '-', '–', '—', '•', ',')
            guard++
        } while (text != prev && guard < 3)

        val firstPart = MULTI_ARTIST_SPLIT_REGEX.split(text)
            .map { it.trim(' ', '-', '–', '—', '•', ',') }
            .firstOrNull { it.isNotBlank() }
            .orEmpty()

        val lowered = firstPart.lowercase(Locale.ROOT)
        if (lowered in GENERIC_ARTIST_LABELS) return ""
        return firstPart
    }

    /**
     * Builds a clean `"Track Title Artist"` seed query for Chosic autocomplete.
     * Avoids duplicating the artist if already embedded in the title.
     */
    fun buildSeedQuery(rawTitle: String, rawArtist: String): String {
        var titlePart = cleanTrackTitle(rawTitle)
        val artistPart = cleanPrimaryArtist(rawArtist)

        // Handle YouTube titles formatted as "Artist - Song Title"
        if (artistPart.isNotBlank() && titlePart.contains(" - ")) {
            val left = titlePart.substringBefore(" - ").trim()
            val right = titlePart.substringAfter(" - ").trim()
            if (right.isNotBlank() && normalizeAlphaNum(left) == normalizeAlphaNum(artistPart)) {
                titlePart = right
            }
        }

        val normTitle = normalizeAlphaNum(titlePart)
        val normArtist = normalizeAlphaNum(artistPart)
        return when {
            titlePart.isBlank() -> artistPart
            artistPart.isBlank() -> titlePart
            normArtist.isNotBlank() && normTitle.contains(normArtist) -> titlePart
            else -> "$titlePart $artistPart"
        }.replace(MULTI_SPACE_REGEX, " ").trim()
    }

    /**
     * Produces ordered, deduplicated Chosic autocomplete query variants:
     * full cleaned "Title Artist", hyphen-stripped title + artist (when title has "Artist - Song"),
     * title-only, and stripped core title.
     */
    fun buildSeedQueryVariants(rawTitle: String, rawArtist: String): List<String> {
        val out = LinkedHashSet<String>()
        val cleanTitle = cleanTrackTitle(rawTitle)
        val cleanArtist = cleanPrimaryArtist(rawArtist)

        fun addIfUseful(q: String) {
            val cleaned = q.replace(MULTI_SPACE_REGEX, " ").trim(' ', '-', '–', '—', '•', ',')
            if (cleaned.length >= 2) out.add(cleaned)
        }

        // 1. Primary cleaned query ("Title Artist")
        addIfUseful(buildSeedQuery(rawTitle, rawArtist))

        // 2. If title contains a separator ("Artist - Song" or "Song - Movie"), try each side
        val dashSplit = cleanTitle.split(Regex("""\s+[-–—]\s+"""))
        if (dashSplit.size >= 2) {
            val left = dashSplit[0].trim()
            val right = dashSplit.drop(1).joinToString(" ").trim()
            if (cleanArtist.isNotBlank()) {
                val normLeft = normalizeAlphaNum(left)
                val normRight = normalizeAlphaNum(right)
                val normArtist = normalizeAlphaNum(cleanArtist)
                when {
                    normLeft == normArtist && right.length >= 2 -> {
                        addIfUseful("$right $cleanArtist")
                        addIfUseful(right)
                    }
                    normRight == normArtist && left.length >= 2 -> {
                        addIfUseful("$left $cleanArtist")
                        addIfUseful(left)
                    }
                    left.length >= 2 -> addIfUseful("$left $cleanArtist")
                }
            } else {
                addIfUseful(right)
                addIfUseful(left)
            }
        }

        // 3. Title-only fallback (helpful when artist tag is a YouTube label/channel)
        if (cleanTitle.isNotBlank()) {
            addIfUseful(cleanTitle)
        }

        // 4. Core title without extra modifiers (remix, live, slowed, etc.)
        val core = extractCoreTitle(rawTitle)
        if (core.length >= 3 && normalizeAlphaNum(cleanTitle) != core) {
            addIfUseful(core)
        }

        return out.take(4).toList()
    }

    /**
     * Deterministic cache key scoped to the currently playing track ID (YouTube videoId,
     * SoundCloud URL, or local track fingerprint).
     */
    fun buildSeedCacheKey(
        trackIdOrUrl: String,
        rawTitle: String,
        rawArtist: String
    ): String {
        val rawId = trackIdOrUrl.trim()
        if (rawId.isNotBlank()) {
            val ytId = SnapWcMp4Extractor.extractYouTubeVideoId(rawId)
            if (!ytId.isNullOrBlank()) return "yt:$ytId"
            return "id:${rawId.lowercase(Locale.ROOT)}"
        }
        val cleanT = normalizeAlphaNum(cleanTrackTitle(rawTitle))
        val cleanA = normalizeAlphaNum(cleanPrimaryArtist(rawArtist))
        return "meta:$cleanT|$cleanA"
    }

    fun buildChosicStableKey(title: String, artist: String): String {
        val normT = normalizeAlphaNum(title).ifBlank { title.lowercase(Locale.ROOT).trim() }
        val normA = normalizeAlphaNum(artist).ifBlank { artist.lowercase(Locale.ROOT).trim() }
        val slug = "$normT-$normA"
            .replace(MULTI_SPACE_REGEX, "-")
            .replace(Regex("""[^a-z0-9-]"""), "")
            .trim('-')
            .take(40)
            .ifBlank { "item" }
        val hash = Integer.toHexString("$normT|$normA".hashCode())
        return "$CHOSIC_URL_PREFIX${slug}_$hash"
    }

    fun isChosicKey(pageUrl: String): Boolean = pageUrl.startsWith(CHOSIC_URL_PREFIX)

    fun extractCoreTitle(rawTitle: String): String {
        val cleaned = cleanTrackTitle(rawTitle)
            .lowercase(Locale.ROOT)
            .replace(NON_ALNUM_REGEX, " ")
            .replace(VARIANT_NOISE_WORDS_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        return cleaned.ifBlank { normalizeAlphaNum(rawTitle) }
    }

    fun isSameTrack(
        titleA: String,
        artistA: String,
        titleB: String,
        artistB: String
    ): Boolean {
        val coreA = extractCoreTitle(titleA)
        val coreB = extractCoreTitle(titleB)
        if (coreA.isBlank() || coreB.isBlank()) return false

        val artistNormA = normalizeAlphaNum(cleanPrimaryArtist(artistA))
        val artistNormB = normalizeAlphaNum(cleanPrimaryArtist(artistB))
        val artistsCompatible = when {
            artistNormA.isBlank() || artistNormB.isBlank() -> true
            artistNormA == artistNormB -> true
            else -> {
                val aWords = artistNormA.split(" ").filter { it.isNotBlank() }.toSet()
                val bWords = artistNormB.split(" ").filter { it.isNotBlank() }.toSet()
                val smaller = minOf(aWords.size, bWords.size)
                smaller >= 1 && aWords.intersect(bWords).size == smaller &&
                    (aWords.size == bWords.size || smaller >= 2)
            }
        }
        if (!artistsCompatible) return false

        if (coreA == coreB) return true

        val tokensA = coreA.split(" ").filter { it.length >= 3 || (it.isNotEmpty() && it.all(Char::isDigit)) }.toSet()
        val tokensB = coreB.split(" ").filter { it.length >= 3 || (it.isNotEmpty() && it.all(Char::isDigit)) }.toSet()
        if (tokensA.isEmpty() || tokensB.isEmpty()) return false

        val digitsA = tokensA.filter { it.all(Char::isDigit) }.toSet()
        val digitsB = tokensB.filter { it.all(Char::isDigit) }.toSet()
        if (digitsA != digitsB) return false

        if (coreA.length >= 5 && coreB.length >= 5 &&
            (coreA.startsWith("$coreB ") || coreB.startsWith("$coreA "))
        ) {
            return true
        }

        val shared = tokensA.intersect(tokensB).size
        val minSize = minOf(tokensA.size, tokensB.size)
        val overlap = shared.toFloat() / minSize.toFloat()
        return minSize >= 2 && overlap >= 0.85f
    }

    /**
     * Parses the JSON array emitted by Chosic WebView automation using Moshi's streaming [JsonReader]
     * so it runs reliably in both Android runtime and pure JVM unit tests.
     */
    fun parseChosicCandidatesJson(rawJson: String): List<ChosicTrackCandidate> {
        val trimmed = rawJson.trim()
        if (!trimmed.startsWith("[")) return emptyList()
        return runCatching {
            val buffer = Buffer().writeUtf8(trimmed)
            val reader = JsonReader.of(buffer)
            val out = mutableListOf<ChosicTrackCandidate>()
            reader.isLenient = true
            reader.beginArray()
            while (reader.hasNext()) {
                if (reader.peek() != JsonReader.Token.BEGIN_OBJECT) {
                    reader.skipValue()
                    continue
                }
                var title = ""
                var artist = ""
                var coverUrl = ""
                var youtubeVideoId = ""
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "title", "name" -> title = readSafeString(reader)
                        "artist", "artists" -> artist = readSafeString(reader)
                        "coverUrl", "cover", "image", "thumbnailUrl" -> coverUrl = readSafeString(reader)
                        "videoId", "youtubeId", "youtubeVideoId", "ytId" -> youtubeVideoId = readSafeString(reader)
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
                if (title.isNotBlank()) {
                    out.add(
                        ChosicTrackCandidate(
                            title = title.trim(),
                            artist = artist.trim(),
                            coverUrl = sanitizeCoverUrl(coverUrl),
                            youtubeVideoId = youtubeVideoId.trim()
                        )
                    )
                }
            }
            reader.endArray()
            reader.close()
            out
        }.getOrDefault(emptyList())
    }

    private fun readSafeString(reader: JsonReader): String {
        return when (reader.peek()) {
            JsonReader.Token.STRING -> reader.nextString().orEmpty()
            JsonReader.Token.NUMBER -> reader.nextString().orEmpty()
            JsonReader.Token.NULL -> {
                reader.nextNull<Unit>()
                ""
            }
            else -> {
                reader.skipValue()
                ""
            }
        }
    }

    fun sanitizeCoverUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return ""
        val lower = trimmed.lowercase(Locale.ROOT)
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) return ""
        if (lower.endsWith(".svg") || lower.contains("favicon") || lower.contains("logo")) return ""
        return trimmed
    }

    /**
     * Deduplicates Chosic candidates against each other and against the current seed track,
     * drops UI chrome false positives, and caps the playlist at [limit] (default 100).
     */
    fun buildAsTracks(
        candidates: List<ChosicTrackCandidate>,
        seedTitle: String,
        seedArtist: String,
        limit: Int = MAX_AS_TRACKS
    ): List<OnlineTrack> {
        val result = ArrayList<OnlineTrack>(minOf(candidates.size, limit))
        val seenKeys = HashSet<String>()
        val seenExact = HashSet<String>()

        for (raw in candidates) {
            if (result.size >= limit) break
            val title = raw.title.replace(MULTI_SPACE_REGEX, " ").trim()
            val artist = raw.artist.replace(MULTI_SPACE_REGEX, " ").trim()
                .removePrefix("by ")
                .removePrefix("By ")
                .replace(TRAILING_YEAR_TAG_REGEX, "")
                .trim(' ', '-', '–', '—', '•', '·', ',')

            if (title.isBlank() || title.length > 160) continue
            val lowerTitle = title.lowercase(Locale.ROOT)
            if (lowerTitle in UI_JUNK_TITLES) continue

            // Deduplicate against currently playing seed track
            if (seedTitle.isNotBlank() && isSameTrack(title, artist, seedTitle, seedArtist)) continue

            val exactKey = "${normalizeAlphaNum(title)}|${normalizeAlphaNum(cleanPrimaryArtist(artist))}"
            if (exactKey == "|" || !seenExact.add(exactKey)) continue

            val stableKey = buildChosicStableKey(title, artist)
            if (!seenKeys.add(stableKey)) continue

            // Deduplicate near-identical title+artist entries inside the same Chosic batch
            if (result.any { isSameTrack(it.title, it.artist, title, artist) }) continue

            val directVidId = raw.youtubeVideoId.trim().takeIf { it.length >= 6 }.orEmpty()
            result.add(
                OnlineTrack(
                    title = title,
                    artist = artist.ifBlank { "Unknown Artist" },
                    pageUrl = stableKey,
                    durationSeconds = 0L,
                    thumbnailUrl = sanitizeCoverUrl(raw.coverUrl),
                    service = OnlineService.YOUTUBE_MUSIC,
                    viewCount = -1L,
                    genre = "Chosic AS",
                    resolvedVideoId = directVidId
                )
            )
        }
        return result
    }

    /**
     * Scores a candidate YouTube Music search result for lazy resolution of a Chosic track.
     * Higher score = stronger title + primary artist match with clean audio duration.
     */
    fun scoreYouTubeCandidate(
        targetTitle: String,
        targetArtist: String,
        candidate: OnlineTrack
    ): Int {
        var score = 0
        val cleanTargetTitle = normalizeAlphaNum(cleanTrackTitle(targetTitle))
        val rawTargetLower = targetTitle.lowercase(Locale.ROOT)
        val candTitleRawLower = candidate.title.lowercase(Locale.ROOT)
        val cleanCandTitle = normalizeAlphaNum(cleanTrackTitle(candidate.title))
        val targetCore = extractCoreTitle(targetTitle)
        val candCore = extractCoreTitle(candidate.title)

        val targetPrimaryArtist = normalizeAlphaNum(cleanPrimaryArtist(targetArtist))
        val candArtistNorm = normalizeAlphaNum(candidate.artist)
        val candFullArtistClean = normalizeAlphaNum(cleanPrimaryArtist(candidate.artist))

        // Title similarity
        when {
            cleanTargetTitle.isNotBlank() && cleanCandTitle == cleanTargetTitle -> score += 120
            targetCore.isNotBlank() && candCore == targetCore -> score += 100
            cleanTargetTitle.isNotBlank() && cleanCandTitle.contains(cleanTargetTitle) -> score += 68
            cleanCandTitle.isNotBlank() && cleanTargetTitle.contains(cleanCandTitle) -> score += 55
        }

        val targetTokens = targetCore.split(" ").filter { it.length >= 2 }.toSet()
        val candTokens = candCore.split(" ").filter { it.length >= 2 }.toSet()
        if (targetTokens.isNotEmpty()) {
            val shared = targetTokens.intersect(candTokens).size
            score += shared * 14
            if (shared == targetTokens.size) score += 20
        }

        // Artist similarity
        if (targetPrimaryArtist.isNotBlank()) {
            when {
                candFullArtistClean == targetPrimaryArtist || candArtistNorm == targetPrimaryArtist -> score += 65
                candArtistNorm.contains(targetPrimaryArtist) || targetPrimaryArtist.contains(candFullArtistClean.ifBlank { "___" }) -> score += 48
                normalizeAlphaNum(candidate.title).contains(targetPrimaryArtist) -> score += 35
                else -> score -= 18
            }
        }

        // Penalize unintended modifiers (e.g. karaoke, slowed, cover, live) unless the seed wanted them
        for (mod in SPECIAL_MODIFIER_WORDS) {
            if (candTitleRawLower.contains(mod) && !rawTargetLower.contains(mod)) {
                score -= 35
            }
        }

        if (NON_MUSIC_PENALTY_REGEX.containsMatchIn(candidate.title)) {
            score -= 80
        }

        // Prefer genuine full-song durations (60s..600s)
        val dur = candidate.durationSeconds
        score += when {
            dur in 90L..420L -> 20
            dur in 60L..600L -> 12
            dur > 900L -> -50
            dur in 1L..29L -> -40
            else -> 0
        }

        // Subtle bonus for clean topic/official audio
        if (candidate.artist.contains("Topic", ignoreCase = true) ||
            candTitleRawLower.contains("official audio")
        ) {
            score += 8
        }

        // Keep penalty bounded slightly if exact duration/words still dominate
        if (abs(score) > 500) score = score.coerceIn(-500, 500)
        return score
    }

    internal fun normalizeAlphaNum(input: String): String {
        return input.lowercase(Locale.ROOT)
            .replace(NON_ALNUM_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }
}
