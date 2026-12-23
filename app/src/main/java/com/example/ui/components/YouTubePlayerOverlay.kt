package com.example.ui.components

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeMute
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.data.youtube.YouTubeMusicRepository
import com.example.data.youtube.YouTubePlaylistItem
import com.example.data.youtube.YouTubeRepeatMode
import com.example.data.youtube.YouTubeTrack
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.isBorderless
import com.example.ui.theme.trackBackground
import com.example.ui.viewmodel.YouTubePlayerCommand
import com.example.ui.viewmodel.YouTubeRelatedState
import kotlinx.coroutines.flow.SharedFlow
import org.json.JSONObject

private enum class YouTubeOverlayTab(val label: String) {
    RELATED("Related"),
    QUEUE("Queue")
}

private class YouTubeIframeBridge(
    private val onReady: () -> Unit,
    private val onState: (Int) -> Unit,
    private val onProgress: (Float, Float) -> Unit,
    private val onError: (Int) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onPlayerReady() {
        mainHandler.post { onReady() }
    }

    @JavascriptInterface
    fun onStateChange(state: Int) {
        mainHandler.post { onState(state) }
    }

    @JavascriptInterface
    fun onTimeUpdate(positionSec: Double, durationSec: Double) {
        mainHandler.post { onProgress(positionSec.toFloat(), durationSec.toFloat()) }
    }

    @JavascriptInterface
    fun onPlayerError(code: Int) {
        mainHandler.post { onError(code) }
    }
}

private fun buildYouTubePlayerHtml(initialVideoId: String, appOrigin: String): String {
    val safeId = JSONObject.quote(initialVideoId)
    val safeOrigin = JSONObject.quote(appOrigin)
    return """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
          <meta name="referrer" content="strict-origin-when-cross-origin">
          <style>
            * { margin: 0; padding: 0; box-sizing: border-box; }
            html, body { width: 100%; height: 100%; background: #000000; overflow: hidden; }
            #player, iframe { position: absolute; inset: 0; width: 100%; height: 100%; border: 0; }
          </style>
        </head>
        <body>
          <div id="player"></div>
          <script>
            var tag = document.createElement('script');
            tag.src = "https://www.youtube.com/iframe_api";
            var firstScriptTag = document.getElementsByTagName('script')[0];
            firstScriptTag.parentNode.insertBefore(tag, firstScriptTag);

            var player = null;
            var progressTimer = null;
            var initialVideoId = $safeId;
            var appOrigin = $safeOrigin;

            function onYouTubeIframeAPIReady() {
              player = new YT.Player('player', {
                height: '100%',
                width: '100%',
                videoId: initialVideoId,
                playerVars: {
                  'playsinline': 1,
                  'controls': 1,
                  'rel': 0,
                  'modestbranding': 1,
                  'enablejsapi': 1,
                  'origin': appOrigin,
                  'widget_referrer': appOrigin
                },
                events: {
                  'onReady': onPlayerReady,
                  'onStateChange': onPlayerStateChange,
                  'onError': onPlayerError
                }
              });
              try {
                var iframe = player.getIframe ? player.getIframe() : document.querySelector('#player iframe');
                if (iframe) {
                  iframe.setAttribute('referrerpolicy', 'strict-origin-when-cross-origin');
                  iframe.setAttribute('allow', 'autoplay; encrypted-media; picture-in-picture');
                }
              } catch (e) {}
            }

            function onPlayerReady() {
              if (window.YouTubeBridge) {
                window.YouTubeBridge.onPlayerReady();
              }
              if (progressTimer) clearInterval(progressTimer);
              progressTimer = setInterval(function() {
                if (player && typeof player.getCurrentTime === 'function' && window.YouTubeBridge) {
                  var pos = player.getCurrentTime() || 0;
                  var dur = player.getDuration() || 0;
                  window.YouTubeBridge.onTimeUpdate(pos, dur);
                }
              }, 500);
            }

            function onPlayerStateChange(event) {
              if (window.YouTubeBridge) {
                window.YouTubeBridge.onStateChange(event.data);
              }
            }

            function onPlayerError(event) {
              if (window.YouTubeBridge) {
                window.YouTubeBridge.onPlayerError(event.data);
              }
            }

            window.galaLoadVideo = function(videoId, autoPlay) {
              if (!player || typeof player.loadVideoById !== 'function') return;
              if (autoPlay) player.loadVideoById(videoId);
              else player.cueVideoById(videoId);
            };
            window.galaPlay = function() {
              if (player && typeof player.playVideo === 'function') player.playVideo();
            };
            window.galaPause = function() {
              if (player && typeof player.pauseVideo === 'function') player.pauseVideo();
            };
            window.galaSeek = function(sec) {
              if (player && typeof player.seekTo === 'function') player.seekTo(sec, true);
            };
            window.galaVolume = function(vol) {
              if (player && typeof player.setVolume === 'function') {
                player.setVolume(vol);
                if (vol === 0 && typeof player.mute === 'function') player.mute();
                else if (typeof player.unMute === 'function') player.unMute();
              }
            };
            window.galaStop = function() {
              if (player && typeof player.stopVideo === 'function') player.stopVideo();
            };
          </script>
        </body>
        </html>
    """.trimIndent()
}

/**
 * Compliant official YouTube IFrame Player with a single persistent WebView so playback
 * continues seamlessly when collapsing between the full sheet and the docked mini-bar.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubePlayerHost(
    currentTrack: YouTubeTrack?,
    queue: List<YouTubeTrack>,
    currentIndex: Int,
    relatedState: YouTubeRelatedState,
    isExpanded: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    positionSec: Float,
    durationSec: Float,
    volume: Int,
    shuffleEnabled: Boolean,
    repeatMode: YouTubeRepeatMode,
    embedError: String?,
    playerCommands: SharedFlow<YouTubePlayerCommand>,
    bottomBarClearance: Dp,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    onCloseAndClear: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Float) -> Unit,
    onVolumeChange: (Int) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onPlayTrackNow: (YouTubeTrack, List<YouTubeTrack>) -> Unit,
    onPlayNext: (YouTubeTrack) -> Unit,
    onAddToQueue: (YouTubeTrack) -> Unit,
    onJumpToQueueIndex: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onRetryEmbed: () -> Unit,
    onBridgeReady: () -> Unit,
    onBridgeStateChanged: (Int) -> Unit,
    onBridgeProgress: (Float, Float) -> Unit,
    onBridgeError: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (currentTrack == null) return

    val atm = LocalGalaAtmosphere.current
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    BackHandler(enabled = isExpanded) {
        onCollapse()
    }

    var activeTab by remember { mutableStateOf(YouTubeOverlayTab.RELATED) }
    var isSeeking by remember { mutableStateOf(false) }
    var seekDraft by remember { mutableFloatStateOf(0f) }

    // Single persistent WebView initialized with app package origin to satisfy YouTube embed security (Error 152/153)
    val initialVideoId = remember { currentTrack.videoId }
    val appOrigin = remember(context) { "https://${context.packageName}" }
    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            val defaultUa = settings.userAgentString
            if (defaultUa.contains("; wv")) {
                settings.userAgentString = defaultUa.replace("; wv", "")
            }
            runCatching {
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            }
            webChromeClient = WebChromeClient()
            webViewClient = WebViewClient()
            addJavascriptInterface(
                YouTubeIframeBridge(
                    onReady = onBridgeReady,
                    onState = onBridgeStateChanged,
                    onProgress = onBridgeProgress,
                    onError = onBridgeError
                ),
                "YouTubeBridge"
            )
            setBackgroundColor(android.graphics.Color.BLACK)
            loadDataWithBaseURL(
                appOrigin,
                buildYouTubePlayerHtml(initialVideoId, appOrigin),
                "text/html",
                "utf-8",
                null
            )
        }
    }

    DisposableEffect(webView) {
        onDispose {
            runCatching {
                webView.removeJavascriptInterface("YouTubeBridge")
                webView.stopLoading()
                webView.destroy()
            }
        }
    }

    LaunchedEffect(playerCommands, webView) {
        playerCommands.collect { cmd ->
            val js = when (cmd) {
                is YouTubePlayerCommand.LoadVideo -> {
                    if (YouTubeMusicRepository.isValidVideoId(cmd.videoId)) {
                        "window.galaLoadVideo && window.galaLoadVideo(${JSONObject.quote(cmd.videoId)}, ${cmd.autoPlay});"
                    } else null
                }
                YouTubePlayerCommand.Play -> "window.galaPlay && window.galaPlay();"
                YouTubePlayerCommand.Pause -> "window.galaPause && window.galaPause();"
                is YouTubePlayerCommand.SeekTo -> "window.galaSeek && window.galaSeek(${cmd.seconds});"
                is YouTubePlayerCommand.SetVolume -> "window.galaVolume && window.galaVolume(${cmd.volume});"
                YouTubePlayerCommand.StopAndClear -> "window.galaStop && window.galaStop();"
            }
            if (js != null) {
                webView.evaluateJavascript(js, null)
            }
        }
    }

    val safeDuration = durationSec.coerceAtLeast(1f)
    val displayPos = if (isSeeking) seekDraft else positionSec.coerceIn(0f, safeDuration)
    val progressFraction = (displayPos / safeDuration).coerceIn(0f, 1f)

    Box(modifier = modifier.fillMaxSize()) {
        // Fullscreen / Expanded Player Sheet
        AnimatedVisibility(
            visible = isExpanded,
            enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(atm.backgroundBase)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onCollapse,
                        modifier = Modifier.testTag("yt_player_collapse_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Minimize YouTube player",
                            tint = atm.textPrimary
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "YouTube Music",
                            style = MaterialTheme.typography.labelMedium,
                            color = atm.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${currentIndex.coerceAtLeast(0) + 1} of ${queue.size.coerceAtLeast(1)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = atm.textTertiary
                        )
                    }
                    IconButton(
                        onClick = onCloseAndClear,
                        modifier = Modifier.testTag("yt_player_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close YouTube player",
                            tint = atm.textSecondary
                        )
                    }
                }

                // Song-Format Thumbnail Card (keeps official YouTube embed visible & compact; full video lives in Gala Browser)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = atm.surfaceCard,
                    border = if (atm.isBorderless) null else BorderStroke(0.8.dp, atm.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    if (embedError != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(atm.surfaceElevated),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (currentTrack.thumbnailUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = currentTrack.thumbnailUrl,
                                            contentDescription = currentTrack.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(Icons.Rounded.MusicNote, null, tint = atm.primary, modifier = Modifier.size(28.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Rounded.ErrorOutline, null, tint = atm.secondary, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = "Playback restricted",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = atm.textPrimary
                                        )
                                    }
                                    Text(
                                        text = embedError,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = atm.textSecondary
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { runCatching { uriHandler.openUri(currentTrack.watchUrl) } },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = atm.primary,
                                        contentColor = atm.onPrimary
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open YouTube")
                                }
                                OutlinedButton(
                                    onClick = {
                                        webView.loadDataWithBaseURL(
                                            appOrigin,
                                            buildYouTubePlayerHtml(currentTrack.videoId, appOrigin),
                                            "text/html",
                                            "utf-8",
                                            null
                                        )
                                        onRetryEmbed()
                                    },
                                    border = if (atm.isBorderless) null else BorderStroke(0.8.dp, atm.hairline),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (atm.isBorderless) atm.surfaceElevated else Color.Transparent,
                                        contentColor = atm.textPrimary
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Retry")
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Crisp song thumbnail artwork
                            Box(
                                modifier = Modifier
                                    .size(116.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(atm.surfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                if (currentTrack.thumbnailUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = currentTrack.thumbnailUrl,
                                        contentDescription = currentTrack.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = atm.primary,
                                        modifier = Modifier.size(40.dp)
                                    )
                                }
                            }
                            // Compact unobstructed official YouTube embed player (song mode)
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SmartDisplay,
                                        contentDescription = null,
                                        tint = atm.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Song Mode · YouTube",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = atm.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.Black),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isExpanded) {
                                        AndroidView(
                                            factory = {
                                                (webView.parent as? android.view.ViewGroup)?.removeView(webView)
                                                webView
                                            },
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Title / Artist / External Link
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentTrack.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = atm.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = currentTrack.channelTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = atm.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { runCatching { uriHandler.openUri(currentTrack.watchUrl) } },
                        modifier = Modifier.testTag("yt_open_external_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Open on YouTube",
                            tint = atm.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Seek bar
                Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                    Slider(
                        value = displayPos,
                        onValueChange = {
                            isSeeking = true
                            seekDraft = it
                        },
                        onValueChangeFinished = {
                            isSeeking = false
                            onSeek(seekDraft)
                        },
                        valueRange = 0f..safeDuration,
                        colors = SliderDefaults.colors(
                            thumbColor = atm.primary,
                            activeTrackColor = atm.primary,
                            inactiveTrackColor = atm.trackBackground
                        ),
                        modifier = Modifier.testTag("yt_seek_slider")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = YouTubeMusicRepository.formatDuration((displayPos * 1000f).toLong()).ifBlank { "0:00" },
                            style = MaterialTheme.typography.labelSmall,
                            color = atm.textTertiary
                        )
                        Text(
                            text = YouTubeMusicRepository.formatDuration((safeDuration * 1000f).toLong()).ifBlank { "0:00" },
                            style = MaterialTheme.typography.labelSmall,
                            color = atm.textTertiary
                        )
                    }
                }

                // Transport Controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onToggleShuffle,
                        modifier = Modifier.testTag("yt_shuffle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle queue",
                            tint = if (shuffleEnabled) atm.primary else atm.textSecondary
                        )
                    }
                    IconButton(
                        onClick = onPrevious,
                        modifier = Modifier.testTag("yt_prev_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous song",
                            tint = atm.textPrimary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = atm.primary,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onPlayPause)
                            .testTag("yt_play_pause_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isBuffering && embedError == null) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.5.dp,
                                    color = atm.onPrimary
                                )
                            } else {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = atm.onPrimary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onNext,
                        modifier = Modifier.testTag("yt_next_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next song",
                            tint = atm.textPrimary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    IconButton(
                        onClick = onCycleRepeat,
                        modifier = Modifier.testTag("yt_repeat_button")
                    ) {
                        Icon(
                            imageVector = if (repeatMode == YouTubeRepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = "Repeat mode",
                            tint = if (repeatMode != YouTubeRepeatMode.OFF) atm.primary else atm.textSecondary
                        )
                    }
                }

                // Compact Volume Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { onVolumeChange(if (volume > 0) 0 else 100) },
                        modifier = Modifier.testTag("yt_mute_button")
                    ) {
                        Icon(
                            imageVector = when {
                                volume == 0 -> Icons.AutoMirrored.Rounded.VolumeMute
                                volume < 50 -> Icons.AutoMirrored.Rounded.VolumeDown
                                else -> Icons.AutoMirrored.Rounded.VolumeUp
                            },
                            contentDescription = "Volume toggle",
                            tint = atm.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Slider(
                        value = volume.toFloat(),
                        onValueChange = { onVolumeChange(it.toInt()) },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = atm.primary,
                            activeTrackColor = atm.primary.copy(alpha = 0.85f),
                            inactiveTrackColor = atm.trackBackground
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "$volume%",
                        style = MaterialTheme.typography.labelSmall,
                        color = atm.textTertiary,
                        modifier = Modifier.width(36.dp),
                        textAlign = TextAlign.End
                    )
                }

                // Related | Queue Tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    YouTubeOverlayTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (selected) atm.primary.copy(alpha = 0.18f) else atm.surfaceCard,
                            border = if (atm.isBorderless) null else BorderStroke(
                                0.7.dp,
                                if (selected) atm.primary.copy(alpha = 0.55f) else atm.hairline
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(50))
                                .clickable { activeTab = tab }
                                .testTag("yt_tab_${tab.name.lowercase()}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            ) {
                                Text(
                                    text = if (tab == YouTubeOverlayTab.QUEUE) "Queue (${queue.size})" else tab.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) atm.primary else atm.textSecondary,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    if (activeTab == YouTubeOverlayTab.QUEUE && queue.isNotEmpty()) {
                        TextButton(
                            onClick = onClearQueue,
                            modifier = Modifier.testTag("yt_clear_queue_button")
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, null, tint = atm.secondary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear", color = atm.secondary)
                        }
                    }
                }

                AnimatedContent(
                    targetState = activeTab,
                    label = "ytSheetTabContent",
                    modifier = Modifier.weight(1f)
                ) { tab ->
                    when (tab) {
                        YouTubeOverlayTab.RELATED -> {
                            RelatedSongsList(
                                relatedState = relatedState,
                                currentVideoId = currentTrack.videoId,
                                isPlaying = isPlaying,
                                onPlayNow = onPlayTrackNow,
                                onPlayNext = onPlayNext,
                                onAddToQueue = onAddToQueue,
                                onOpenPlaylist = { playlist ->
                                    runCatching { uriHandler.openUri(playlist.playlistUrl) }
                                }
                            )
                        }
                        YouTubeOverlayTab.QUEUE -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                itemsIndexed(queue, key = { idx, t -> "${t.videoId}_$idx" }) { idx, item ->
                                    YouTubeResultRow(
                                        track = item,
                                        isCurrent = idx == currentIndex,
                                        isPlaying = isPlaying && idx == currentIndex,
                                        onPlayNow = { onJumpToQueueIndex(idx) },
                                        onPlayNext = { onPlayNext(item) },
                                        onAddToQueue = { onAddToQueue(item) },
                                        trailingRemove = { onRemoveFromQueue(idx) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Docked Mini-Player Bar (visible while collapsed; keeps tiny live YouTube embed visible for compliance)
        AnimatedVisibility(
            visible = !isExpanded,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 12.dp, end = 12.dp, bottom = bottomBarClearance + 8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = atm.surfaceElevated,
                border = if (atm.isBorderless) null else BorderStroke(0.8.dp, atm.hairline),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onExpand)
                    .testTag("yt_mini_player")
            ) {
                Column {
                    LinearProgressIndicator(
                        progress = { progressFraction },
                        color = atm.primary,
                        trackColor = atm.trackBackground,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(64.dp)
                                .height(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!isExpanded) {
                                AndroidView(
                                    factory = {
                                        (webView.parent as? android.view.ViewGroup)?.removeView(webView)
                                        webView
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else if (currentTrack.thumbnailUrl.isNotBlank()) {
                                AsyncImage(
                                    model = currentTrack.thumbnailUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentTrack.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = atm.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${currentTrack.channelTitle} · YouTube",
                                style = MaterialTheme.typography.labelSmall,
                                color = atm.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onPlayPause,
                            modifier = Modifier.testTag("yt_mini_play_pause")
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = atm.textPrimary
                            )
                        }
                        IconButton(
                            onClick = onNext,
                            modifier = Modifier.testTag("yt_mini_next")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Next song",
                                tint = atm.textPrimary
                            )
                        }
                        IconButton(
                            onClick = onCloseAndClear,
                            modifier = Modifier.testTag("yt_mini_close")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close player",
                                tint = atm.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RelatedSongsList(
    relatedState: YouTubeRelatedState,
    currentVideoId: String,
    isPlaying: Boolean,
    onPlayNow: (YouTubeTrack, List<YouTubeTrack>) -> Unit,
    onPlayNext: (YouTubeTrack) -> Unit,
    onAddToQueue: (YouTubeTrack) -> Unit,
    onOpenPlaylist: (YouTubePlaylistItem) -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    when (relatedState) {
        YouTubeRelatedState.Idle -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Related songs will load when YOUTUBE_API_KEY is configured.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = atm.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(24.dp)
                )
            }
        }
        YouTubeRelatedState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = atm.primary, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                    Text("Finding related music…", style = MaterialTheme.typography.bodySmall, color = atm.textSecondary)
                }
            }
        }
        is YouTubeRelatedState.Error -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    relatedState.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = atm.secondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(24.dp)
                )
            }
        }
        is YouTubeRelatedState.Loaded -> {
            val content = relatedState.content
            if (content.isEmpty) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No related tracks found.", style = MaterialTheme.typography.bodyMedium, color = atm.textSecondary)
                }
                return
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (content.officialAudio.isNotEmpty()) {
                    item(key = "hdr_official") { SectionLabel("Official Audio") }
                    items(content.officialAudio, key = { "off_${it.videoId}" }) { t ->
                        YouTubeResultRow(
                            track = t,
                            isCurrent = t.videoId == currentVideoId,
                            isPlaying = isPlaying && t.videoId == currentVideoId,
                            onPlayNow = { onPlayNow(t, content.officialAudio) },
                            onPlayNext = { onPlayNext(t) },
                            onAddToQueue = { onAddToQueue(t) }
                        )
                    }
                }
                if (content.sameArtist.isNotEmpty()) {
                    item(key = "hdr_artist") { SectionLabel("More from Artist") }
                    items(content.sameArtist, key = { "art_${it.videoId}" }) { t ->
                        YouTubeResultRow(
                            track = t,
                            isCurrent = t.videoId == currentVideoId,
                            isPlaying = isPlaying && t.videoId == currentVideoId,
                            onPlayNow = { onPlayNow(t, content.sameArtist) },
                            onPlayNext = { onPlayNext(t) },
                            onAddToQueue = { onAddToQueue(t) }
                        )
                    }
                }
                if (content.similarSongs.isNotEmpty()) {
                    item(key = "hdr_similar") { SectionLabel("Similar Songs") }
                    items(content.similarSongs, key = { "sim_${it.videoId}" }) { t ->
                        YouTubeResultRow(
                            track = t,
                            isCurrent = t.videoId == currentVideoId,
                            isPlaying = isPlaying && t.videoId == currentVideoId,
                            onPlayNow = { onPlayNow(t, content.similarSongs) },
                            onPlayNext = { onPlayNext(t) },
                            onAddToQueue = { onAddToQueue(t) }
                        )
                    }
                }
                if (content.remixesAndCovers.isNotEmpty()) {
                    item(key = "hdr_remix") { SectionLabel("Remixes & Covers") }
                    items(content.remixesAndCovers, key = { "rem_${it.videoId}" }) { t ->
                        YouTubeResultRow(
                            track = t,
                            isCurrent = t.videoId == currentVideoId,
                            isPlaying = isPlaying && t.videoId == currentVideoId,
                            onPlayNow = { onPlayNow(t, content.remixesAndCovers) },
                            onPlayNext = { onPlayNext(t) },
                            onAddToQueue = { onAddToQueue(t) }
                        )
                    }
                }
                if (content.playlists.isNotEmpty()) {
                    item(key = "hdr_playlists") { SectionLabel("Related Playlists") }
                    items(content.playlists, key = { "pl_${it.playlistId}" }) { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onOpenPlaylist(pl) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(64.dp)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(atm.surfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                if (pl.thumbnailUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = pl.thumbnailUrl,
                                        contentDescription = pl.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = atm.primary)
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pl.title, style = MaterialTheme.typography.titleSmall, color = atm.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${pl.channelTitle} · Playlist", style = MaterialTheme.typography.bodySmall, color = atm.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = atm.textTertiary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    val atm = LocalGalaAtmosphere.current
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = atm.primary,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
    )
}
