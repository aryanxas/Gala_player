package com.example.browser

import android.net.Uri
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import java.util.Locale

enum class SniffSource(val label: String) {
    NETWORK("Network"),
    DOM("Page"),
    EXTRACTED("Extracted")
}

data class SniffedVideo(
    val id: String,
    val url: String,
    val title: String,
    val extension: String,
    val mimeHint: String = "",
    val source: SniffSource = SniffSource.NETWORK,
    val referer: String? = null,
    val origin: String? = null,
    val userAgent: String? = null,
    val cookie: String? = null,
    val formatId: String? = null,
    val resolution: String? = null,
    val fileSizeBytes: Long = -1L,
    val isAudioOnly: Boolean = false,
    val streamKindLabel: String? = null,
    val streamUrl: String? = null
) {
    val badgeLabel: String
        get() = when (extension.lowercase(Locale.US)) {
            "m3u8" -> "HLS"
            "mpd" -> "DASH"
            "mp4" -> "MP4"
            "webm" -> "WEBM"
            "m4a" -> "M4A"
            "mp3" -> "MP3"
            "opus" -> "OPUS"
            else -> extension.uppercase(Locale.US).ifBlank { "MEDIA" }
        }
}

object VideoSnifferBridge {
    const val JS_BRIDGE_NAME = "GalaVideoSniffer"

    private val SUPPORTED_EXTENSIONS = setOf("m3u8", "mp4")
    private val IGNORED_CHUNK_EXTENSIONS = setOf("ts", "m4s")

    /**
     * MutationObserver + SPA navigation JS injected in onPageFinished to catch:
     * 1) Non-blob: <video> and <source> URLs added dynamically.
     * 2) YouTube watch / Shorts / youtu.be URLs across SPA navigations (pushState, replaceState,
     *    popstate, hashchange, yt-navigate-finish, yt-page-data-updated) on m.youtube.com.
     */
    val MUTATION_OBSERVER_JS: String = """
(function() {
  if (window.__galaVideoObserverInstalled) {
    if (window.__galaScanMediaElements) window.__galaScanMediaElements();
    if (window.__galaReportYouTubeUrl) window.__galaReportYouTubeUrl();
    return;
  }
  window.__galaVideoObserverInstalled = true;
  var seen = Object.create(null);
  var lastYtKey = '';
  var ytTimer = null;

  function report(src) {
    if (!src || typeof src !== 'string') return;
    var trimmed = src.trim();
    if (!trimmed || trimmed.indexOf('blob:') === 0 || trimmed.indexOf('data:') === 0) return;
    if (trimmed.indexOf('http://') !== 0 && trimmed.indexOf('https://') !== 0) return;
    if (trimmed.length > 4096 || seen[trimmed]) return;
    seen[trimmed] = true;
    try {
      if (window.GalaVideoSniffer && window.GalaVideoSniffer.onMediaFound) {
        window.GalaVideoSniffer.onMediaFound(trimmed);
      }
    } catch (_) {}
  }

  function isYouTubeVideoUrl(u) {
    if (!u || typeof u !== 'string') return false;
    try {
      var parsed = new URL(u);
      var h = (parsed.hostname || '').toLowerCase().replace(/^www\./, '');
      var p = (parsed.pathname || '').toLowerCase();
      if (h === 'youtu.be' && p.length > 1) return true;
      if (h === 'youtube.com' || h === 'm.youtube.com' || h === 'music.youtube.com') {
        if (p.indexOf('/watch') === 0 && parsed.searchParams.get('v')) return true;
        if (p.indexOf('/shorts/') === 0 || p.indexOf('/live/') === 0 || p.indexOf('/embed/') === 0) return true;
      }
    } catch (_) {}
    return false;
  }

  function extractBestTitle() {
    try {
      var og = document.querySelector('meta[property="og:title"]');
      if (og && og.content && og.content.trim()) return og.content.trim();
      var mobileTitle = document.querySelector('h2.slim-video-information-title, .slim-video-metadata-title');
      if (mobileTitle && mobileTitle.textContent && mobileTitle.textContent.trim()) return mobileTitle.textContent.trim();
      var desktopTitle = document.querySelector('ytd-watch-metadata h1, h1.ytd-watch-metadata');
      if (desktopTitle && desktopTitle.textContent && desktopTitle.textContent.trim()) return desktopTitle.textContent.trim();
      var shortTitle = document.querySelector('ytm-reel-player-header-renderer .reel-player-header-title, .ReelPlayerHeaderRendererTitle');
      if (shortTitle && shortTitle.textContent && shortTitle.textContent.trim()) return shortTitle.textContent.trim();
    } catch (_) {}
    return (document.title || '').trim();
  }

  function reportYouTubeNow() {
    var href = window.location.href || '';
    if (!isYouTubeVideoUrl(href)) return;
    var title = extractBestTitle();
    var key = href + '|' + title;
    if (key === lastYtKey) return;
    lastYtKey = key;
    try {
      if (window.GalaVideoSniffer && window.GalaVideoSniffer.onYouTubePageDetected) {
        window.GalaVideoSniffer.onYouTubePageDetected(href, title);
      }
    } catch (_) {}
  }

  window.__galaReportYouTubeUrl = function() {
    if (ytTimer) clearTimeout(ytTimer);
    reportYouTubeNow();
    ytTimer = setTimeout(reportYouTubeNow, 650);
  };

  if (!window.__galaHistoryPatched && window.history) {
    window.__galaHistoryPatched = true;
    var origPush = history.pushState;
    if (typeof origPush === 'function') {
      history.pushState = function() {
        var r = origPush.apply(this, arguments);
        window.__galaReportYouTubeUrl();
        return r;
      };
    }
    var origReplace = history.replaceState;
    if (typeof origReplace === 'function') {
      history.replaceState = function() {
        var r = origReplace.apply(this, arguments);
        window.__galaReportYouTubeUrl();
        return r;
      };
    }
  }

  window.addEventListener('popstate', window.__galaReportYouTubeUrl, true);
  window.addEventListener('hashchange', window.__galaReportYouTubeUrl, true);
  document.addEventListener('yt-navigate-finish', window.__galaReportYouTubeUrl, true);
  document.addEventListener('yt-page-data-updated', window.__galaReportYouTubeUrl, true);
  window.__galaReportYouTubeUrl();

  function inspectElement(el) {
    if (!el || !el.tagName) return;
    var tag = el.tagName.toLowerCase();
    if (tag === 'video' || tag === 'source') {
      report(el.currentSrc);
      report(el.getAttribute && el.getAttribute('src'));
    }
    if (el.querySelectorAll) {
      var nodes = el.querySelectorAll('video, source');
      for (var i = 0; i < nodes.length; i++) {
        var n = nodes[i];
        report(n.currentSrc);
        report(n.getAttribute && n.getAttribute('src'));
      }
    }
  }
  window.__galaScanMediaElements = function() {
    inspectElement(document);
  };
  window.__galaScanMediaElements();
  var observer = new MutationObserver(function(mutations) {
    for (var i = 0; i < mutations.length; i++) {
      var m = mutations[i];
      if (m.type === 'attributes' && m.target) {
        inspectElement(m.target);
      } else if (m.addedNodes) {
        for (var j = 0; j < m.addedNodes.length; j++) {
          inspectElement(m.addedNodes[j]);
        }
      }
    }
    if (isYouTubeVideoUrl(window.location.href)) {
      window.__galaReportYouTubeUrl();
    }
  });
  if (document.documentElement) {
    observer.observe(document.documentElement, {
      childList: true,
      subtree: true,
      attributes: true,
      attributeFilter: ['src']
    });
  }
})();
""".trimIndent()

    /**
     * Thread-safe network request inspector meant to be called from WebViewClient.shouldInterceptRequest.
     * Ignores HLS/DASH chunk segments (.ts, .m4s, segment, chunk) and only captures .m3u8 manifests
     * and direct .mp4 files. Always returns null from shouldInterceptRequest (never blocks playback).
     */
    fun inspectRequest(
        request: WebResourceRequest,
        pageUrl: String?,
        pageTitle: String?,
        defaultUserAgent: String?
    ): SniffedVideo? {
        val url = request.url?.toString() ?: return null
        val reqHeaders = request.requestHeaders ?: emptyMap()
        val referer = headerIgnoreCase(reqHeaders, "Referer") ?: pageUrl?.takeIf { BrowserSecurityHelper.isSafeHttpUrl(it) }
        val userAgent = headerIgnoreCase(reqHeaders, "User-Agent") ?: defaultUserAgent

        // Capture YouTube watch/Shorts/youtu.be page requests or InnerTube player requests immediately
        val ytUrlCandidate = when {
            extractYouTubeVideoId(url) != null -> url
            url.contains("/youtubei/v1/player", ignoreCase = true) && extractYouTubeVideoId(referer) != null -> referer
            else -> null
        }
        if (ytUrlCandidate != null) {
            return buildDetectedYouTubeVideo(
                rawUrl = ytUrlCandidate,
                pageTitle = pageTitle,
                userAgent = userAgent
            )
        }

        val ext = extractSupportedExtension(url) ?: return null
        val origin = headerIgnoreCase(reqHeaders, "Origin") ?: deriveOrigin(pageUrl)
        val cookie = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
            ?.takeIf { it.isNotBlank() }

        return buildSniffedVideo(
            url = url,
            extension = ext,
            source = SniffSource.NETWORK,
            pageTitle = pageTitle,
            referer = referer,
            origin = origin,
            userAgent = userAgent,
            cookie = cookie
        )
    }

    /**
     * Builds a SniffedVideo from a DOM URL reported by the MutationObserver JS snippet.
     * Strictly ignores .ts, .m4s, segment, and chunk URLs and only accepts .m3u8 or .mp4.
     */
    fun inspectDomUrl(
        rawUrl: String?,
        pageUrl: String?,
        pageTitle: String?,
        userAgent: String?
    ): SniffedVideo? {
        val url = rawUrl?.trim() ?: return null
        if (url.length > 4096) return null
        if (!BrowserSecurityHelper.isSafeHttpUrl(url)) return null
        if (isIgnoredUrl(url)) return null

        val ext = extractSupportedExtension(url) ?: inferDomExtension(url) ?: return null
        val cookie = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
            ?.takeIf { it.isNotBlank() }

        return buildSniffedVideo(
            url = url,
            extension = ext,
            source = SniffSource.DOM,
            pageTitle = pageTitle,
            referer = pageUrl?.takeIf { BrowserSecurityHelper.isSafeHttpUrl(it) },
            origin = deriveOrigin(pageUrl),
            userAgent = userAgent,
            cookie = cookie
        )
    }

    fun buildPageHeaders(pageUrl: String?, userAgent: String?): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        pageUrl?.takeIf { BrowserSecurityHelper.isSafeHttpUrl(it) }?.let { safe ->
            map["Referer"] = safe
            deriveOrigin(safe)?.let { map["Origin"] = it }
            runCatching { CookieManager.getInstance().getCookie(safe) }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?.let { map["Cookie"] = it }
        }
        userAgent?.takeIf { it.isNotBlank() }?.let { map["User-Agent"] = it }
        return map
    }

    private val ytIdRegex = Regex("^[a-zA-Z0-9_-]{6,20}$")

    fun extractYouTubeVideoId(rawUrl: String?): String? {
        if (!BrowserSecurityHelper.isSafeHttpUrl(rawUrl)) return null
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.US)?.removePrefix("www.") ?: return null
        val path = uri.path.orEmpty()
        val segments = uri.pathSegments.orEmpty()

        val candidate = when {
            host == "youtu.be" && segments.isNotEmpty() -> segments.first()
            host == "youtube.com" || host == "m.youtube.com" || host == "music.youtube.com" -> when {
                path.startsWith("/watch", ignoreCase = true) -> uri.getQueryParameter("v")
                segments.size >= 2 && (
                    segments[0].equals("shorts", ignoreCase = true) ||
                        segments[0].equals("live", ignoreCase = true) ||
                        segments[0].equals("embed", ignoreCase = true)
                    ) -> segments[1]
                else -> null
            }
            else -> null
        }?.trim()

        return candidate?.takeIf { ytIdRegex.matches(it) }
    }

    fun buildDetectedYouTubeVideo(
        rawUrl: String?,
        pageTitle: String?,
        userAgent: String?
    ): SniffedVideo? {
        val videoId = extractYouTubeVideoId(rawUrl) ?: return null
        val isShort = rawUrl.orEmpty().contains("/shorts/", ignoreCase = true)
        val canonicalUrl = if (isShort) {
            "https://www.youtube.com/shorts/$videoId"
        } else {
            "https://www.youtube.com/watch?v=$videoId"
        }
        val cleanedTitle = pageTitle.orEmpty()
            .replace(Regex("""\s*-\s*(YouTube|m\.youtube\.com)\s*$""", RegexOption.IGNORE_CASE), "")
            .trim()
            .takeIf {
                it.isNotBlank() &&
                    !it.equals("YouTube", ignoreCase = true) &&
                    !it.equals("m.youtube.com", ignoreCase = true)
            }
            ?: if (isShort) "YouTube Short ($videoId)" else "YouTube Video ($videoId)"

        val cookie = runCatching { CookieManager.getInstance().getCookie(canonicalUrl) }.getOrNull()
            ?.takeIf { it.isNotBlank() }

        return SniffedVideo(
            id = "YT_PAGE_$videoId",
            url = canonicalUrl,
            title = cleanedTitle.take(80),
            extension = "mp4",
            mimeHint = "video/mp4",
            source = SniffSource.EXTRACTED,
            referer = canonicalUrl,
            origin = "https://www.youtube.com",
            userAgent = userAgent,
            cookie = cookie,
            streamKindLabel = if (isShort) "YouTube Shorts" else "YouTube Video"
        )
    }

    fun isExtractablePageUrl(rawUrl: String?): Boolean {
        if (!BrowserSecurityHelper.isSafeHttpUrl(rawUrl)) return false
        if (extractYouTubeVideoId(rawUrl) != null) return true
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return false
        val host = uri.host?.lowercase(Locale.US)?.removePrefix("www.") ?: return false
        val path = uri.path?.lowercase(Locale.US).orEmpty()
        val isInstagram = (host == "instagram.com" || host == "m.instagram.com") &&
            (path.startsWith("/reel/") || path.startsWith("/reels/") || path.startsWith("/p/") || path.startsWith("/tv/"))

        return isInstagram
    }

    private fun extractSupportedExtension(url: String): String? {
        if (!BrowserSecurityHelper.isSafeHttpUrl(url)) return null
        if (isIgnoredUrl(url)) return null

        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return null
        val path = uri.path?.lowercase(Locale.US).orEmpty()
        val ext = path.substringAfterLast('.', "").substringBefore(';').trim()
        if (ext in IGNORED_CHUNK_EXTENSIONS) return null
        return ext.takeIf { it in SUPPORTED_EXTENSIONS }
    }

    private fun inferDomExtension(url: String): String? {
        val lower = url.lowercase(Locale.US)
        return when {
            lower.contains(".m3u8") -> "m3u8"
            lower.contains(".mp4") -> "mp4"
            else -> null
        }
    }

    fun isIgnoredUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        if (lower.contains("googlevideo.com/videoplayback")) return true
        if (lower.contains("segment") || lower.contains("chunk")) return true

        val parsed = runCatching { Uri.parse(url) }.getOrNull()
        val path = parsed?.path?.lowercase(Locale.US).orEmpty()
        if (path.endsWith(".ts") || path.endsWith(".m4s")) return true
        val ext = path.substringAfterLast('.', "").substringBefore(';').trim()
        if (ext in IGNORED_CHUNK_EXTENSIONS) return true

        val pathAndQuery = lower.substringBefore('#')
        if (pathAndQuery.contains(".ts?") || pathAndQuery.contains(".m4s?") ||
            pathAndQuery.contains(".ts&") || pathAndQuery.contains(".m4s&") ||
            pathAndQuery.endsWith(".ts") || pathAndQuery.endsWith(".m4s")
        ) {
            return true
        }
        return false
    }

    private fun buildSniffedVideo(
        url: String,
        extension: String,
        source: SniffSource,
        pageTitle: String?,
        referer: String?,
        origin: String?,
        userAgent: String?,
        cookie: String?
    ): SniffedVideo {
        val uri = runCatching { Uri.parse(url) }.getOrNull()
        val lastSeg = uri?.lastPathSegment?.substringBefore('?')?.trim().orEmpty()
        val cleanTitle = when {
            lastSeg.isNotBlank() && lastSeg.contains('.') && lastSeg.length <= 64 -> lastSeg
            !pageTitle.isNullOrBlank() -> "${pageTitle.take(40).trim()}.$extension"
            else -> "${BrowserSecurityHelper.extractDomain(url).ifBlank { "media" }}.$extension"
        }
        val mimeHint = when (extension) {
            "m3u8" -> "application/x-mpegURL"
            "mpd" -> "application/dash+xml"
            "webm" -> "video/webm"
            "m4a" -> "audio/mp4"
            else -> "video/mp4"
        }
        val id = "${source.name}_${url.hashCode()}"
        return SniffedVideo(
            id = id,
            url = url,
            title = cleanTitle,
            extension = extension,
            mimeHint = mimeHint,
            source = source,
            referer = referer,
            origin = origin,
            userAgent = userAgent,
            cookie = cookie,
            isAudioOnly = extension == "m4a"
        )
    }

    private fun headerIgnoreCase(headers: Map<String, String>, key: String): String? {
        return headers.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
            ?.takeIf { it.isNotBlank() }
    }

    private fun deriveOrigin(pageUrl: String?): String? {
        if (!BrowserSecurityHelper.isSafeHttpUrl(pageUrl)) return null
        val uri = runCatching { Uri.parse(pageUrl) }.getOrNull() ?: return null
        val scheme = uri.scheme ?: return null
        val host = uri.host ?: return null
        val port = if (uri.port > 0 && uri.port != 80 && uri.port != 443) ":${uri.port}" else ""
        return "$scheme://$host$port"
    }
}

/**
 * Minimal hardened @JavascriptInterface bridge exposing media URL reporting and
 * video long-press detection. All validation runs on the Kotlin side; no cookies,
 * files, or app controls are exposed to JS.
 */
class VideoSnifferJsBridge(
    private val onCandidateUrl: (String) -> Unit,
    private val onLongPressPayload: (String) -> Unit = {},
    private val onPageScrolledCallback: () -> Unit = {},
    private val onYouTubePageCallback: (url: String, title: String) -> Unit = { _, _ -> }
) {
    @JavascriptInterface
    fun onMediaFound(rawUrl: String?) {
        if (rawUrl.isNullOrBlank() || rawUrl.length > 4096) return
        val trimmed = rawUrl.trim()
        if (!BrowserSecurityHelper.isSafeHttpUrl(trimmed)) return
        onCandidateUrl(trimmed)
    }

    @JavascriptInterface
    fun onYouTubePageDetected(rawUrl: String?, rawTitle: String?) {
        if (rawUrl.isNullOrBlank() || rawUrl.length > 4096) return
        val trimmed = rawUrl.trim()
        if (VideoSnifferBridge.extractYouTubeVideoId(trimmed) == null) return
        onYouTubePageCallback(trimmed, rawTitle.orEmpty().trim().take(160))
    }

    @JavascriptInterface
    fun onVideoLongPressed(payloadJson: String?) {
        if (payloadJson.isNullOrBlank() || payloadJson.length > 16384) return
        onLongPressPayload(payloadJson)
    }

    @JavascriptInterface
    fun onPageScrolled() {
        onPageScrolledCallback()
    }
}
