package com.example.ui.components

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.youtube.YouTubeMusicRepository
import com.example.data.youtube.YouTubeSessionStore
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.viewmodel.WebPlayerCommand
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.collectLatest

/**
 * Hybrid YouTube WebView player used automatically whenever NewPipeExtractor hits LOGIN_REQUIRED,
 * bot verification, or cloud/emulator IP blocks.
 *
 * Uses the YouTube IFrame Player API first with live JS state syncing (play/pause/seek/volume/
 * progress/ended). If the video owner disables iframe embedding (error 101/150/152), it
 * automatically loads the mobile YouTube watch page inside the same authenticated WebView so
 * playback continues seamlessly inside Gala Player.
 */
@SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
@Composable
fun HybridYouTubeWebPlayer(
    videoId: String,
    initialVolume: Int,
    commands: SharedFlow<WebPlayerCommand>,
    onReady: () -> Unit,
    onStateChanged: (isPlaying: Boolean, isBuffering: Boolean, isEnded: Boolean) -> Unit,
    onProgress: (positionSec: Float, durationSec: Float) -> Unit,
    onFatalError: (String) -> Unit,
    onRendererExhausted: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loadedVideoId by remember { mutableStateOf("") }
    var usingWatchFallback by remember { mutableStateOf(false) }
    var retriedError150ForId by remember { mutableStateOf("") }
    var rendererDeathCount by remember { mutableStateOf(0) }
    var lastProgressMs by remember { mutableStateOf(0L) }
    var showSpinner by remember { mutableStateOf(true) }

    val latestOnReady by rememberUpdatedState(onReady)
    val latestOnStateChanged by rememberUpdatedState(onStateChanged)
    val latestOnProgress by rememberUpdatedState(onProgress)
    val latestOnFatalError by rememberUpdatedState(onFatalError)
    val latestOnRendererExhausted by rememberUpdatedState(onRendererExhausted)
    val latestInitialVolume by rememberUpdatedState(initialVolume)

    fun loadWatchPageFallback(wv: WebView, id: String) {
        if (!YouTubeMusicRepository.isValidVideoId(id)) return
        usingWatchFallback = true
        showSpinner = true
        wv.loadUrl("https://m.youtube.com/watch?v=$id")
    }

    fun loadIframeEmbed(wv: WebView, id: String) {
        if (!YouTubeMusicRepository.isValidVideoId(id)) return
        usingWatchFallback = false
        showSpinner = true
        loadedVideoId = id
        val html = buildYouTubeIframeHtml(id, latestInitialVolume.coerceIn(0, 100))
        wv.loadDataWithBaseURL(
            "https://www.youtube.com",
            html,
            "text/html",
            "UTF-8",
            null
        )
    }

    LaunchedEffect(commands, webViewRef, usingWatchFallback) {
        commands.collectLatest { cmd ->
            val wv = webViewRef ?: return@collectLatest
            val js = if (usingWatchFallback) {
                when (cmd) {
                    WebPlayerCommand.Play -> "(function(){var v=document.querySelector('video');if(v){v.play().catch(function(){});}})();"
                    WebPlayerCommand.Pause -> "(function(){var v=document.querySelector('video');if(v){v.pause();}})();"
                    is WebPlayerCommand.SeekTo -> "(function(){var v=document.querySelector('video');if(v){v.currentTime=${cmd.seconds.coerceAtLeast(0f)};}})();"
                    is WebPlayerCommand.SetVolume -> "(function(){var v=document.querySelector('video');if(v){v.volume=${(cmd.volume.coerceIn(0, 100) / 100f)};v.muted=${cmd.volume == 0};}})();"
                }
            } else {
                when (cmd) {
                    WebPlayerCommand.Play -> "window.__galaPlay && window.__galaPlay();"
                    WebPlayerCommand.Pause -> "window.__galaPause && window.__galaPause();"
                    is WebPlayerCommand.SeekTo -> "window.__galaSeek && window.__galaSeek(${cmd.seconds.coerceAtLeast(0f)});"
                    is WebPlayerCommand.SetVolume -> "window.__galaSetVolume && window.__galaSetVolume(${cmd.volume.coerceIn(0, 100)});"
                }
            }
            mainHandler.post {
                runCatching { wv.evaluateJavascript(js, null) }
            }
        }
    }

    LaunchedEffect(videoId, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (videoId.isNotBlank() && videoId != loadedVideoId) {
            loadIframeEmbed(wv, videoId)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    setBackgroundColor(android.graphics.Color.BLACK)
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        databaseEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        allowFileAccess = false
                        allowContentAccess = false
                        javaScriptCanOpenWindowsAutomatically = false
                        setSupportMultipleWindows(false)
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        cacheMode = WebSettings.LOAD_DEFAULT
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        val ua = userAgentString
                        if (ua.contains("; wv")) {
                            userAgentString = ua.replace("; wv", "")
                        }
                    }

                    runCatching {
                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        cm.setAcceptThirdPartyCookies(this, true)
                    }

                    addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun onPlayerReady() {
                                mainHandler.post {
                                    showSpinner = false
                                    latestOnReady()
                                }
                            }

                            @JavascriptInterface
                            fun onPlayerState(state: Int) {
                                mainHandler.post {
                                    when (state) {
                                        1 -> { // PLAYING
                                            showSpinner = false
                                            latestOnStateChanged(true, false, false)
                                        }
                                        2 -> { // PAUSED
                                            showSpinner = false
                                            latestOnStateChanged(false, false, false)
                                        }
                                        3 -> { // BUFFERING
                                            showSpinner = true
                                            latestOnStateChanged(false, true, false)
                                        }
                                        0 -> { // ENDED
                                            showSpinner = false
                                            latestOnStateChanged(false, false, true)
                                        }
                                        else -> Unit
                                    }
                                }
                            }

                            @JavascriptInterface
                            fun onPlayerProgress(posSec: Float, durSec: Float) {
                                val now = System.currentTimeMillis()
                                // Debounce JS bridge progress updates to <= 4/sec (250ms minimum interval)
                                if (now - lastProgressMs < 250L) return
                                lastProgressMs = now
                                mainHandler.post {
                                    latestOnProgress(
                                        posSec.coerceAtLeast(0f),
                                        durSec.coerceAtLeast(0f)
                                    )
                                }
                            }

                            @JavascriptInterface
                            fun onEmbedError(errorCode: Int) {
                                mainHandler.post {
                                    val activeId = loadedVideoId.ifBlank { videoId }
                                    // Retry once on IFrame error 150 before switching to m.youtube.com
                                    if (!usingWatchFallback && errorCode == 150 && retriedError150ForId != activeId) {
                                        retriedError150ForId = activeId
                                        loadIframeEmbed(this@apply, activeId)
                                    } else if (!usingWatchFallback && (errorCode == 101 || errorCode == 150 || errorCode == 152 || errorCode == 153)) {
                                        loadWatchPageFallback(this@apply, activeId)
                                    } else if (errorCode == 100 || errorCode == 2) {
                                        showSpinner = false
                                        latestOnFatalError("This track is unavailable on YouTube right now.")
                                    } else if (!usingWatchFallback) {
                                        loadWatchPageFallback(this@apply, activeId)
                                    }
                                }
                            }
                        },
                        "GalaYtBridge"
                    )

                    webChromeClient = WebChromeClient()

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val uri = request?.url ?: return true
                            if (!uri.scheme.equals("https", ignoreCase = true)) return true
                            val host = uri.host.orEmpty()
                            return !YouTubeSessionStore.isYouTubeHost(host) &&
                                !host.endsWith("google.com", ignoreCase = true)
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (view == null || !usingWatchFallback) return
                            val host = runCatching { Uri.parse(url.orEmpty()).host }.getOrNull()
                            if (!YouTubeSessionStore.isYouTubeHost(host)) return
                            showSpinner = false
                            latestOnReady()
                            view.evaluateJavascript(WATCH_PAGE_BRIDGE_JS, null)
                        }

                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: RenderProcessGoneDetail?
                        ): Boolean {
                            webViewRef = null
                            showSpinner = false
                            rendererDeathCount++
                            if (rendererDeathCount >= 3) {
                                latestOnRendererExhausted()
                            } else {
                                latestOnFatalError("Web player reset unexpectedly. Tap Retry to continue.")
                            }
                            return true
                        }
                    }

                    webViewRef = this
                    if (videoId.isNotBlank()) {
                        loadIframeEmbed(this, videoId)
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("yt_hybrid_webview")
        )

        if (showSpinner) {
            CircularProgressIndicator(
                color = atm.primary,
                strokeWidth = 2.5.dp,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val wv = webViewRef
            webViewRef = null
            if (wv != null) {
                runCatching {
                    wv.onPause()
                    wv.stopLoading()
                    wv.webViewClient = WebViewClient()
                    wv.webChromeClient = null
                    wv.removeJavascriptInterface("GalaYtBridge")
                    wv.removeAllViews()
                }
                mainHandler.postDelayed({
                    runCatching { wv.destroy() }
                }, 350L)
            }
        }
    }
}

private fun buildYouTubeIframeHtml(videoId: String, initialVolume: Int): String {
    val safeId = videoId.replace(Regex("[^a-zA-Z0-9_-]"), "")
    return """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
          <style>
            html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #000; overflow: hidden; }
            #player { position: absolute; top: 0; left: 0; width: 100%; height: 100%; }
          </style>
        </head>
        <body>
          <div id="player"></div>
          <script>
            var tag = document.createElement('script');
            tag.src = 'https://www.youtube.com/iframe_api';
            document.head.appendChild(tag);

            var player = null;
            var timer = null;

            function startTicker() {
              if (timer) return;
              timer = setInterval(function() {
                try {
                  if (player && typeof player.getCurrentTime === 'function') {
                    var pos = player.getCurrentTime() || 0;
                    var dur = player.getDuration() || 0;
                    window.GalaYtBridge && window.GalaYtBridge.onPlayerProgress(pos, dur);
                  }
                } catch (e) {}
              }, 500);
            }

            function onYouTubeIframeAPIReady() {
              player = new YT.Player('player', {
                videoId: '$safeId',
                playerVars: {
                  autoplay: 1,
                  playsinline: 1,
                  controls: 1,
                  rel: 0,
                  modestbranding: 1,
                  fs: 0,
                  enablejsapi: 1,
                  origin: 'https://www.youtube.com'
                },
                events: {
                  onReady: function(e) {
                    try { e.target.setVolume($initialVolume); } catch (err) {}
                    try { e.target.playVideo(); } catch (err) {}
                    window.GalaYtBridge && window.GalaYtBridge.onPlayerReady();
                    startTicker();
                  },
                  onStateChange: function(e) {
                    window.GalaYtBridge && window.GalaYtBridge.onPlayerState(e.data);
                    if (e.data === 1) startTicker();
                  },
                  onError: function(e) {
                    window.GalaYtBridge && window.GalaYtBridge.onEmbedError(e.data);
                  }
                }
              });
            }

            window.__galaPlay = function() { try { player && player.playVideo(); } catch (e) {} };
            window.__galaPause = function() { try { player && player.pauseVideo(); } catch (e) {} };
            window.__galaSeek = function(sec) { try { player && player.seekTo(sec, true); } catch (e) {} };
            window.__galaSetVolume = function(v) {
              try {
                if (!player) return;
                player.setVolume(v);
                if (v <= 0) player.mute(); else player.unMute();
              } catch (e) {}
            };
          </script>
        </body>
        </html>
    """.trimIndent()
}

private val WATCH_PAGE_BRIDGE_JS = """
    (function() {
      if (window.__galaWatchAttached) return;
      window.__galaWatchAttached = true;

      function attach() {
        var v = document.querySelector('video');
        if (!v) return false;
        v.playsInline = true;
        v.play().catch(function(){});
        v.addEventListener('play', function() {
          window.GalaYtBridge && window.GalaYtBridge.onPlayerState(1);
        });
        v.addEventListener('pause', function() {
          window.GalaYtBridge && window.GalaYtBridge.onPlayerState(2);
        });
        v.addEventListener('waiting', function() {
          window.GalaYtBridge && window.GalaYtBridge.onPlayerState(3);
        });
        v.addEventListener('ended', function() {
          window.GalaYtBridge && window.GalaYtBridge.onPlayerState(0);
        });
        setInterval(function() {
          try {
            var cur = document.querySelector('video');
            if (cur) {
              window.GalaYtBridge && window.GalaYtBridge.onPlayerProgress(cur.currentTime || 0, cur.duration || 0);
            }
          } catch (e) {}
        }, 500);
        return true;
      }

      if (!attach()) {
        var tries = 0;
        var iv = setInterval(function() {
          tries++;
          if (attach() || tries > 20) clearInterval(iv);
        }, 400);
      }
    })();
""".trimIndent()
