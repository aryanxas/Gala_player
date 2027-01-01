package com.example.share

import java.util.Locale

enum class SharePlatform(
    val displayName: String,
    val badgeColorHex: Long
) {
    YOUTUBE("YouTube", 0xFFFF3B30),
    YOUTUBE_MUSIC("YT Music", 0xFFFF2D55),
    INSTAGRAM("Instagram", 0xFFE1306C),
    FACEBOOK("Facebook", 0xFF1877F2),
    SOUNDCLOUD("SoundCloud", 0xFFFF7700),
    WEB("Web Link", 0xFF4FC3F7)
}

enum class ShareFormatCategory(val sectionTitle: String) {
    MUSIC("Music"),
    VIDEO("Video"),
    IMAGE("Image")
}

data class ShareFormatOption(
    val id: String,
    val category: ShareFormatCategory,
    val title: String,
    val subtitle: String,
    val badge: String? = null,
    val estimatedBytes: Long = -1L,
    val url: String,
    val mimeType: String,
    val extension: String,
    val separateAudioUrl: String? = null,
    val separateAudioMime: String? = null,
    val extractAudioOnlyFromVideo: Boolean = false,
    val heightPx: Int = 0,
    val widthPx: Int = 0,
    val bitrateKbps: Int = 0,
    val isRecommended: Boolean = false
)

data class ShareSubtitleOption(
    val id: String,
    val languageName: String,
    val languageCode: String,
    val formatExtension: String,
    val url: String
)

data class ResolvedShareMedia(
    val sourceUrl: String,
    val platform: SharePlatform,
    val title: String,
    val author: String = "",
    val thumbnailUrl: String = "",
    val durationSeconds: Long = 0L,
    val musicOptions: List<ShareFormatOption> = emptyList(),
    val videoOptions: List<ShareFormatOption> = emptyList(),
    val imageOptions: List<ShareFormatOption> = emptyList(),
    val subtitleOptions: List<ShareSubtitleOption> = emptyList(),
    val noticeMessage: String? = null,
    val isLoginOrRestrictionLikely: Boolean = false
) {
    val allDownloadableOptions: List<ShareFormatOption>
        get() = musicOptions + videoOptions + imageOptions

    fun defaultSelection(): ShareFormatOption? {
        return videoOptions.firstOrNull { it.isRecommended }
            ?: videoOptions.maxByOrNull { it.heightPx }
            ?: musicOptions.firstOrNull { it.isRecommended }
            ?: musicOptions.maxByOrNull { it.bitrateKbps }
            ?: imageOptions.firstOrNull()
    }
}

sealed interface ShareDownloadUiState {
    data object Idle : ShareDownloadUiState
    data class Loading(val url: String, val platform: SharePlatform) : ShareDownloadUiState
    data class Ready(val media: ResolvedShareMedia) : ShareDownloadUiState
    data class Error(val url: String, val platform: SharePlatform, val message: String) : ShareDownloadUiState
}

sealed interface ShareDownloadProgress {
    data object Idle : ShareDownloadProgress
    data class Running(
        val label: String,
        val progress: Float,
        val bytesDownloaded: Long = 0L,
        val totalBytes: Long = -1L,
        val speedBytesPerSec: Long = 0L,
        val etaSeconds: Long = -1L
    ) : ShareDownloadProgress
    data class Success(val fileName: String, val displayPath: String, val contentUri: String, val mimeType: String) : ShareDownloadProgress
    data class Failure(val message: String) : ShareDownloadProgress
}

/**
 * Pure-Kotlin utilities for extracting shared URLs from Android SEND intents,
 * identifying social/video platforms, estimating sizes, and parsing HTML media tags.
 */
object ShareMediaLinkParser {
    private val URL_REGEX = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
    private val TRAILING_PUNCTUATION = charArrayOf('.', ',', ';', ')', ']', '}', '!', '?', '\'', '"')

    fun extractFirstUrl(rawText: String?): String? {
        if (rawText.isNullOrBlank()) return null
        val match = URL_REGEX.find(rawText)?.value ?: return null
        var cleaned = match.trim()
        while (cleaned.isNotEmpty() && cleaned.last() in TRAILING_PUNCTUATION) {
            cleaned = cleaned.dropLast(1)
        }
        return cleaned.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
    }

    fun detectPlatform(url: String): SharePlatform {
        val lower = url.trim().lowercase(Locale.US)
        return when {
            lower.contains("music.youtube.com/") -> SharePlatform.YOUTUBE_MUSIC
            lower.contains("youtube.com/") || lower.contains("youtu.be/") -> SharePlatform.YOUTUBE
            lower.contains("instagram.com/") || lower.contains("instagr.am/") -> SharePlatform.INSTAGRAM
            lower.contains("facebook.com/") || lower.contains("fb.watch/") || lower.contains("fb.com/") -> SharePlatform.FACEBOOK
            lower.contains("soundcloud.com/") -> SharePlatform.SOUNDCLOUD
            else -> SharePlatform.WEB
        }
    }

    fun estimateSizeBytes(totalBitrateBps: Long, durationSeconds: Long): Long {
        if (totalBitrateBps <= 0L || durationSeconds <= 0L) return -1L
        return (totalBitrateBps * durationSeconds) / 8L
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.1f KB", kb)
            else -> "$bytes B"
        }
    }

    fun sanitizeFileName(raw: String, fallback: String = "gala_media"): String {
        val cleaned = raw
            .replace(Regex("""[\\/:*?"<>|\r\n\t]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('.')
            .take(80)
        return cleaned.ifBlank { fallback }
    }

    fun normalizeYouTubeUrl(url: String): String {
        val trimmed = url.trim()
        val id = com.example.online.SavedSongIdPolicy.extractYouTubeId(trimmed) ?: return trimmed
        return "https://www.youtube.com/watch?v=$id"
    }
}

/**
 * Pure-Kotlin HTML/JSON metadata extractor used for Instagram, Facebook, and general web links.
 */
object ShareMediaHtmlExtractor {
    data class ParsedWebMedia(
        val title: String,
        val author: String,
        val hdVideoUrls: List<String>,
        val sdVideoUrls: List<String>,
        val audioUrls: List<String>,
        val imageUrls: List<String>
    )

    private val META_PROP_CONTENT_1 = Regex(
        """<meta[^>]+(?:property|name)\s*=\s*["']([^"']+)["'][^>]+content\s*=\s*["']([^"']+)["'][^>]*>""",
        RegexOption.IGNORE_CASE
    )
    private val META_PROP_CONTENT_2 = Regex(
        """<meta[^>]+content\s*=\s*["']([^"']+)["'][^>]+(?:property|name)\s*=\s*["']([^"']+)["'][^>]*>""",
        RegexOption.IGNORE_CASE
    )
    private val TITLE_TAG = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    // Common JSON fields embedded inside Instagram, Facebook, and media web pages
    private val FB_HD_PATTERNS = listOf(
        Regex(""""playable_url_quality_hd"\s*:\s*"([^"]+)""""),
        Regex(""""browser_native_hd_url"\s*:\s*"([^"]+)""""),
        Regex(""""hd_src_no_ratelimit"\s*:\s*"([^"]+)""""),
        Regex(""""hd_src"\s*:\s*"([^"]+)"""")
    )
    private val FB_SD_PATTERNS = listOf(
        Regex(""""playable_url"\s*:\s*"([^"]+)""""),
        Regex(""""browser_native_sd_url"\s*:\s*"([^"]+)""""),
        Regex(""""sd_src_no_ratelimit"\s*:\s*"([^"]+)""""),
        Regex(""""sd_src"\s*:\s*"([^"]+)"""")
    )
    private val IG_VIDEO_PATTERNS = listOf(
        Regex(""""video_url"\s*:\s*"([^"]+)""""),
        Regex(""""contentUrl"\s*:\s*"([^"]+\.mp4[^"]*)"""", RegexOption.IGNORE_CASE)
    )
    private val IG_IMAGE_PATTERNS = listOf(
        Regex(""""display_url"\s*:\s*"([^"]+)""""),
        Regex(""""thumbnailUrl"\s*:\s*"([^"]+)""""),
        Regex(""""image_versions2"\s*:\s*\{\s*"candidates"\s*:\s*\[\s*\{\s*[^}]*"url"\s*:\s*"([^"]+)"""")
    )
    private val VIDEO_SRC_TAG = Regex("""<(?:video|source)[^>]+src\s*=\s*["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE)
    private val AUDIO_SRC_TAG = Regex("""<audio[^>]+src\s*=\s*["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE)
    private val DIRECT_MP4_IN_HTML = Regex("""https?:\\?/\\?/[^"'<>\s]+\.mp4[^"'<>\s\\]*""", RegexOption.IGNORE_CASE)
    private val DIRECT_IMG_IN_HTML = Regex("""<(?:img)[^>]+src\s*=\s*["'](https?://[^"']+\.(?:jpg|jpeg|png|webp)[^"']*)["']""", RegexOption.IGNORE_CASE)

    fun parse(html: String, platform: SharePlatform): ParsedWebMedia {
        val metas = LinkedHashMap<String, MutableList<String>>()
        fun addMeta(key: String, value: String) {
            val k = key.trim().lowercase(Locale.US)
            val v = unescapeHtmlAndJson(value)
            if (v.isNotBlank()) metas.getOrPut(k) { mutableListOf() }.add(v)
        }
        META_PROP_CONTENT_1.findAll(html).forEach { addMeta(it.groupValues[1], it.groupValues[2]) }
        META_PROP_CONTENT_2.findAll(html).forEach { addMeta(it.groupValues[2], it.groupValues[1]) }

        val rawTitle = metas["og:title"]?.firstOrNull()
            ?: metas["twitter:title"]?.firstOrNull()
            ?: TITLE_TAG.find(html)?.groupValues?.getOrNull(1)?.let(::unescapeHtmlAndJson)
            ?: ""
        val cleanTitle = rawTitle
            .replace(Regex("""\s*\|\s*(Instagram|Facebook|YouTube).*$""", RegexOption.IGNORE_CASE), "")
            .trim()
        val author = metas["og:site_name"]?.firstOrNull().orEmpty()

        val hdVideos = LinkedHashSet<String>()
        val sdVideos = LinkedHashSet<String>()
        val audios = LinkedHashSet<String>()
        val images = LinkedHashSet<String>()

        fun addIfHttp(target: MutableSet<String>, raw: String?) {
            val u = unescapeHtmlAndJson(raw.orEmpty())
            if (u.startsWith("http://", ignoreCase = true) || u.startsWith("https://", ignoreCase = true)) {
                target.add(u)
            }
        }

        // OpenGraph / Twitter video tags
        listOf("og:video:secure_url", "og:video:url", "og:video", "twitter:player:stream").forEach { key ->
            metas[key]?.forEach { candidate ->
                val lower = candidate.lowercase(Locale.US)
                if (".mp4" in lower || ".webm" in lower || "fbcdn" in lower || "cdninstagram" in lower || "mime=video" in lower) {
                    addIfHttp(hdVideos, candidate)
                }
            }
        }

        // Facebook & Instagram embedded JSON video fields
        FB_HD_PATTERNS.forEach { rx -> rx.findAll(html).forEach { addIfHttp(hdVideos, it.groupValues[1]) } }
        FB_SD_PATTERNS.forEach { rx -> rx.findAll(html).forEach { addIfHttp(sdVideos, it.groupValues[1]) } }
        IG_VIDEO_PATTERNS.forEach { rx -> rx.findAll(html).forEach { addIfHttp(hdVideos, it.groupValues[1]) } }

        VIDEO_SRC_TAG.findAll(html).forEach { addIfHttp(sdVideos, it.groupValues[1]) }
        AUDIO_SRC_TAG.findAll(html).forEach { addIfHttp(audios, it.groupValues[1]) }
        if (hdVideos.isEmpty() && sdVideos.isEmpty()) {
            DIRECT_MP4_IN_HTML.findAll(html).take(4).forEach { addIfHttp(sdVideos, it.value) }
        }

        // Images (OpenGraph + Instagram/JSON-LD + fallback large image tags)
        listOf("og:image:secure_url", "og:image", "twitter:image:src", "twitter:image").forEach { key ->
            metas[key]?.forEach { addIfHttp(images, it) }
        }
        IG_IMAGE_PATTERNS.forEach { rx -> rx.findAll(html).forEach { addIfHttp(images, it.groupValues[1]) } }
        if (images.isEmpty()) {
            DIRECT_IMG_IN_HTML.findAll(html).take(4).forEach { addIfHttp(images, it.groupValues[1]) }
        }

        // Filter obvious duplicate URLs between HD and SD sets
        val filteredSd = sdVideos.filterNot { it in hdVideos }

        val finalTitle = cleanTitle.ifBlank {
            when (platform) {
                SharePlatform.INSTAGRAM -> "Instagram Media"
                SharePlatform.FACEBOOK -> "Facebook Video"
                else -> "Shared Media"
            }
        }

        return ParsedWebMedia(
            title = finalTitle,
            author = author,
            hdVideoUrls = hdVideos.toList().take(3),
            sdVideoUrls = filteredSd.take(3),
            audioUrls = audios.toList().take(3),
            imageUrls = images.toList().take(4)
        )
    }

    fun unescapeHtmlAndJson(raw: String): String {
        if (raw.isBlank()) return ""
        var out = raw
            .replace("\\/", "/")
            .replace("\\u0026", "&")
            .replace("\\u0025", "%")
            .replace("\\u003d", "=")
            .replace("\\u003D", "=")
            .replace("\\u003f", "?")
            .replace("\\u003F", "?")
            .replace("\\u002f", "/")
            .replace("\\u002F", "/")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .trim()
        // Decode remaining \uXXXX sequences
        val unicodeRegex = Regex("""\\u([0-9a-fA-F]{4})""")
        if (unicodeRegex.containsMatchIn(out)) {
            out = unicodeRegex.replace(out) { m ->
                m.groupValues[1].toInt(16).toChar().toString()
            }
        }
        return out
    }
}
