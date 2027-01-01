package com.example.ui.components

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PlaylistAddCheck
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.diagnostics.AppDiagnostics
import com.example.online.ChosicPlaylistGenerator
import com.example.online.ChosicSeedCleaner
import com.example.ui.theme.LocalGalaAtmosphere
import java.io.ByteArrayInputStream

/**
 * Interactive WebView fallback dialog shown when offscreen Chosic automation encounters
 * a CAPTCHA/Cloudflare challenge, timeout, or DOM change. Lets the user complete verification
 * or manually pick the seed track and tap "Extract Tracks" to populate the AS queue immediately.
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun ChosicInteractiveFallbackDialog(
    seedQuery: String,
    seedTitle: String,
    onTracksExtracted: (tracksJson: String, seedMatchedLabel: String) -> Boolean,
    onDismiss: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var statusText by remember {
        mutableStateOf("Complete verification or generate a playlist, then tap Extract.")
    }
    val currentOnExtracted by rememberUpdatedState(onTracksExtracted)
    val currentSeedLabel by rememberUpdatedState(seedQuery.ifBlank { seedTitle })

    val bridge: ChosicFallbackJsBridge = remember {
        ChosicFallbackJsBridge(
            mainHandler = mainHandler,
            onExtracted = { tracksJson, seedMatchedLabel ->
                val accepted = currentOnExtracted(tracksJson, seedMatchedLabel)
                if (!accepted) {
                    statusText = "No usable songs found after filtering. Try generating again."
                }
            },
            onStatus = { message ->
                statusText = message
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            val view = webViewRef
            webViewRef = null
            if (view != null) {
                runCatching {
                    view.stopLoading()
                    view.removeJavascriptInterface(ChosicPlaylistGenerator.JS_BRIDGE_NAME)
                    view.loadUrl("about:blank")
                    view.clearHistory()
                    view.removeAllViews()
                    view.destroy()
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(atm.backgroundBase)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .testTag("chosic_interactive_dialog")
        ) {
            // Compact Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(atm.surfaceElevated)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close Chosic fallback",
                        tint = atm.textPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Chosic Manual Assist",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = atm.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = atm.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clip = ClipData.newPlainText("Chosic seed", currentSeedLabel)
                        cm?.setPrimaryClip(clip)
                        statusText = "Copied \"$currentSeedLabel\" — paste into Chosic search."
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy seed query",
                        tint = atm.textSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Button(
                    onClick = {
                        val js = ChosicPlaylistGenerator.buildManualExtractJs(currentSeedLabel)
                        webViewRef?.evaluateJavascript(js, null)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = atm.primary,
                        contentColor = atm.onPrimary
                    ),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("chosic_manual_extract_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlaylistAddCheck,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Extract",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            if (loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    color = atm.primary,
                    trackColor = atm.surfaceCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                )
            }

            // Helpful seed chip reminder
            if (currentSeedLabel.isNotBlank()) {
                Surface(
                    color = atm.surfaceCard,
                    border = BorderStroke(0.6.dp, atm.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Seed: $currentSeedLabel",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = atm.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Target: ${ChosicSeedCleaner.MAX_AS_TRACKS}",
                            style = MaterialTheme.typography.labelSmall,
                            color = atm.primary
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            webViewRef = this
                            runCatching {
                                val cm = android.webkit.CookieManager.getInstance()
                                cm.setAcceptCookie(true)
                                cm.setAcceptThirdPartyCookies(this, true)
                            }
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                databaseEnabled = true
                                loadWithOverviewMode = true
                                useWideViewPort = true
                                allowFileAccess = false
                                allowContentAccess = false
                                setSupportMultipleWindows(false)
                                javaScriptCanOpenWindowsAutomatically = false
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                mediaPlaybackRequiresUserGesture = true
                                cacheMode = WebSettings.LOAD_DEFAULT
                                userAgentString = ChosicPlaylistGenerator.MOBILE_CHROME_UA
                            }
                            addJavascriptInterface(bridge, ChosicPlaylistGenerator.JS_BRIDGE_NAME)
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): WebResourceResponse? {
                                    if (ChosicPlaylistGenerator.isBlockedResourceHost(request?.url?.host)) {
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
                                    return !ChosicPlaylistGenerator.isAllowedNavigationHost(host)
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?
                                ): Boolean {
                                    AppDiagnostics.warn(
                                        "ChosicAS",
                                        "Interactive Chosic WebView render process gone",
                                        code = "CHOSIC_UI_RENDERER_GONE"
                                    )
                                    val dead = view ?: webViewRef
                                    if (webViewRef === dead) webViewRef = null
                                    runCatching {
                                        (dead?.parent as? android.view.ViewGroup)?.removeView(dead)
                                        dead?.destroy()
                                    }
                                    statusText = "Web page restarted. Close and tap Open Chosic again."
                                    return true
                                }
                            }
                            loadUrl(ChosicPlaylistGenerator.CHOSIC_GENERATOR_URL)
                        }
                    }
                )
            }
        }
    }
}

internal class ChosicFallbackJsBridge(
    private val mainHandler: Handler,
    private val onExtracted: (tracksJson: String, seedMatchedLabel: String) -> Unit,
    private val onStatus: (message: String) -> Unit
) {
    @JavascriptInterface
    fun onTracksReady(tracksJson: String, seedMatchedLabel: String) {
        mainHandler.post { onExtracted(tracksJson, seedMatchedLabel) }
    }

    @JavascriptInterface
    fun onCaptchaDetected(reason: String) {
        mainHandler.post {
            onStatus(reason.ifBlank { "Please finish verification inside the page below." })
        }
    }

    @JavascriptInterface
    fun onError(message: String) {
        mainHandler.post {
            onStatus(message.ifBlank { "Could not extract tracks yet." })
        }
    }

    @JavascriptInterface
    fun onProgress(stage: String) {
        if (stage.isNotBlank()) {
            mainHandler.post { onStatus(stage) }
        }
    }
}
