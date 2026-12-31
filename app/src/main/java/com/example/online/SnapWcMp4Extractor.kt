package com.example.online

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.DownloadListener
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.diagnostics.AppDiagnostics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * Sandboxed invisible WebView extractor that resolves a YouTube Music track URL into a direct,
 * playable HTTPS MP4 link via SnapWC (https://snapwc.com/youtube-v2) so playback avoids
 * direct YouTube sign-in walls. Falls back silently to null on timeout or extraction failure.
 */
object SnapWcMp4Extractor {

    private const val SNAPWC_URL = "https://snapwc.com/youtube-v2"
    private const val EXTRACT_TIMEOUT_MS = 12_000L
    private const val POLL_INTERVAL_MS = 750L
    private const val MAX_POLL_ATTEMPTS = 14

    private val YT_ID_REGEX = Regex(
        """(?:youtu\.be/|youtube-nocookie\.com/embed/|youtube\.com/(?:watch\?(?:[^#]*&)?v=|embed/|shorts/|live/|v/)|music\.youtube\.com/watch\?(?:[^#]*&)?v=)([A-Za-z0-9_-]{11})""",
        RegexOption.IGNORE_CASE
    )
    private val IPV4_REGEX = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")

    private val BLOCKED_HOST_TOKENS = listOf(
        "doubleclick", "googlesyndication", "googleadservices", "adservice",
        "popads", "popcash", "propellerads", "exoclick", "adsterra",
        "clickadu", "juicyads", "trafficjunky", "googletagmanager",
        "google-analytics", "facebook.net", "connect.facebook"
    )

    fun extractYouTubeVideoId(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val match = YT_ID_REGEX.find(trimmed) ?: return null
        return match.groupValues.getOrNull(1)?.takeIf { it.length == 11 }
    }

    /**
     * Validates that a discovered media URL is a safe, public HTTPS MP4 stream URL.
     * Rejects non-HTTPS schemes, private/loopback/link-local hosts, ads, WebM, and audio-only links.
     */
    fun isSafeHttpsMp4Url(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.length < 16 || trimmed.length > 4096) return false
        val lower = trimmed.lowercase(Locale.ROOT)
        if (!lower.startsWith("https://")) return false
        if (lower.startsWith("javascript:") || lower.startsWith("data:") ||
            lower.startsWith("blob:") || lower.startsWith("file:") || lower.startsWith("content:")
        ) return false

        val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return false
        if (!parsed.scheme.equals("https", ignoreCase = true)) return false
        val host = parsed.host?.lowercase(Locale.ROOT)?.trim().orEmpty()
        if (host.isBlank() || host == "localhost" || host.endsWith(".local") || host.endsWith(".localhost")) {
            return false
        }
        if (isPrivateOrLoopbackHost(host)) return false
        if (BLOCKED_HOST_TOKENS.any { host.contains(it) }) return false

        // Reject SnapWC web pages themselves unless explicitly a file download endpoint with mp4 indicator
        val isSnapWcPage = (host == "snapwc.com" || host.endsWith(".snapwc.com")) &&
            !lower.contains(".mp4") && !lower.contains("download") && !lower.contains("videoplayback")
        if (isSnapWcPage) return false

        // Reject audio-only or WebM/HLS/DASH manifests; keep MP4 only
        if (lower.contains(".webm") || lower.contains("mime=audio") || lower.contains("mime%3daudio") ||
            lower.contains(".m3u8") || lower.contains(".mpd") || lower.contains(".mp3") ||
            lower.contains(".m4a") || lower.contains(".ogg") || lower.contains(".opus") ||
            lower.contains("format=mp3") || lower.contains("type=audio")
        ) return false

        // Accept clear MP4 indicators
        val path = parsed.path?.lowercase(Locale.ROOT).orEmpty()
        val query = parsed.rawQuery?.lowercase(Locale.ROOT).orEmpty()
        val combined = "$path?$query"
        return path.endsWith(".mp4") ||
            combined.contains(".mp4?") ||
            combined.contains(".mp4&") ||
            combined.contains("mime=video/mp4") ||
            combined.contains("mime%3dvideo%2fmp4") ||
            combined.contains("type=mp4") ||
            combined.contains("format=mp4") ||
            combined.contains("itag=18") ||
            combined.contains("itag=22") ||
            (combined.contains("videoplayback") && (combined.contains("mp4") || combined.contains("itag=18") || combined.contains("itag=22")))
    }

    private fun isPrivateOrLoopbackHost(host: String): Boolean {
        val clean = host.trim('[', ']')
        if (clean == "::1" || (clean.contains(':') && (clean.startsWith("fe80:") || clean.startsWith("fc") || clean.startsWith("fd")))) {
            return true
        }
        val m = IPV4_REGEX.matchEntire(clean) ?: return false
        val octets = m.groupValues.drop(1).mapNotNull { it.toIntOrNull() }
        if (octets.size != 4 || octets.any { it !in 0..255 }) return true
        val (a, b) = octets[0] to octets[1]
        return a == 0 ||
            a == 10 ||
            a == 127 ||
            (a == 169 && b == 254) ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168) ||
            a >= 224
    }

    private fun isAllowedNavigationHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val h = host.lowercase(Locale.ROOT)
        return h == "snapwc.com" || h.endsWith(".snapwc.com")
    }

    private fun scoreMp4Candidate(url: String, label: String): Int {
        val u = url.lowercase(Locale.ROOT)
        val l = label.lowercase(Locale.ROOT)
        var score = 10
        when {
            l.contains("720") || u.contains("itag=22") || u.contains("720p") -> score += 60
            l.contains("480") || u.contains("480p") -> score += 50
            l.contains("360") || u.contains("itag=18") || u.contains("360p") -> score += 45
            l.contains("1080") || u.contains("1080p") -> score += 20 // sometimes video-only
            l.contains("240") || l.contains("144") -> score += 15
        }
        if (l.contains("mp4") || u.contains(".mp4")) score += 30
        if (l.contains("no audio") || l.contains("muted") || l.contains("video only") || u.contains("videoonly")) {
            score -= 80
        }
        if (u.contains("googlevideo.com/videoplayback")) score += 10
        return score
    }

    /**
     * Attempts to resolve a YouTube / YouTube Music URL into a direct playable HTTPS MP4 link
     * via https://snapwc.com/youtube-v2. Returns null if extraction fails or times out.
     */
    suspend fun extractMp4Url(context: Context, youtubeUrl: String): String? {
        val videoId = extractYouTubeVideoId(youtubeUrl) ?: run {
            AppDiagnostics.warn("SnapWC", "Rejected non-YouTube URL for MP4 extraction", code = "SNAPWC_BAD_URL")
            return null
        }
        val canonicalUrl = "https://www.youtube.com/watch?v=$videoId"
        val appContext = context.applicationContext

        return withTimeoutOrNull(EXTRACT_TIMEOUT_MS) {
            withContext(Dispatchers.Main.immediate) {
                runWebViewExtraction(appContext, canonicalUrl)
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun runWebViewExtraction(
        appContext: Context,
        canonicalUrl: String
    ): String? = suspendCancellableCoroutine { continuation ->
        val finished = AtomicBoolean(false)
        val inputSubmitted = AtomicBoolean(false)
        val handler = Handler(Looper.getMainLooper())
        var webView: WebView? = null
        var pollRunnable: Runnable? = null

        fun cleanupAndResume(result: String?) {
            if (!finished.compareAndSet(false, true)) return
            pollRunnable?.let { handler.removeCallbacks(it) }
            pollRunnable = null
            val view = webView
            webView = null
            if (view != null) {
                runCatching {
                    view.stopLoading()
                    view.loadUrl("about:blank")
                    view.clearHistory()
                    view.removeAllViews()
                    view.destroy()
                }
            }
            if (result != null) {
                AppDiagnostics.info("SnapWC", "Extracted playable HTTPS MP4 stream", code = "SNAPWC_OK")
            } else {
                AppDiagnostics.warn("SnapWC", "No playable MP4 stream found; falling back to YT Music", code = "SNAPWC_FALLBACK")
            }
            if (continuation.isActive) {
                continuation.resume(result)
            }
        }

        continuation.invokeOnCancellation {
            handler.post { cleanupAndResume(null) }
        }

        try {
            val view = WebView(appContext)
            webView = view

            view.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = false
                allowFileAccess = false
                allowContentAccess = false
                setSupportMultipleWindows(false)
                javaScriptCanOpenWindowsAutomatically = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                mediaPlaybackRequiresUserGesture = true
                blockNetworkImage = true
                loadsImagesAutomatically = false
                cacheMode = WebSettings.LOAD_DEFAULT
                userAgentString = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/159.0.0.0 Mobile Safari/537.36"
            }

            view.setDownloadListener(DownloadListener { url, _, _, mimetype, _ ->
                val mimeLower = mimetype.orEmpty().lowercase(Locale.ROOT)
                val looksMp4 = mimeLower.contains("mp4") || isSafeHttpsMp4Url(url.orEmpty())
                if (looksMp4 && isSafeHttpsMp4Url(url.orEmpty())) {
                    cleanupAndResume(url.trim())
                }
            })

            val quotedUrl = JSONObject.quote(canonicalUrl)
            val fillAndSubmitJs = """
                (function() {
                    var target = $quotedUrl;
                    var inputs = Array.prototype.slice.call(document.querySelectorAll('input[type="url"], input[type="text"], input:not([type]), textarea'));
                    var field = inputs.find(function(el) {
                        var ph = ((el.placeholder || '') + ' ' + (el.name || '') + ' ' + (el.id || '') + ' ' + (el.className || '')).toLowerCase();
                        return ph.indexOf('url') >= 0 || ph.indexOf('link') >= 0 || ph.indexOf('youtube') >= 0 || ph.indexOf('paste') >= 0 || ph.indexOf('video') >= 0 || el.type === 'url';
                    }) || inputs[0];
                    if (!field) return 'NO_INPUT';
                    var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value');
                    if (setter && setter.set) {
                        setter.set.call(field, target);
                    } else {
                        field.value = target;
                    }
                    field.dispatchEvent(new Event('input', { bubbles: true }));
                    field.dispatchEvent(new Event('change', { bubbles: true }));
                    field.dispatchEvent(new Event('paste', { bubbles: true }));
                    var buttons = Array.prototype.slice.call(document.querySelectorAll('button, input[type="submit"], a[role="button"]'));
                    var submitBtn = buttons.find(function(b) {
                        var txt = ((b.innerText || b.value || b.getAttribute('aria-label') || '') + '').toLowerCase();
                        return txt.indexOf('download') >= 0 || txt.indexOf('convert') >= 0 || txt.indexOf('start') >= 0 || txt.indexOf('fetch') >= 0 || txt.indexOf('get') >= 0 || txt.indexOf('search') >= 0 || b.type === 'submit';
                    }) || (field.form ? field.form.querySelector('button[type="submit"], button') : null);
                    if (submitBtn && !submitBtn.disabled) {
                        submitBtn.click();
                        return 'SUBMITTED';
                    }
                    if (field.form && field.form.requestSubmit) {
                        field.form.requestSubmit();
                        return 'FORM_SUBMITTED';
                    }
                    return 'FILLED_NO_BTN';
                })();
            """.trimIndent()

            val scanLinksJs = """
                (function() {
                    var found = [];
                    var pushUrl = function(url, label) {
                        if (!url || typeof url !== 'string') return;
                        if (url.indexOf('https://') !== 0) return;
                        found.push({ url: url, label: (label || '').slice(0, 80) });
                    };
                    var els = document.querySelectorAll('a[href], video[src], source[src], [data-url], [data-href], [data-download]');
                    for (var i = 0; i < els.length; i++) {
                        var el = els[i];
                        var label = (el.innerText || el.textContent || el.getAttribute('title') || el.getAttribute('download') || '').trim();
                        if (el.href) pushUrl(el.href, label);
                        if (el.src) pushUrl(el.src, label);
                        var du = el.getAttribute('data-url');
                        var dh = el.getAttribute('data-href');
                        var dd = el.getAttribute('data-download');
                        if (du) pushUrl(du, label);
                        if (dh) pushUrl(dh, label);
                        if (dd) pushUrl(dd, label);
                    }
                    return JSON.stringify(found);
                })();
            """.trimIndent()

            var attempts = 0
            fun schedulePoll() {
                if (finished.get()) return
                val runnable = Runnable {
                    if (finished.get()) return@Runnable
                    attempts++
                    if (attempts > MAX_POLL_ATTEMPTS) {
                        cleanupAndResume(null)
                        return@Runnable
                    }
                    val activeView = webView ?: run {
                        cleanupAndResume(null)
                        return@Runnable
                    }
                    if (!inputSubmitted.get()) {
                        activeView.evaluateJavascript(fillAndSubmitJs) { rawStatus ->
                            val status = rawStatus?.trim('"').orEmpty()
                            if (status == "SUBMITTED" || status == "FORM_SUBMITTED") {
                                inputSubmitted.set(true)
                            }
                            if (!finished.get()) schedulePoll()
                        }
                    } else {
                        activeView.evaluateJavascript(scanLinksJs) { rawJson ->
                            val bestUrl = pickBestMp4FromJson(rawJson)
                            if (bestUrl != null) {
                                cleanupAndResume(bestUrl)
                            } else if (!finished.get()) {
                                schedulePoll()
                            }
                        }
                    }
                }
                pollRunnable = runnable
                handler.postDelayed(runnable, POLL_INTERVAL_MS)
            }

            view.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val uri = request?.url ?: return true
                    val urlStr = uri.toString()
                    if (isSafeHttpsMp4Url(urlStr)) {
                        handler.post { cleanupAndResume(urlStr) }
                        return true
                    }
                    val isHttps = uri.scheme.equals("https", ignoreCase = true)
                    return !(isHttps && isAllowedNavigationHost(uri.host))
                }

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val urlStr = request?.url?.toString().orEmpty()
                    if (urlStr.isNotBlank() && isSafeHttpsMp4Url(urlStr)) {
                        handler.post { cleanupAndResume(urlStr) }
                        return WebResourceResponse("text/plain", "utf-8", null)
                    }
                    val host = request?.url?.host?.lowercase(Locale.ROOT).orEmpty()
                    if (BLOCKED_HOST_TOKENS.any { host.contains(it) }) {
                        return WebResourceResponse("text/plain", "utf-8", null)
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    if (!finished.get() && pollRunnable == null) {
                        schedulePoll()
                    }
                }
            }

            view.loadUrl(SNAPWC_URL)
        } catch (t: Throwable) {
            AppDiagnostics.warn("SnapWC", "WebView initialization failed: ${t.message}", code = "SNAPWC_WEBVIEW_ERR")
            cleanupAndResume(null)
        }
    }

    private fun pickBestMp4FromJson(rawEvaluateResult: String?): String? {
        if (rawEvaluateResult.isNullOrBlank() || rawEvaluateResult == "null") return null
        // evaluateJavascript wraps string return values in JSON string quotes
        val decoded = runCatching {
            val wrapped = JSONArray("[$rawEvaluateResult]")
            wrapped.optString(0)
        }.getOrNull() ?: return null
        if (!decoded.startsWith("[")) return null
        val arr = runCatching { JSONArray(decoded) }.getOrNull() ?: return null
        var bestUrl: String? = null
        var bestScore = Int.MIN_VALUE
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val url = obj.optString("url").trim()
            val label = obj.optString("label").trim()
            if (!isSafeHttpsMp4Url(url)) continue
            val score = scoreMp4Candidate(url, label)
            if (score > bestScore) {
                bestScore = score
                bestUrl = url
            }
        }
        return bestUrl
    }
}
