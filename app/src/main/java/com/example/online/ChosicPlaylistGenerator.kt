package com.example.online

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import com.example.diagnostics.AppDiagnostics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.lang.ref.WeakReference
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

class ChosicJsBridge(
    private val onProgress: (String) -> Unit,
    private val onReadyToExtract: () -> Unit,
    private val onFallbackUrl: (String) -> Unit,
    private val onError: (String, String) -> Unit
) {
    @JavascriptInterface
    fun logStep(step: String) = onProgress(step)

    @JavascriptInterface
    fun onPlaylistRendered() = onReadyToExtract()

    @JavascriptInterface
    fun onDirectFallback(url: String) = onFallbackUrl(url)

    @JavascriptInterface
    fun onFailed(reason: String, debugInfo: String) = onError(reason, debugInfo)
}

@SuppressLint("SetJavaScriptEnabled")
fun configureChosicWebView(webView: WebView, bridge: ChosicJsBridge) {
    webView.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        databaseEnabled = true
        loadWithOverviewMode = true
        useWideViewPort = true
        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        userAgentString = ChosicPlaylistGenerator.MOBILE_CHROME_UA
    }
    CookieManager.getInstance().setAcceptCookie(true)
    CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
    webView.removeJavascriptInterface(ChosicPlaylistGenerator.CHOSIC_BRIDGE_NAME)
    webView.addJavascriptInterface(bridge, ChosicPlaylistGenerator.CHOSIC_BRIDGE_NAME)
}

fun buildChosicAutomationJs(songTitle: String, artistName: String): String {
    val cleanTitle = songTitle.trim()
    val cleanArtist = artistName
        .replace(Regex("\\s*[•-]\\s*YT Music", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s*-\\s*Topic", RegexOption.IGNORE_CASE), "")
        .trim()
    val fullSeed = listOf(cleanTitle, cleanArtist).filter { it.isNotBlank() }.joinToString(" ")
    val qFull = JSONObject.quote(fullSeed)
    val qTitle = JSONObject.quote(cleanTitle)
    val qArtist = JSONObject.quote(cleanArtist)
    return """
(function() {
  if (window.__chosicAutoRunning) return;
  window.__chosicAutoRunning = true;
  var FULL_QUERY = $qFull;
  var SONG_TITLE = $qTitle;
  var ARTIST_NAME = $qArtist;
  window.__chosicNetLog = [];
  window.__chosicCapturedTrackId = null;

  function log(msg) {
    try { if (window.ChosicBridge) window.ChosicBridge.logStep(String(msg)); } catch (e) {}
  }
  function fail(reason, debug) {
    window.__chosicAutoRunning = false;
    try { if (window.ChosicBridge) window.ChosicBridge.onFailed(String(reason), String(debug || '')); } catch (e) {}
  }
  function success() {
    window.__chosicAutoRunning = false;
    try { if (window.ChosicBridge) window.ChosicBridge.onPlaylistRendered(); } catch (e) {}
  }
  function fallbackDirect(trackId) {
    window.__chosicAutoRunning = false;
    var url = 'https://www.chosic.com/similar-songs/track/' + trackId + '/';
    try { if (window.ChosicBridge) window.ChosicBridge.onDirectFallback(url); } catch (e) {}
  }
  function sleep(ms) {
    return new Promise(function(resolve) { setTimeout(resolve, ms); });
  }
  function norm(str) {
    return (str || '').toLowerCase().replace(/[^a-z0-9\s]/g, ' ').replace(/\s+/g, ' ').trim();
  }
  function tryExtractSpotifyId(text) {
    if (!text || typeof text !== 'string') return null;
    var patterns = [
      /"id"\s*:\s*"([A-Za-z0-9]{22})"/,
      /spotify:track:([A-Za-z0-9]{22})/,
      /open\.spotify\.com\/track\/([A-Za-z0-9]{22})/,
      /\/similar-songs\/track\/([A-Za-z0-9]{22})/
    ];
    for (var i = 0; i < patterns.length; i++) {
      var m = text.match(patterns[i]);
      if (m && m[1]) return m[1];
    }
    return null;
  }
  function recordNet(entry, body) {
    window.__chosicNetLog.push(entry);
    if (window.__chosicNetLog.length > 10) window.__chosicNetLog.shift();
    if (!window.__chosicCapturedTrackId && body) {
      var id = tryExtractSpotifyId(body);
      if (id) {
        window.__chosicCapturedTrackId = id;
        log('Captured Spotify Track ID: ' + id);
      }
    }
  }
  function installNetworkHooks() {
    if (window.__chosicNetHooked) return;
    window.__chosicNetHooked = true;
    try {
      var origFetch = window.fetch;
      if (origFetch) {
        window.fetch = function() {
          var args = arguments;
          var url = '';
          try { url = (typeof args[0] === 'string' ? args[0] : (args[0] && args[0].url)) || ''; } catch (e) {}
          return origFetch.apply(this, args).then(function(res) {
            try {
              var shortUrl = url.replace(location.origin, '').slice(0, 60);
              res.clone().text().then(function(txt) {
                recordNet('FETCH ' + res.status + ' ' + shortUrl + ' (' + txt.length + 'b)', txt);
              }).catch(function() {
                recordNet('FETCH ' + res.status + ' ' + shortUrl, '');
              });
            } catch (e) {}
            return res;
          }).catch(function(err) {
            recordNet('FETCH_ERR ' + url.slice(0, 50) + ' ' + (err && err.message), '');
            throw err;
          });
        };
      }
    } catch (e) {}
    try {
      var origOpen = XMLHttpRequest.prototype.open;
      var origSend = XMLHttpRequest.prototype.send;
      XMLHttpRequest.prototype.open = function(method, url) {
        this.__chosicUrl = String(url || '');
        return origOpen.apply(this, arguments);
      };
      XMLHttpRequest.prototype.send = function() {
        var self = this;
        self.addEventListener('loadend', function() {
          try {
            var u = (self.__chosicUrl || '').replace(location.origin, '').slice(0, 60);
            var body = '';
            try { body = String(self.responseText || ''); } catch (e) {}
            recordNet('XHR ' + self.status + ' ' + u + ' (' + body.length + 'b)', body);
          } catch (e) {}
        });
        return origSend.apply(this, arguments);
      };
    } catch (e) {}
  }
  function isVisible(el) {
    var st = window.getComputedStyle(el);
    if (!st) return true;
    return st.display !== 'none' && st.visibility !== 'hidden' && parseFloat(st.opacity || '1') > 0;
  }
  function realClick(el) {
    var r = el.getBoundingClientRect();
    var opts = {
      bubbles: true,
      cancelable: true,
      view: window,
      clientX: r.left + Math.max(4, r.width / 2),
      clientY: r.top + Math.max(4, r.height / 2)
    };
    try { el.dispatchEvent(new PointerEvent('pointerdown', opts)); } catch (e) {}
    try { el.dispatchEvent(new MouseEvent('mousedown', opts)); } catch (e) {}
    try { el.dispatchEvent(new PointerEvent('pointerup', opts)); } catch (e) {}
    try { el.dispatchEvent(new MouseEvent('mouseup', opts)); } catch (e) {}
    try { el.click(); } catch (e) {}
  }
  function makeKeyEvent(type, ch) {
    var code = ch ? ch.charCodeAt(0) : 65;
    var ev;
    try {
      ev = new KeyboardEvent(type, {
        key: ch || 'a',
        code: 'KeyA',
        keyCode: code,
        which: code,
        bubbles: true,
        cancelable: true
      });
    } catch (e) {
      ev = document.createEvent('Event');
      ev.initEvent(type, true, true);
    }
    try {
      Object.defineProperty(ev, 'keyCode', { get: function() { return code; } });
      Object.defineProperty(ev, 'which', { get: function() { return code; } });
    } catch (e) {}
    return ev;
  }
  function findSearchInput() {
    var selectors = [
      '#search-word',
      'input[placeholder*="song" i]',
      'input[placeholder*="artist" i]',
      'input[type="search"]',
      'input[type="text"]'
    ];
    for (var i = 0; i < selectors.length; i++) {
      var list = document.querySelectorAll(selectors[i]);
      for (var j = 0; j < list.length; j++) {
        var r = list[j].getBoundingClientRect();
        if (r.width > 120 && r.height > 20 && isVisible(list[j])) return list[j];
      }
    }
    return null;
  }
  function triggerSearch(input, text) {
    input.scrollIntoView({ block: 'center' });
    input.focus();
    input.click();
    var usedExec = false;
    try {
      input.setSelectionRange(0, (input.value || '').length);
      usedExec = document.execCommand('insertText', false, text);
    } catch (e) {}
    if (!usedExec || input.value !== text) {
      var desc = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value');
      if (desc && desc.set) desc.set.call(input, text);
      else input.value = text;
    }
    var lastChar = text.length > 0 ? text.charAt(text.length - 1) : 'a';
    input.dispatchEvent(new Event('focus', { bubbles: true }));
    input.dispatchEvent(makeKeyEvent('keydown', lastChar));
    try {
      input.dispatchEvent(new InputEvent('input', {
        bubbles: true,
        cancelable: true,
        inputType: 'insertText',
        data: text
      }));
    } catch (e) {
      input.dispatchEvent(new Event('input', { bubbles: true }));
    }
    input.dispatchEvent(makeKeyEvent('keypress', lastChar));
    input.dispatchEvent(makeKeyEvent('keyup', lastChar));
    input.dispatchEvent(new Event('change', { bubbles: true }));
    if (window.jQuery) {
      try {
        window.jQuery(input).val(text).trigger('focus').trigger('input').trigger('keyup');
      } catch (e) {}
    }
  }
  function findBestSuggestion(input) {
    var inRect = input.getBoundingClientRect();
    var titleTokens = norm(SONG_TITLE).split(' ').filter(function(w) { return w.length > 1; });
    var artistTokens = norm(ARTIST_NAME).split(' ').filter(function(w) { return w.length > 1; });
    var all = document.querySelectorAll('li, a, div, button, [role="option"]');
    var candidates = [];
    for (var i = 0; i < all.length; i++) {
      var el = all[i];
      if (el === input || el.contains(input)) continue;
      var tag = el.tagName.toLowerCase();
      if (tag === 'select' || tag === 'option' || tag === 'script' || tag === 'style' || tag === 'form') continue;
      if (!isVisible(el)) continue;
      var r = el.getBoundingClientRect();
      // Removed broken inRect.left filter: Chosic's mobile dropdown starts under the "Song" selector (~95px left of input)
      if (r.width < inRect.width * 0.55 || r.width > window.innerWidth + 10) continue;
      if (r.height < 28 || r.height > 120) continue;
      if (r.top < inRect.bottom - 12 || r.top > inRect.bottom + 460) continue;
      var txt = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
      if (txt.length < 3 || txt.length > 160) continue;
      var low = norm(txt);
      if (low === 'generate' || low === 'song' || low === 'artist' || low === 'customize' || low.indexOf('similar songs finder') !== -1 || low.indexOf('no results') !== -1) continue;
      var score = 0;
      if (el.querySelector('img')) score += 4;
      if (txt.indexOf(' - ') !== -1) score += 3;
      if (el.hasAttribute('data-id') || el.hasAttribute('data-track') || (el.getAttribute('href') || '').indexOf('track') !== -1) score += 4;
      for (var t = 0; t < titleTokens.length; t++) {
        if (low.indexOf(titleTokens[t]) !== -1) score += 3;
      }
      for (var a = 0; a < artistTokens.length; a++) {
        if (low.indexOf(artistTokens[a]) !== -1) score += 2;
      }
      if (score >= 4) {
        var depth = 0;
        var p = el;
        while (p && depth < 30) { depth++; p = p.parentElement; }
        candidates.push({ el: el, score: score, depth: depth, top: r.top, text: txt });
      }
    }
    if (candidates.length === 0) return null;
    candidates.sort(function(a, b) {
      if (b.score !== a.score) return b.score - a.score;
      if (Math.abs(a.top - b.top) > 12) return a.top - b.top;
      return b.depth - a.depth;
    });
    return candidates[0];
  }
  function snapshotBelowInput(input) {
    var inRect = input.getBoundingClientRect();
    var all = document.querySelectorAll('li, a, div, ul, button');
    var seen = [];
    for (var i = 0; i < all.length && seen.length < 6; i++) {
      var el = all[i];
      if (!isVisible(el) || el === input || el.contains(input)) continue;
      var r = el.getBoundingClientRect();
      if (r.top >= inRect.bottom - 5 && r.top <= inRect.bottom + 200 && r.height >= 22 && r.height <= 120 && r.width > 120) {
        var txt = (el.innerText || '').replace(/\s+/g, ' ').trim().slice(0, 45);
        if (txt) seen.push(el.tagName + '#' + (el.id || '') + '.' + String(el.className || '').slice(0, 18) + ':"' + txt + '"');
      }
    }
    return seen.join(' | ');
  }
  function findGenerateButton() {
    var btns = document.querySelectorAll('button, input[type="submit"], a, div[role="button"]');
    for (var i = 0; i < btns.length; i++) {
      var el = btns[i];
      if (!isVisible(el)) continue;
      var txt = (el.innerText || el.value || '').trim().toLowerCase();
      var r = el.getBoundingClientRect();
      if ((txt === 'generate' || txt === 'generate playlist') && r.width > 60 && r.height > 25) {
        return el;
      }
    }
    return null;
  }
  function isPlaylistReady() {
    var bodyText = (document.body.innerText || '').toLowerCase();
    var hasSummary = /\d+\s+songs/.test(bodyText);
    var hasLinks = document.querySelectorAll('a[href*="open.spotify.com/track"], a[href*="youtube.com/watch"], a[href*="youtu.be"]').length >= 3;
    return hasSummary || hasLinks;
  }
  async function run() {
    installNetworkHooks();
    if (location.href.indexOf('/similar-songs/track/') !== -1) {
      log('On direct similar-songs page; waiting for tracks...');
      for (var d = 0; d < 24; d++) {
        await sleep(500);
        if (isPlaylistReady()) {
          await sleep(400);
          log('Extracting direct playlist...');
          success();
          return;
        }
      }
      fail('Timed out loading direct similar-songs page', 'URL=' + location.href);
      return;
    }
    log('Waiting for Chosic search input...');
    var input = null;
    for (var i = 0; i < 30; i++) {
      input = findSearchInput();
      if (input) break;
      await sleep(300);
    }
    if (!input) {
      fail('Search input not found on Chosic page', 'URL=' + location.href + ' W=' + window.innerWidth);
      return;
    }
    var queriesToTry = [FULL_QUERY];
    if (SONG_TITLE && norm(SONG_TITLE) !== norm(FULL_QUERY)) {
      queriesToTry.push(SONG_TITLE);
    }
    var picked = null;
    for (var qIdx = 0; qIdx < queriesToTry.length; qIdx++) {
      var q = queriesToTry[qIdx];
      log('Searching "' + q + '"...');
      triggerSearch(input, q);
      for (var poll = 0; poll < 26; poll++) {
        await sleep(300);
        picked = findBestSuggestion(input);
        if (picked) break;
      }
      if (picked) break;
    }
    if (!picked) {
      if (window.__chosicCapturedTrackId) {
        log('No dropdown click match; using direct track ID fallback...');
        fallbackDirect(window.__chosicCapturedTrackId);
        return;
      }
      var rect = input.getBoundingClientRect();
      fail(
        'No matching song suggestion found on Chosic for "' + SONG_TITLE + '".',
        'inputRect=' + Math.round(rect.width) + 'x' + Math.round(rect.height) +
          ' val=' + input.value +
          ' net=[' + window.__chosicNetLog.join('; ') + ']' +
          ' below=[' + snapshotBelowInput(input) + ']'
      );
      return;
    }
    log('Selecting suggestion: ' + picked.text);
    realClick(picked.el);
    await sleep(700);
    var genBtn = findGenerateButton();
    if (!genBtn) {
      if (window.__chosicCapturedTrackId) {
        fallbackDirect(window.__chosicCapturedTrackId);
        return;
      }
      fail('Generate button not found after selecting suggestion', 'picked=' + picked.text);
      return;
    }
    log('Generating Chosic playlist...');
    realClick(genBtn);
    for (var w = 0; w < 30; w++) {
      await sleep(500);
      if (isPlaylistReady()) {
        await sleep(400);
        log('Extracting playlist...');
        success();
        return;
      }
    }
    if (window.__chosicCapturedTrackId) {
      fallbackDirect(window.__chosicCapturedTrackId);
      return;
    }
    fail('Timed out waiting for Chosic playlist results', 'URL=' + location.href + ' net=[' + window.__chosicNetLog.join('; ') + ']');
  }
  run();
})();
    """.trimIndent()
}

/**
 * Background Android WebView automation engine for https://www.chosic.com/playlist-generator/.
 *
 * Uses the persistent Compose-mounted 390dp × 844dp WebView behind the opaque app background
 * (never View.GONE or 0dp), shares exact cookies/storage/User-Agent with Manual Assist,
 * drives the resilient ChosicBridge state machine, and invokes the exact same Manual Assist
 * DOM extractor (`buildManualExtractJs`) once the playlist renders.
 */
object ChosicPlaylistGenerator {

    private const val LOG_TAG = "ChosicAuto"

    @Volatile
    private var hostContainerRef: WeakReference<ViewGroup>? = null

    @Volatile
    private var persistentWebViewRef: WeakReference<WebView>? = null

    @Volatile
    private var onPersistentRendererCrash: (() -> Unit)? = null

    fun attachHostContainer(container: ViewGroup) {
        hostContainerRef = WeakReference(container)
    }

    fun detachHostContainer(container: ViewGroup) {
        if (hostContainerRef?.get() === container) {
            hostContainerRef = null
        }
    }

    fun attachPersistentWebView(webView: WebView, onRendererCrash: () -> Unit = {}) {
        persistentWebViewRef = WeakReference(webView)
        onPersistentRendererCrash = onRendererCrash
    }

    fun detachPersistentWebView(webView: WebView) {
        if (persistentWebViewRef?.get() === webView) {
            persistentWebViewRef = null
            onPersistentRendererCrash = null
        }
    }

    const val CHOSIC_GENERATOR_URL = "https://www.chosic.com/playlist-generator/"
    const val CHOSIC_BRIDGE_NAME = "ChosicBridge"
    const val JS_BRIDGE_NAME = "GalaChosicBridge"
    const val MOBILE_CHROME_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private const val EXTRACT_TIMEOUT_MS = 50_000L
    private const val OFFSCREEN_WIDTH_PX = 1080
    private const val OFFSCREEN_HEIGHT_PX = 2400
    private const val MAX_TRACKS_JSON_CHARS = 512_000

    private val BLOCKED_HOST_TOKENS = listOf(
        "doubleclick", "googlesyndication", "googleadservices", "adservice",
        "popads", "popcash", "propellerads", "exoclick", "adsterra",
        "clickadu", "juicyads", "trafficjunky", "googletagmanager",
        "google-analytics", "facebook.net", "connect.facebook", "pubmatic",
        "criteo", "taboola", "outbrain", "amazon-adsystem", "rubiconproject",
        "adnxs", "quantserve", "scorecardresearch", "mediavine", "ezoic",
        "adsafeprotected", "moatads", "bidswitch", "openx"
    )

    fun isBlockedResourceHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val lower = host.lowercase(Locale.ROOT)
        return BLOCKED_HOST_TOKENS.any { lower.contains(it) }
    }

    private fun hostMatchesDomain(host: String, domain: String): Boolean =
        host == domain || host.endsWith(".$domain")

    fun isAllowedNavigationHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val h = host.lowercase(Locale.ROOT)
        return hostMatchesDomain(h, "chosic.com") ||
            hostMatchesDomain(h, "cloudflare.com") ||
            hostMatchesDomain(h, "recaptcha.net") ||
            hostMatchesDomain(h, "hcaptcha.com")
    }

    suspend fun generateSimilarPlaylist(
        context: Context,
        seedTitle: String,
        seedArtist: String,
        onProgress: (String) -> Unit = {}
    ): ChosicFetchResult {
        val cleanTitle = ChosicSeedCleaner.cleanTrackTitle(seedTitle).ifBlank { seedTitle.trim() }
        val cleanArtist = ChosicSeedCleaner.cleanPrimaryArtist(seedArtist).ifBlank { seedArtist.trim() }
        val seedQuery = ChosicSeedCleaner.buildSeedQuery(cleanTitle, cleanArtist)
            .ifBlank { listOf(cleanTitle, cleanArtist).filter { it.isNotBlank() }.joinToString(" ") }
        if (seedQuery.isBlank()) {
            return ChosicFetchResult.Error("No track metadata available for Chosic seed.")
        }

        val appContext = context.applicationContext
        Log.d(LOG_TAG, "Starting Chosic auto-generation for title='$cleanTitle' artist='$cleanArtist'")
        AppDiagnostics.info(
            "ChosicAS",
            "Starting background Chosic generation for '$seedQuery'",
            code = "CHOSIC_START"
        )
        onProgress("Loading Chosic…")

        val outcome = withTimeoutOrNull(EXTRACT_TIMEOUT_MS) {
            withContext(Dispatchers.Main.immediate) {
                runAutomationOnWebView(
                    appContext = appContext,
                    seedTitle = cleanTitle,
                    seedArtist = cleanArtist,
                    rawSeedTitle = seedTitle,
                    rawSeedArtist = seedArtist,
                    seedQuery = seedQuery,
                    onProgress = onProgress
                )
            }
        }

        return outcome ?: ChosicFetchResult.Timeout(
            message = "Chosic timed out before returning songs. Tap Retry or open Chosic manually.",
            debugInfo = "timeout=${EXTRACT_TIMEOUT_MS / 1000}s seed=$seedQuery"
        ).also {
            Log.w(LOG_TAG, "Generation timed out: ${it.debugInfo}")
            AppDiagnostics.warn("ChosicAS", "Generation timed out for '$seedQuery'", code = "CHOSIC_TIMEOUT")
        }
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private suspend fun runAutomationOnWebView(
        appContext: Context,
        seedTitle: String,
        seedArtist: String,
        rawSeedTitle: String,
        rawSeedArtist: String,
        seedQuery: String,
        onProgress: (String) -> Unit
    ): ChosicFetchResult = suspendCancellableCoroutine { continuation ->
        val finished = AtomicBoolean(false)
        val handler = Handler(Looper.getMainLooper())
        val pendingRunnables = mutableListOf<Runnable>()

        val persistent = persistentWebViewRef?.get()?.takeIf { it.isAttachedToWindow }
        val usingPersistent = persistent != null
        var webView: WebView? = persistent

        fun schedule(delayMs: Long, action: () -> Unit) {
            val r = object : Runnable {
                override fun run() {
                    pendingRunnables.remove(this)
                    if (!finished.get()) action()
                }
            }
            pendingRunnables.add(r)
            handler.postDelayed(r, delayMs)
        }

        fun cleanupAndResume(result: ChosicFetchResult) {
            if (!finished.compareAndSet(false, true)) return
            pendingRunnables.forEach { handler.removeCallbacks(it) }
            pendingRunnables.clear()
            val view = webView
            webView = null
            if (view != null) {
                runCatching {
                    view.stopLoading()
                    view.evaluateJavascript("window.__chosicAutoRunning = false;", null)
                    view.removeJavascriptInterface(CHOSIC_BRIDGE_NAME)
                    view.removeJavascriptInterface(JS_BRIDGE_NAME)
                    if (!usingPersistent) {
                        view.onPause()
                        view.loadUrl("about:blank")
                        view.clearHistory()
                        (view.parent as? ViewGroup)?.removeView(view)
                        view.removeAllViews()
                        view.destroy()
                    }
                }
            }
            if (continuation.isActive) {
                continuation.resume(result)
            }
        }

        continuation.invokeOnCancellation {
            handler.post {
                cleanupAndResume(ChosicFetchResult.Error("Chosic generation cancelled."))
            }
        }

        var lastStep = "init"

        val extractBridge = object {
            @JavascriptInterface
            fun onTracksReady(tracksJson: String, seedMatchedLabel: String) {
                if (finished.get()) return
                if (tracksJson.length > MAX_TRACKS_JSON_CHARS) {
                    handler.post {
                        if (finished.get()) return@post
                        cleanupAndResume(
                            ChosicFetchResult.Error(
                                message = "Chosic returned an unexpectedly large response.",
                                debugInfo = "chars=${tracksJson.length}"
                            )
                        )
                    }
                    return
                }
                val candidates = runCatching {
                    ChosicSeedCleaner.parseChosicCandidatesJson(tracksJson)
                }.getOrDefault(emptyList())
                val tracks = runCatching {
                    ChosicSeedCleaner.buildAsTracks(
                        candidates = candidates,
                        seedTitle = rawSeedTitle,
                        seedArtist = rawSeedArtist,
                        limit = ChosicSeedCleaner.MAX_AS_TRACKS
                    )
                }.getOrDefault(emptyList())
                handler.post {
                    if (finished.get()) return@post
                    if (tracks.isEmpty()) {
                        val dbg = "raw=${candidates.size} lastStep=$lastStep"
                        Log.w(LOG_TAG, "0 usable tracks after dedup ($dbg)")
                        cleanupAndResume(
                            ChosicFetchResult.Error(
                                message = "Chosic returned no usable songs. Tap Retry or open Chosic manually.",
                                debugInfo = dbg
                            )
                        )
                    } else {
                        Log.d(LOG_TAG, "Extracted ${tracks.size} tracks for '$seedMatchedLabel'")
                        AppDiagnostics.info(
                            "ChosicAS",
                            "Extracted ${tracks.size} similar tracks from Chosic (seed='$seedMatchedLabel')",
                            code = "CHOSIC_OK"
                        )
                        cleanupAndResume(
                            ChosicFetchResult.Success(
                                tracks = tracks,
                                seedMatchedLabel = seedMatchedLabel.trim()
                            )
                        )
                    }
                }
            }

            @JavascriptInterface
            fun onError(message: String) {
                handler.post {
                    if (finished.get()) return@post
                    val cleanMsg = message.trim().ifBlank { "No generated tracks found yet." }
                    Log.w(LOG_TAG, "Extractor error: $cleanMsg (lastStep=$lastStep)")
                    cleanupAndResume(
                        ChosicFetchResult.Error(
                            message = cleanMsg,
                            debugInfo = "extractFailed step=$lastStep"
                        )
                    )
                }
            }

            @JavascriptInterface
            fun onCaptchaDetected(reason: String) {
                handler.post {
                    if (finished.get()) return@post
                    cleanupAndResume(
                        ChosicFetchResult.CaptchaRequired(
                            reason.trim().ifBlank { "Verification required by Chosic." }
                        )
                    )
                }
            }

            @JavascriptInterface
            fun onProgress(stage: String) {
                val clean = stage.trim()
                if (clean.isNotEmpty()) {
                    handler.post {
                        if (!finished.get()) onProgress(clean)
                    }
                }
            }
        }

        val chosicBridge = ChosicJsBridge(
            onProgress = { step ->
                val clean = step.trim()
                if (clean.isNotEmpty()) {
                    lastStep = clean
                    Log.d(LOG_TAG, "Step: $clean")
                    handler.post {
                        if (!finished.get()) onProgress(clean)
                    }
                }
            },
            onReadyToExtract = {
                handler.post {
                    if (finished.get()) return@post
                    val target = webView ?: return@post
                    Log.d(LOG_TAG, "Playlist rendered — running Manual Assist extractor")
                    onProgress("Extracting playlist…")
                    val extractJs = buildManualExtractJs(seedQuery)
                    runCatching { target.evaluateJavascript(extractJs, null) }
                        .onFailure { err ->
                            cleanupAndResume(
                                ChosicFetchResult.Error(
                                    message = "Failed to extract songs from Chosic.",
                                    debugInfo = "evalExtract=${err.message}"
                                )
                            )
                        }
                }
            },
            onFallbackUrl = { rawUrl ->
                handler.post {
                    if (finished.get()) return@post
                    val target = webView ?: return@post
                    val uri = runCatching { android.net.Uri.parse(rawUrl) }.getOrNull()
                    if (uri == null || !isAllowedNavigationHost(uri.host) || !rawUrl.contains("/similar-songs/track/")) {
                        cleanupAndResume(
                            ChosicFetchResult.Error(
                                message = "Chosic returned an unexpected fallback URL.",
                                debugInfo = "badFallback=$rawUrl"
                            )
                        )
                        return@post
                    }
                    lastStep = "directFallback"
                    Log.d(LOG_TAG, "Loading direct Chosic fallback URL: $rawUrl")
                    onProgress("Loading similar tracks directly…")
                    runCatching {
                        target.evaluateJavascript("window.__chosicAutoRunning = false;", null)
                        target.loadUrl(rawUrl)
                    }.onFailure { err ->
                        cleanupAndResume(
                            ChosicFetchResult.Error(
                                message = "Failed to load direct Chosic fallback page.",
                                debugInfo = "fallbackErr=${err.message}"
                            )
                        )
                    }
                }
            },
            onError = { reason, debugInfo ->
                handler.post {
                    if (finished.get()) return@post
                    val cleanReason = reason.trim().ifBlank { "Could not generate similar songs on Chosic." }
                    val cleanDebug = debugInfo.trim()
                    Log.e(LOG_TAG, "onFailed: reason='$cleanReason' debug='$cleanDebug' lastStep='$lastStep'")
                    AppDiagnostics.warn(
                        "ChosicAS",
                        "JS automation failed: $cleanReason [$cleanDebug]",
                        code = "CHOSIC_ERR"
                    )
                    cleanupAndResume(
                        ChosicFetchResult.Error(
                            message = cleanReason,
                            debugInfo = cleanDebug.ifBlank { "step=$lastStep" }
                        )
                    )
                }
            }
        )

        val automationJs = buildChosicAutomationJs(
            songTitle = seedTitle,
            artistName = seedArtist
        )

        fun injectAutomation(targetView: WebView?) {
            if (finished.get() || targetView == null) return
            val url = targetView.url.orEmpty().lowercase(Locale.ROOT)
            if (!url.contains("chosic.com")) return
            val title = targetView.title.orEmpty().lowercase(Locale.ROOT)
            if (title.contains("just a moment") || title.contains("attention required")) {
                cleanupAndResume(
                    ChosicFetchResult.CaptchaRequired("Chosic requested browser verification (Cloudflare).")
                )
                return
            }
            Log.d(LOG_TAG, "Injecting Chosic automation JS into $url")
            runCatching { targetView.evaluateJavascript(automationJs, null) }
        }

        try {
            val view = persistent ?: WebView(appContext).also { created ->
                webView = created
                val host = hostContainerRef?.get()?.takeIf { it.isAttachedToWindow }
                if (host != null) {
                    val width = host.width.takeIf { it >= 360 } ?: OFFSCREEN_WIDTH_PX
                    val height = host.height.takeIf { it >= 640 } ?: OFFSCREEN_HEIGHT_PX
                    created.alpha = 0.01f
                    created.isClickable = false
                    created.isFocusable = false
                    created.isFocusableInTouchMode = false
                    created.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    host.addView(created, 0, FrameLayout.LayoutParams(width, height))
                } else {
                    created.measure(
                        View.MeasureSpec.makeMeasureSpec(OFFSCREEN_WIDTH_PX, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(OFFSCREEN_HEIGHT_PX, View.MeasureSpec.EXACTLY)
                    )
                    created.layout(0, 0, OFFSCREEN_WIDTH_PX, OFFSCREEN_HEIGHT_PX)
                }
            }

            configureChosicWebView(view, chosicBridge)
            view.removeJavascriptInterface(JS_BRIDGE_NAME)
            view.addJavascriptInterface(extractBridge, JS_BRIDGE_NAME)
            view.onResume()
            view.resumeTimers()

            view.webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                    if (consoleMessage != null && consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                        Log.w(LOG_TAG, "JS console error: ${consoleMessage.message().take(200)}")
                        AppDiagnostics.warn(
                            "ChosicAS",
                            "WebView JS error: ${consoleMessage.message().take(180)}",
                            code = "CHOSIC_JS_ERR"
                        )
                    }
                    return true
                }
            }

            view.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val host = request?.url?.host
                    if (isBlockedResourceHost(host)) {
                        val path = request?.url?.path.orEmpty().lowercase(Locale.ROOT)
                        val mime = if (path.endsWith(".js") || path.endsWith(".mjs")) {
                            "text/javascript"
                        } else {
                            "text/plain"
                        }
                        return WebResourceResponse(
                            mime,
                            "utf-8",
                            ByteArrayInputStream(ByteArray(0))
                        )
                    }
                    return null
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val host = request?.url?.host
                    return !isAllowedNavigationHost(host)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    if (finished.get() || view == null) return
                    val currentUrl = url.orEmpty().lowercase(Locale.ROOT)
                    if (!currentUrl.contains("chosic.com")) return
                    schedule(350L) { injectAutomation(view) }
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: android.webkit.WebResourceError?
                ) {
                    super.onReceivedError(view, request, error)
                    if (request?.isForMainFrame == true && !finished.get()) {
                        val desc = error?.description?.toString().orEmpty()
                        if (desc.contains("ERR_ABORTED", ignoreCase = true) ||
                            (error?.errorCode == ERROR_UNKNOWN && desc.isBlank())
                        ) {
                            return
                        }
                        cleanupAndResume(
                            ChosicFetchResult.Error(
                                message = desc.ifBlank { "Network error loading Chosic." },
                                debugInfo = "code=${error?.errorCode} desc=$desc"
                            )
                        )
                    }
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?
                ): Boolean {
                    val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        detail?.didCrash()
                    } else {
                        null
                    }
                    Log.e(LOG_TAG, "WebView render process gone (didCrash=$didCrash)")
                    AppDiagnostics.warn(
                        "ChosicAS",
                        "Background WebView render process gone (didCrash=$didCrash)",
                        code = "CHOSIC_RENDERER_GONE"
                    )
                    if (usingPersistent) {
                        persistentWebViewRef = null
                        onPersistentRendererCrash?.invoke()
                    }
                    cleanupAndResume(
                        ChosicFetchResult.Error(
                            message = "Web engine restarted while loading Chosic. Tap Retry.",
                            debugInfo = "rendererGone didCrash=$didCrash"
                        )
                    )
                    return true
                }
            }

            // Always reset guard and load fresh Chosic generator page
            view.evaluateJavascript("window.__chosicAutoRunning = false;", null)
            view.loadUrl(CHOSIC_GENERATOR_URL)

            // Backup injection if a slow third-party resource delays onPageFinished
            schedule(4_500L) { injectAutomation(view) }
        } catch (t: Throwable) {
            Log.e(LOG_TAG, "Failed to initialize Chosic WebView", t)
            AppDiagnostics.error(
                "ChosicAS",
                "Failed to initialize Chosic WebView: ${t.message}",
                code = "CHOSIC_INIT_ERR"
            )
            cleanupAndResume(
                ChosicFetchResult.Error(
                    message = "WebView unavailable on this device for Chosic lookup.",
                    debugInfo = t.message.orEmpty()
                )
            )
        }
    }

    /**
     * Shared JavaScript helper defining `extractTracksFromDom()` used by both automatic
     * Chosic automation and the Manual Assist "Extract" button so both extract identically.
     */
    private const val SHARED_TRACK_EXTRACTOR_JS = """
  function norm(s) {
    return (s || '').toLowerCase().replace(/[^a-z0-9\s]+/g, ' ').replace(/\s+/g, ' ').trim();
  }
  function cleanText(s) {
    return (s || '').replace(/\s+/g, ' ').trim();
  }
  function extractCover(root) {
    if (!root) return '';
    var img = root.querySelector('img');
    if (!img) return '';
    var raw = img.getAttribute('data-src') ||
      img.getAttribute('data-lazy-src') ||
      img.getAttribute('data-original') ||
      img.getAttribute('src') ||
      '';
    if (!raw) {
      var srcset = img.getAttribute('srcset') || '';
      if (srcset) raw = srcset.split(',')[0].trim().split(' ')[0];
    }
    raw = (raw || '').trim();
    return (raw.indexOf('http://') === 0 || raw.indexOf('https://') === 0) ? raw : '';
  }
  function splitTitleArtist(rawLine) {
    var s = cleanText(rawLine);
    if (!s) return null;
    var parts = s.split(/\s+[-–—]\s+/);
    if (parts.length >= 2 && parts[0].length > 0 && parts[1].length > 0) {
      return { title: parts[0], artist: parts.slice(1).join(' - ') };
    }
    var byParts = s.split(/\s+by\s+/i);
    if (byParts.length >= 2 && byParts[0].length > 0 && byParts[1].length > 0) {
      return { title: byParts[0], artist: byParts.slice(1).join(' ') };
    }
    return null;
  }
  function extractYoutubeId(root) {
    if (!root) return '';
    var attrs = ['data-youtube-id', 'data-yt-id', 'data-video-id'];
    for (var ai = 0; ai < attrs.length; ai++) {
      var av = (root.getAttribute && root.getAttribute(attrs[ai]) || '').trim();
      if (/^[A-Za-z0-9_-]{11}$/.test(av)) return av;
    }
    var mediaEl = root.querySelector('iframe[src*="youtube.com/embed/"], a[href*="youtube.com/watch"], a[href*="youtu.be/"], [data-youtube-id], [data-video-id]');
    if (mediaEl) {
      for (var aj = 0; aj < attrs.length; aj++) {
        var mav = (mediaEl.getAttribute(attrs[aj]) || '').trim();
        if (/^[A-Za-z0-9_-]{11}$/.test(mav)) return mav;
      }
      var href = mediaEl.getAttribute('src') || mediaEl.getAttribute('href') || '';
      var m = href.match(/(?:embed\/|v=|youtu\.be\/)([A-Za-z0-9_-]{11})/);
      if (m && m[1]) return m[1];
    }
    return '';
  }
  function extractTracksFromDom() {
    var results = [];
    var seen = {};
    var JUNK_TITLES = {
      'preview': 1, 'play': 1, 'save': 1, 'export': 1, 'play on spotify': 1,
      'open in spotify': 1, 'customize': 1, 'generate': 1, 'generate playlist': 1,
      'title': 1, 'artist': 1, 'song': 1, 'track': 1, 'filters': 1, 'reset': 1,
      'popular': 1, 'deep cuts': 1, 'mood': 1, 'filter': 1, 'similar by': 1,
      'last generated': 1, 'login with spotify': 1, 'all': 1
    };

    function addTrack(title, artist, coverUrl, youtubeVideoId) {
      title = cleanText(title);
      artist = cleanText(artist)
        .replace(/^by\s+/i, '')
        .replace(/^[•·\-–—]\s*/, '')
        .replace(/\s*[•·\-–—]\s*(?:19|20)\d{2}\s*$/, '')
        .trim();
      if (!artist && title) {
        var split = splitTitleArtist(title);
        if (split) {
          title = split.title;
          artist = split.artist.replace(/\s*[•·\-–—]\s*(?:19|20)\d{2}\s*$/, '').trim();
        }
      }
      if (!title || title.length > 160) return;
      var lt = title.toLowerCase();
      if (JUNK_TITLES[lt] || /^\d+\s+songs?\b/i.test(lt) || /^similar\s+by/i.test(lt)) return;
      var key = norm(title) + '|' + norm(artist);
      if (key === '|' || seen[key]) return;
      seen[key] = true;
      results.push({
        title: title,
        artist: artist,
        coverUrl: coverUrl || '',
        videoId: youtubeVideoId || ''
      });
    }

    function isIgnoredContainer(el) {
      return !!(el && el.closest('header, nav, footer, .faq, #faq, #form-suggestions, #suggestions, .suggest-list, .ui-autocomplete, .autocomplete-suggestions'));
    }

    // Strategy A: semantic track list rows inside playlist result containers
    var rowSelectors = [
      '#tracks .track-item',
      '#tracks .track-row',
      '#tracks .track',
      '#tracks li',
      '#playlist-results .track',
      '#playlist-tracks .track',
      '.playlist-tracks .track',
      '.playlist-tracks > li',
      '.playlist-tracks > div',
      '.tracks-list .track-item',
      '.tracks-list .track',
      '.track-list .track',
      '.track-list-item',
      '.pl-track',
      '.pl-item',
      '.playlist-item',
      '.song-item',
      '.song-row',
      '.track-card',
      '[data-track-id]',
      '[data-spotify-id]',
      '[data-uri*="spotify:track:"]'
    ];
    for (var s = 0; s < rowSelectors.length; s++) {
      var rows = document.querySelectorAll(rowSelectors[s]);
      for (var i = 0; i < rows.length; i++) {
        var row = rows[i];
        if (isIgnoredContainer(row)) continue;
        var tEl = row.querySelector('.track-name, .song-name, .track-title, .song-title, .title, h3, h4, strong, a[href*="open.spotify.com/track/"]');
        var aEl = row.querySelector('.artist-name, .track-artist, .song-artist, .artist, .artists, .byline, .subtitle, a[href*="open.spotify.com/artist/"]');
        var t = (tEl ? tEl.innerText : '') || row.getAttribute('data-title') || row.getAttribute('data-name') || '';
        var a = (aEl ? aEl.innerText : '') || row.getAttribute('data-artist') || '';
        if (!t || !a) {
          var lines = (row.innerText || '').split('\n').map(cleanText).filter(function(x) {
            return x.length > 0 && !/^\d{1,3}$/.test(x) && !/^\d+:\d{2}$/.test(x) &&
              x.toLowerCase().indexOf('preview') === -1 &&
              x.toLowerCase().indexOf('open in spotify') === -1;
          });
          if (!t && lines.length >= 1) t = lines[0];
          if (!a && lines.length >= 2) {
            for (var li = 0; li < lines.length; li++) {
              if (norm(lines[li]) !== norm(t)) { a = lines[li]; break; }
            }
          }
        }
        if (t) addTrack(t, a, extractCover(row), extractYoutubeId(row));
      }
      if (results.length >= 5) return results;
    }

    // Strategy B: rows containing Spotify track links (resilient to CSS class renames)
    var spLinks = document.querySelectorAll('a[href*="open.spotify.com/track/"]');
    for (var l = 0; l < spLinks.length; l++) {
      var link = spLinks[l];
      if (isIgnoredContainer(link)) continue;
      var container = link.closest('tr, li, .track, .song, .row, [class*="track"], [class*="song"], [class*="item"]') || link.parentElement;
      if (!container) continue;
      var ltEl = container.querySelector('.track-name, .song-name, .track-title, .title, h3, h4, strong');
      var laEl = container.querySelector('.artist-name, .track-artist, .song-artist, .artist, .artists, a[href*="open.spotify.com/artist/"]');
      var titleText = cleanText(ltEl ? ltEl.innerText : link.innerText);
      var artistText = cleanText(laEl ? laEl.innerText : '');
      if (!artistText) {
        var rawLines = (container.innerText || '').split('\n').map(cleanText).filter(function(x) {
          return x.length > 1 && !/^\d{1,3}$/.test(x) && !/^\d+:\d{2}$/.test(x) &&
            x.toLowerCase().indexOf('spotify') === -1 && x.toLowerCase().indexOf('preview') === -1;
        });
        for (var rl = 0; rl < rawLines.length; rl++) {
          if (norm(rawLines[rl]) !== norm(titleText)) {
            artistText = rawLines[rl];
            break;
          }
        }
      }
      if (titleText) addTrack(titleText, artistText, extractCover(container), extractYoutubeId(container));
    }
    if (results.length >= 3) return results;

    // Strategy C: table rows inside main results area
    var trs = document.querySelectorAll('table tbody tr');
    for (var tr = 0; tr < trs.length; tr++) {
      var trow = trs[tr];
      if (isIgnoredContainer(trow)) continue;
      var tds = trow.querySelectorAll('td');
      if (tds.length >= 2) {
        var c0 = cleanText(tds[0].innerText);
        var c1 = cleanText(tds[1].innerText);
        var c2 = tds.length >= 3 ? cleanText(tds[2].innerText) : '';
        if (/^\d{1,3}$/.test(c0) && c1) {
          addTrack(c1, c2, extractCover(trow), extractYoutubeId(trow));
        } else if (c0 && c1) {
          addTrack(c0, c1, extractCover(trow), extractYoutubeId(trow));
        }
      }
    }
    if (results.length >= 3) return results;

    // Strategy D: structured data-artist / data-title elements
    var dataNodes = document.querySelectorAll('[data-artist][data-title], [data-artist][data-name], [data-artist][data-track]');
    for (var d = 0; d < dataNodes.length; d++) {
      var dn = dataNodes[d];
      if (isIgnoredContainer(dn)) continue;
      var dt = dn.getAttribute('data-title') || dn.getAttribute('data-name') || dn.getAttribute('data-track') || '';
      var da = dn.getAttribute('data-artist') || '';
      if (dt) addTrack(dt, da, extractCover(dn), extractYoutubeId(dn));
    }
    if (results.length >= 3) return results;

    // Strategy E: Chosic mobile track cards (thumbnail + bold title + "Artist · YYYY" + action icons)
    var cards = document.querySelectorAll('li, article, div');
    for (var c = 0; c < cards.length; c++) {
      var card = cards[c];
      if (isIgnoredContainer(card) || results.length >= 110) continue;
      var rawText = (card.innerText || '').trim();
      if (rawText.length < 6 || rawText.length > 260) continue;
      if (!/[•·]\s*(?:19|20)\d{2}\b/.test(rawText)) continue;
      if (card.querySelectorAll('img').length > 2) continue;
      if (!card.querySelector('img')) continue;
      // Avoid matching outer wrapper containing multiple year-tagged cards
      var yearMatches = rawText.match(/[•·]\s*(?:19|20)\d{2}\b/g);
      if (yearMatches && yearMatches.length > 1) continue;
      var clines = rawText.split('\n').map(cleanText).filter(function(x) {
        return x.length > 0 && !/^\d+:\d{2}$/.test(x) &&
          x.toLowerCase().indexOf('preview') === -1 &&
          x.toLowerCase().indexOf('open in spotify') === -1;
      });
      if (clines.length >= 2) {
        var yearIdx = -1;
        for (var yi = 0; yi < clines.length; yi++) {
          if (/[•·]\s*(?:19|20)\d{2}\b/.test(clines[yi])) { yearIdx = yi; break; }
        }
        if (yearIdx >= 1) {
          addTrack(clines[yearIdx - 1], clines[yearIdx], extractCover(card), extractYoutubeId(card));
        }
      }
    }

    return results;
  }
    """

    /**
     * Compatibility entry point delegating to [buildChosicAutomationJs].
     */
    fun buildAutomationJs(
        songTitle: String,
        artistName: String
    ): String = buildChosicAutomationJs(songTitle, artistName)

    /**
     * Standalone extractor script used by BOTH Manual Assist's "Extract" button and
     * automatic Chosic generation once `ChosicBridge.onPlaylistRendered()` fires.
     */
    fun buildManualExtractJs(seedLabel: String): String {
        val qLabel = JSONObject.quote(seedLabel)
        return """
(function() {
  var bridge = window.$JS_BRIDGE_NAME;
  if (!bridge) return;
  $SHARED_TRACK_EXTRACTOR_JS
  var results = extractTracksFromDom();
  if (results.length > 0) {
    bridge.onTracksReady(JSON.stringify(results.slice(0, ${ChosicSeedCleaner.MAX_AS_TRACKS})), $qLabel);
  } else {
    bridge.onError('No generated tracks found yet. Select a song and tap Generate first.');
  }
})();
        """.trimIndent()
    }
}
