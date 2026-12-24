package com.example.data.youtube

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import org.schabi.newpipe.extractor.services.youtube.PoTokenProvider
import org.schabi.newpipe.extractor.services.youtube.PoTokenResult
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Non-blocking NewPipeExtractor v0.27.1-compatible Web client [PoTokenProvider].
 *
 * Invariants:
 * - Never blocks the calling thread or extraction hot path.
 * - Never feeds or caches an empty `poToken` (sending an empty token triggers rejection
 *   before cookies are evaluated). Returns a real cached token pair or `null` immediately.
 * - Warms opportunistically via the single reusable [GalaWebViewPool] using [SupervisorJob].
 */
internal class WebClientPoTokenProvider(
    context: Context
) : PoTokenProvider {

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshInFlight = AtomicBoolean(false)
    private val fetchMutex = Mutex()

    init {
        GalaWebViewPool.init(context.applicationContext)
    }

    override fun getWebClientPoToken(videoId: String): PoTokenResult? {
        val cleanId = videoId.trim().takeIf { YouTubeMusicRepository.isValidVideoId(it) }.orEmpty()

        YouTubeSessionStore.getPoTokenCache()?.let { cached ->
            if (cached.visitorData.isNotBlank() && cached.poToken.isNotBlank()) {
                return PoTokenResult(cached.visitorData, cached.poToken, cached.poToken)
            }
        }

        triggerBackgroundWarmup(cleanId)
        return null
    }

    /**
     * Proactively warms visitorData and poToken via the shared [GalaWebViewPool] without
     * blocking playback. Single-flight guarded so sign-in + auto-warm don't collide.
     */
    fun triggerBackgroundWarmup(videoId: String = "") {
        val cached = YouTubeSessionStore.getPoTokenCache()
        if (cached != null && cached.visitorData.isNotBlank() && cached.poToken.isNotBlank()) return
        if (!GalaWebViewPool.isAvailable()) return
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
            val loaded = GalaWebViewPool.loadUrl(target, timeoutMs = 8_000L)
            if (!loaded) {
                GalaWebViewPool.clear()
                return
            }
            delay(JS_SETTLE_DELAY_MS)
            val raw = GalaWebViewPool.evaluateJs(EXTRACT_TOKENS_JS, timeoutMs = 3_500L)
            val (visitor, po) = parseExtractionResult(raw)
            // Only cache when we obtain a genuine non-empty poToken so we never poison the cache.
            if (visitor.isNotBlank() && po.isNotBlank()) {
                YouTubeSessionStore.savePoTokenCache(visitor, po, videoId)
            }
            GalaWebViewPool.clear()
        }
    }

    private fun parseExtractionResult(raw: String?): Pair<String, String> {
        if (raw.isNullOrBlank() || raw == "null") return "" to ""
        return runCatching {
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
                if (window.ytInitialPlayerResponse) {
                  var sd = window.ytInitialPlayerResponse.streamingData || {};
                  if (sd.playerPoToken) poToken = String(sd.playerPoToken);
                  var cfg = window.ytInitialPlayerResponse.webPlayerContextConfig || {};
                  if (!poToken && cfg.poToken) poToken = String(cfg.poToken);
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
