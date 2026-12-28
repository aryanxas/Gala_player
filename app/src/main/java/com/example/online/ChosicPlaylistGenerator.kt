package com.example.online

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.widget.FrameLayout
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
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
import java.lang.ref.WeakReference
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * Offscreen Android WebView automation engine for https://www.chosic.com/playlist-generator/.
 *
 * Workflow:
 * 1. Loads Chosic Playlist Generator in a measured/laid-out offscreen WebView (so getBoundingClientRect
 *    and visibility checks behave identically to a visible browser) with cookies and ad/tracker blocking.
 * 2. Injects JS to input the cleaned "Track Title Artist" seed query and pick the top suggestion.
 * 3. Expands Customize/Options if needed, sets playlist size to 100 tracks, and triggers Generate.
 * 4. Polls for populated track DOM nodes, extracts up to 100 (title, artist, coverUrl) items,
 *    deduplicates against the current seed track, and emits results via JavascriptInterface.
 * 5. Reports CAPTCHA/Turnstile, timeouts, daily limits, or DOM errors gracefully without crashing.
 */
object ChosicPlaylistGenerator {

    @Volatile
    private var hostContainerRef: WeakReference<ViewGroup>? = null

    fun attachHostContainer(container: ViewGroup) {
        hostContainerRef = WeakReference(container)
    }

    fun detachHostContainer(container: ViewGroup) {
        if (hostContainerRef?.get() === container) {
            hostContainerRef = null
        }
    }

    const val CHOSIC_GENERATOR_URL = "https://www.chosic.com/playlist-generator/"
    const val JS_BRIDGE_NAME = "GalaChosicBridge"
    private const val EXTRACT_TIMEOUT_MS = 55_000L
    private const val OFFSCREEN_WIDTH_PX = 1080
    private const val OFFSCREEN_HEIGHT_PX = 2400
    private const val MOBILE_CHROME_UA =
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

    private const val MAX_TRACKS_JSON_CHARS = 512_000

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
        val cleanTitle = ChosicSeedCleaner.cleanTrackTitle(seedTitle)
        val queryVariants = ChosicSeedCleaner.buildSeedQueryVariants(seedTitle, seedArtist)
        val seedQuery = queryVariants.firstOrNull()
            ?: ChosicSeedCleaner.buildSeedQuery(seedTitle, seedArtist)
        if (seedQuery.isBlank()) {
            return ChosicFetchResult.Error("No track metadata available for Chosic seed.")
        }

        val appContext = context.applicationContext
        AppDiagnostics.info(
            "ChosicAS",
            "Starting offscreen Chosic generation for '$seedQuery' (${queryVariants.size} variants)",
            code = "CHOSIC_START"
        )
        onProgress("Loading Chosic…")

        val outcome = withTimeoutOrNull(EXTRACT_TIMEOUT_MS) {
            withContext(Dispatchers.Main.immediate) {
                runOffscreenWebView(
                    appContext = appContext,
                    seedQuery = seedQuery,
                    fallbackTitleQuery = cleanTitle,
                    queryVariants = queryVariants,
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
        queryVariants: List<String>,
        seedTitle: String,
        seedArtist: String,
        onProgress: (String) -> Unit
    ): ChosicFetchResult = suspendCancellableCoroutine { continuation ->
        val finished = AtomicBoolean(false)
        val handler = Handler(Looper.getMainLooper())
        var webView: WebView? = null
        val pendingRunnables = mutableListOf<Runnable>()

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
                    view.removeJavascriptInterface(JS_BRIDGE_NAME)
                    view.onPause()
                    view.loadUrl("about:blank")
                    view.clearHistory()
                    (view.parent as? ViewGroup)?.removeView(view)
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
                if (finished.get()) return
                if (tracksJson.length > MAX_TRACKS_JSON_CHARS) {
                    handler.post {
                        if (finished.get()) return@post
                        AppDiagnostics.warn("ChosicAS", "Oversized JSON payload rejected (${tracksJson.length} chars)", code = "CHOSIC_PAYLOAD_TOO_LARGE")
                        cleanupAndResume(ChosicFetchResult.Error("Chosic returned an unexpectedly large response."))
                    }
                    return
                }
                // JavascriptInterface runs on WebView's background JavaBridge thread, so parse off Main.
                val candidates = runCatching { ChosicSeedCleaner.parseChosicCandidatesJson(tracksJson) }.getOrDefault(emptyList())
                val tracks = runCatching {
                    ChosicSeedCleaner.buildAsTracks(
                        candidates = candidates,
                        seedTitle = seedTitle,
                        seedArtist = seedArtist,
                        limit = ChosicSeedCleaner.MAX_AS_TRACKS
                    )
                }.getOrDefault(emptyList())
                handler.post {
                    if (finished.get()) return@post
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

        val automationJs = buildAutomationJs(
            seedQuery = seedQuery,
            fallbackTitleQuery = fallbackTitleQuery,
            targetSize = ChosicSeedCleaner.MAX_AS_TRACKS,
            queryVariants = queryVariants
        )

        fun injectAutomation(targetView: WebView?) {
            if (finished.get() || targetView == null) return
            val url = targetView.url.orEmpty().lowercase(Locale.ROOT)
            if (!url.contains("chosic.com")) return
            runCatching { targetView.evaluateJavascript(automationJs, null) }
        }

        try {
            val view = WebView(appContext)
            webView = view

            runCatching {
                val cookieManager = CookieManager.getInstance()
                cookieManager.setAcceptCookie(true)
                cookieManager.setAcceptThirdPartyCookies(view, true)
            }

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
                userAgentString = MOBILE_CHROME_UA
            }

            // Attach invisibly to the live Activity window when available so Chromium does not
            // throttle timers, focus events, autocomplete AJAX, or Cloudflare checks.
            val host = hostContainerRef?.get()?.takeIf { it.isAttachedToWindow }
            if (host != null) {
                val width = host.width.takeIf { it >= 360 } ?: OFFSCREEN_WIDTH_PX
                val height = host.height.takeIf { it >= 640 } ?: OFFSCREEN_HEIGHT_PX
                view.alpha = 0f
                view.translationX = -10_000f
                view.isClickable = false
                view.isFocusable = false
                view.isFocusableInTouchMode = false
                view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                host.addView(view, FrameLayout.LayoutParams(width, height))
            } else {
                view.measure(
                    View.MeasureSpec.makeMeasureSpec(OFFSCREEN_WIDTH_PX, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(OFFSCREEN_HEIGHT_PX, View.MeasureSpec.EXACTLY)
                )
                view.layout(0, 0, OFFSCREEN_WIDTH_PX, OFFSCREEN_HEIGHT_PX)
            }
            view.onResume()
            view.resumeTimers()

            view.addJavascriptInterface(bridge, JS_BRIDGE_NAME)

            view.webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                    if (consoleMessage != null && consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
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

                    // Allow re-injection if Cloudflare or Chosic reloads the document;
                    // the script itself guards against running twice via window.__galaChosicActive.
                    schedule(700L) { injectAutomation(view) }
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: android.webkit.WebResourceError?
                ) {
                    super.onReceivedError(view, request, error)
                    if (request?.isForMainFrame == true && !finished.get()) {
                        val desc = error?.description?.toString().orEmpty()
                        // Ignore transient aborts caused by redirects/reloads
                        if (desc.contains("ERR_ABORTED", ignoreCase = true) ||
                            error?.errorCode == ERROR_UNKNOWN && desc.isBlank()
                        ) {
                            return
                        }
                        cleanupAndResume(
                            ChosicFetchResult.Error(
                                desc.ifBlank { "Network error loading Chosic." }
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
                    AppDiagnostics.warn(
                        "ChosicAS",
                        "Offscreen WebView render process gone (didCrash=$didCrash)",
                        code = "CHOSIC_RENDERER_GONE"
                    )
                    cleanupAndResume(
                        ChosicFetchResult.Error("Web engine restarted while loading Chosic. Tap Retry.")
                    )
                    return true
                }
            }

            view.loadUrl(CHOSIC_GENERATOR_URL)

            // Backup injection if a slow third-party resource delays onPageFinished
            schedule(5_500L) { injectAutomation(view) }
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
     * Shared JavaScript helper defining `extractTracksFromDom()` used by both offscreen
     * automation and the manual fallback dialog so both extract identically across Chosic layouts.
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
     * Generates the multi-stage DOM automation script injected into Chosic Playlist Generator.
     * Supports both classic Chosic IDs and resilient semantic fallbacks across DOM updates.
     */
    fun buildAutomationJs(
        seedQuery: String,
        fallbackTitleQuery: String,
        targetSize: Int = ChosicSeedCleaner.MAX_AS_TRACKS,
        queryVariants: List<String> = listOf(seedQuery, fallbackTitleQuery)
    ): String {
        val mergedVariants = LinkedHashSet<String>()
        if (seedQuery.isNotBlank()) mergedVariants.add(seedQuery.trim())
        queryVariants.forEach { v ->
            val trimmed = v.trim()
            if (trimmed.length >= 2) mergedVariants.add(trimmed)
        }
        if (fallbackTitleQuery.isNotBlank()) mergedVariants.add(fallbackTitleQuery.trim())
        val variantsJson = org.json.JSONArray(mergedVariants.take(5).toList()).toString()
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
  var QUERY_VARIANTS = $variantsJson;
  if (!QUERY_VARIANTS || QUERY_VARIANTS.length === 0) {
    QUERY_VARIANTS = [PRIMARY_QUERY];
  }
  var TARGET_SIZE = $targetSize;
  var variantIndex = 0;
  var activeQuery = QUERY_VARIANTS[0] || PRIMARY_QUERY;
  var songTabClicked = false;
  var customizeOpened = false;
  var sizeConfigured = false;
  var generateClicked = false;
  var consentDismissed = false;
  var preGenerateCount = 0;
  var stage = 'SEARCH_INPUT';
  var stageTicks = 0;
  var lastTrackCount = 0;
  var stableTicks = 0;
  var matchedSeedLabel = '';
  var totalTicks = 0;
  var MAX_TOTAL_TICKS = 105; // ~52s at 500ms interval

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

  $SHARED_TRACK_EXTRACTOR_JS

  function isVisible(el) {
    if (!el) return false;
    var style = window.getComputedStyle(el);
    if (!style || style.display === 'none' || style.visibility === 'hidden' || parseFloat(style.opacity || '1') === 0) {
      return false;
    }
    var r = el.getBoundingClientRect();
    if (r.width > 0 && r.height > 0) return true;
    if (el.offsetWidth > 0 || el.offsetHeight > 0) return true;
    return (window.innerWidth === 0 || window.innerHeight === 0) && el.offsetParent !== null;
  }

  function setNativeInputValue(input, value) {
    try { input.focus(); } catch (e) {}
    try {
      var proto = window.HTMLInputElement && window.HTMLInputElement.prototype;
      var setter = proto && Object.getOwnPropertyDescriptor(proto, 'value');
      if (setter && setter.set) {
        setter.set.call(input, '');
        setter.set.call(input, value);
      } else {
        input.value = value;
      }
    } catch (e) {
      input.value = value;
    }
    var lastChar = value.length > 0 ? value.charAt(value.length - 1) : 'a';
    try {
      input.dispatchEvent(new KeyboardEvent('keydown', { bubbles: true, cancelable: true, key: lastChar }));
    } catch (e) {}
    try {
      if (typeof InputEvent === 'function') {
        input.dispatchEvent(new InputEvent('input', { bubbles: true, cancelable: true, inputType: 'insertText', data: value }));
      } else {
        input.dispatchEvent(new Event('input', { bubbles: true, cancelable: true }));
      }
    } catch (e) {
      try { input.dispatchEvent(new Event('input', { bubbles: true, cancelable: true })); } catch (e2) {}
    }
    try {
      input.dispatchEvent(new KeyboardEvent('keyup', { bubbles: true, cancelable: true, key: lastChar }));
      input.dispatchEvent(new Event('change', { bubbles: true, cancelable: true }));
    } catch (e) {}
    try {
      if (window.jQuery) {
        window.jQuery(input).val(value).trigger('input').trigger('keyup');
      }
    } catch (e) {}
  }

  function fireClick(el) {
    if (!el) return;
    ['pointerdown', 'mousedown', 'pointerup', 'mouseup'].forEach(function(type) {
      try {
        var EvCtor = type.indexOf('pointer') === 0 && window.PointerEvent ? PointerEvent : MouseEvent;
        el.dispatchEvent(new EvCtor(type, { bubbles: true, cancelable: true, view: window }));
      } catch (e) {}
    });
    try {
      if (typeof el.click === 'function') {
        el.click();
      } else {
        el.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true, view: window }));
      }
    } catch (e) {}
  }

  function dismissConsentBannerIfNeeded() {
    if (consentDismissed) return;
    var btns = document.querySelectorAll('#qc-cmp2-ui button, .cc-dismiss, .cc-allow, [id*="consent"] button, [class*="consent"] button, [class*="cookie"] button');
    for (var i = 0; i < btns.length; i++) {
      var b = btns[i];
      if (!isVisible(b)) continue;
      var t = norm(b.innerText || '');
      if (t === 'agree' || t === 'accept' || t === 'accept all' || t === 'i agree' || t === 'got it' || t === 'allow all') {
        consentDismissed = true;
        fireClick(b);
        return;
      }
    }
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

  function detectBlockingError() {
    var alerts = document.querySelectorAll('[role="alert"], .error-message, .limit-reached, .modal.show, .modal[style*="block"], .toast, .alert-danger, .alert-warning, .error');
    for (var i = 0; i < alerts.length; i++) {
      var el = alerts[i];
      if (!isVisible(el)) continue;
      if (el.closest('footer, .faq, #faq, [class*="faq"]')) continue;
      var t = (el.innerText || '').toLowerCase();
      if (t.indexOf('limit') !== -1 || t.indexOf('5 playlists') !== -1 ||
          t.indexOf('too many requests') !== -1 || t.indexOf('try again later') !== -1 ||
          t.indexOf('please select a song') !== -1 || t.indexOf('no tracks found') !== -1 ||
          t.indexOf('something went wrong') !== -1) {
        return cleanText(el.innerText || '').slice(0, 140);
      }
    }
    return null;
  }

  function ensureSongCategory() {
    if (songTabClicked) return;
    // On Chosic's real mobile layout, "Song" is a <select> dropdown (defaults to Song).
    // Never click generic buttons/links labeled "Song" which can disrupt the form.
    var selects = document.querySelectorAll('select');
    for (var i = 0; i < selects.length; i++) {
      var sel = selects[i];
      if (sel.closest('header, nav, footer, .faq')) continue;
      for (var o = 0; o < sel.options.length; o++) {
        var txt = cleanText(sel.options[o].text || '').toLowerCase();
        if (txt === 'song' || txt === 'songs') {
          songTabClicked = true;
          if (sel.selectedIndex !== o) {
            sel.value = sel.options[o].value;
            sel.dispatchEvent(new Event('change', { bubbles: true }));
          }
          return;
        }
      }
    }
  }

  function isExcludedInput(inp) {
    if (!inp || inp.disabled || inp.readOnly) return true;
    var type = (inp.getAttribute('type') || 'text').toLowerCase();
    if (type === 'email' || type === 'hidden' || type === 'password' ||
        type === 'checkbox' || type === 'radio' || type === 'number' || type === 'range' || type === 'submit') {
      return true;
    }
    var meta = ((inp.name || '') + ' ' + (inp.id || '') + ' ' + (inp.placeholder || '')).toLowerCase();
    return /email|newsletter|subscribe|comment|login|password|coupon/.test(meta);
  }

  function findSearchInput() {
    var selectors = [
      '#search-word',
      '#autocomplete-input',
      '#track-search',
      'input[name="search-word"]',
      'input[placeholder*="song" i]',
      'input[placeholder*="track" i]',
      'input[placeholder*="seed" i]',
      'input[placeholder*="artist" i]',
      'input[name*="search" i]',
      'input[placeholder*="search" i]',
      'input[type="search"]'
    ];
    for (var i = 0; i < selectors.length; i++) {
      var el = document.querySelector(selectors[i]);
      if (el && !isExcludedInput(el) && isVisible(el) && !el.closest('header, nav, footer')) return el;
    }
    var inputs = document.querySelectorAll('input[type="text"], input:not([type])');
    for (var j = 0; j < inputs.length; j++) {
      var inp = inputs[j];
      if (!isExcludedInput(inp) && !inp.closest('header, nav, footer') && isVisible(inp)) {
        return inp;
      }
    }
    return null;
  }

  function isPlaceholderSuggestion(text) {
    var l = norm(text);
    if (!l || l.length < 2) return true;
    return l.indexOf('no results') !== -1 ||
      l.indexOf('nothing found') !== -1 ||
      l.indexOf('no match') !== -1 ||
      l === 'loading' ||
      l.indexOf('loading ') === 0 ||
      l.indexOf('searching') !== -1 ||
      l.indexOf('type to search') !== -1 ||
      l.indexOf('enter a song') !== -1 ||
      l === 'see all' ||
      l.indexOf('see all ') === 0 ||
      l === 'show more' ||
      l === 'view all' ||
      l.indexOf('more results') !== -1 ||
      l.indexOf('search for ') === 0;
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
      '.suggest-list li',
      '.suggest-list > div',
      '.ui-autocomplete li',
      '.autocomplete-suggestions .autocomplete-suggestion',
      '.autocomplete-suggestion',
      '.autocomplete-items > div',
      '.search-suggestions li',
      '.search-suggestions > div',
      '.search-results .result',
      '.search-results li',
      '.track-suggestion',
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
        var text = cleanText(item.innerText || '');
        if (text.length >= 2 && text.length <= 220 && !isPlaceholderSuggestion(text)) {
          found.push(item);
        }
      }
      if (found.length > 0) return found;
    }
    // Fallback: inspect visible sibling container near input
    if (inputEl && inputEl.parentElement) {
      var parent = inputEl.parentElement;
      for (var depth = 0; depth < 4 && parent; depth++) {
        var rows = parent.querySelectorAll('ul li, [role="option"], [data-id], [data-spotify-id], .item, [data-type="track"]');
        for (var r = 0; r < rows.length; r++) {
          var row = rows[r];
          if (isVisible(row) && row !== inputEl && !row.contains(inputEl)) {
            var rt = cleanText(row.innerText || '');
            if (rt.length >= 3 && rt.length <= 220 && !isPlaceholderSuggestion(rt)) {
              found.push(row);
            }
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

  function hasVisibleSize100Control() {
    var els = document.querySelectorAll('button, label, option, input[value="100"], span, select');
    for (var i = 0; i < els.length; i++) {
      var el = els[i];
      if (el.closest('header, nav, footer, .faq')) continue;
      if (el.tagName === 'SELECT') {
        for (var o = 0; o < el.options.length; o++) {
          if (el.options[o].value === '100' || cleanText(el.options[o].text) === '100') {
            if (isVisible(el)) return true;
          }
        }
      } else if (((el.innerText || '').trim() === '100' || el.value === '100') && isVisible(el)) {
        return true;
      }
    }
    return false;
  }

  function openCustomizeIfNeeded() {
    if (customizeOpened || hasVisibleSize100Control()) return false;
    var toggles = document.querySelectorAll('button, a, summary, div[role="button"], span');
    for (var i = 0; i < toggles.length; i++) {
      var tg = toggles[i];
      if (tg.closest('header, nav, footer, .faq')) continue;
      var label = cleanText(tg.innerText || '').toLowerCase();
      if (label === 'customize' || label === 'options' || label === 'options+' || label === 'filters') {
        customizeOpened = true;
        fireClick(tg);
        return true;
      }
    }
    return false;
  }

  function setPlaylistSizeTo100() {
    // Strategy 1: <select> with option 100
    var selects = document.querySelectorAll('select');
    for (var s = 0; s < selects.length; s++) {
      var sel = selects[s];
      if (sel.closest('header, nav, footer, .faq')) continue;
      for (var o = 0; o < sel.options.length; o++) {
        var opt = sel.options[o];
        if (opt.value === String(TARGET_SIZE) || cleanText(opt.text || '') === String(TARGET_SIZE)) {
          sel.value = opt.value;
          sel.dispatchEvent(new Event('input', { bubbles: true }));
          sel.dispatchEvent(new Event('change', { bubbles: true }));
          return true;
        }
      }
    }

    // Strategy 2: radio / range / number input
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
      if (cleanText(el.innerText || '') === String(TARGET_SIZE) && isVisible(el)) {
        var ctx = (el.parentElement && el.parentElement.innerText || '').toLowerCase();
        if (ctx.indexOf('25') !== -1 || ctx.indexOf('50') !== -1 || ctx.indexOf('75') !== -1 || ctx.indexOf('track') !== -1) {
          fireClick(el);
          return true;
        }
      }
    }
    return false;
  }

  function findAndClickGenerate() {
    var candidates = document.querySelectorAll('#generate-btn, #generate, button.generate, .generate-button, input[type="submit"], button[type="submit"], button, a[role="button"], .btn');
    for (var i = 0; i < candidates.length; i++) {
      var el = candidates[i];
      if (el.closest('header, nav, footer, .faq')) continue;
      if (!isVisible(el) || el.disabled) continue;
      var txt = norm(el.innerText || el.value || '');
      if (el.id === 'generate-btn' || el.id === 'generate' ||
          txt === 'generate' || txt === 'generate playlist' ||
          txt.indexOf('generate') === 0 ||
          txt === 'find similar songs' || txt.indexOf('find similar') === 0 ||
          txt === 'create playlist') {
        fireClick(el);
        return true;
      }
    }
    return false;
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
      var blockErr = detectBlockingError();
      if (blockErr && existing.length === 0) {
        fail(blockErr);
        return;
      }
      if (existing.length >= 90) {
        progress('Loaded ' + existing.length + ' similar songs…');
        emitTracks(existing);
        return;
      }
      // Wait past the single seed header card shown with a spinner before the 100 songs populate
      if (existing.length >= 2) {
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
      } else if (stageTicks > 36) {
        fail('Chosic did not return similar songs for this track. Try opening Chosic manually.');
        return;
      }
      stageTicks++;
      setTimeout(tick, 500);
      return;
    }

    if (stage === 'SEARCH_INPUT') {
      dismissConsentBannerIfNeeded();
      ensureSongCategory();
      var input = findSearchInput();
      if (input) {
        progress('Searching "' + activeQuery + '"…');
        setNativeInputValue(input, activeQuery);
        stage = 'WAIT_SUGGESTION';
        stageTicks = 0;
      } else if (stageTicks > 20) {
        fail('Could not locate Chosic search box (page layout may have changed).');
        return;
      }
      stageTicks++;
      setTimeout(tick, 500);
      return;
    }

    if (stage === 'WAIT_SUGGESTION') {
      dismissConsentBannerIfNeeded();
      var inp = findSearchInput();
      var suggestions = findSuggestions(inp);
      if (suggestions.length > 0) {
        var top = pickBestSuggestion(suggestions, activeQuery);
        matchedSeedLabel = cleanText(top.innerText || activeQuery).slice(0, 80);
        preGenerateCount = existing.length;
        progress('Selected top match…');
        var innerTarget = top.querySelector && top.querySelector('a, button');
        if (innerTarget && innerTarget !== top && isVisible(innerTarget)) {
          fireClick(innerTarget);
        } else {
          fireClick(top);
        }
        stage = 'CONFIGURE_AND_GENERATE';
        stageTicks = 0;
      } else if (stageTicks >= 8 && variantIndex + 1 < QUERY_VARIANTS.length) {
        variantIndex++;
        activeQuery = QUERY_VARIANTS[variantIndex];
        if (inp) {
          progress('Retrying with "' + activeQuery + '"…');
          setNativeInputValue(inp, activeQuery);
        }
        stageTicks = 0;
      } else if (stageTicks >= 16) {
        fail('No matching song suggestion found on Chosic for "' + activeQuery + '".');
        return;
      }
      stageTicks++;
      setTimeout(tick, 500);
      return;
    }

    if (stage === 'CONFIGURE_AND_GENERATE') {
      // Only treat existing tracks as auto-generated results if the count grew after selection.
      if (existing.length > preGenerateCount + 2) {
        stage = 'WAIT_RESULTS';
        stageTicks = 0;
      } else if (stageTicks >= 1) {
        if (!generateClicked) {
          progress('Generating 100 similar songs…');
        }
        if (findAndClickGenerate()) {
          generateClicked = true;
          stage = 'WAIT_RESULTS';
          stageTicks = 0;
        } else if (stageTicks >= 3 && existing.length >= 5) {
          stage = 'WAIT_RESULTS';
          stageTicks = 0;
        } else if (stageTicks > 14) {
          fail('Could not trigger Generate on Chosic. Try opening Chosic manually.');
          return;
        }
      }
      stageTicks++;
      setTimeout(tick, 500);
      return;
    }
  }

  setTimeout(tick, 300);
})();
        """.trimIndent()
    }

    /**
     * Standalone extractor script for the interactive Chosic WebView fallback dialog.
     * Uses the same multi-strategy DOM extractor as offscreen automation.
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
