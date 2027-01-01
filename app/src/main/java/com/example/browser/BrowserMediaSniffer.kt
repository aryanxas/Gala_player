package com.example.browser

import java.net.URI
import java.util.Locale

enum class SniffedMediaKind(val badge: String) {
    VIDEO("VIDEO"),
    HLS("HLS"),
    DASH("DASH"),
    AUDIO("AUDIO")
}

data class SniffedMediaItem(
    val url: String,
    val title: String,
    val kind: SniffedMediaKind,
    val formatLabel: String,
    val mimeType: String,
    val resolutionHint: String = "",
    val referer: String = "",
    val host: String = "",
    val isLiveStream: Boolean = false,
    val detectedAtMs: Long = System.currentTimeMillis()
) {
    val isPlaylistStream: Boolean
        get() = kind == SniffedMediaKind.HLS || kind == SniffedMediaKind.DASH
}

/**
 * Built-in, permanent Quetta-style video & media sniffer for Gala Browser.
 * Detects MP4, WebM, MOV, MKV, HLS (.m3u8), DASH (.mpd), and audio streams
 * passively from both WebView network requests and DOM/JS video hooks.
 */
object BrowserMediaSniffer {

    private val VIDEO_EXTENSIONS = listOf(".mp4", ".webm", ".m4v", ".mov", ".mkv", ".flv", ".3gp", ".avi")
    private val AUDIO_EXTENSIONS = listOf(".mp3", ".m4a", ".aac", ".flac", ".ogg", ".opus", ".wav")
    private val IGNORED_SEGMENTS = listOf(
        ".ts", ".m4s", ".cmfv", ".cmfa", ".vtt", ".srt", ".ass",
        ".jpg", ".jpeg", ".png", ".gif", ".webp", ".svg", ".woff", ".woff2", ".css", ".js", ".json"
    )
    private val IGNORED_NAME_HINTS = listOf(
        "blank.mp4", "spacer", "pixel", "beacon", "init.mp4", "audio_init",
        "video_init", "seg-", "chunk-", "fragment", "preroll", "doubleclick",
        "googlesyndication", "imasdk", "adsystem", "/ads/", "/ad/", "vast", "vpaid"
    )
    private val SOCIAL_VIDEO_HOSTS = listOf(
        "youtube.com", "youtu.be", "music.youtube.com",
        "instagram.com", "facebook.com", "fb.watch",
        "tiktok.com", "vm.tiktok.com", "twitter.com", "x.com",
        "reddit.com", "v.redd.it", "vimeo.com", "dailymotion.com", "soundcloud.com"
    )

    fun isSupportedBySocialDownloader(url: String?): Boolean {
        val raw = url?.trim()?.lowercase(Locale.ROOT) ?: return false
        if (!raw.startsWith("http://") && !raw.startsWith("https://")) return false
        val host = extractHost(raw)
        return SOCIAL_VIDEO_HOSTS.any { host == it || host.endsWith(".$it") }
    }

    /**
     * Classifies a candidate URL into a [SniffedMediaKind] + format label, or returns `null`
     * if it is not a downloadable video/audio/manifest resource (or is a tiny segment/ad).
     */
    fun classifyMediaUrl(
        rawUrl: String?,
        mimeTypeHint: String? = null
    ): Pair<SniffedMediaKind, String>? {
        val url = rawUrl?.trim().orEmpty()
        if (url.length < 10) return null
        val lower = url.lowercase(Locale.ROOT)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return null

        val host = extractHost(lower)
        if (host.isEmpty()) return null
        if (BrowserShieldsEngine.isBlockedDomain(host) || BrowserShieldsEngine.isPopupOrRedirectDomain(host)) {
            return null
        }

        val noQuery = lower.substringBefore('?').substringBefore('#')
        val query = lower.substringAfter('?', "")
        val lowerMime = mimeTypeHint?.trim()?.lowercase(Locale.ROOT).orEmpty()

        // Skip individual media chunks, captions, images, scripts, and obvious ad/spacer clips
        if (IGNORED_SEGMENTS.any { noQuery.endsWith(it) }) return null
        if (IGNORED_NAME_HINTS.any { lower.contains(it) }) return null

        // Streaming manifests (HLS / DASH)
        if (noQuery.endsWith(".m3u8") ||
            lowerMime.contains("mpegurl") ||
            query.contains(".m3u8") ||
            query.contains("format=m3u8")
        ) {
            return SniffedMediaKind.HLS to "M3U8 / HLS"
        }
        if (noQuery.endsWith(".mpd") ||
            lowerMime.contains("dash+xml") ||
            query.contains(".mpd") ||
            query.contains("format=dash")
        ) {
            return SniffedMediaKind.DASH to "MPD / DASH"
        }

        // Direct video files
        for (ext in VIDEO_EXTENSIONS) {
            if (noQuery.endsWith(ext)) {
                return SniffedMediaKind.VIDEO to ext.removePrefix(".").uppercase(Locale.ROOT)
            }
        }

        // Direct audio files
        for (ext in AUDIO_EXTENSIONS) {
            if (noQuery.endsWith(ext)) {
                return SniffedMediaKind.AUDIO to ext.removePrefix(".").uppercase(Locale.ROOT)
            }
        }

        // MIME / query parameter fallback for extension-less CDN video links
        if (lowerMime.startsWith("video/")) {
            val sub = lowerMime.removePrefix("video/").substringBefore(';').uppercase(Locale.ROOT)
            return SniffedMediaKind.VIDEO to if (sub.isNotBlank() && sub.length <= 8) sub else "MP4"
        }
        if (lowerMime.startsWith("audio/")) {
            val sub = lowerMime.removePrefix("audio/").substringBefore(';').uppercase(Locale.ROOT)
            return SniffedMediaKind.AUDIO to if (sub.isNotBlank() && sub.length <= 8) sub else "AUDIO"
        }
        if (query.contains("mime=video%2fmp4") || query.contains("mime=video/mp4") || query.contains("content_type=video")) {
            return SniffedMediaKind.VIDEO to "MP4"
        }
        if (query.contains("mime=video%2fwebm") || query.contains("mime=video/webm")) {
            return SniffedMediaKind.VIDEO to "WEBM"
        }

        return null
    }

    fun buildSniffedItem(
        url: String,
        pageTitle: String,
        pageUrl: String,
        mimeTypeHint: String? = null,
        resolutionHint: String = ""
    ): SniffedMediaItem? {
        val (kind, formatLabel) = classifyMediaUrl(url, mimeTypeHint) ?: return null
        val host = extractHost(url)
        val cleanTitle = deriveDisplayTitle(pageTitle, url, formatLabel)
        val inferredMime = mimeTypeHint?.takeIf { it.isNotBlank() } ?: when (kind) {
            SniffedMediaKind.HLS -> "application/vnd.apple.mpegurl"
            SniffedMediaKind.DASH -> "application/dash+xml"
            SniffedMediaKind.VIDEO -> if (formatLabel == "WEBM") "video/webm" else "video/mp4"
            SniffedMediaKind.AUDIO -> "audio/mpeg"
        }
        val cleanRes = resolutionHint.trim().ifBlank { inferResolutionFromUrl(url) }
        val isLive = url.lowercase(Locale.ROOT).let {
            it.contains("live=1") || it.contains("/live/") || it.contains("livestream")
        }
        return SniffedMediaItem(
            url = url.trim(),
            title = cleanTitle,
            kind = kind,
            formatLabel = formatLabel,
            mimeType = inferredMime,
            resolutionHint = cleanRes,
            referer = pageUrl,
            host = host,
            isLiveStream = isLive
        )
    }

    fun mergeUnique(
        existing: List<SniffedMediaItem>,
        incoming: SniffedMediaItem,
        maxItems: Int = 30
    ): List<SniffedMediaItem> {
        val key = dedupeKey(incoming.url)
        val existingMatch = existing.firstOrNull { dedupeKey(it.url) == key }
        if (existingMatch != null) {
            val better = if (existingMatch.resolutionHint.isBlank() && incoming.resolutionHint.isNotBlank()) {
                existingMatch.copy(
                    resolutionHint = incoming.resolutionHint,
                    title = if (existingMatch.title.length < 4 && incoming.title.isNotBlank()) incoming.title else existingMatch.title
                )
            } else {
                return existing
            }
            return existing.map { if (dedupeKey(it.url) == key) better else it }
        }
        val updated = (listOf(incoming) + existing)
            .sortedBy { sortPriority(it.kind) }
        return if (updated.size > maxItems) updated.take(maxItems) else updated
    }

    private fun sortPriority(kind: SniffedMediaKind): Int = when (kind) {
        SniffedMediaKind.VIDEO -> 0
        SniffedMediaKind.HLS -> 1
        SniffedMediaKind.DASH -> 2
        SniffedMediaKind.AUDIO -> 3
    }

    private fun dedupeKey(url: String): String {
        val trimmed = url.trim()
        return trimmed.substringBefore('#')
    }

    private fun inferResolutionFromUrl(url: String): String {
        val match = RES_REGEX.find(url) ?: return ""
        return match.groupValues[1].uppercase(Locale.ROOT)
    }

    private fun deriveDisplayTitle(pageTitle: String, url: String, formatLabel: String): String {
        val cleanPage = pageTitle.trim().take(72)
        if (cleanPage.isNotBlank() && !cleanPage.startsWith("http")) {
            return cleanPage
        }
        val pathName = url.substringBefore('?').substringBefore('#').substringAfterLast('/').trim()
        if (pathName.length in 3..72) return pathName
        return "${extractHost(url).ifBlank { "Stream" }} ($formatLabel)"
    }

    fun suggestedFileName(item: SniffedMediaItem): String {
        val safeBase = item.title
            .replace(Regex("[\\u0000-\\u001F<>:\"|?*/\\\\]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(64)
            .ifBlank { "gala_video_${System.currentTimeMillis()}" }
        val ext = when (item.kind) {
            SniffedMediaKind.HLS -> "m3u8"
            SniffedMediaKind.DASH -> "mpd"
            SniffedMediaKind.VIDEO -> when (item.formatLabel.lowercase(Locale.ROOT)) {
                "webm" -> "webm"
                "mov" -> "mov"
                "mkv" -> "mkv"
                "m4v" -> "m4v"
                else -> "mp4"
            }
            SniffedMediaKind.AUDIO -> when (item.formatLabel.lowercase(Locale.ROOT)) {
                "m4a" -> "m4a"
                "aac" -> "aac"
                "ogg", "opus" -> "ogg"
                "flac" -> "flac"
                "wav" -> "wav"
                else -> "mp3"
            }
        }
        return if (safeBase.lowercase(Locale.ROOT).endsWith(".$ext")) safeBase else "$safeBase.$ext"
    }

    private fun extractHost(url: String): String {
        return runCatching {
            URI(url).host?.lowercase(Locale.ROOT)?.removePrefix("www.")?.trim().orEmpty()
        }.getOrDefault("")
    }

    private val RES_REGEX = Regex("(?:^|[^0-9])(2160p|1440p|1080p|720p|480p|360p|4k)(?:[^0-9]|$)", RegexOption.IGNORE_CASE)

    /**
     * Permanent, passive JS media sniffer injected on web pages (mirrors Quetta Video Downloader's
     * automatic DOM + network stream detection for MP4, WebM, HLS/M3U8, DASH/MPD, TikTok, Instagram).
     */
    val MEDIA_SNIFFER_JS: String = """
        (function(){
          if (window.__galaMediaSnifferActive) {
            if (typeof window.__galaScanMedia === 'function') window.__galaScanMedia();
            return;
          }
          window.__galaMediaSnifferActive = true;
          var seen = Object.create(null);
          function report(raw, mime, res) {
            try {
              if (!raw || typeof raw !== 'string') return;
              var u = raw.trim();
              if (u.indexOf('http://') !== 0 && u.indexOf('https://') !== 0) return;
              if (seen[u]) return;
              var low = u.toLowerCase().split('?')[0].split('#')[0];
              if (/\.(m3u8|mpd|mp4|webm|m4v|mov|mkv|mp3|m4a|aac|ogg|opus|flac)$/.test(low) ||
                  (mime && /^(video|audio)\//i.test(mime)) ||
                  u.toLowerCase().indexOf('.m3u8') > 0 ||
                  u.toLowerCase().indexOf('.mpd') > 0) {
                if (/\.(ts|m4s|vtt|srt|jpg|jpeg|png|webp|css|js)$/i.test(low)) return;
                seen[u] = true;
                if (window.GalaMediaSniffer && typeof window.GalaMediaSniffer.onMediaFound === 'function') {
                  window.GalaMediaSniffer.onMediaFound(u, mime || '', res || '', document.title || '');
                }
              }
            } catch(e) {}
          }
          function resOf(el) {
            try {
              if (el && el.videoHeight > 0) return el.videoHeight + 'p';
            } catch(e) {}
            return '';
          }
          function scanDom() {
            try {
              var vids = document.querySelectorAll('video, audio, source');
              for (var i = 0; i < vids.length; i++) {
                var el = vids[i];
                var r = resOf(el);
                var t = el.getAttribute('type') || '';
                if (el.currentSrc) report(el.currentSrc, t, r);
                if (el.src) report(el.src, t, r);
                var ds = el.getAttribute('data-src') || el.getAttribute('data-video-src') || '';
                if (ds) report(ds, t, r);
              }
              var og = document.querySelector('meta[property="og:video"], meta[property="og:video:url"], meta[property="og:video:secure_url"]');
              if (og && og.content) report(og.content, 'video/mp4', '');
            } catch(e) {}
          }
          window.__galaScanMedia = scanDom;
          try {
            var origFetch = window.fetch;
            if (typeof origFetch === 'function') {
              window.fetch = function(input) {
                try {
                  var u = (typeof input === 'string') ? input : (input && input.url);
                  if (u) report(u, '', '');
                } catch(e) {}
                return origFetch.apply(this, arguments);
              };
            }
          } catch(e) {}
          try {
            var origOpen = XMLHttpRequest.prototype.open;
            XMLHttpRequest.prototype.open = function(method, url) {
              try { if (typeof url === 'string') report(url, '', ''); } catch(e) {}
              return origOpen.apply(this, arguments);
            };
          } catch(e) {}
          try {
            var obs = new MutationObserver(function() { scanDom(); });
            if (document.documentElement) {
              obs.observe(document.documentElement, { childList: true, subtree: true, attributes: true, attributeFilter: ['src'] });
            }
          } catch(e) {}
          document.addEventListener('play', function(ev) {
            try {
              var el = ev.target;
              if (el && (el.currentSrc || el.src)) report(el.currentSrc || el.src, el.getAttribute('type') || '', resOf(el));
            } catch(e) {}
          }, true);
          scanDom();
          setTimeout(scanDom, 900);
          setTimeout(scanDom, 2400);
        })();
    """.trimIndent()
}
