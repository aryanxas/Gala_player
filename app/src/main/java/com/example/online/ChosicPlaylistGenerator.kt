package com.example.online

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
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
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * Offscreen Android WebView automation engine for https://www.chosic.com/playlist-generator/.
 *
 * Workflow:
 * 1. Loads Chosic Playlist Generator with ad/tracker blocking and render-process containment.
 * 2. Injects JS to input the cleaned "Track Title Artist" seed query and pick the top suggestion.
 * 3. Sets playlist size to 100 tracks and triggers Generate.
 * 4. Polls for populated track DOM nodes, extracts up to 100 (title, artist, coverUrl) items,
 *    deduplicates against the current seed track, and emits results via JavascriptInterface.
 * 5. Reports CAPTCHA/Turnstile, timeouts, daily limits, or DOM errors gracefully without crashing.
 */
object ChosicPlaylistGenerator {

    const val CHOSIC_GENERATOR_URL = "https://www.chosic.com/playlist-generator/"
    const val JS_BRIDGE_NAME = "GalaChosicBridge"
    private const val EXTRACT_TIMEOUT_MS = 45_000L
    private const val DESKTOP_CHROME_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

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

    fun isAllowedNavigationHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val h = host.lowercase(Locale.ROOT)
        return h == "chosic.com" ||
            h.endsWith(".chosic.com") ||
            h.contains("cloudflare.com") ||
            h.contains("recaptcha.net") ||
            h.contains("hcaptcha.com")
    }

    suspend fun generateSimilarPlaylist(
        context: Context,
        seedTitle: String,
        seedArtist: String,
        onProgress: (String) -> Unit = {}
    ): ChosicFetchResult {
        val cleanTitle = ChosicSeedCleaner.cleanTrackTitle(seedTitle)
        val seedQuery = ChosicSeedCleaner.buildSeedQuery(seedTitle, seedArtist)
        if (seedQuery.isBlank()) {
            return ChosicFetchResult.Error("No track metadata available for Chosic seed.")
        }

        val appContext = context.applicationContext
        AppDiagnostics.info(
            "ChosicAS",
            "Starting offscreen Chosic generation for '$seedQuery'",
            code = "CHOSIC_START"
        )
        onProgress("Loading Chosic…")

        val outcome = withTimeoutOrNull(EXTRACT_TIMEOUT_MS) {
            withContext(Dispatchers.Main.immediate) {
                runOffscreenWebView(
                    appContext = appContext,
                    seedQuery = seedQuery,
                    fallbackTitleQuery = cleanTitle,
                    seedTitle = seedTitle,
                    seedArtist = seedArtist,
                    onProgress = onProgress
                )
            }
        }

        return outcome ?: ChosicFetchResult.Timeout(
            "Chosic timed out before returning songs. Tap Retry or open Chosic manually."
        ).also {
            AppDiagnostics.warn("ChosicAS", "Generation timed out for '$seedQuery'", code = "CHOSIC_TIMEOUT")
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun runOffscreenWebView(
        appContext: Context,
        seedQuery: String,
        fallbackTitleQuery: String,
        seedTitle: String,
        seedArtist: String,
        onProgress: (String) -> Unit
    ): ChosicFetchResult = suspendCancellableCoroutine { continuation ->
        val finished = AtomicBoolean(false)
        val automationInjected = AtomicBoolean(false)
        val handler = Handler(Looper.getMainLooper())
        var webView: WebView? = null
        var retryInjectRunnable: Runnable? = null

        fun cleanupAndResume(result: ChosicFetchResult) {
            if (!finished.compareAndSet(false, true)) return
            retryInjectRunnable?.let { handler.removeCallbacks(it) }
            retryInjectRunnable = null
            val view = webView
            webView = null
            if (view != null) {
                runCatching {
                    view.stopLoading()
                    view.removeJavascriptInterface(JS_BRIDGE_NAME)
                    view.loadUrl("about:blank")
                    view.clearHistory()
                    view.removeAllViews()
                    view.destroy()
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

        val bridge = object {
            @JavascriptInterface
            fun onTracksReady(tracksJson: String, seedMatchedLabel: String) {
                handler.post {
                    if (finished.get()) return@post
                    val candidates = ChosicSeedCleaner.parseChosicCandidatesJson(tracksJson)
                    val tracks = ChosicSeedCleaner.buildAsTracks(
                        candidates = candidates,
                        seedTitle = seedTitle,
                        seedArtist = seedArtist,
                        limit = ChosicSeedCleaner.MAX_AS_TRACKS
                    )
                    if (tracks.isEmpty()) {
                        AppDiagnostics.warn(
                            "ChosicAS",
                            "Chosic DOM returned 0 usable tracks after dedup (raw=${candidates.size})",
                            code = "CHOSIC_EMPTY"
                        )
                        cleanupAndResume(
                            ChosicFetchResult.Error(
                                "Chosic returned no usable songs. Tap Retry or open Chosic manually."
                            )
                        )
                    } else {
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
            fun onCaptchaDetected(reason: String) {
                handler.post {
                    if (finished.get()) return@post
                    val cleanReason = reason.trim().ifBlank {
                        "Verification required by Chosic."
                    }
                    AppDiagnostics.warn("ChosicAS", "CAPTCHA detected: $cleanReason", code = "CHOSIC_CAPTCHA")
                    cleanupAndResume(ChosicFetchResult.CaptchaRequired(cleanReason))
                }
            }

            @JavascriptInterface
            fun onError(message: String) {
                handler.post {
                    if (finished.get()) return@post
                    val cleanMsg = message.trim().ifBlank {
                        "Could not generate similar songs on Chosic."
                    }
                    AppDiagnostics.warn("ChosicAS", "JS automation error: $cleanMsg", code = "CHOSIC_ERR")
                    cleanupAndResume(ChosicFetchResult.Error(cleanMsg))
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
                userAgentString = DESKTOP_CHROME_UA
            }

            view.addJavascriptInterface(bridge, JS_BRIDGE_NAME)

            view.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val host = request?.url?.host
                    if (isBlockedResourceHost(host)) {
                        return WebResourceResponse(
                            "text/plain",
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

                    if (automationInjected.compareAndSet(false, true)) {
                        val js = buildAutomationJs(
                            seedQuery = seedQuery,
                            fallbackTitleQuery = fallbackTitleQuery,
                            targetSize = ChosicSeedCleaner.MAX_AS_TRACKS
                        )
                        val r = Runnable {
                            if (!finished.get()) {
                                runCatching { view.evaluateJavascript(js, null) }
                            }
                        }
                        retryInjectRunnable = r
                        handler.postDelayed(r, 850L)
                    }
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: android.webkit.WebResourceError?
                ) {
                    super.onReceivedError(view, request, error)
                    if (request?.isForMainFrame == true && !finished.get()) {
                        val desc = error?.description?.toString()?.takeIf { it.isNotBlank() }
                            ?: "Network error loading Chosic."
                        cleanupAndResume(ChosicFetchResult.Error(desc))
                    }
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?
                ): Boolean {
                    AppDiagnostics.warn(
                        "ChosicAS",
                        "Offscreen WebView render process gone (didCrash=${detail?.didCrash()})",
                        code = "CHOSIC_RENDERER_GONE"
                    )
                    cleanupAndResume(
                        ChosicFetchResult.Error("Web engine restarted while loading Chosic. Tap Retry.")
                    )
                    return true
                }
            }

            view.loadUrl(CHOSIC_GENERATOR_URL)
        } catch (t: Throwable) {
            AppDiagnostics.error(
                "ChosicAS",
                "Failed to initialize Chosic WebView: ${t.message}",
                code = "CHOSIC_INIT_ERR"
            )
            cleanupAndResume(
                ChosicFetchResult.Error("WebView unavailable on this device for Chosic lookup.")
            )
        }
    }

    /**
     * Generates the multi-stage DOM automation script injected into Chosic Playlist Generator.
     * Supports both classic Chosic IDs and resilient semantic fallbacks across DOM updates.
     */
    fun buildAutomationJs(
        seedQuery: String,
        fallbackTitleQuery: String,
        targetSize: Int = ChosicSeedCleaner.MAX_AS_TRACKS
    ): String {
        val qPrimary = JSONObject.quote(seedQuery)
        val qFallback = JSONObject.quote(fallbackTitleQuery)
        return """
(function() {
  if (window.__galaChosicActive) return;
  window.__galaChosicActive = true;

  var bridge = window.$JS_BRIDGE_NAME;
  if (!bridge) return;

  var PRIMARY_QUERY = $qPrimary;
  var FALLBACK_QUERY = $qFallback;
  var TARGET_SIZE = $targetSize;
  var activeQuery = PRIMARY_QUERY;
  var triedFallback = false;
  var stage = 'SEARCH_INPUT';
  var stageTicks = 0;
  var lastTrackCount = 0;
  var stableTicks = 0;
  var matchedSeedLabel = '';
  var totalTicks = 0;
  var MAX_TOTAL_TICKS = 90; // ~45s at 500ms interval

  function progress(msg) {
    try { bridge.onProgress(msg); } catch (e) {}
  }

  function fail(msg) {
    window.__galaChosicActive = false;
    try { bridge.onError(msg); } catch (e) {}
  }

  function captcha(msg) {
    window.__galaChosicActive = false;
    try { bridge.onCaptchaDetected(msg); } catch (e) {}
  }

  function emitTracks(tracks) {
    window.__galaChosicActive = false;
    try {
      bridge.onTracksReady(JSON.stringify(tracks.slice(0, TARGET_SIZE)), matchedSeedLabel || activeQuery);
    } catch (e) {
      fail('Failed to send extracted songs back to app.');
    }
  }

  function isVisible(el) {
    if (!el) return false;
    var style = window.getComputedStyle(el);
    if (!style || style.display === 'none' || style.visibility === 'hidden' || parseFloat(style.opacity || '1') === 0) {
      return false;
    }
    var r = el.getBoundingClientRect();
    return r.width > 0 && r.height > 0;
  }

  function norm(s) {
    return (s || '').toLowerCase().replace(/[^a-z0-9\s]+/g, ' ').replace(/\s+/g, ' ').trim();
  }

  function setNativeInputValue(input, value) {
    try {
      var proto = window.HTMLInputElement && window.HTMLInputElement.prototype;
      var setter = proto && Object.getOwnPropertyDescriptor(proto, 'value');
      if (setter && setter.set) {
        setter.set.call(input, value);
      } else {
        input.value = value;
      }
    } catch (e) {
      input.value = value;
    }
    input.focus();
    ['input', 'keydown', 'keyup', 'change'].forEach(function(type) {
      try {
        var ev;
        if (type === 'keydown' || type === 'keyup') {
          ev = new KeyboardEvent(type, { bubbles: true, cancelable: true, key: 'a' });
        } else {
          ev = new Event(type, { bubbles: true, cancelable: true });
        }
        input.dispatchEvent(ev);
      } catch (e) {}
    });
  }

  function fireClick(el) {
    if (!el) return;
    ['pointerdown', 'mousedown', 'pointerup', 'mouseup', 'click'].forEach(function(type) {
      try {
        var EvCtor = type.indexOf('pointer') === 0 && window.PointerEvent ? PointerEvent : MouseEvent;
        el.dispatchEvent(new EvCtor(type, { bubbles: true, cancelable: true, view: window }));
      } catch (e) {}
    });
    try { if (typeof el.click === 'function') el.click(); } catch (e) {}
  }

  function detectCaptchaOrChallenge() {
    var title = (document.title || '').toLowerCase();
    if (title.indexOf('just a moment') !== -1 || title.indexOf('attention required') !== -1) {
      return 'Chosic requested browser verification (Cloudflare).';
    }
    var challengeEl = document.querySelector(
      '#challenge-form, #cf-challenge-running, .cf-turnstile, iframe[src*="challenges.cloudflare"], iframe[src*="recaptcha"], iframe[src*="hcaptcha"]'
    );
    if (challengeEl && isVisible(challengeEl)) {
      return 'Chosic requested CAPTCHA verification.';
    }
    var bodyText = (document.body && document.body.innerText || '').slice(0, 1200).toLowerCase();
    if (bodyText.indexOf('verify you are human') !== -1 || bodyText.indexOf('checking your browser') !== -1) {
      return 'Chosic requested human verification.';
    }
    return null;
  }

  function detectBlockingRateLimit() {
    var alerts = document.querySelectorAll('[role="alert"], .error-message, .limit-reached, .modal.show, .modal[style*="block"], .toast, .alert-danger, .alert-warning');
    for (var i = 0; i < alerts.length; i++) {
      var el = alerts[i];
      if (!isVisible(el)) continue;
      if (el.closest('footer, .faq, #faq, [class*="faq"]')) continue;
      var t = (el.innerText || '').toLowerCase();
      if (t.indexOf('limit') !== -1 || t.indexOf('5 playlists') !== -1 || t.indexOf('too many requests') !== -1 || t.indexOf('try again later') !== -1) {
        return (el.innerText || '').trim().slice(0, 140);
      }
    }
    return null;
  }

  function ensureSongCategory() {
    var candidates = document.querySelectorAll('button, a, li, label, [role="tab"], [role="radio"]');
    for (var i = 0; i < candidates.length; i++) {
      var el = candidates[i];
      if (el.closest('header, nav, footer, .faq')) continue;
      var txt = (el.innerText || '').trim().toLowerCase();
      if (txt === 'song' && isVisible(el)) {
        fireClick(el);
        return;
      }
    }
  }

  function findSearchInput() {
    var selectors = [
      '#search-word',
      '#autocomplete-input',
      '#track-search',
      'input[name="search-word"]',
      'input[name*="search" i]',
      'input[placeholder*="song" i]',
      'input[placeholder*="track" i]',
      'input[placeholder*="seed" i]',
      'input[placeholder*="search" i]',
      'input[type="search"]'
    ];
    for (var i = 0; i < selectors.length; i++) {
      var el = document.querySelector(selectors[i]);
      if (el && isVisible(el) && !el.closest('header, nav, footer')) return el;
    }
    var inputs = document.querySelectorAll('input[type="text"], input:not([type])');
    for (var j = 0; j < inputs.length; j++) {
      var inp = inputs[j];
      if (!inp.closest('header, nav, footer') && isVisible(inp) && !inp.disabled && !inp.readOnly) {
        return inp;
      }
    }
    return null;
  }

  function findSuggestions(inputEl) {
    var selectors = [
      '#form-suggestions li',
      '#form-suggestions .suggestion',
      '#form-suggestions a',
      '#form-suggestions button',
      '#form-suggestions > div',
      '#suggestions li',
      '#suggestions > div',
      '.ui-autocomplete li',
      '.autocomplete-suggestions .autocomplete-suggestion',
      '.autocomplete-suggestion',
      '.search-suggestions li',
      '.search-suggestions > div',
      '.search-results .result',
      '.search-results li',
      '[role="listbox"] [role="option"]',
      '.dropdown-menu.show .dropdown-item',
      '.tt-suggestion'
    ];
    var found = [];
    for (var i = 0; i < selectors.length; i++) {
      var list = document.querySelectorAll(selectors[i]);
      for (var k = 0; k < list.length; k++) {
        var item = list[k];
        if (!isVisible(item)) continue;
        if (item.closest('header, nav, footer, .faq')) continue;
        var text = (item.innerText || '').trim();
        if (text.length >= 2 && text.length <= 220) {
          found.push(item);
        }
      }
      if (found.length > 0) return found;
    }
    // Fallback: inspect visible sibling container near input
    if (inputEl && inputEl.parentElement) {
      var parent = inputEl.parentElement;
      for (var depth = 0; depth < 3 && parent; depth++) {
        var rows = parent.querySelectorAll('ul li, [role="option"], [data-id], [data-spotify-id], .item');
        for (var r = 0; r < rows.length; r++) {
          var row = rows[r];
          if (isVisible(row) && row !== inputEl && !row.contains(inputEl)) {
            var rt = (row.innerText || '').trim();
            if (rt.length >= 3 && rt.length <= 220) found.push(row);
          }
        }
        if (found.length > 0) return found;
        parent = parent.parentElement;
      }
    }
    return found;
  }

  function pickBestSuggestion(items, query) {
    var tokens = norm(query).split(' ').filter(function(w) { return w.length >= 2; });
    var best = items[0];
    var bestScore = -999;
    for (var i = 0; i < Math.min(items.length, 10); i++) {
      var el = items[i];
      var txt = norm(el.innerText || '');
      if (!txt) continue;
      var score = (10 - i); // prefer top results on tie
      for (var t = 0; t < tokens.length; t++) {
        if (txt.indexOf(tokens[t]) !== -1) score += 15;
      }
      if (el.querySelector('img')) score += 4;
      if (score > bestScore) {
        bestScore = score;
        best = el;
      }
    }
    return best;
  }

  function setPlaylistSizeTo100() {
    // Open "Customize" panel if hidden
    var toggles = document.querySelectorAll('button, a, summary, div[role="button"], span');
    for (var i = 0; i < toggles.length; i++) {
      var tg = toggles[i];
      if (tg.closest('header, nav, footer, .faq')) continue;
      var label = (tg.innerText || '').trim().toLowerCase();
      if (label === 'customize' || label === 'options' || label === 'options+') {
        var expanded = tg.getAttribute('aria-expanded');
        if (expanded === 'false' || !hasVisibleSize100Control()) {
          fireClick(tg);
        }
        break;
      }
    }

    // Strategy 1: <select> with option 100
    var selects = document.querySelectorAll('select');
    for (var s = 0; s < selects.length; s++) {
      var sel = selects[s];
      if (sel.closest('header, nav, footer, .faq')) continue;
      for (var o = 0; o < sel.options.length; o++) {
        var opt = sel.options[o];
        if (opt.value === String(TARGET_SIZE) || (opt.text || '').trim() === String(TARGET_SIZE)) {
          sel.value = opt.value;
          sel.dispatchEvent(new Event('input', { bubbles: true }));
          sel.dispatchEvent(new Event('change', { bubbles: true }));
          return true;
        }
      }
    }

    // Strategy 2: radio / checkbox / range / number input
    var numInputs = document.querySelectorAll('input[type="radio"], input[type="number"], input[type="range"]');
    for (var n = 0; n < numInputs.length; n++) {
      var ni = numInputs[n];
      if (ni.closest('header, nav, footer, .faq')) continue;
      if (ni.type === 'radio' && String(ni.value) === String(TARGET_SIZE)) {
        fireClick(ni);
        return true;
      }
      if ((ni.type === 'number' || ni.type === 'range') &&
          (String(ni.max) === '100' || (ni.id + ' ' + ni.name).toLowerCase().match(/limit|count|track|size|num/))) {
        ni.value = String(TARGET_SIZE);
        ni.dispatchEvent(new Event('input', { bubbles: true }));
        ni.dispatchEvent(new Event('change', { bubbles: true }));
        return true;
      }
    }

    // Strategy 3: clickable pill/button/label/li reading "100"
    var btns = document.querySelectorAll('button, a, label, li, span, div[role="radio"]');
    for (var b = 0; b < btns.length; b++) {
      var el = btns[b];
      if (el.closest('header, nav, footer, .faq')) continue;
      if ((el.innerText || '').trim() === String(TARGET_SIZE) && isVisible(el)) {
        var ctx = (el.parentElement && el.parentElement.innerText || '').toLowerCase();
        if (ctx.indexOf('25') !== -1 || ctx.indexOf('50') !== -1 || ctx.indexOf('75') !== -1 || ctx.indexOf('track') !== -1) {
          fireClick(el);
          return true;
        }
      }
    }
    return false;
  }

  function hasVisibleSize100Control() {
    var els = document.querySelectorAll('button, label, option, input[value="100"], span');
    for (var i = 0; i < els.length; i++) {
      var el = els[i];
      if (el.closest('header, nav, footer, .faq')) continue;
      if (((el.innerText || '').trim() === '100' || el.value === '100') && isVisible(el)) {
        return true;
      }
    }
    return false;
  }

  function findAndClickGenerate() {
    var candidates = document.querySelectorAll('#generate-btn, #generate, button.generate, input[type="submit"], button, a[role="button"], .btn');
    for (var i = 0; i < candidates.length; i++) {
      var el = candidates[i];
      if (el.closest('header, nav, footer, .faq')) continue;
      if (!isVisible(el) || el.disabled) continue;
      var txt = norm(el.innerText || el.value || '');
      if (txt === 'generate' || txt === 'generate playlist' || txt === 'find similar songs' ||
          el.id === 'generate-btn' || el.id === 'generate') {
        fireClick(el);
        return true;
      }
    }
    return false;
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
    if (raw.indexOf('http://') === 0 || raw.indexOf('https://') === 0) return raw;
    return '';
  }

  function cleanText(s) {
    return (s || '').replace(/\s+/g, ' ').trim();
  }

  function extractTracksFromDom() {
    var results = [];
    var seen = {};

    function addTrack(title, artist, coverUrl) {
      title = cleanText(title);
      artist = cleanText(artist).replace(/^by\s+/i, '').replace(/^[•·\-–—]\s*/, '');
      if (!title || title.length > 160) return;
      var lt = title.toLowerCase();
      if (lt === 'preview' || lt === 'save' || lt === 'export' || lt === 'play on spotify' ||
          lt === 'customize' || lt === 'generate' || lt === 'title' || lt === 'artist') return;
      var key = norm(title) + '|' + norm(artist);
      if (key === '|' || seen[key]) return;
      seen[key] = true;
      results.push({ title: title, artist: artist, coverUrl: coverUrl || '' });
    }

    // Strategy A: semantic track list rows inside playlist result containers
    var rowSelectors = [
      '#tracks .track-item',
      '#tracks .track-row',
      '#tracks .track',
      '#playlist-results .track',
      '#playlist-tracks .track',
      '.playlist-tracks .track',
      '.playlist-tracks > li',
      '.tracks-list .track-item',
      '.tracks-list .track',
      '.track-list-item',
      '.pl-track',
      '[data-track-id]',
      '[data-spotify-id]'
    ];
    for (var s = 0; s < rowSelectors.length; s++) {
      var rows = document.querySelectorAll(rowSelectors[s]);
      for (var i = 0; i < rows.length; i++) {
        var row = rows[i];
        if (row.closest('header, nav, footer, .faq, #form-suggestions, #suggestions, .ui-autocomplete')) continue;
        var tEl = row.querySelector('.track-name, .song-name, .track-title, .song-title, .title, h3, h4, strong, a[href*="open.spotify.com/track/"]');
        var aEl = row.querySelector('.artist-name, .track-artist, .song-artist, .artist, .artists, .byline, .subtitle, a[href*="open.spotify.com/artist/"]');
        var t = tEl ? tEl.innerText : '';
        var a = aEl ? aEl.innerText : '';
        if (!t) {
          var lines = (row.innerText || '').split('\n').map(cleanText).filter(function(x) { return x.length > 0 && !/^\d{1,3}$/.test(x); });
          if (lines.length >= 2) {
            t = lines[0];
            a = lines[1];
          }
        }
        if (t) addTrack(t, a, extractCover(row));
      }
      if (results.length >= 5) return results;
    }

    // Strategy B: rows containing Spotify track links (super resilient to CSS class renames)
    var spLinks = document.querySelectorAll('a[href*="open.spotify.com/track/"]');
    for (var l = 0; l < spLinks.length; l++) {
      var link = spLinks[l];
      if (link.closest('header, nav, footer, .faq, #form-suggestions, #suggestions')) continue;
      var container = link.closest('tr, li, .track, .song, .row, [class*="track"], [class*="song"], [class*="item"]') || link.parentElement;
      if (!container) continue;
      var ltEl = container.querySelector('.track-name, .song-name, .title, h3, h4, strong');
      var laEl = container.querySelector('.artist-name, .track-artist, .artist, .artists, a[href*="open.spotify.com/artist/"]');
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
      if (titleText) addTrack(titleText, artistText, extractCover(container));
    }
    if (results.length >= 3) return results;

    // Strategy C: table rows inside main results area
    var trs = document.querySelectorAll('table tbody tr');
    for (var tr = 0; tr < trs.length; tr++) {
      var trow = trs[tr];
      if (trow.closest('header, nav, footer, .faq')) continue;
      var tds = trow.querySelectorAll('td');
      if (tds.length >= 2) {
        var c0 = cleanText(tds[0].innerText);
        var c1 = cleanText(tds[1].innerText);
        var c2 = tds.length >= 3 ? cleanText(tds[2].innerText) : '';
        if (/^\d{1,3}$/.test(c0) && c1) {
          addTrack(c1, c2, extractCover(trow));
        } else if (c0 && c1) {
          addTrack(c0, c1, extractCover(trow));
        }
      }
    }

    return results;
  }

  function tick() {
    totalTicks++;
    if (totalTicks > MAX_TOTAL_TICKS) {
      var partial = extractTracksFromDom();
      if (partial.length > 0) {
        emitTracks(partial);
      } else {
        fail('Timed out waiting for Chosic results. Tap Retry or open Chosic manually.');
      }
      return;
    }

    var cap = detectCaptchaOrChallenge();
    if (cap) {
      captcha(cap);
      return;
    }

    var existing = extractTracksFromDom();
    if (stage === 'WAIT_RESULTS') {
      var rateErr = detectBlockingRateLimit();
      if (rateErr && existing.length === 0) {
        fail(rateErr);
        return;
      }
      if (existing.length >= 90) {
        progress('Loaded ' + existing.length + ' similar songs…');
        emitTracks(existing);
        return;
      }
      if (existing.length > 0) {
        if (existing.length === lastTrackCount) {
          stableTicks++;
          if ((existing.length >= 10 && stableTicks >= 4) || stableTicks >= 8) {
            emitTracks(existing);
            return;
          }
        } else {
          lastTrackCount = existing.length;
          stableTicks = 0;
          progress('Extracting similar songs… (' + existing.length + ' found)');
        }
      } else if (stageTicks > 24) {
        fail('Chosic did not return similar songs for this track. Try opening Chosic manually.');
        return;
      }
      stageTicks++;
      setTimeout(tick, 500);
      return;
    }

    if (stage === 'SEARCH_INPUT') {
      ensureSongCategory();
      var input = findSearchInput();
      if (input) {
        progress('Searching "' + activeQuery + '"…');
        setNativeInputValue(input, activeQuery);
        stage = 'WAIT_SUGGESTION';
        stageTicks = 0;
      } else if (stageTicks > 18) {
        fail('Could not locate Chosic search box (page layout may have changed).');
        return;
      }
      stageTicks++;
      setTimeout(tick, 500);
      return;
    }

    if (stage === 'WAIT_SUGGESTION') {
      var inp = findSearchInput();
      var suggestions = findSuggestions(inp);
      if (suggestions.length > 0) {
        var top = pickBestSuggestion(suggestions, activeQuery);
        matchedSeedLabel = cleanText(top.innerText || activeQuery).slice(0, 80);
        progress('Selected top match…');
        fireClick(top);
        stage = 'CONFIGURE_AND_GENERATE';
        stageTicks = 0;
      } else if (stageTicks >= 10 && !triedFallback && FALLBACK_QUERY && norm(FALLBACK_QUERY) !== norm(activeQuery)) {
        triedFallback = true;
        activeQuery = FALLBACK_QUERY;
        if (inp) {
          progress('Retrying with "' + activeQuery + '"…');
          setNativeInputValue(inp, activeQuery);
        }
        stageTicks = 0;
      } else if (stageTicks >= 18) {
        fail('No matching song suggestion found on Chosic for "' + activeQuery + '".');
        return;
      }
      stageTicks++;
      setTimeout(tick, 500);
      return;
    }

    if (stage === 'CONFIGURE_AND_GENERATE') {
      if (stageTicks === 0) {
        progress('Setting playlist size to 100…');
        setPlaylistSizeTo100();
      } else if (stageTicks === 2) {
        progress('Generating ~100 similar songs…');
        var clicked = findAndClickGenerate();
        if (clicked) {
          stage = 'WAIT_RESULTS';
          stageTicks = 0;
        }
      } else if (stageTicks > 10) {
        var retryClick = findAndClickGenerate();
        if (retryClick || extractTracksFromDom().length > 0) {
          stage = 'WAIT_RESULTS';
          stageTicks = 0;
        } else {
          fail('Could not trigger Generate on Chosic. Try opening Chosic manually.');
          return;
        }
      }
      stageTicks++;
      setTimeout(tick, 500);
      return;
    }
  }

  setTimeout(tick, 250);
})();
        """.trimIndent()
    }

    /**
     * Standalone extractor script for the interactive Chosic WebView fallback dialog.
     * Extracts whatever generated tracks are currently rendered on the page and sends them to Kotlin.
     */
    fun buildManualExtractJs(seedLabel: String): String {
        val qLabel = JSONObject.quote(seedLabel)
        return """
(function() {
  var bridge = window.$JS_BRIDGE_NAME;
  if (!bridge) return;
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
    var raw = img.getAttribute('data-src') || img.getAttribute('data-lazy-src') || img.getAttribute('src') || '';
    raw = (raw || '').trim();
    return (raw.indexOf('http://') === 0 || raw.indexOf('https://') === 0) ? raw : '';
  }
  var results = [];
  var seen = {};
  function addTrack(title, artist, coverUrl) {
    title = cleanText(title);
    artist = cleanText(artist).replace(/^by\s+/i, '').replace(/^[•·\-–—]\s*/, '');
    if (!title || title.length > 160) return;
    var lt = title.toLowerCase();
    if (lt === 'preview' || lt === 'save' || lt === 'export' || lt === 'play on spotify' ||
        lt === 'customize' || lt === 'generate' || lt === 'title' || lt === 'artist') return;
    var key = norm(title) + '|' + norm(artist);
    if (key === '|' || seen[key]) return;
    seen[key] = true;
    results.push({ title: title, artist: artist, coverUrl: coverUrl || '' });
  }
  var selectors = [
    '#tracks .track-item', '#tracks .track-row', '#tracks .track',
    '#playlist-results .track', '.playlist-tracks .track', '.playlist-tracks > li',
    '.tracks-list .track-item', '.tracks-list .track', '.track-list-item',
    '.pl-track', '[data-track-id]', '[data-spotify-id]'
  ];
  for (var s = 0; s < selectors.length && results.length < 5; s++) {
    var rows = document.querySelectorAll(selectors[s]);
    for (var i = 0; i < rows.length; i++) {
      var row = rows[i];
      if (row.closest('header, nav, footer, .faq, #form-suggestions, #suggestions')) continue;
      var tEl = row.querySelector('.track-name, .song-name, .track-title, .song-title, .title, h3, h4, strong, a[href*="open.spotify.com/track/"]');
      var aEl = row.querySelector('.artist-name, .track-artist, .song-artist, .artist, .artists, .byline, .subtitle, a[href*="open.spotify.com/artist/"]');
      var t = tEl ? tEl.innerText : '';
      var a = aEl ? aEl.innerText : '';
      if (!t) {
        var lines = (row.innerText || '').split('\n').map(cleanText).filter(function(x) { return x.length > 0 && !/^\d{1,3}$/.test(x); });
        if (lines.length >= 2) { t = lines[0]; a = lines[1]; }
      }
      if (t) addTrack(t, a, extractCover(row));
    }
  }
  if (results.length < 3) {
    var spLinks = document.querySelectorAll('a[href*="open.spotify.com/track/"]');
    for (var l = 0; l < spLinks.length; l++) {
      var link = spLinks[l];
      if (link.closest('header, nav, footer, .faq, #form-suggestions, #suggestions')) continue;
      var container = link.closest('tr, li, .track, .song, .row, [class*="track"], [class*="song"], [class*="item"]') || link.parentElement;
      if (!container) continue;
      var ltEl = container.querySelector('.track-name, .song-name, .title, h3, h4, strong');
      var laEl = container.querySelector('.artist-name, .track-artist, .artist, .artists, a[href*="open.spotify.com/artist/"]');
      var titleText = cleanText(ltEl ? ltEl.innerText : link.innerText);
      var artistText = cleanText(laEl ? laEl.innerText : '');
      if (titleText) addTrack(titleText, artistText, extractCover(container));
    }
  }
  if (results.length > 0) {
    bridge.onTracksReady(JSON.stringify(results.slice(0, ${ChosicSeedCleaner.MAX_AS_TRACKS})), $qLabel);
  } else {
    bridge.onError('No generated tracks found yet. Select a song and tap Generate first.');
  }
})();
        """.trimIndent()
    }
}
