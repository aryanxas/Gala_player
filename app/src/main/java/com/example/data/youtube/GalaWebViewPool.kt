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
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/**
 * Single long-lived off-screen WebView pool reused by all background YouTube token work.
 * Eliminates per-call WebView create/destroy churn that causes Chromium renderer crashes
 * (`aw_browser_terminator.cc(154)`, code -1) on low-memory/cloud emulators.
 *
 * Important Android constraint: WebView MUST be created and accessed on the Main Looper
 * (calling it from a background HandlerThread triggers `WrongThreadException` on modern
 * WebView builds). Callers invoke these suspend APIs off the main thread while operations
 * are serialized via [poolMutex] and posted asynchronously to [mainHandler].
 */
internal object GalaWebViewPool {

    private const val MAX_RENDERER_DEATHS = 3

    private val mainHandler = Handler(Looper.getMainLooper())
    private val poolMutex = Mutex()
    private val rendererDeaths = AtomicInteger(0)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var webView: WebView? = null

    @Volatile
    private var isDisabledForSession = false

    @Volatile
    private var activeLoadContinuation: CancellableContinuation<Boolean>? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun isAvailable(): Boolean = !isDisabledForSession && appContext != null

    @SuppressLint("SetJavaScriptEnabled")
    private fun ensureWebViewOnMain(): WebView? {
        if (isDisabledForSession) return null
        webView?.let { return it }
        val ctx = appContext ?: return null

        return runCatching {
            WebView(ctx).apply {
                with(settings) {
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
                    val ua = userAgentString
                    if (ua.contains("; wv")) {
                        userAgentString = ua.replace("; wv", "")
                    }
                }

                runCatching {
                    val cm = CookieManager.getInstance()
                    cm.setAcceptCookie(true)
                    cm.setAcceptThirdPartyCookies(this, false)
                }

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val uri = request?.url ?: return true
                        if (!uri.scheme.equals("https", ignoreCase = true)) return true
                        return !YouTubeSessionStore.isYouTubeHost(uri.host)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        val host = runCatching { Uri.parse(url.orEmpty()).host }.getOrNull()
                        if (YouTubeSessionStore.isYouTubeHost(host)) {
                            activeLoadContinuation?.takeIf { it.isActive }?.resume(true)
                            activeLoadContinuation = null
                        }
                    }

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: RenderProcessGoneDetail?
                    ): Boolean {
                        activeLoadContinuation?.takeIf { it.isActive }?.resume(false)
                        activeLoadContinuation = null
                        destroyWebViewOnMain(view)
                        if (rendererDeaths.incrementAndGet() >= MAX_RENDERER_DEATHS) {
                            isDisabledForSession = true
                        }
                        return true
                    }
                }
                webView = this
            }
        }.getOrNull()
    }

    suspend fun loadUrl(url: String, timeoutMs: Long = 8_000L): Boolean =
        withContext(Dispatchers.Default) {
            if (!isAvailable()) return@withContext false
            poolMutex.withLock {
                withTimeoutOrNull(timeoutMs) {
                    suspendCancellableCoroutine { cont ->
                        mainHandler.post {
                            val wv = ensureWebViewOnMain()
                            if (wv == null) {
                                if (cont.isActive) cont.resume(false)
                                return@post
                            }
                            activeLoadContinuation?.takeIf { it.isActive }?.resume(false)
                            activeLoadContinuation = cont
                            cont.invokeOnCancellation {
                                if (activeLoadContinuation === cont) {
                                    activeLoadContinuation = null
                                }
                            }
                            runCatching {
                                wv.stopLoading()
                                wv.loadUrl(url)
                            }.onFailure {
                                activeLoadContinuation = null
                                if (cont.isActive) cont.resume(false)
                            }
                        }
                    }
                } ?: false
            }
        }

    suspend fun evaluateJs(script: String, timeoutMs: Long = 4_000L): String? =
        withContext(Dispatchers.Default) {
            if (!isAvailable()) return@withContext null
            poolMutex.withLock {
                withTimeoutOrNull(timeoutMs) {
                    suspendCancellableCoroutine { cont ->
                        mainHandler.post {
                            val wv = webView ?: run {
                                if (cont.isActive) cont.resume(null)
                                return@post
                            }
                            runCatching {
                                wv.evaluateJavascript(script) { raw ->
                                    if (cont.isActive) cont.resume(raw)
                                }
                            }.onFailure {
                                if (cont.isActive) cont.resume(null)
                            }
                        }
                    }
                }
            }
        }

    fun clear() {
        mainHandler.post {
            webView?.let { wv ->
                runCatching {
                    wv.stopLoading()
                    wv.loadUrl("about:blank")
                }
            }
        }
    }

    fun release() {
        mainHandler.post {
            activeLoadContinuation?.takeIf { it.isActive }?.resume(false)
            activeLoadContinuation = null
            destroyWebViewOnMain(webView)
        }
    }

    private fun destroyWebViewOnMain(target: WebView?) {
        if (target == null) return
        if (webView === target) {
            webView = null
        }
        runCatching {
            target.onPause()
            target.stopLoading()
            target.webViewClient = WebViewClient()
            target.webChromeClient = null
            target.removeAllViews()
        }
        mainHandler.postDelayed({
            runCatching { target.destroy() }
        }, 350L)
    }
}
