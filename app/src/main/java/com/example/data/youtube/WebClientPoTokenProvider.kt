package com.example.data.youtube

import android.content.Context
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import org.schabi.newpipe.extractor.services.youtube.PoTokenProvider
import org.schabi.newpipe.extractor.services.youtube.PoTokenResult
import java.util.concurrent.atomic.AtomicBoolean

/**
 * NewPipeExtractor v0.27.1-compatible Web client [PoTokenProvider].
 *
 * Design goals (vs. the previous per-call WebView approach):
 *   - NEVER blocks the playback hot path. [getWebClientPoToken] returns a cached, real
 *     poToken if we have one, otherwise returns null immediately and warms one in the
 *     background. Blocking WebView creation on NewPipe's network thread was a primary
 *     cause of the `aw_browser_terminator.cc(154)` renderer crashes.
 *   - Reuses [GalaWebViewPool] (a single, long-lived WebView) instead of creating and
 *     destroying a fresh WebView for every extraction. This eliminates renderer churn.
 *
 * Important reality: a genuine BotGuard poToken cannot be reliably read from
 * `window.ytcfg.get('PO_TOKEN')` (that field is not populated on YouTube pages). The
 * reliable, production path for native ExoPlayer playback is [YoutubeDlStreamExtractor]
 * (android player client, poToken-free). This provider is best-effort and only returns a
 * [PoTokenResult] when a REAL non-blank poToken was captured, so we never feed NewPipe a
 * fake empty poToken (which is worse than none).
 */
internal class WebClientPoTokenProvider(
    context: Context
) : PoTokenProvider {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(Dispatchers.IO + Job())
    private val refreshInFlight = AtomicBoolean(false)
    private val fetchMutex = Mutex()

    override fun getWebClientPoToken(videoId: String): PoTokenResult? {
        val cleanId = videoId.trim().takeIf { YouTubeMusicRepository.isValidVideoId(it) }.orEmpty()

        // Only return when we have a genuine poToken; otherwise let NewPipe proceed without one.
        YouTubeSessionStore.getPoTokenCache()?.let { cached ->
            if (cached.visitorData.isNotBlank() && cached.poToken.isNotBlank()) {
                return PoTokenResult(cached.visitorData, cached.poToken, cached.poToken)
            }
        }

        // Warm opportunistically without blocking playback.
        triggerBackgroundWarmup(cleanId)
        return null
    }

    /**
     * Proactively warms the cached visitorData / poToken on a background coroutine using the
     * shared [GalaWebViewPool]. Single-flight guarded so sign-in + auto-warm don't collide.
     */
    fun triggerBackgroundWarmup(videoId: String = "") {
        if (YouTubeSessionStore.getPoTokenCache() != null) return
        if (!refreshInFlight.compareAndSet(false, true)) return
        ioScope.launch {
            try {
                captureViaPool(videoId)
            } finally {
                refreshInFlight.set(false)
            }
        }
    }

    /** Forces cache invalidation after an HTTP 403 or LOGIN_REQUIRED response. */
    fun invalidateCache() {
        YouTubeSessionStore.invalidatePoTokenCache()
    }

    private suspend fun captureViaPool(videoId: String) {
        fetchMutex.withLock {
            val target = if (videoId.isNotBlank()) {
                "https://www.youtube.com/embed/$videoId?hl=en&rel=0"
            } else {
                "https://m.youtube.com/?app=m&persist_app=1"
            }
            GalaWebViewPool.loadUrl(target)
            // Give YouTube's inline ytcfg / integrity script a moment to execute.
            delay(JS_SETTLE_DELAY_MS)
            val raw = GalaWebViewPool.evaluateJs(EXTRACT_TOKENS_JS) ?: return
            val (visitor, po) = parseExtractionResult(raw)
            if (visitor.isNotBlank() || po.isNotBlank()) {
                YouTubeSessionStore.savePoTokenCache(visitor, po, videoId)
            }
            GalaWebViewPool.clear()
        }
    }

    private fun parseExtractionResult(raw: String?): Pair<String, String> {
        if (raw.isNullOrBlank() || raw == "null") return "" to ""
        return runCatching {
            // evaluateJavascript returns a JSON-quoted string literal for object results.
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
                }
                if (!visitorData && window.yt && window.yt.config_) {
                  visitorData = window.yt.config_.VISITOR_DATA || '';
                }
                if (!visitorData && document.cookie) {
                  var m = document.cookie.match(/(?:^|;\s*)VISITOR_INFO1_LIVE=([^;]+)/);
                  if (m && m[1]) visitorData = decodeURIComponent(m[1]);
                }
                if (window.ytInitialPlayerResponse && window.ytInitialPlayerResponse.streamingData) {
                  var sd = window.ytInitialPlayerResponse.streamingData;
                  if (sd.playerPoToken) poToken = String(sd.playerPoToken);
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
