package com.example.browser

import android.net.Uri
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import java.util.Locale

object BrowserSecurityHelper {
    const val DOWNLOAD_SUBFOLDER = "Gala Player"

    private val DANGEROUS_SCHEMES = setOf(
        "javascript", "file", "content", "data", "vbscript", "blob", "intent", "about"
    )

    private val AUDIO_EXTENSIONS = setOf(
        "mp3", "flac", "wav", "m4a", "aac", "ogg", "opus", "wma", "aiff", "alac"
    )

    fun isSafeHttpUrl(rawUrl: String?): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        val trimmed = rawUrl.trim()
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
        if (scheme != "http" && scheme != "https") return false
        val host = uri.host
        return !host.isNullOrBlank() && !host.contains(" ")
    }

    /**
     * Converts omnibox text into a safe http/https URL, or returns null when input uses
     * a blocked/dangerous scheme (javascript:, file:, content:, data:, etc.).
     */
    fun normalizeUserInput(input: String, searchEngineTemplate: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null

        val lower = trimmed.lowercase(Locale.US)
        val colonIdx = lower.indexOf(':')
        if (colonIdx > 0) {
            val candidateScheme = lower.substring(0, colonIdx).trim()
            if (candidateScheme in DANGEROUS_SCHEMES) {
                return null
            }
            if (candidateScheme == "http" || candidateScheme == "https") {
                return if (isSafeHttpUrl(trimmed)) trimmed else null
            }
        }

        val hasSpaces = trimmed.any { it.isWhitespace() }
        val looksLikeDomain = !hasSpaces && (
            trimmed.contains('.') &&
                !trimmed.startsWith(".") &&
                !trimmed.endsWith(".")
            )

        return if (looksLikeDomain) {
            val candidate = "https://$trimmed"
            if (isSafeHttpUrl(candidate)) candidate else buildSearchUrl(trimmed, searchEngineTemplate)
        } else {
            buildSearchUrl(trimmed, searchEngineTemplate)
        }
    }

    private fun buildSearchUrl(query: String, template: String): String {
        val base = if (isSafeHttpUrl(template)) template else "https://www.google.com/search?q="
        val encoded = Uri.encode(query)
        return "$base$encoded"
    }

    fun sanitizeFileName(
        rawName: String?,
        url: String,
        contentDisposition: String? = null,
        mimeType: String? = null
    ): String {
        val guessed = when {
            !rawName.isNullOrBlank() -> rawName
            isSafeHttpUrl(url) -> runCatching {
                URLUtil.guessFileName(url, contentDisposition, mimeType)
            }.getOrNull()
            else -> null
        } ?: "gala_download_${System.currentTimeMillis()}"

        // Strip directory paths and traversal segments
        val baseOnly = guessed
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace("..", "_")
            .replace(Regex("[\\p{Cntrl}:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')

        val fallbackBase = if (baseOnly.isBlank()) "gala_download_${System.currentTimeMillis()}" else baseOnly

        // Ensure extension exists when MIME type gives us one
        val hasExt = fallbackBase.contains('.') && fallbackBase.substringAfterLast('.').length in 1..6
        val withExt = if (!hasExt && !mimeType.isNullOrBlank()) {
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType.substringBefore(';').trim())
            if (!ext.isNullOrBlank()) "$fallbackBase.$ext" else fallbackBase
        } else {
            fallbackBase
        }

        // Cap length while preserving extension
        return if (withExt.length <= 120) {
            withExt
        } else {
            val dot = withExt.lastIndexOf('.')
            if (dot > 0 && withExt.length - dot <= 8) {
                val ext = withExt.substring(dot)
                withExt.substring(0, 120 - ext.length) + ext
            } else {
                withExt.take(120)
            }
        }
    }

    fun isAudioDownload(fileName: String, mimeType: String?): Boolean {
        val lowerMime = mimeType?.lowercase(Locale.US).orEmpty()
        if (lowerMime.startsWith("audio/")) return true
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        return ext in AUDIO_EXTENSIONS
    }

    fun extractDomain(url: String?): String {
        if (url.isNullOrBlank()) return ""
        val host = runCatching { Uri.parse(url).host }.getOrNull().orEmpty()
        return host.removePrefix("www.")
    }

    fun makeMonogram(title: String, url: String): String {
        val cleanTitle = title.trim()
        if (cleanTitle.isNotEmpty()) {
            return cleanTitle.first().uppercaseChar().toString()
        }
        val domain = extractDomain(url)
        if (domain.isNotEmpty()) {
            return domain.first().uppercaseChar().toString()
        }
        return "G"
    }

    fun formatByteSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.1f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    val ACCENT_PALETTE: List<Long> = listOf(
        0xFF00E5FF, // Gala Cyan
        0xFFFF5A36, // Coral Red
        0xFF1DA0C3, // Teal Blue
        0xFF7B61FF, // Electric Violet
        0xFF00D68F, // Emerald
        0xFFFFB74D, // Warm Amber
        0xFFFF4D8D  // Neon Rose
    )

    val SEARCH_ENGINES: List<Pair<String, String>> = listOf(
        "Google" to "https://www.google.com/search?q=",
        "DuckDuckGo" to "https://duckduckgo.com/?q=",
        "Brave Search" to "https://search.brave.com/search?q="
    )
}
