package com.example.ui.components

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.youtube.YouTubeSessionStore
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.isBorderless
import com.example.ui.theme.trackBackground

private const val YOUTUBE_SIGN_IN_URL = "https://accounts.google.com/ServiceLogin?service=youtube"

/**
 * Optional one-time prompt shown after splash on first launch so users can sign in to YouTube
 * upfront and avoid bot-check ("Sign in to confirm you're not a bot") interruptions later.
 * Users can skip anytime and keep using local music or sign in later from the player.
 */
@Composable
fun YouTubeFirstLaunchPromptDialog(
    onSignInNow: () -> Unit,
    onSkip: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    Dialog(
        onDismissRequest = onSkip,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("yt_first_launch_signin_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = atm.surfaceCard,
            border = if (atm.isBorderless) null else BorderStroke(0.9.dp, atm.hairline)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = atm.primary.copy(alpha = 0.16f),
                    modifier = Modifier.size(44.dp)
                ) {
                    androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = atm.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Text(
                    text = "Sign in to YouTube?",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = atm.textPrimary
                )
                Text(
                    text = "Signing in once helps unlock songs that show a bot check and keeps both native and web playback working smoothly. Your cookies stay encrypted on this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = atm.textSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onSignInNow,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = atm.primary,
                        contentColor = atm.backgroundBase
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("yt_first_launch_signin_button")
                ) {
                    Text(
                        text = "Sign in now",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
                TextButton(
                    onClick = onSkip,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("yt_first_launch_skip_button")
                ) {
                    Text(
                        text = "Skip for now",
                        style = MaterialTheme.typography.labelLarge,
                        color = atm.textSecondary
                    )
                }
            }
        }
    }
}

/**
 * Clean modal WebView allowing optional YouTube sign-in when YouTube returns LOGIN_REQUIRED.
 * Once Google redirects back to youtube.com with authenticated session cookies, captures only
 * `.youtube.com` cookies, passes them to [onSignedIn], and closes automatically.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeSignInDialog(
    onDismiss: () -> Unit,
    onSignedIn: (String) -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    var loadProgress by remember { mutableIntStateOf(0) }
    var currentHost by remember { mutableStateOf("accounts.google.com") }
    var captured by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun tryCaptureYouTubeCookies(url: String?) {
        if (captured || url.isNullOrBlank()) return
        val host = runCatching { Uri.parse(url).host }.getOrNull()
        if (!YouTubeSessionStore.isYouTubeAuthOriginHost(host)) return

        val cm = CookieManager.getInstance()
        val wwwCookies = cm.getCookie("https://www.youtube.com").orEmpty()
        val mobileCookies = cm.getCookie("https://m.youtube.com").orEmpty()
        val musicCookies = cm.getCookie("https://music.youtube.com").orEmpty()
        val rootCookies = cm.getCookie("https://youtube.com").orEmpty()
        var merged = YouTubeSessionStore.mergeCookieHeaders(wwwCookies, mobileCookies)
        merged = YouTubeSessionStore.mergeCookieHeaders(merged, musicCookies)
        merged = YouTubeSessionStore.mergeCookieHeaders(merged, rootCookies)
        if (YouTubeSessionStore.hasAuthCookie(merged)) {
            captured = true
            runCatching { cm.flush() }
            onSignedIn(merged)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 8.dp, vertical = 10.dp),
            shape = RoundedCornerShape(24.dp),
            color = atm.backgroundBase,
            border = if (atm.isBorderless) null else BorderStroke(0.9.dp, atm.hairline)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(atm.surfaceCard)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("yt_signin_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close sign-in",
                            tint = atm.textPrimary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sign in to YouTube",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = atm.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = atm.primary,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = currentHost,
                                style = MaterialTheme.typography.labelSmall,
                                color = atm.textTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = { webViewRef?.reload() },
                        modifier = Modifier.testTag("yt_signin_reload_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reload sign-in page",
                            tint = atm.textSecondary
                        )
                    }
                }

                // Subtle security note
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(atm.surfaceElevated)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Only .youtube.com cookies are saved encrypted on this device for playback.",
                        style = MaterialTheme.typography.labelSmall,
                        color = atm.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(4.dp))
                }

                if (loadProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { loadProgress / 100f },
                        color = atm.primary,
                        trackColor = atm.trackBackground,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                    )
                }

                AndroidView(
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.javaScriptCanOpenWindowsAutomatically = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.cacheMode = WebSettings.LOAD_DEFAULT
                            val defaultUa = settings.userAgentString
                            if (defaultUa.contains("; wv")) {
                                settings.userAgentString = defaultUa.replace("; wv", "")
                            }

                            runCatching {
                                val cm = CookieManager.getInstance()
                                cm.setAcceptCookie(true)
                                cm.setAcceptThirdPartyCookies(this, true)
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val uri = request?.url ?: return true
                                    // Block non-HTTPS schemes (javascript:, file:, intent:, etc.)
                                    if (!uri.scheme.equals("https", ignoreCase = true)) return true
                                    currentHost = uri.host.orEmpty()
                                    tryCaptureYouTubeCookies(uri.toString())
                                    return false
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    val host = runCatching { Uri.parse(url.orEmpty()).host }.getOrNull()
                                    if (!host.isNullOrBlank()) currentHost = host
                                    tryCaptureYouTubeCookies(url)
                                }

                                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                    val host = runCatching { Uri.parse(url.orEmpty()).host }.getOrNull()
                                    if (!host.isNullOrBlank()) currentHost = host
                                    tryCaptureYouTubeCookies(url)
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?
                                ): Boolean {
                                    webViewRef = null
                                    onDismiss()
                                    return true
                                }
                            }

                            loadUrl(YOUTUBE_SIGN_IN_URL)
                            webViewRef = this
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("yt_signin_webview")
                )
            }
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
                    wv.removeAllViews()
                }
                Handler(Looper.getMainLooper()).postDelayed({
                    runCatching { wv.destroy() }
                }, 350L)
            }
        }
    }
}
