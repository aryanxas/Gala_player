package com.example.data.youtube

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import org.schabi.newpipe.extractor.services.youtube.PoTokenProvider
import org.schabi.newpipe.extractor.services.youtube.PoTokenResult
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * NewPipeExtractor v0.27.1-compatible Web client [PoTokenProvider].
 * Strictly implements only [getWebClientPoToken] returning a [PoTokenResult] containing
 * `visitorData`, `playerRequestPoToken`, and `streamingDataPoToken`.
 *
 * Uses a lightweight, off-screen Android [WebView] on the main thread (never blocking the main
 * looper) to load https://m.youtube.com/ or https://www.youtube.com/embed/{videoId}, read active
 * `VISITOR_DATA`, and capture a matching BotGuard `poToken`. Cached in memory and encrypted
 * SharedPreferences via [YouTubeSessionStore], with automatic invalidation on 403 / LOGIN_REQUIRED.
 */
internal class WebClientPoTokenProvider(
    context: Context
) : PoTokenProvider {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val refreshInFlight = AtomicBoolean(false)

    override fun getWebClientPoToken(videoId: String): PoTokenResult? {
        val cleanId = videoId.trim().takeIf { YouTubeMusicRepository.isValidVideoId(it) }.orEmpty()
        YouTubeSessionStore.getPoTokenCache()?.let { cached ->
            if (cached.visitorData.isNotBlank()) {
                return PoTokenResult(
                    cached.visitorData,
                    cached.poToken,
                    cached.poToken
                )
            }
        }

        // Never block the main thread with a latch.
        if (Looper.myLooper() == Looper.getMainLooper()) {
            triggerBackgroundWarmup(cleanId)
            return null
        }

        val fetched = fetchPoTokenViaWebView(cleanId)
        return fetched?.let {
            PoTokenResult(
                it.visitorData,
                it.poToken,
                it.poToken
            )
        }
    }

    /**
     * Proactively warms the cached visitorData / poToken on a background thread.
     */
    fun triggerBackgroundWarmup(videoId: String = "") {
        if (YouTubeSessionStore.getPoTokenCache() != null) return
        if (!refreshInFlight.compareAndSet(false, true)) return
        mainHandler.post {
            loadAndExtract(videoId) { visitorData, poToken ->
                if (visitorData.isNotBlank() || poToken.isNotBlank()) {
                    YouTubeSessionStore.savePoTokenCache(visitorData, poToken, videoId)
                }
                refreshInFlight.set(false)
            }
        }
    }

    /**
     * Forces cache invalidation after an HTTP 403 or LOGIN_REQUIRED response.
     */
    fun invalidateCache() {
        YouTubeSessionStore.invalidatePoTokenCache()
    }

    private fun fetchPoTokenViaWebView(videoId: String): YouTubeSessionStore.CachedPoToken? {
        val latch = CountDownLatch(1)
        val resultRef = AtomicReference<YouTubeSessionStore.CachedPoToken?>(null)

        mainHandler.post {
            loadAndExtract(videoId) { visitorData, poToken ->
                if (visitorData.isNotBlank() || poToken.isNotBlank()) {
                    YouTubeSessionStore.savePoTokenCache(visitorData, poToken, videoId)
                    resultRef.set(
                        YouTubeSessionStore.CachedPoToken(
                            visitorData = visitorData,
                            poToken = poToken,
                            videoId = videoId,
                            createdAtMs = System.currentTimeMillis()
                        )
                    )
                }
                latch.countDown()
            }
        }

        runCatching { latch.await(FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS) }
        return resultRef.get()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun loadAndExtract(
        videoId: String,
        onComplete: (visitorData: String, poToken: String) -> Unit
    ) {
        val finished = AtomicBoolean(false)
        var webView: WebView? = null
        var settleRunnable: Runnable? = null
        lateinit var timeoutRunnable: Runnable

        fun destroySafely(wv: WebView?) {
            if (wv == null) return
            runCatching {
                wv.stopLoading()
                wv.webViewClient = WebViewClient()
                wv.webChromeClient = null
                wv.removeAllViews()
            }
            // Defer native Chromium teardown to a later message so JS/renderer callbacks complete cleanly.
            mainHandler.post {
                runCatching { wv.destroy() }
            }
        }

        fun finish(visitorData: String, poToken: String) {
            if (!finished.compareAndSet(false, true)) return
            mainHandler.removeCallbacks(timeoutRunnable)
            settleRunnable?.let { mainHandler.removeCallbacks(it) }
            settleRunnable = null
            val wv = webView
            webView = null
            destroySafely(wv)
            onComplete(visitorData, poToken)
        }

        timeoutRunnable = Runnable { finish("", "") }
        mainHandler.postDelayed(timeoutRunnable, WEBVIEW_TIMEOUT_MS)

        runCatching {
            val wv = WebView(appContext)
            webView = wv

            with(wv.settings) {
                javaScriptEnabled = true
                domStorageEnabled = true
                loadsImagesAutomatically = false
                blockNetworkImage = true
                allowFileAccess = false
                allowContentAccess = false
                javaScriptCanOpenWindowsAutomatically = false
                mediaPlaybackRequiresUserGesture = true
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                cacheMode = WebSettings.LOAD_DEFAULT
                val defaultUa = userAgentString
                if (defaultUa.contains("; wv")) {
                    userAgentString = defaultUa.replace("; wv", "")
                }
            }

            runCatching {
                val cm = CookieManager.getInstance()
                cm.setAcceptCookie(true)
                cm.setAcceptThirdPartyCookies(wv, false)
                val stored = YouTubeSessionStore.getCookieHeader()
                if (!stored.isNullOrBlank()) {
                    stored.split(";").forEach { part ->
                        val trimmed = part.trim()
                        if (trimmed.contains("=")) {
                            cm.setCookie("https://m.youtube.com", "$trimmed; Domain=.youtube.com; Path=/; Secure")
                        }
                    }
                }
            }

            wv.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val uri = request?.url ?: return true
                    val scheme = uri.scheme?.lowercase()
                    if (scheme != "https") return true
                    return !YouTubeSessionStore.isYouTubeHost(uri.host)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    if (finished.get() || view == null) return
                    val currentHost = runCatching { Uri.parse(url.orEmpty()).host }.getOrNull()
                    if (!YouTubeSessionStore.isYouTubeHost(currentHost)) return

                    settleRunnable?.let { mainHandler.removeCallbacks(it) }
                    val runnable = Runnable {
                        if (finished.get() || webView == null) return@Runnable
                        runCatching {
                            view.evaluateJavascript(EXTRACT_TOKENS_JS) { rawJson ->
                                val (visitorData, poToken) = parseExtractionResult(rawJson)
                                finish(visitorData, poToken)
                            }
                        }.onFailure {
                            finish("", "")
                        }
                    }
                    settleRunnable = runnable
                    // Delay briefly so YouTube's inline ytcfg and BotGuard integrity script execute.
                    mainHandler.postDelayed(runnable, JS_SETTLE_DELAY_MS)
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?
                ): Boolean {
                    finish("", "")
                    return true
                }
            }

            val targetUrl = if (videoId.isNotBlank()) {
                "https://www.youtube.com/embed/$videoId?hl=en&rel=0"
            } else {
                "https://m.youtube.com/?app=m&persist_app=1"
            }
            wv.loadUrl(targetUrl)
        }.onFailure {
            finish("", "")
        }
    }

    private fun parseExtractionResult(raw: String?): Pair<String, String> {
        if (raw.isNullOrBlank() || raw == "null") return "" to ""
        return runCatching {
            // evaluateJavascript returns a JSON-quoted string literal for object.toString() results.
            val unwrapped = if (raw.startsWith("\"") && raw.endsWith("\"")) {
                JSONObject("{\"v\":$raw}").optString("v")
            } else {
                raw
            }
            val obj = JSONObject(unwrapped)
            val visitor = obj.optString("visitorData").trim()
            val po = obj.optString("poToken").trim()
            visitor to po
        }.getOrDefault("" to "")
    }

    private companion object {
        const val FETCH_TIMEOUT_SECONDS = 9L
        const val WEBVIEW_TIMEOUT_MS = 8_500L
        const val JS_SETTLE_DELAY_MS = 1_200L

        val EXTRACT_TOKENS_JS = """
            (function() {
              try {
                var visitorData = '';
                var poToken = '';
                if (window.ytcfg && typeof window.ytcfg.get === 'function') {
                  visitorData = window.ytcfg.get('VISITOR_DATA') || '';
                  var service = window.ytcfg.get('SERVICE_INTEGRITY_DIMENSIONS') ||
                                window.ytcfg.get('INNERTUBE_CONTEXT');
                  if (!visitorData && service && service.client && service.client.visitorData) {
                    visitorData = service.client.visitorData;
                  }
                  var pot = window.ytcfg.get('PO_TOKEN') || '';
                  if (pot) poToken = String(pot);
                }
                if (!visitorData && window.yt && window.yt.config_) {
                  visitorData = window.yt.config_.VISITOR_DATA || '';
                }
                if (!visitorData && document.cookie) {
                  var m = document.cookie.match(/(?:^|;\s*)VISITOR_INFO1_LIVE=([^;]+)/);
                  if (m && m[1]) visitorData = decodeURIComponent(m[1]);
                }
                if (!poToken && window.ytInitialPlayerResponse &&
                    window.ytInitialPlayerResponse.serviceTrackingParams) {
                  var cfg = window.ytInitialPlayerResponse.webPlayerContextConfig || {};
                  if (cfg.poToken) poToken = String(cfg.poToken);
                }
                if (!poToken && window.__ytPoToken) {
                  poToken = String(window.__ytPoToken);
                }
                return JSON.stringify({ visitorData: visitorData || '', poToken: poToken || '' });
              } catch (e) {
                return JSON.stringify({ visitorData: '', poToken: '' });
              }
            })();
        """.trimIndent()
    }
}
