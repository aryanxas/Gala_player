package com.example.data.youtube

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume

/**
 * A single, long-lived, off-screen WebView reused for all background YouTube work
 * (token extraction, opportunistic poToken warmup, etc.) across the whole app.
 *
 * This is the single most effective mitigation for the
 * `aw_browser_terminator.cc(154) Renderer process crash detected (code -1)` errors
 * seen on low-memory / cloud Android emulators. The root cause there is creating and
 * destroying many WebViews in rapid succession (BrowserScreen, YouTubeSignInDialog,
 * the old per-call PoToken WebView, HybridYouTubeWebPlayer). Each create/destroy churns
 * the shared Chromium renderer pool and, under memory pressure, the renderer process dies
 * with code -1 and takes down every other WebView in the process.
 *
 * Reusing ONE WebView for off-screen work (and never blocking the UI thread on it)
 * removes that churn. The pool:
 *   - lives on its own [HandlerThread] (never the main looper),
 *   - recreates itself via [WebViewClient.onRenderProcessGone] returning true (so a
 *     renderer death is contained and the app keeps running),
 *   - is cleared (about:blank) between jobs instead of destroyed.
 */
internal object GalaWebViewPool {

    @Volatile
    private var thread: HandlerThread? = null

    @Volatile
    private var handler: Handler? = null

    @Volatile
    private var webView: WebView? = null

    @Volatile
    private var destroyed = false

    @Synchronized
    fun init(context: Context) {
        if (handler != null || destroyed) return
        val appContext = context.applicationContext
        val t = HandlerThread("GalaWebViewPool").apply { start() }
        thread = t
        handler = Handler(t.looper)
        handler?.post { createWebView(appContext) }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(appContext: Context) {
        if (destroyed) return
        val wv = runCatching { WebView(appContext) }.getOrNull() ?: return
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
            val ua = userAgentString
            if (ua.contains("; wv")) userAgentString = ua.replace("; wv", "")
        }
        runCatching {
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(wv, false)
        }
        wv.webViewClient = object : WebViewClient() {
            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?
            ): Boolean {
                // Contain the crash: drop the dead WebView and rebuild on the pool thread.
                webView = null
                handler?.post { createWebView(appContext) }
                return true
            }
        }
        webView = wv
        wv.loadUrl("about:blank")
    }

    /**
     * Loads [url] in the shared WebView, replacing any previous page.
     * Safe to call from any thread; the work is dispatched to the pool thread.
     */
    fun loadUrl(url: String) {
        handler?.post {
            webView?.apply {
                stopLoading()
                loadUrl(url)
            }
        }
    }

    /**
     * Runs [javaScript] in the shared WebView and resumes with the evaluated result,
     * or null on error / timeout. Never blocks the calling thread.
     */
    suspend fun evaluateJs(javaScript: String, timeoutMs: Long = 9_000L): String? {
        val h = handler ?: return null
        return try {
            withTimeout(timeoutMs) {
                suspendCancellableCoroutine { cont: CancellableContinuation<String?> ->
                    h.post {
                        val wv = webView
                        if (wv == null) {
                            cont.resume(null)
                            return@post
                        }
                        wv.evaluateJavascript(javaScript) { result -> cont.resume(result) }
                    }
                    cont.invokeOnCancellation {
                        // evaluateJavascript cannot be cancelled mid-flight; the result is ignored.
                    }
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    /** Clears the current page so a stale document cannot leak cookies/state into the next job. */
    fun clear() {
        handler?.post { webView?.loadUrl("about:blank") }
    }

    @Synchronized
    fun release() {
        destroyed = true
        handler?.post {
            runCatching { webView?.destroy() }
            webView = null
        }
        thread?.quitSafely()
        thread = null
        handler = null
    }
}
