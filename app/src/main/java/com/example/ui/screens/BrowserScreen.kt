package com.example.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.GalaApplication
import com.example.R
import com.example.browser.BlockedReason
import com.example.browser.BrowserMediaSniffer
import com.example.browser.BrowserShieldsEngine
import com.example.browser.BrowserShieldsPolicy
import com.example.browser.BrowserTabSnapshotCache
import com.example.browser.LiveDownloadState
import com.example.browser.ShieldsLevel
import com.example.data.local.BrowserDownloadEntity
import com.example.data.local.BrowserShortcutEntity
import com.example.data.local.TrackEntity
import com.example.feedback.LocalUiFeedback
import com.example.online.ResolvedAudioStream
import com.example.share.DownloadTelemetryPolicy
import com.example.ui.components.TrackArtwork
import com.example.ui.easteregg.LocalSecretEggController
import com.example.ui.viewmodel.BrowserViewModel
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import android.webkit.JavascriptInterface
import org.json.JSONObject
import java.io.File
import kotlin.math.abs

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/159.0.0.0 Safari/537.36"
private const val MAX_POOLED_WEBVIEWS = 3

/**
 * Clean, extractor-free in-app web browser matching the original Gala Browser UI.
 * Pure black start page, circular cyan-ringed Speed Dial grid, scrollable 17-item overflow menu,
 * full-screen tab switcher, full-page multi-threaded Downloads screen, Browser Settings modal sheet,
 * real-finger Choreographer auto-scroller, and collapsible frosted-glass song bar.
 * Contains zero video/audio extractors, sniffers, or bypass scripts.
 */
@Composable
fun BrowserScreen(
    browserViewModel: BrowserViewModel,
    isOfflineMode: Boolean,
    currentTrack: TrackEntity?,
    activeOnlineStream: ResolvedAudioStream?,
    isPlaying: Boolean,
    onGoOnline: () -> Unit,
    onOpenStudio: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onCloseOnlineStream: () -> Unit,
    onShowMessage: (String) -> Unit,
    onExitBrowser: () -> Unit,
    positionMs: Long = 0L,
    durationMs: Long = 0L,
    isBuffering: Boolean = false,
    onSkipNext: () -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(),
    modifier: Modifier = Modifier,
    positionMsProvider: (() -> Long)? = null,
    openDownloadsTrigger: Int = 0,
    onSendUrlToMediaDownloader: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val shareDownloadManager = remember(context) {
        (context.applicationContext as? GalaApplication)?.shareMediaDownloadManager
    }
    val shareDownloadTasks = shareDownloadManager?.tasks?.collectAsStateWithLifecycle()?.value.orEmpty()
    val activity = remember(context) { context.findActivity() }
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current
    val feedback = LocalUiFeedback.current
    val secretEgg = LocalSecretEggController.current
    val keyboard = LocalSoftwareKeyboardController.current

    val prefs by browserViewModel.preferences.collectAsStateWithLifecycle()
    val shortcuts by browserViewModel.shortcuts.collectAsStateWithLifecycle()
    val history by browserViewModel.history.collectAsStateWithLifecycle()
    val downloads by browserViewModel.downloads.collectAsStateWithLifecycle()
    val liveDownloadStates by browserViewModel.liveDownloadStates.collectAsStateWithLifecycle()
    val tabs by browserViewModel.tabs.collectAsStateWithLifecycle()
    val activeTabId by browserViewModel.activeTabId.collectAsStateWithLifecycle()
    val tabSnapshotVersion by browserViewModel.tabSnapshotVersion.collectAsStateWithLifecycle()
    val pendingUrl by browserViewModel.pendingUrl.collectAsStateWithLifecycle()
    val autoScrollEnabled by browserViewModel.autoScrollEnabled.collectAsStateWithLifecycle()
    val autoScrollPaused by browserViewModel.autoScrollPaused.collectAsStateWithLifecycle()
    val autoScrollSpeed by browserViewModel.autoScrollSpeed.collectAsStateWithLifecycle()
    val isFullscreen by browserViewModel.isFullscreen.collectAsStateWithLifecycle()
    val toolbarCollapsed by browserViewModel.toolbarCollapsed.collectAsStateWithLifecycle()
    val showDimmerOverlay by browserViewModel.showDimmerOverlay.collectAsStateWithLifecycle()
    val blockedCountByTab by browserViewModel.blockedCountByTab.collectAsStateWithLifecycle()
    val blockedEventsByTab by browserViewModel.blockedEventsByTab.collectAsStateWithLifecycle()
    val totalBlockedCount by browserViewModel.totalBlockedCount.collectAsStateWithLifecycle()
    val recentlyClosedTabs by browserViewModel.recentlyClosedTabs.collectAsStateWithLifecycle()
    val lastClosedTabForUndo by browserViewModel.lastClosedTabForUndo.collectAsStateWithLifecycle()
    val findInPageState by browserViewModel.findInPageState.collectAsStateWithLifecycle()
    val readerModeState by browserViewModel.readerModeState.collectAsStateWithLifecycle()
    val detectedMediaByTab by browserViewModel.detectedMediaByTab.collectAsStateWithLifecycle()

    val clipboardManager = LocalClipboardManager.current
    val activeTab = remember(tabs, activeTabId) {
        tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()
    }
    var addressText by remember(activeTab.id) {
        mutableStateOf(activeTab.url.removePrefix("https://").removePrefix("http://"))
    }
    var isAddressFocused by remember { mutableStateOf(false) }
    LaunchedEffect(activeTab.id, activeTab.url, isAddressFocused) {
        if (!isAddressFocused) {
            addressText = activeTab.url.removePrefix("https://").removePrefix("http://")
        }
    }

    val autoScroller = remember { BrowserTouchAutoScroller() }
    val webViewPool = remember {
        object : LinkedHashMap<String, PooledWebViewEntry>(MAX_POOLED_WEBVIEWS + 1, 0.75f, true) {}
    }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var webViewGeneration by remember { mutableIntStateOf(0) }
    var isLifecycleResumed by remember { mutableStateOf(true) }

    val tabErrors = remember { mutableStateMapOf<String, BrowserPageError>() }
    var jsDialogRequest by remember { mutableStateOf<BrowserJsDialogRequest?>(null) }
    var customVideoView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showTabSwitcher by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showStarredSheet by remember { mutableStateOf(false) }
    var showDownloadsPage by remember { mutableStateOf(false) }
    LaunchedEffect(openDownloadsTrigger) {
        if (openDownloadsTrigger > 0) {
            showDownloadsPage = true
        }
    }
    var showAddBookmarkDialog by remember { mutableStateOf(false) }
    var shortcutToDelete by remember { mutableStateOf<BrowserShortcutEntity?>(null) }
    var showClearDataDialog by remember { mutableStateOf(false) }
    var showOnlineBubbleControls by remember { mutableStateOf(false) }
    var showShieldsSheet by remember { mutableStateOf(false) }
    var showMediaSnifferSheet by remember { mutableStateOf(false) }
    var showTabQuickMenu by remember { mutableStateOf(false) }
    var pendingRedirectPrompt by remember { mutableStateOf<BrowserRedirectRequest?>(null) }

    LaunchedEffect(activeTab.id) {
        if (pendingRedirectPrompt?.tabId != activeTab.id) {
            pendingRedirectPrompt = null
        }
    }

    val anyOverlayOpen = showOverflowMenu || showTabSwitcher || showSettingsSheet ||
        showHistorySheet || showStarredSheet || showDownloadsPage ||
        showAddBookmarkDialog || shortcutToDelete != null || showClearDataDialog ||
        showDimmerOverlay || jsDialogRequest != null || customVideoView != null ||
        showShieldsSheet || showMediaSnifferSheet || readerModeState.isOpen ||
        pendingRedirectPrompt != null

    val activeSiteHost = remember(activeTab.url) {
        if (activeTab.url.startsWith("http://") || activeTab.url.startsWith("https://")) {
            BrowserShieldsEngine.normalizeHost(activeTab.url)
        } else {
            ""
        }
    }
    val siteShieldOverrides = remember(prefs.browserShieldsSiteOverrides) {
        BrowserShieldsPolicy.parseSiteOverrides(prefs.browserShieldsSiteOverrides)
    }
    val activeSiteOverrideLevel = remember(activeSiteHost, siteShieldOverrides) {
        if (activeSiteHost.isNotEmpty()) siteShieldOverrides[activeSiteHost] else null
    }
    val effectiveShieldsLevel = remember(activeSiteHost, prefs.browserShieldsLevel, siteShieldOverrides) {
        BrowserShieldsPolicy.effectiveLevel(activeSiteHost, prefs.browserShieldsLevel, siteShieldOverrides)
    }
    val shieldsSiteEnabled = remember(activeSiteHost, prefs.browserShieldsDisabledHosts) {
        activeSiteHost.isEmpty() || activeSiteHost !in prefs.browserShieldsDisabledHosts
    }
    val shieldsActiveForPage = prefs.browserShieldsEnabled && shieldsSiteEnabled
    val activeTabBlockedCount = blockedCountByTab[activeTab.id] ?: 0
    val activeTabBlockedEvents = blockedEventsByTab[activeTab.id].orEmpty()
    val activeTabDetectedMedia = detectedMediaByTab[activeTab.id].orEmpty()

    val isBookmarked = remember(shortcuts, activeTab.url) {
        val norm = activeTab.url.trimEnd('/')
        activeTab.url.isNotBlank() && shortcuts.any { it.url == activeTab.url || it.url.trimEnd('/') == norm }
    }
    val chromeAccent = if (activeTab.isSecret) Color(0xFFB794F4) else GalaBrowserCyan
    val currentActiveTabError = tabErrors[activeTab.id]

    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = pendingFileCallback
        pendingFileCallback = null
        if (callback == null) return@rememberLauncherForActivityResult
        val parsed = runCatching {
            WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
        }.getOrNull()
        val uris = if (parsed != null) {
            parsed
        } else if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val clip = data?.clipData
            val singleData = data?.data
            when {
                clip != null && clip.itemCount > 0 -> Array(clip.itemCount) { idx -> clip.getItemAt(idx).uri }
                singleData != null -> arrayOf(singleData)
                else -> null
            }
        } else {
            null
        }
        runCatching { callback.onReceiveValue(uris) }
    }

    fun exitCustomVideoView() {
        val cb = customViewCallback
        customVideoView = null
        customViewCallback = null
        runCatching { cb?.onCustomViewHidden() }
    }

    // Pause active WebView immediately when entering Offline Mode or full-page Downloads
    LaunchedEffect(isOfflineMode, showDownloadsPage) {
        if (isOfflineMode || showDownloadsPage) {
            autoScroller.update(webView = null, enabled = false, speed = autoScrollSpeed)
            webViewRef?.let { wv -> runCatching { wv.onPause() } }
        } else if (isLifecycleResumed && activeTab.url.isNotBlank()) {
            webViewRef?.let { wv -> runCatching { wv.onResume() } }
        }
    }

    // Immersive system bars while HTML5 fullscreen video is showing
    DisposableEffect(customVideoView, activity) {
        val win = activity?.window
        if (customVideoView != null && win != null) {
            val controller = WindowCompat.getInsetsController(win, win.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            onDispose {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        } else {
            onDispose { }
        }
    }

    // Prevent screenshots / Recents previews on secret tabs while preserving prior window flag state
    DisposableEffect(activeTab.isSecret, activity) {
        val win = activity?.window
        val hadFlagSecure = win?.let {
            (it.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        } ?: false
        if (win != null && activeTab.isSecret) {
            win.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            if (win != null && activeTab.isSecret && !hadFlagSecure) {
                win.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    // Evict closed tabs and tabs returned to blank start page from the LRU WebView pool
    LaunchedEffect(tabs) {
        val liveTabUrls = tabs.associate { it.id to it.url }
        val toRemove = webViewPool.keys.filter { id ->
            val url = liveTabUrls[id]
            url == null || url.isBlank()
        }
        toRemove.forEach { id ->
            webViewPool.remove(id)?.let { entry ->
                if (webViewRef === entry.webView) webViewRef = null
                destroyPooledEntry(entry)
            }
            tabErrors.remove(id)
        }
    }

    // Pause/resume active WebView cleanly with host lifecycle
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    isLifecycleResumed = false
                    autoScroller.update(webView = null, enabled = false, speed = autoScrollSpeed)
                    webViewRef?.let { wv -> runCatching { wv.onPause() } }
                }
                Lifecycle.Event.ON_RESUME -> {
                    isLifecycleResumed = true
                    webViewRef?.let { wv ->
                        if (!isOfflineMode && !showDownloadsPage && activeTab.url.isNotBlank()) {
                            runCatching { wv.onResume() }
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Release auto-scroller, pooled WebViews, and pending callbacks when leaving BrowserScreen
    DisposableEffect(Unit) {
        onDispose {
            autoScroller.release()
            jsDialogRequest?.let { it.onCancel() }
            jsDialogRequest = null
            pendingFileCallback?.let { cb -> runCatching { cb.onReceiveValue(null) } }
            pendingFileCallback = null
            exitCustomVideoView()
            val entries = webViewPool.values.toList()
            webViewPool.clear()
            entries.forEach { destroyPooledEntry(it) }
            webViewRef = null
        }
    }

    // Keep screen awake toggle
    DisposableEffect(prefs.browserKeepAwake) {
        val prev = view.keepScreenOn
        if (prefs.browserKeepAwake) view.keepScreenOn = true
        onDispose { view.keepScreenOn = prev }
    }

    // Lock rotation toggle
    DisposableEffect(prefs.browserRotationLocked, activity) {
        val act = activity
        val prevOrientation = act?.requestedOrientation
        if (act != null && prefs.browserRotationLocked) {
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
        }
        onDispose {
            if (act != null && prevOrientation != null) {
                act.requestedOrientation = prevOrientation
            }
        }
    }

    // Window brightness override
    DisposableEffect(prefs.browserBrightness, activity) {
        val win = activity?.window
        val prevBrightness = win?.attributes?.screenBrightness
        if (win != null) {
            val lp = win.attributes
            lp.screenBrightness = if (prefs.browserBrightness >= 0.99f) -1f else prefs.browserBrightness.coerceIn(0.2f, 1.0f)
            win.attributes = lp
        }
        onDispose {
            if (win != null && prevBrightness != null) {
                val lp = win.attributes
                lp.screenBrightness = prevBrightness
                win.attributes = lp
            }
        }
    }

    // Drive Choreographer real-finger synthetic touch auto-scroll (works on MangaDex, NamiComi, Instagram, SPAs!)
    val shouldRunAutoScroll = autoScrollEnabled &&
        !autoScrollPaused &&
        kotlin.math.abs(autoScrollSpeed) > 0.05f &&
        !isOfflineMode &&
        activeTab.url.isNotBlank() &&
        isLifecycleResumed &&
        !anyOverlayOpen &&
        currentActiveTabError == null
    LaunchedEffect(shouldRunAutoScroll, autoScrollSpeed, webViewRef) {
        autoScroller.update(
            webView = webViewRef,
            enabled = shouldRunAutoScroll,
            speed = autoScrollSpeed
        )
    }

    BackHandler {
        val wv = webViewPool[activeTab.id]?.webView ?: webViewRef
        val activeEntry = webViewPool[activeTab.id]
        val canStepBack = wv != null && (
            wv.canGoBack() || runCatching { wv.copyBackForwardList().currentIndex > 0 }.getOrDefault(false)
        )
        when {
            customVideoView != null -> exitCustomVideoView()
            pendingRedirectPrompt != null -> {
                val req = pendingRedirectPrompt!!
                pendingRedirectPrompt = null
                browserViewModel.recordBlockedRequest(
                    req.tabId,
                    BrowserShieldsEngine.normalizeHost(req.targetUrl),
                    BlockedReason.REDIRECT,
                    req.targetUrl
                )
            }
            readerModeState.isOpen -> browserViewModel.closeReaderMode()
            findInPageState.isOpen -> {
                webViewRef?.clearMatches()
                browserViewModel.closeFindInPage()
            }
            showMediaSnifferSheet -> showMediaSnifferSheet = false
            showOverflowMenu -> showOverflowMenu = false
            showShieldsSheet -> showShieldsSheet = false
            showSettingsSheet -> showSettingsSheet = false
            showHistorySheet -> showHistorySheet = false
            showStarredSheet -> showStarredSheet = false
            showAddBookmarkDialog -> showAddBookmarkDialog = false
            shortcutToDelete != null -> shortcutToDelete = null
            showClearDataDialog -> showClearDataDialog = false
            showOnlineBubbleControls -> showOnlineBubbleControls = false
            showDownloadsPage -> showDownloadsPage = false
            showTabSwitcher -> showTabSwitcher = false
            showDimmerOverlay -> browserViewModel.setShowDimmerOverlay(false)
            isFullscreen -> browserViewModel.setFullscreen(false)
            isOfflineMode -> onExitBrowser()
            canStepBack -> {
                tabErrors.remove(activeTab.id)
                val historyList = runCatching { wv.copyBackForwardList() }.getOrNull()
                if (activeEntry != null &&
                    historyList != null &&
                    activeEntry.redirectOriginIndex >= 0 &&
                    historyList.currentIndex > activeEntry.redirectOriginIndex
                ) {
                    val steps = activeEntry.redirectOriginIndex - historyList.currentIndex
                    val urlsToWipe = buildList {
                        addAll(activeEntry.redirectedUrls)
                        wv.url?.takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                    activeEntry.redirectedUrls.clear()
                    activeEntry.redirectOriginIndex = -1
                    wv.goBackOrForward(steps)
                    browserViewModel.deleteHistoryByUrls(urlsToWipe)
                    onShowMessage("Back to original page · redirected page removed")
                } else {
                    wv.goBack()
                }
            }
            activeTab.isRedirectedTab -> {
                tabErrors.remove(activeTab.id)
                val urlsToWipe = activeEntry?.redirectedUrls.orEmpty()
                browserViewModel.dismissRedirectedTabAndReturn(activeTab.id, urlsToWipe)
                onShowMessage("Back to original page · redirected tab removed")
            }
            activeTab.url.isNotBlank() && activeTab.canGoBack && wv != null -> {
                tabErrors.remove(activeTab.id)
                wv.goBack()
            }
            activeTab.url.isNotBlank() -> {
                tabErrors.remove(activeTab.id)
                browserViewModel.goHome()
            }
            else -> onExitBrowser()
        }
    }

    fun submitAddress(raw: String) {
        keyboard?.hide()
        focusManager.clearFocus()
        if (secretEgg?.tryBrowserCode(raw) == true) {
            addressText = ""
            return
        }
        val target = browserViewModel.resolveInputToUrl(raw, prefs.browserSearchEngine)
        if (target.isNotBlank()) {
            tabErrors.remove(activeTab.id)
            browserViewModel.requestLoadUrl(target)
        } else if (raw.isNotBlank()) {
            onShowMessage("Unsupported address scheme")
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .navigationBarsPadding()
            .padding(bottom = contentPadding.calculateBottomPadding())
    ) {
        val glassTokens = com.example.ui.theme.LocalGlassTokens.current
        val atm = com.example.ui.theme.LocalGalaAtmosphere.current
        val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navBaseTint = remember(glassTokens, atm, activeTab.isSecret) {
            if (activeTab.isSecret) {
                Color(0xFF0E0A16).copy(alpha = 0.94f)
            } else {
                androidx.compose.ui.graphics.lerp(
                    glassTokens.bottomNavFill.copy(alpha = 1f),
                    atm.primary,
                    if (atm.mode == com.example.model.AtmosphereMode.OLED_NEON) 0.10f else 0.14f
                ).copy(
                    alpha = if (glassTokens.effectiveBlurEnabled) {
                        glassTokens.bottomNavFill.alpha.coerceIn(0.24f, 0.56f)
                    } else {
                        glassTokens.bottomNavFill.alpha.coerceIn(0.54f, 0.78f)
                    }
                )
            }
        }
        val topBarMatchedTint = navBaseTint
        val statusBarStripColor = if (!isFullscreen && !toolbarCollapsed && !prefs.browserBottomToolbar) {
            topBarMatchedTint
        } else if (activeTab.isSecret) {
            Color(0xFF0E0A16)
        } else {
            Color(0xFF070B10)
        }
        val triggerReaderMode: () -> Unit = {
            val wv = webViewRef
            if (wv == null || activeTab.url.isBlank()) {
                onShowMessage("Open an article page first")
            } else {
                browserViewModel.startReaderModeLoading()
                wv.evaluateJavascript(BrowserJsTools.READER_EXTRACTOR_JS) { raw ->
                    runCatching {
                        val cleaned = raw?.trim().orEmpty()
                        val jsonStr = if (cleaned.startsWith("\"") && cleaned.endsWith("\"")) {
                            org.json.JSONTokener(cleaned).nextValue() as String
                        } else cleaned
                        val obj = JSONObject(jsonStr)
                        val title = obj.optString("title")
                        val byline = obj.optString("byline")
                        val arr = obj.optJSONArray("paragraphs")
                        val paras = buildList {
                            if (arr != null) {
                                for (i in 0 until arr.length()) {
                                    val p = arr.optString(i).trim()
                                    if (p.isNotEmpty()) add(p)
                                }
                            }
                        }
                        browserViewModel.setReaderModeArticle(title, byline, paras)
                    }.onFailure {
                        browserViewModel.setReaderModeError("Could not extract readable text from this page.")
                    }
                }
            }
        }
        val toolbarBlock: @Composable () -> Unit = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(topBarMatchedTint)
                    .background(glassTokens.sheenBrush())
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 2.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isAddressFocused) {
                        IconButton(
                            onClick = {
                                focusManager.clearFocus()
                                keyboard?.hide()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("browser_address_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Close address editor",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    } else {
                        IconButton(
                            onClick = {
                                feedback?.buttonTap()
                                onExitBrowser()
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("browser_exit_logo_button")
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_gala_browser_g),
                                contentDescription = "Back to Gala Player",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(23.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                feedback?.buttonTap()
                                browserViewModel.setToolbarCollapsed(true)
                            },
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("browser_collapse_chevron")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "Collapse toolbar",
                                tint = Color.White.copy(alpha = 0.86f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = if (activeTab.isSecret) Color(0xFF1A1228) else glassTokens.searchFill.copy(alpha = maxOf(glassTokens.searchFill.alpha, 0.44f)),
                        border = BorderStroke(1.dp, chromeAccent.copy(alpha = if (isAddressFocused) 0.9f else 0.56f)),
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = if (isAddressFocused) 8.dp else 0.dp)
                            .height(46.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!isAddressFocused) {
                                if (activeTab.isSecret) {
                                    Icon(
                                        imageVector = Icons.Rounded.VisibilityOff,
                                        contentDescription = "Private tab",
                                        tint = chromeAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Image(
                                        painter = painterResource(R.drawable.ic_gala_browser_hex_g),
                                        contentDescription = "Gala Browser",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            BasicTextField(
                                value = addressText,
                                onValueChange = { addressText = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = Color.White,
                                    fontSize = 14.5.sp
                                ),
                                cursorBrush = SolidColor(chromeAccent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(onGo = { submitAddress(addressText) }),
                                decorationBox = { inner ->
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (addressText.isEmpty()) {
                                            Text(
                                                text = if (activeTab.isSecret) "Search privately" else "Search or URL",
                                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.5.sp),
                                                color = GalaBrowserTextMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        inner()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .onFocusChanged { focusState ->
                                        val wasFocused = isAddressFocused
                                        isAddressFocused = focusState.isFocused
                                        if (focusState.isFocused && !wasFocused) {
                                            addressText = activeTab.url
                                        } else if (!focusState.isFocused && wasFocused) {
                                            addressText = activeTab.url.removePrefix("https://").removePrefix("http://")
                                        }
                                    }
                                    .testTag("browser_address_input")
                            )
                            if (isAddressFocused || activeTab.isLoading) {
                                IconButton(
                                    onClick = {
                                        if (activeTab.isLoading && !isAddressFocused) {
                                            webViewRef?.stopLoading()
                                            browserViewModel.forceStopLoading(activeTab.id)
                                        } else {
                                            addressText = ""
                                        }
                                    },
                                    modifier = Modifier.testTag("browser_address_action")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = if (activeTab.isLoading && !isAddressFocused) "Stop loading" else "Clear address",
                                        tint = GalaBrowserTextMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (!isAddressFocused) {

                    // Permanent built-in Quetta-style Video Downloader Sniffer icon
                    IconButton(
                        onClick = {
                            feedback?.buttonTap()
                            webViewRef?.evaluateJavascript(BrowserMediaSniffer.MEDIA_SNIFFER_JS, null)
                            showMediaSnifferSheet = true
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("browser_video_sniffer_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            val hasMedia = activeTabDetectedMedia.isNotEmpty()
                            Icon(
                                imageVector = Icons.Rounded.VideoLibrary,
                                contentDescription = if (hasMedia) "Video downloader, ${activeTabDetectedMedia.size} found" else "Video downloader",
                                tint = if (hasMedia) Color(0xFF34D399) else Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                            if (hasMedia) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(start = 10.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFF061A12))
                                        .border(0.7.dp, Color(0xFF34D399), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 3.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = activeTabDetectedMedia.size.coerceAtMost(99).toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            lineHeight = 10.sp
                                        ),
                                        color = Color(0xFF34D399),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Shields / Ad Blocker button with live blocked counter & level tint
                    val shieldTint = shieldsLevelColor(effectiveShieldsLevel, shieldsActiveForPage)
                    IconButton(
                        onClick = {
                            feedback?.buttonTap()
                            showShieldsSheet = true
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("browser_shields_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = if (shieldsActiveForPage) {
                                    "Shields ${effectiveShieldsLevel.label}, $activeTabBlockedCount blocked"
                                } else {
                                    "Shields off"
                                },
                                tint = shieldTint,
                                modifier = Modifier.size(20.dp)
                            )
                            if (shieldsActiveForPage && activeTabBlockedCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(start = 10.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFF06131A))
                                        .border(0.7.dp, shieldTint, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 3.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (activeTabBlockedCount > 99) "99+" else activeTabBlockedCount.toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            lineHeight = 10.sp
                                        ),
                                        color = shieldTint,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Tab count square badge with long-press quick menu
                    Box {
                        @OptIn(ExperimentalFoundationApi::class)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .combinedClickable(
                                    onClick = {
                                        feedback?.buttonTap()
                                        if (!activeTab.isSecret) {
                                            val currentEntry = webViewPool[activeTab.id]
                                            BrowserTabSnapshotCache.capture(
                                                context = context,
                                                tabId = activeTab.id,
                                                webView = currentEntry?.webView ?: webViewRef,
                                                isSecret = false,
                                                force = true
                                            )
                                        }
                                        showTabSwitcher = true
                                    },
                                    onLongClick = {
                                        feedback?.buttonTap()
                                        showTabQuickMenu = true
                                    }
                                )
                                .testTag("browser_tabs_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(21.dp)
                                    .border(
                                        width = 1.7.dp,
                                        color = if (activeTab.isSecret) chromeAccent else Color.White,
                                        shape = RoundedCornerShape(6.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tabs.size.coerceAtMost(99).toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.5.sp
                                    ),
                                    color = if (activeTab.isSecret) chromeAccent else Color.White
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showTabQuickMenu,
                            onDismissRequest = { showTabQuickMenu = false },
                            containerColor = glassTokens.modalFill
                        ) {
                            DropdownMenuItem(
                                text = { Text("New tab", color = Color.White) },
                                onClick = {
                                    showTabQuickMenu = false
                                    browserViewModel.newTab(isSecret = false)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("New private tab", color = GalaBrowserSecretPurple) },
                                onClick = {
                                    showTabQuickMenu = false
                                    browserViewModel.newTab(isSecret = true)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Close current tab", color = Color(0xFFFF6B81)) },
                                onClick = {
                                    showTabQuickMenu = false
                                    browserViewModel.closeTab(activeTab.id)
                                }
                            )
                        }
                    }

                    // ⋮ Overflow menu button
                    IconButton(
                        onClick = {
                            feedback?.buttonTap()
                            showOverflowMenu = true
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("browser_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Browser menu",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    }
                }

                // Quick full-URL preview + Copy / Paste / Clear bar when editing address
                if (isAddressFocused) {
                    BrowserUrlQuickBar(
                        fullUrl = addressText.ifBlank { activeTab.url },
                        hasText = addressText.isNotBlank() || activeTab.url.isNotBlank(),
                        accent = chromeAccent,
                        onCopy = {
                            val toCopy = activeTab.url.ifBlank { addressText }
                            clipboardManager.setText(AnnotatedString(toCopy))
                            onShowMessage("Full URL copied")
                        },
                        onPaste = {
                            val clip = clipboardManager.getText()?.text?.trim().orEmpty()
                            if (clip.isNotBlank()) {
                                addressText = clip
                                submitAddress(clip)
                            }
                        },
                        onClear = { addressText = "" }
                    )
                }

                // Find in page docked bar
                if (findInPageState.isOpen) {
                    BrowserFindInPageBar(
                        state = findInPageState,
                        accent = chromeAccent,
                        onQueryChange = { q ->
                            browserViewModel.updateFindQuery(q)
                            val wv = webViewRef
                            if (wv != null) {
                                if (q.isBlank()) {
                                    wv.clearMatches()
                                } else {
                                    wv.findAllAsync(q)
                                }
                            }
                        },
                        onFindPrevious = { webViewRef?.findNext(false) },
                        onFindNext = { webViewRef?.findNext(true) },
                        onClose = {
                            webViewRef?.clearMatches()
                            browserViewModel.closeFindInPage()
                        }
                    )
                }

                if (activeTab.isLoading && activeTab.progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { activeTab.progress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                        color = chromeAccent,
                        trackColor = Color.Transparent
                    )
                }

                // Slim live download progress strip for active Browser or Share downloads
                val activeBrowserDl = remember(liveDownloadStates) {
                    liveDownloadStates.values.firstOrNull { it.status == "running" }
                }
                val activeShareDl = remember(shareDownloadTasks) {
                    shareDownloadTasks.firstOrNull { it.isRunning }
                }
                if (activeBrowserDl != null || activeShareDl != null) {
                    val barProgress: Float
                    val barLabel: String
                    if (activeBrowserDl != null) {
                        val entityTitle = downloads.firstOrNull { it.id == activeBrowserDl.dbId }?.fileName
                            ?: "Downloading file"
                        val pct = if (activeBrowserDl.totalBytes > 0L) {
                            ((activeBrowserDl.bytesDownloaded * 100L) / activeBrowserDl.totalBytes).toInt().coerceIn(0, 100)
                        } else 0
                        barProgress = if (activeBrowserDl.totalBytes > 0L) {
                            (activeBrowserDl.bytesDownloaded.toFloat() / activeBrowserDl.totalBytes.toFloat()).coerceIn(0.03f, 1f)
                        } else 0.25f
                        val telemetry = DownloadTelemetryPolicy.formatSpeedAndEta(
                            activeBrowserDl.speedBytesPerSec,
                            activeBrowserDl.etaSeconds
                        )
                        barLabel = buildString {
                            append("$entityTitle · $pct%")
                            if (telemetry.isNotBlank()) append(" · $telemetry")
                        }
                    } else {
                        val task = activeShareDl!!
                        val pct = (task.progress * 100f).toInt().coerceIn(0, 100)
                        barProgress = task.progress.coerceIn(0.03f, 1f)
                        val telemetry = task.telemetryLine
                        barLabel = buildString {
                            append("${task.title} · $pct%")
                            if (telemetry.isNotBlank()) append(" · $telemetry")
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0C121B))
                            .clickable { showDownloadsPage = true }
                            .testTag("browser_active_download_bar")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Active download",
                                tint = chromeAccent,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = barLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.sp
                                ),
                                color = Color.White.copy(alpha = 0.92f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        LinearProgressIndicator(
                            progress = { barProgress },
                            color = chromeAccent,
                            trackColor = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.75.dp)
                        .background(Color.White.copy(alpha = 0.14f))
                )
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Permanent solid status-bar backing strip so webpage headers NEVER collide
            // with Android clock/notification/battery icons (expanded, collapsed, or fullscreen browser).
            if (customVideoView == null && statusBarTop > 0.dp) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(statusBarTop)
                        .background(statusBarStripColor)
                        .then(
                            if (!isFullscreen && !toolbarCollapsed) {
                                Modifier.background(glassTokens.sheenBrush())
                            } else {
                                Modifier
                            }
                        )
                )
            }

            // Attached Full-Width Toolbar at Top (default) when Bottom Bar setting is off
            AnimatedVisibility(
                visible = !isFullscreen && !toolbarCollapsed && !prefs.browserBottomToolbar,
                enter = com.example.ui.components.GalaMotion.sectionExpandEnter(),
                exit = com.example.ui.components.GalaMotion.sectionShrinkExit()
            ) {
                toolbarBlock()
            }

            // Dedicated slim non-overlapping expand bar when toolbar is collapsed (tap or drag down)
            AnimatedVisibility(
                visible = !isFullscreen && toolbarCollapsed,
                enter = com.example.ui.components.GalaMotion.sectionExpandEnter(),
                exit = com.example.ui.components.GalaMotion.sectionShrinkExit()
            ) {
                var dragAccum by remember { mutableStateOf(0f) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF070B10))
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragStart = { dragAccum = 0f },
                                onVerticalDrag = { _, dragAmount ->
                                    dragAccum += dragAmount
                                    if (dragAccum > 24f) {
                                        dragAccum = 0f
                                        browserViewModel.setToolbarCollapsed(false)
                                    }
                                }
                            )
                        }
                        .clickable {
                            feedback?.buttonTap()
                            browserViewModel.setToolbarCollapsed(false)
                        }
                        .testTag("browser_expand_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(0.6.dp, chromeAccent.copy(alpha = 0.32f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Expand toolbar",
                                    tint = chromeAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (activeTab.url.isNotBlank()) extractHost(activeTab.url) else "Show toolbar",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    color = Color.White.copy(alpha = 0.88f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.6.dp)
                            .background(Color.White.copy(alpha = 0.12f))
                    )
                }
            }

            // Main Viewport positioned cleanly below the rectangular top bar / slim expand bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
            Column(modifier = Modifier.fillMaxSize()) {
            when {
                isOfflineMode -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = GalaBrowserSurface,
                            border = BorderStroke(0.9.dp, GalaBrowserBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(GalaBrowserCyan.copy(alpha = 0.14f), Color.Transparent)
                                        )
                                    )
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = GalaBrowserCyan, modifier = Modifier.size(36.dp))
                                Text(
                                    text = "Offline Mode is active",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "Turn off Offline Mode to browse websites inside Gala Player.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = GalaBrowserTextMuted,
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = onGoOnline,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = GalaBrowserCyan, contentColor = Color.Black),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Go Online", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }

                activeTab.url.isBlank() -> {
                    // Pure black 4-column circular Speed Dial start page matching Screenshot 1
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(26.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        items(shortcuts, key = { it.id }) { shortcut ->
                            CircularSpeedDialItem(
                                shortcut = shortcut,
                                accentColor = chromeAccent,
                                onClick = {
                                    feedback?.buttonTap()
                                    browserViewModel.requestLoadUrl(shortcut.url)
                                },
                                onLongClick = { shortcutToDelete = shortcut }
                            )
                        }
                        item(key = "add_speed_dial") {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        feedback?.buttonTap()
                                        showAddBookmarkDialog = true
                                    }
                                    .padding(vertical = 4.dp)
                                    .testTag("browser_add_shortcut")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(58.dp)
                                        .clip(CircleShape)
                                        .background(com.example.ui.theme.LocalGlassTokens.current.sheetFill)
                                        .border(1.dp, chromeAccent.copy(alpha = 0.45f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Add shortcut",
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Text(
                                    text = "Add",
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                                    color = Color(0xFFD5E1E8),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                else -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        BrowserWebViewPane(
                            tabId = activeTab.id,
                            initialUrl = activeTab.url,
                            pendingUrl = pendingUrl,
                            desktopSite = prefs.browserDesktopSiteDefault,
                            darkMode = prefs.browserDarkModeEnabled,
                            forceDarkWeb = prefs.browserForceDarkWeb,
                            shieldsEnabled = prefs.browserShieldsEnabled,
                            shieldsDisabledHosts = prefs.browserShieldsDisabledHosts,
                            shieldsLevel = effectiveShieldsLevel,
                            shieldsHostAllowlist = prefs.browserShieldsHostAllowlist,
                            isSecret = activeTab.isSecret,
                            webViewGeneration = webViewGeneration,
                            webViewPool = webViewPool,
                            isLifecycleResumed = isLifecycleResumed,
                            onBlockedRequest = { tId, host, reason, reqUrl ->
                                browserViewModel.recordBlockedRequest(tId, host, reason, reqUrl)
                            },
                            onMediaDetected = { tId, mediaUrl, pageTitle, pageUrl, mimeHint, resHint ->
                                browserViewModel.recordDetectedMedia(tId, mediaUrl, pageTitle, pageUrl, mimeHint, resHint)
                            },
                            onClearDetectedMedia = browserViewModel::clearDetectedMediaForTab,
                            onFindMatchesUpdated = browserViewModel::updateFindMatches,
                            onResetBlockedCount = browserViewModel::resetBlockedCount,
                            onConsumePendingUrl = { browserViewModel.clearPendingUrl() },
                            onWebViewReady = { webViewRef = it },
                            onStateChange = { tabId, title, url, progress, loading, back, fwd, allowBlankTitle ->
                                browserViewModel.updateTabState(
                                    tabId = tabId,
                                    title = title,
                                    url = url,
                                    progress = progress,
                                    isLoading = loading,
                                    canGoBack = back,
                                    canGoForward = fwd,
                                    allowBlankTitle = allowBlankTitle
                                )
                            },
                            onPageStartedClearError = { tabId ->
                                tabErrors.remove(tabId)
                            },
                            onPageFinished = { tabId, title, url ->
                                browserViewModel.recordHistory(tabId, title, url)
                            },
                            onPageError = { tabId, error ->
                                tabErrors[tabId] = error
                                if (error.isSslError) {
                                    onShowMessage("Blocked insecure connection (SSL error)")
                                }
                            },
                            onOpenNewTab = { url, secret, parentTabId, isRedirectedTab ->
                                browserViewModel.newTab(
                                    initialUrl = url,
                                    isSecret = secret,
                                    parentTabId = parentTabId,
                                    isRedirectedTab = isRedirectedTab
                                )
                            },
                            onRequestRedirectPermission = { req ->
                                pendingRedirectPrompt = req
                            },
                            onJsDialog = { req ->
                                jsDialogRequest = req
                            },
                            onShowFileChooser = { callback, params ->
                                pendingFileCallback?.let { prev -> runCatching { prev.onReceiveValue(null) } }
                                pendingFileCallback = callback
                                val intent = runCatching { params?.createIntent() }.getOrNull()
                                    ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                                        addCategory(Intent.CATEGORY_OPENABLE)
                                        type = "*/*"
                                    }
                                val launched = runCatching {
                                    fileChooserLauncher.launch(intent)
                                    true
                                }.getOrDefault(false)
                                if (!launched) {
                                    pendingFileCallback = null
                                    runCatching { callback.onReceiveValue(null) }
                                    onShowMessage("No file picker available")
                                    false
                                } else {
                                    true
                                }
                            },
                            onShowCustomView = { customView, callback ->
                                customViewCallback?.let { prev -> runCatching { prev.onCustomViewHidden() } }
                                customVideoView = customView
                                customViewCallback = callback
                            },
                            onHideCustomView = {
                                exitCustomVideoView()
                            },
                            onStartDownload = { url, userAgent, contentDisposition, mimeType, referer, contentLength, isSecretTab ->
                                val cookies = if (!isSecretTab) {
                                    runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
                                } else {
                                    null
                                }
                                browserViewModel.enqueueDownload(
                                    url = url,
                                    contentDisposition = contentDisposition,
                                    mimeType = mimeType,
                                    userAgent = userAgent,
                                    referer = referer,
                                    cookies = cookies,
                                    contentLengthHint = contentLength,
                                    threadCount = prefs.browserDownloadThreads
                                )
                                onShowMessage("Added to Downloads (${prefs.browserDownloadThreads}x)")
                            },
                            autoScroller = autoScroller,
                            onRenderProcessCrash = { crashedTabId ->
                                webViewPool.remove(crashedTabId)?.let { entry ->
                                    entry.isRendererDead = true
                                    if (webViewRef === entry.webView) webViewRef = null
                                    destroyPooledEntry(entry)
                                }
                                webViewGeneration++
                                onShowMessage("Web page reloaded after a graphics reset")
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        currentActiveTabError?.let { pageError ->
                            val activeWv = webViewPool[activeTab.id]?.webView ?: webViewRef
                            val errorCanGoBack = activeWv != null && (
                                activeWv.canGoBack() || runCatching { activeWv.copyBackForwardList().currentIndex > 0 }.getOrDefault(false)
                            )
                            BrowserErrorOverlay(
                                error = pageError,
                                accentColor = chromeAccent,
                                canGoBack = errorCanGoBack,
                                onRetry = {
                                    tabErrors.remove(activeTab.id)
                                    val wv = webViewPool[activeTab.id]?.webView ?: webViewRef
                                    if (wv != null) {
                                        if (pageError.url.isNotBlank()) wv.loadUrl(pageError.url) else wv.reload()
                                    }
                                },
                                onGoBack = {
                                    tabErrors.remove(activeTab.id)
                                    val wv = webViewPool[activeTab.id]?.webView ?: webViewRef
                                    if (wv != null && (wv.canGoBack() || runCatching { wv.copyBackForwardList().currentIndex > 0 }.getOrDefault(false))) {
                                        wv.goBack()
                                    } else {
                                        browserViewModel.goHome()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
            }

            // Docked non-overlapping frosted-glass song bar for both local and online tracks
            if (!isFullscreen && !showOnlineBubbleControls && (currentTrack != null || activeOnlineStream != null)) {
                BrowserDockedSongBar(
                    currentTrack = currentTrack,
                    activeOnlineStream = activeOnlineStream,
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    positionMs = positionMs,
                    positionMsProvider = positionMsProvider,
                    durationMs = durationMs,
                    accentColor = chromeAccent,
                    onExpandNowPlaying = {
                        feedback?.buttonTap()
                        onOpenNowPlaying()
                    },
                    onTogglePlayPause = {
                        feedback?.buttonTap()
                        onTogglePlayPause()
                    },
                    onSkipNext = {
                        feedback?.trackChange(forward = true)
                        onSkipNext()
                    },
                    onCloseOnlineStream = {
                        feedback?.buttonTap()
                        onCloseOnlineStream()
                    },
                    onCollapse = {
                        feedback?.buttonTap()
                        showOnlineBubbleControls = true
                    }
                )
            }

            // Attached Full-Width Toolbar at Bottom when user enables Bottom Address Bar
            AnimatedVisibility(
                visible = !isFullscreen && !toolbarCollapsed && prefs.browserBottomToolbar,
                enter = com.example.ui.components.GalaMotion.sectionExpandEnter(),
                exit = com.example.ui.components.GalaMotion.sectionShrinkExit()
            ) {
                toolbarBlock()
            }
        }

        // Bottom Redirect Permission Pop-up (Allow / Block before navigating cross-site)
        AnimatedVisibility(
            visible = pendingRedirectPrompt != null && !isFullscreen,
            enter = slideInVertically(initialOffsetY = { it / 2 }, animationSpec = tween(200)) + fadeIn(tween(180)),
            exit = slideOutVertically(targetOffsetY = { it / 2 }, animationSpec = tween(160)) + fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (prefs.browserBottomToolbar) 82.dp else 18.dp)
        ) {
            pendingRedirectPrompt?.let { req ->
                BrowserRedirectPermissionBanner(
                    sourceHost = req.sourceHost,
                    targetUrl = req.targetUrl,
                    opensNewTab = req.opensNewTab,
                    accent = chromeAccent,
                    onBlock = {
                        pendingRedirectPrompt = null
                        browserViewModel.recordBlockedRequest(
                            req.tabId,
                            BrowserShieldsEngine.normalizeHost(req.targetUrl),
                            BlockedReason.REDIRECT,
                            req.targetUrl
                        )
                    },
                    onAllow = {
                        pendingRedirectPrompt = null
                        if (req.opensNewTab) {
                            browserViewModel.newTab(
                                initialUrl = req.targetUrl,
                                isSecret = req.isSecret,
                                parentTabId = req.tabId,
                                isRedirectedTab = true
                            )
                        } else {
                            val entry = webViewPool[req.tabId]
                            val wv = entry?.webView
                            if (entry != null && wv != null) {
                                val currentIndex = runCatching { wv.copyBackForwardList().currentIndex }.getOrDefault(-1)
                                if (currentIndex >= 0 && entry.redirectOriginIndex < 0) {
                                    entry.redirectOriginIndex = currentIndex
                                }
                                if (req.targetUrl !in entry.redirectedUrls) {
                                    entry.redirectedUrls.add(req.targetUrl)
                                }
                                wv.loadUrl(req.targetUrl)
                            }
                        }
                    }
                )
            }
        }

        // Software dimmer scrim (works cleanly alongside window screenBrightness)
        if (prefs.browserBrightness < 0.99f) {
            val dimAlpha = ((1f - prefs.browserBrightness) * 0.68f).coerceIn(0f, 0.62f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dimAlpha))
            )
        }

        // Subtle restore pill when in Full screen mode
        if (isFullscreen) {
            Surface(
                shape = CircleShape,
                color = Color(0xFF0A1118).copy(alpha = 0.94f),
                border = BorderStroke(0.9.dp, GalaBrowserCyan.copy(alpha = 0.55f)),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = statusBarTop + 10.dp, end = 12.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable { browserViewModel.setFullscreen(false) }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Exit full screen",
                        tint = GalaBrowserCyan,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // Vertical volume-style bi-directional auto-scroll pill docked along the right edge
        AnimatedVisibility(
            visible = autoScrollEnabled && activeTab.url.isNotBlank() && !showDownloadsPage,
            enter = com.example.ui.components.GalaMotion.panelFadeEnter(),
            exit = com.example.ui.components.GalaMotion.panelFadeExit(),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 10.dp)
        ) {
            VerticalAutoScrollPill(
                speed = autoScrollSpeed,
                paused = autoScrollPaused,
                onSpeedChange = { nextSpeed ->
                    browserViewModel.setAutoScrollSpeed(nextSpeed)
                },
                onTogglePause = {
                    feedback?.buttonTap()
                    browserViewModel.toggleAutoScrollPaused()
                },
                onClose = {
                    feedback?.buttonTap()
                    browserViewModel.setAutoScrollEnabled(false)
                }
            )
        }

        // Floating screen dimmer slider card
        AnimatedVisibility(
            visible = showDimmerOverlay,
            enter = com.example.ui.components.GalaMotion.panelFadeEnter(),
            exit = com.example.ui.components.GalaMotion.panelFadeExit(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 92.dp)
        ) {
            ScreenDimmerControlCard(
                brightness = prefs.browserBrightness,
                onBrightnessChange = browserViewModel::setBrightness,
                onClose = { browserViewModel.setShowDimmerOverlay(false) }
            )
        }

        // Compact bottom-left album-art bubble when user collapses the docked song bar (or in fullscreen)
        if ((isFullscreen || showOnlineBubbleControls) && (currentTrack != null || activeOnlineStream != null)) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, bottom = 18.dp)
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(com.example.ui.theme.LocalGlassTokens.current.dockFill)
                    .border(
                        width = 1.4.dp,
                        color = if (isPlaying) chromeAccent else Color.White.copy(alpha = 0.35f),
                        shape = CircleShape
                    )
                    .clickable {
                        feedback?.buttonTap()
                        if (isFullscreen) {
                            onOpenNowPlaying()
                        } else {
                            showOnlineBubbleControls = false
                        }
                    }
                    .testTag("browser_floating_player_bubble"),
                contentAlignment = Alignment.Center
            ) {
                if (activeOnlineStream != null) {
                    SubcomposeAsyncImage(
                        model = activeOnlineStream.thumbnailUrl,
                        contentDescription = activeOnlineStream.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        error = {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = chromeAccent)
                        }
                    )
                } else if (currentTrack != null) {
                    TrackArtwork(
                        albumId = currentTrack.albumId,
                        title = currentTrack.title,
                        isCircle = true,
                        ringColor = if (isPlaying) chromeAccent else Color.White.copy(alpha = 0.35f),
                        fingerprint = currentTrack.fingerprint,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Scrollable Overflow Menu Popup (Screenshots 2 & 3)
        BrowserOverflowMenu(
            expanded = showOverflowMenu,
            onDismiss = { showOverflowMenu = false },
            isCurrentPageStarred = isBookmarked,
            canReload = activeTab.url.isNotBlank(),
            darkModeEnabled = prefs.browserDarkModeEnabled,
            autoScrollEnabled = autoScrollEnabled,
            isFullscreen = isFullscreen,
            keepAwake = prefs.browserKeepAwake,
            rotationLocked = prefs.browserRotationLocked,
            shieldsActive = shieldsActiveForPage,
            shieldsBlockedCount = activeTabBlockedCount,
            shieldsLevelLabel = effectiveShieldsLevel.label,
            detectedMediaCount = activeTabDetectedMedia.size,
            forceDarkWebEnabled = prefs.browserForceDarkWeb,
            onOpenShields = { showShieldsSheet = true },
            onOpenVideoSniffer = {
                webViewRef?.evaluateJavascript(BrowserMediaSniffer.MEDIA_SNIFFER_JS, null)
                showMediaSnifferSheet = true
            },
            onSendToMediaDownloader = {
                if (activeTab.url.isNotBlank()) {
                    onSendUrlToMediaDownloader(activeTab.url)
                }
            },
            onOpenFindInPage = { browserViewModel.openFindInPage() },
            onOpenReaderMode = triggerReaderMode,
            onToggleForceDarkWeb = {
                val next = !prefs.browserForceDarkWeb
                browserViewModel.setForceDarkWeb(next)
                webViewRef?.evaluateJavascript(
                    if (next) BrowserJsTools.DARK_WEB_CSS_JS else BrowserJsTools.DARK_WEB_REMOVE_JS,
                    null
                )
            },
            onNewTab = { browserViewModel.newTab(isSecret = false) },
            onNewSecretTab = { browserViewModel.newTab(isSecret = true) },
            onDownloads = { showDownloadsPage = true },
            onReload = {
                val entry = webViewPool[activeTab.id]
                val wv = entry?.webView ?: webViewRef
                if (wv != null) {
                    if (!activeTab.isSecret) {
                        entry?.manualReloadPending = true
                        wv.settings.cacheMode = WebSettings.LOAD_DEFAULT
                    }
                    wv.reload()
                }
            },
            onToggleAutoScroll = {
                if (activeTab.url.isBlank()) {
                    onShowMessage("Open a page to use auto scroll")
                } else {
                    browserViewModel.toggleAutoScroll()
                }
            },
            onOpenStarred = { showStarredSheet = true },
            onToggleStarCurrent = {
                if (activeTab.url.isNotBlank()) {
                    browserViewModel.toggleBookmark(activeTab.title, activeTab.url)
                    onShowMessage(if (isBookmarked) "Removed from starred" else "Starred this page")
                } else {
                    onShowMessage("Open a page to star it")
                }
            },
            onOpenHistory = { showHistorySheet = true },
            onTranslateTab = {
                if (activeTab.url.isNotBlank()) {
                    browserViewModel.translateCurrentTab()
                } else {
                    onShowMessage("Open a page to translate")
                }
            },
            onToggleDarkMode = { browserViewModel.setDarkModeEnabled(!prefs.browserDarkModeEnabled) },
            onToggleFullscreen = { browserViewModel.setFullscreen(!isFullscreen) },
            onToggleKeepAwake = { browserViewModel.setKeepAwake(!prefs.browserKeepAwake) },
            onToggleLockRotation = { browserViewModel.setRotationLocked(!prefs.browserRotationLocked) },
            onOpenDimmer = { browserViewModel.setShowDimmerOverlay(true) },
            onOpenSettings = { showSettingsSheet = true },
            onOpenCustomize = onOpenStudio,
            onClearBrowsingData = { showClearDataDialog = true },
            onGoStartPage = { browserViewModel.goHome() },
            onOpenNowPlaying = {
                if (currentTrack != null || activeOnlineStream != null) {
                    onOpenNowPlaying()
                } else {
                    onShowMessage("No track playing right now")
                }
            }
        )

        // Full-Screen Tab Switcher (Screenshot 4)
        if (showTabSwitcher) {
            BrowserTabSwitcherOverlay(
                tabs = tabs,
                activeTabId = activeTabId,
                snapshotVersion = tabSnapshotVersion,
                recentlyClosedTabs = recentlyClosedTabs,
                onRestoreClosedTab = browserViewModel::restoreClosedTab,
                onClearRecentlyClosed = browserViewModel::clearRecentlyClosedTabs,
                onSelectTab = { targetId ->
                    if (targetId != activeTabId) {
                        val currentEntry = webViewPool[activeTabId]
                        val curTab = tabs.firstOrNull { it.id == activeTabId }
                        if (curTab != null && !curTab.isSecret) {
                            BrowserTabSnapshotCache.capture(
                                context = context,
                                tabId = curTab.id,
                                webView = currentEntry?.webView,
                                isSecret = false,
                                force = true
                            )
                        }
                    }
                    browserViewModel.selectTab(targetId)
                },
                onCloseTab = browserViewModel::closeTab,
                onReorderTabs = browserViewModel::reorderTabs,
                onNewTab = { browserViewModel.newTab(isSecret = false) },
                onNewSecretTab = { browserViewModel.newTab(isSecret = true) },
                onCloseAllTabs = { secretOnly ->
                    if (secretOnly == true) {
                        browserViewModel.closeAllPrivateTabs()
                    } else {
                        browserViewModel.closeAllTabs(secretOnly)
                    }
                },
                onDismiss = { showTabSwitcher = false }
            )
        }

        // Undo Close Tab floating snackbar banner
        AnimatedVisibility(
            visible = lastClosedTabForUndo != null && !showTabSwitcher && !showDownloadsPage,
            enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
            exit = fadeOut(tween(150)) + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (prefs.browserBottomToolbar) 96.dp else 72.dp, start = 16.dp, end = 16.dp)
        ) {
            val closed = lastClosedTabForUndo
            if (closed != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0E1822),
                    border = BorderStroke(1.dp, chromeAccent.copy(alpha = 0.5f)),
                    shadowElevation = 10.dp
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Closed ${closed.title.ifBlank { extractHost(closed.url) }}",
                            color = Color.White,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        TextButton(onClick = { browserViewModel.restoreClosedTab(closed.id) }) {
                            Text("UNDO", color = chromeAccent, fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = { browserViewModel.dismissUndoCloseTab() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = GalaBrowserTextMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Distraction-free Reader Mode Overlay
        if (readerModeState.isOpen) {
            BrowserReaderModeOverlay(
                state = readerModeState,
                onSelectTheme = browserViewModel::setReaderTheme,
                onAdjustFontSize = browserViewModel::adjustReaderFontSize,
                onClose = browserViewModel::closeReaderMode
            )
        }

        // Full-Page Multi-Threaded Downloads Screen
        AnimatedVisibility(
            visible = showDownloadsPage,
            enter = slideInVertically(animationSpec = tween(220), initialOffsetY = { it / 12 }) + fadeIn(tween(180)),
            exit = slideOutVertically(animationSpec = tween(180), targetOffsetY = { it / 12 }) + fadeOut(tween(150))
        ) {
            BrowserDownloadsPage(
                downloads = downloads,
                liveStates = liveDownloadStates,
                threadCount = prefs.browserDownloadThreads,
                onBack = { showDownloadsPage = false },
                onAddUrl = { rawUrl ->
                    val trimmed = rawUrl.trim()
                    val scheme = runCatching { Uri.parse(trimmed).scheme?.lowercase() }.getOrNull()
                    if (scheme == "http" || scheme == "https") {
                        browserViewModel.enqueueDownload(
                            url = trimmed,
                            threadCount = prefs.browserDownloadThreads
                        )
                        onShowMessage("Download queued (${prefs.browserDownloadThreads}x)")
                    } else {
                        onShowMessage("Enter a valid http:// or https:// URL")
                    }
                },
                onPause = { dbId -> browserViewModel.pauseDownload(dbId) },
                onResume = { dbId -> browserViewModel.resumeDownload(dbId, prefs.browserDownloadThreads) },
                onRetry = { dbId -> browserViewModel.retryDownload(dbId, prefs.browserDownloadThreads) },
                onCancel = { dbId -> browserViewModel.cancelDownload(dbId) },
                onOpen = { entity ->
                    openDownloadedFile(context, entity, liveDownloadStates[entity.id], onShowMessage)
                },
                onShare = { entity ->
                    shareDownloadedFile(context, entity, liveDownloadStates[entity.id], onShowMessage)
                },
                onDelete = { entity -> browserViewModel.deleteDownload(entity) },
                onClearCompleted = { browserViewModel.clearCompletedDownloads(deleteFiles = false) },
                onChangeThreadCount = { count -> browserViewModel.setDownloadThreads(count) }
            )
        }

        // Fullscreen HTML5 video custom view overlay
        customVideoView?.let { videoView ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            setBackgroundColor(android.graphics.Color.BLACK)
                        }
                    },
                    update = { container ->
                        if (videoView.parent !== container) {
                            (videoView.parent as? ViewGroup)?.removeView(videoView)
                            container.removeAllViews()
                            container.addView(
                                videoView,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    // Permanent built-in Quetta-style Video Downloader Sniffer Sheet
    if (showMediaSnifferSheet) {
        BrowserMediaSnifferSheet(
            pageUrl = activeTab.url,
            pageTitle = activeTab.title,
            detectedMedia = activeTabDetectedMedia,
            accent = chromeAccent,
            onRescan = {
                webViewRef?.evaluateJavascript(BrowserMediaSniffer.MEDIA_SNIFFER_JS, null)
                onShowMessage("Scanning page for video streams…")
            },
            onDownloadItem = { item ->
                val cookies = if (!activeTab.isSecret) {
                    runCatching { CookieManager.getInstance().getCookie(item.url) }.getOrNull()
                } else null
                if (item.isPlaylistStream && BrowserMediaSniffer.isSupportedBySocialDownloader(activeTab.url)) {
                    showMediaSnifferSheet = false
                    onSendUrlToMediaDownloader(activeTab.url)
                } else {
                    browserViewModel.enqueueDownload(
                        url = item.url,
                        suggestedFileName = BrowserMediaSniffer.suggestedFileName(item),
                        mimeType = item.mimeType,
                        referer = item.referer.ifBlank { activeTab.url },
                        cookies = cookies,
                        threadCount = prefs.browserDownloadThreads
                    )
                    showMediaSnifferSheet = false
                    onShowMessage("Downloading ${item.formatLabel} (${prefs.browserDownloadThreads}x)")
                }
            },
            onPlayItem = { item ->
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(Uri.parse(item.url), item.mimeType)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }.onFailure {
                    onShowMessage("No player found for ${item.formatLabel}")
                }
            },
            onCopyUrl = { url ->
                clipboardManager.setText(AnnotatedString(url))
                onShowMessage("Media link copied")
            },
            onOpenFullMediaDownloader = { url ->
                onSendUrlToMediaDownloader(url)
            },
            onDismiss = { showMediaSnifferSheet = false }
        )
    }

    // Upgraded 4-mode Global Shields Sheet (Low · Medium · Max · Ultra + blocked log)
    if (showShieldsSheet) {
        BrowserShieldsSheetV2(
            siteHost = activeSiteHost,
            globalEnabled = prefs.browserShieldsEnabled,
            siteEnabled = shieldsSiteEnabled,
            globalLevel = prefs.browserShieldsLevel,
            siteOverrideLevel = activeSiteOverrideLevel,
            pageBlockedCount = activeTabBlockedCount,
            totalBlockedCount = totalBlockedCount,
            blockedEvents = activeTabBlockedEvents,
            hostAllowlist = prefs.browserShieldsHostAllowlist,
            onToggleSite = { enabled ->
                if (activeSiteHost.isNotBlank()) {
                    browserViewModel.setShieldsEnabledForHost(activeSiteHost, enabled)
                    webViewPool[activeTab.id]?.let { entry ->
                        val active = prefs.browserShieldsEnabled && enabled
                        entry.shieldsActive = active
                        runCatching {
                            CookieManager.getInstance().setAcceptThirdPartyCookies(
                                entry.webView,
                                !entry.isSecret && !active
                            )
                        }
                        if (activeTab.url.isNotBlank()) {
                            browserViewModel.resetBlockedCount(activeTab.id)
                            entry.webView.reload()
                        }
                    }
                    onShowMessage(if (enabled) "Shields ON for $activeSiteHost" else "Shields OFF for $activeSiteHost")
                }
            },
            onToggleGlobal = { enabled ->
                browserViewModel.setShieldsEnabled(enabled)
                webViewPool.values.forEach { entry ->
                    val entryHost = BrowserShieldsEngine.normalizeHost(entry.currentPageHost)
                    val active = enabled && (entryHost.isEmpty() || entryHost !in prefs.browserShieldsDisabledHosts)
                    entry.shieldsActive = active
                    runCatching {
                        CookieManager.getInstance().setAcceptThirdPartyCookies(
                            entry.webView,
                            !entry.isSecret && !active
                        )
                    }
                }
                if (activeTab.url.isNotBlank()) {
                    browserViewModel.resetBlockedCount(activeTab.id)
                    webViewRef?.reload()
                }
                onShowMessage(if (enabled) "Shields enabled globally" else "Shields paused globally")
            },
            onSelectGlobalLevel = { level ->
                browserViewModel.setShieldsLevel(level)
                if (activeTab.url.isNotBlank()) {
                    browserViewModel.resetBlockedCount(activeTab.id)
                    webViewRef?.reload()
                }
                onShowMessage("Global Shields set to ${level.label}")
            },
            onSelectSiteLevel = { level ->
                if (activeSiteHost.isNotBlank()) {
                    browserViewModel.setSiteShieldsOverride(activeSiteHost, level)
                    if (activeTab.url.isNotBlank()) {
                        browserViewModel.resetBlockedCount(activeTab.id)
                        webViewRef?.reload()
                    }
                    onShowMessage(
                        if (level == null) "$activeSiteHost reset to global"
                        else "$activeSiteHost set to ${level.label}"
                    )
                }
            },
            onToggleAllowlistHost = { host ->
                browserViewModel.toggleShieldsHostAllowlist(host)
                val willAllow = host !in prefs.browserShieldsHostAllowlist
                onShowMessage(if (willAllow) "Allowed $host" else "Removed $host from allowlist")
            },
            onDismiss = { showShieldsSheet = false }
        )
    }

    // Browser Settings Bottom Sheet
    if (showSettingsSheet) {
        BrowserSettingsSheet(
            prefs = prefs,
            onSelectSearchEngine = browserViewModel::setSearchEngine,
            onToggleDarkMode = browserViewModel::setDarkModeEnabled,
            onToggleDesktopSite = { enabled ->
                browserViewModel.setDesktopSite(enabled)
            },
            onToggleShields = { enabled ->
                browserViewModel.setShieldsEnabled(enabled)
                webViewPool.values.forEach { entry ->
                    val entryHost = BrowserShieldsEngine.normalizeHost(entry.currentPageHost)
                    val active = enabled && (entryHost.isEmpty() || entryHost !in prefs.browserShieldsDisabledHosts)
                    entry.shieldsActive = active
                    runCatching {
                        CookieManager.getInstance().setAcceptThirdPartyCookies(
                            entry.webView,
                            !entry.isSecret && !active
                        )
                    }
                }
                if (activeTab.url.isNotBlank()) {
                    browserViewModel.resetBlockedCount(activeTab.id)
                    webViewRef?.reload()
                }
            },
            onToggleBottomToolbar = browserViewModel::setBottomToolbar,
            onToggleForceDarkWeb = { enabled ->
                browserViewModel.setForceDarkWeb(enabled)
                webViewRef?.evaluateJavascript(
                    if (enabled) BrowserJsTools.DARK_WEB_CSS_JS else BrowserJsTools.DARK_WEB_REMOVE_JS,
                    null
                )
            },
            onOpenShields = { showShieldsSheet = true },
            onSelectDownloadThreads = browserViewModel::setDownloadThreads,
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showHistorySheet) {
        BrowserHistorySheet(
            history = history,
            snapshotVersion = tabSnapshotVersion,
            onOpenUrl = browserViewModel::requestLoadUrl,
            onDeleteItem = browserViewModel::deleteHistoryItem,
            onDeleteItems = browserViewModel::deleteHistoryItems,
            onClearAll = browserViewModel::clearAllHistory,
            onDismiss = { showHistorySheet = false }
        )
    }

    if (showStarredSheet) {
        BrowserStarredSheet(
            shortcuts = shortcuts,
            onOpenUrl = browserViewModel::requestLoadUrl,
            onDelete = browserViewModel::deleteShortcut,
            onAddClick = { showAddBookmarkDialog = true },
            onDismiss = { showStarredSheet = false }
        )
    }

    if (showAddBookmarkDialog) {
        BrowserAddShortcutDialog(
            onConfirm = { title, url ->
                browserViewModel.addShortcut(
                    title = title,
                    rawUrl = url,
                    onDuplicate = { onShowMessage("Shortcut already exists") }
                )
                showAddBookmarkDialog = false
            },
            onDismiss = { showAddBookmarkDialog = false }
        )
    }

    shortcutToDelete?.let { sc ->
        AlertDialog(
            onDismissRequest = { shortcutToDelete = null },
            containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill,
            title = { Text("Remove shortcut?", color = Color.White) },
            text = { Text("Remove \"${sc.title}\" from your start page?", color = GalaBrowserTextMuted) },
            confirmButton = {
                TextButton(onClick = {
                    browserViewModel.deleteShortcut(sc.id)
                    shortcutToDelete = null
                }) { Text("Remove", color = Color(0xFFFF6B81)) }
            },
            dismissButton = {
                TextButton(onClick = { shortcutToDelete = null }) { Text("Cancel", color = GalaBrowserTextMuted) }
            }
        )
    }

    if (showClearDataDialog) {
        AlertDialog(
            onDismissRequest = { showClearDataDialog = false },
            containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill,
            title = { Text("Clear browsing data?", color = Color.White) },
            text = { Text("This clears browser history, cookies, site storage, and WebView cache.", color = GalaBrowserTextMuted) },
            confirmButton = {
                TextButton(onClick = {
                    browserViewModel.clearBrowsingData()
                    var clearedCache = false
                    webViewPool.values.forEach { entry ->
                        if (!entry.isRendererDead) {
                            if (!clearedCache) {
                                runCatching { entry.webView.clearCache(true) }
                                clearedCache = true
                            }
                            runCatching { entry.webView.clearHistory() }
                            @Suppress("DEPRECATION")
                            runCatching { entry.webView.clearFormData() }
                        }
                    }
                    showClearDataDialog = false
                    onShowMessage("Cleared browsing data")
                }) { Text("Clear", color = GalaBrowserCyan) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDataDialog = false }) { Text("Cancel", color = GalaBrowserTextMuted) }
            }
        )
    }

    jsDialogRequest?.let { req ->
        BrowserJsDialog(
            title = req.title,
            message = req.message,
            isPrompt = req.isPrompt,
            showCancel = req.showCancel,
            defaultPromptValue = req.defaultValue,
            onConfirm = { value ->
                jsDialogRequest = null
                req.onConfirm(value)
            },
            onCancel = {
                jsDialogRequest = null
                req.onCancel()
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CircularSpeedDialItem(
    shortcut: BrowserShortcutEntity,
    accentColor: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val host = remember(shortcut.url) { extractHost(shortcut.url) }
    val faviconUrl = remember(host) {
        if (host.contains(".")) "https://www.google.com/s2/favicons?sz=128&domain=$host" else null
    }
    val fallbackAccent = Color(shortcut.accentHex)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(vertical = 4.dp)
            .testTag("speed_dial_${shortcut.title.lowercase()}")
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(com.example.ui.theme.LocalGlassTokens.current.sheetFill)
                .border(1.dp, accentColor.copy(alpha = 0.48f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            SpeedDialFallbackBadge(title = shortcut.title, accent = fallbackAccent)
            if (faviconUrl != null) {
                val context = LocalContext.current
                val imageRequest = remember(faviconUrl, context) {
                    ImageRequest.Builder(context)
                        .data(faviconUrl)
                        .size(96)
                        .crossfade(true)
                        .build()
                }
                AsyncImage(
                    model = imageRequest,
                    contentDescription = shortcut.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            }
        }
        Text(
            text = shortcut.title,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
            color = Color(0xFFD5E1E8),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SpeedDialFallbackBadge(title: String, accent: Color) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(accent.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title.firstOrNull()?.uppercase() ?: "W",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = accent
        )
    }
}

private data class BrowserPageError(
    val url: String,
    val message: String,
    val isSslError: Boolean = false
)

private data class BrowserJsDialogRequest(
    val title: String,
    val message: String,
    val isPrompt: Boolean,
    val showCancel: Boolean,
    val defaultValue: String = "",
    val onConfirm: (String) -> Unit,
    val onCancel: () -> Unit
)

private data class BrowserRedirectRequest(
    val tabId: String,
    val sourceHost: String,
    val targetUrl: String,
    val opensNewTab: Boolean,
    val isSecret: Boolean
)

private class PooledWebViewEntry(
    val tabId: String,
    val isSecret: Boolean,
    val webView: WebView,
    var lastAppliedDesktopSite: Boolean,
    var lastAppliedDarkMode: Boolean,
    var lastReportedProgress: Int = -1,
    var lastReportedLoading: Boolean? = null,
    var lastReportedUrl: String? = null,
    var isRendererDead: Boolean = false,
    @Volatile var shieldsActive: Boolean = true,
    @Volatile var currentPageHost: String = "",
    @Volatile var manualReloadPending: Boolean = false,
    var redirectOriginIndex: Int = -1,
    val redirectedUrls: MutableList<String> = mutableListOf()
)

private val NOOP_WEB_VIEW_CLIENT = WebViewClient()

private fun destroyPooledEntry(entry: PooledWebViewEntry) {
    val wv = entry.webView
    runCatching { (wv.parent as? ViewGroup)?.removeView(wv) }
    runCatching { wv.webChromeClient = null }
    runCatching { wv.webViewClient = NOOP_WEB_VIEW_CLIENT }
    runCatching { wv.removeJavascriptInterface("GalaMediaSniffer") }
    runCatching { wv.setFindListener(null) }
    runCatching { wv.setDownloadListener(null) }
    runCatching { wv.setOnTouchListener(null) }
    if (!entry.isRendererDead) {
        runCatching { wv.stopLoading() }
        // Never call clearCache(true) for secret tabs — Android WebView cache is app-wide.
        if (entry.isSecret) {
            runCatching { wv.clearHistory() }
            @Suppress("DEPRECATION")
            runCatching { wv.clearFormData() }
            runCatching { wv.clearMatches() }
        }
    }
    runCatching {
        wv.removeAllViews()
        wv.destroy()
    }
}

private fun resolveDownloadUri(
    context: Context,
    entity: BrowserDownloadEntity,
    liveState: LiveDownloadState?
): Uri? {
    val candidate = listOfNotNull(
        liveState?.contentUri?.takeIf { it.isNotBlank() },
        entity.localUri.takeIf { it.isNotBlank() },
        liveState?.localPath?.takeIf { it.isNotBlank() }
    ).firstOrNull() ?: return null
    return if (candidate.startsWith("content://")) {
        runCatching { Uri.parse(candidate) }.getOrNull()
    } else {
        val filePath = if (candidate.startsWith("file://")) {
            runCatching { Uri.parse(candidate).path }.getOrNull()
        } else {
            candidate
        }
        val file = filePath?.let { File(it) }?.takeIf { it.exists() } ?: return null
        runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
    }
}

private fun openDownloadedFile(
    context: Context,
    entity: BrowserDownloadEntity,
    liveState: LiveDownloadState?,
    onShowMessage: (String) -> Unit
) {
    val uri = resolveDownloadUri(context, entity, liveState)
    if (uri == null) {
        onShowMessage("Downloaded file is unavailable")
        return
    }
    val mime = entity.mimeType.ifBlank { "*/*" }
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }.onFailure {
        onShowMessage("No app found to open ${entity.fileName}")
    }
}

private fun shareDownloadedFile(
    context: Context,
    entity: BrowserDownloadEntity,
    liveState: LiveDownloadState?,
    onShowMessage: (String) -> Unit
) {
    val uri = resolveDownloadUri(context, entity, liveState)
    if (uri == null) {
        onShowMessage("Downloaded file is unavailable")
        return
    }
    val mime = entity.mimeType.ifBlank { "*/*" }
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(shareIntent, "Share ${entity.fileName}").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(chooser) }.onFailure {
        onShowMessage("Could not share ${entity.fileName}")
    }
}

private fun handleExternalNavigation(
    context: Context,
    view: WebView?,
    request: WebResourceRequest?
): Boolean {
    val uri = request?.url ?: return false
    val scheme = uri.scheme?.lowercase().orEmpty()
    if (scheme == "http" || scheme == "https" || scheme == "about") {
        return false
    }
    if (scheme == "file" || scheme == "content" || scheme == "javascript" || scheme == "data" || scheme == "blob") {
        return true
    }
    // Never launch external apps without an explicit user gesture.
    if (!request.hasGesture()) {
        return true
    }
    val pm = context.packageManager
    if (scheme == "intent") {
        runCatching {
            val intent = Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                component = null
                selector = null
            }
            if (intent.resolveActivity(pm) != null) {
                context.startActivity(intent)
            } else {
                val fallback = intent.getStringExtra("browser_fallback_url")
                val fbScheme = fallback?.let { runCatching { Uri.parse(it).scheme?.lowercase() }.getOrNull() }
                if (fallback != null && (fbScheme == "http" || fbScheme == "https")) {
                    view?.loadUrl(fallback)
                }
            }
        }
        return true
    }
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        if (intent.resolveActivity(pm) != null) {
            context.startActivity(intent)
        }
    }
    return true
}

@Composable
private fun BrowserErrorOverlay(
    error: BrowserPageError,
    accentColor: Color,
    canGoBack: Boolean,
    onRetry: () -> Unit,
    onGoBack: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.96f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = GalaBrowserSurface,
            border = BorderStroke(0.9.dp, if (error.isSslError) Color(0xFFFF6B81).copy(alpha = 0.55f) else GalaBrowserBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = if (error.isSslError) Color(0xFFFF6B81) else accentColor,
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = if (error.isSslError) "Connection not private" else "Page failed to load",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = error.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = GalaBrowserTextMuted,
                    textAlign = TextAlign.Center
                )
                if (error.url.isNotBlank()) {
                    Text(
                        text = extractHost(error.url),
                        style = MaterialTheme.typography.labelMedium,
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(onClick = onGoBack) {
                        Text(if (canGoBack) "Go Back" else "Start Page", color = GalaBrowserTextMuted)
                    }
                    if (!error.isSslError) {
                        Button(
                            onClick = onRetry,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black)
                        ) {
                            Text("Retry")
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun BrowserWebViewPane(
    tabId: String,
    initialUrl: String,
    pendingUrl: Pair<String, Long>?,
    desktopSite: Boolean,
    darkMode: Boolean,
    forceDarkWeb: Boolean,
    shieldsEnabled: Boolean,
    shieldsDisabledHosts: Set<String>,
    shieldsLevel: ShieldsLevel,
    shieldsHostAllowlist: Set<String>,
    isSecret: Boolean,
    webViewGeneration: Int,
    webViewPool: LinkedHashMap<String, PooledWebViewEntry>,
    isLifecycleResumed: Boolean,
    onBlockedRequest: (tabId: String, host: String, reason: BlockedReason, url: String) -> Unit,
    onMediaDetected: (tabId: String, url: String, pageTitle: String, pageUrl: String, mimeHint: String?, resHint: String) -> Unit,
    onClearDetectedMedia: (tabId: String) -> Unit,
    onFindMatchesUpdated: (activeOrdinal: Int, count: Int) -> Unit,
    onResetBlockedCount: (tabId: String) -> Unit,
    onConsumePendingUrl: () -> Unit,
    onWebViewReady: (WebView?) -> Unit,
    onStateChange: (
        tabId: String,
        title: String?,
        url: String?,
        progress: Int?,
        isLoading: Boolean?,
        canGoBack: Boolean,
        canGoForward: Boolean,
        allowBlankTitle: Boolean
    ) -> Unit,
    onPageStartedClearError: (tabId: String) -> Unit,
    onPageFinished: (tabId: String, title: String, url: String) -> Unit,
    onPageError: (tabId: String, error: BrowserPageError) -> Unit,
    onOpenNewTab: (url: String, isSecret: Boolean, parentTabId: String?, isRedirectedTab: Boolean) -> Unit,
    onRequestRedirectPermission: (BrowserRedirectRequest) -> Unit,
    onJsDialog: (BrowserJsDialogRequest) -> Unit,
    onShowFileChooser: (ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams?) -> Boolean,
    onShowCustomView: (View, WebChromeClient.CustomViewCallback?) -> Unit,
    onHideCustomView: () -> Unit,
    onStartDownload: (
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?,
        referer: String?,
        contentLength: Long,
        isSecretTab: Boolean
    ) -> Unit,
    autoScroller: BrowserTouchAutoScroller,
    onRenderProcessCrash: (tabId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentOnConsumePendingUrl by rememberUpdatedState(onConsumePendingUrl)
    val currentOnWebViewReady by rememberUpdatedState(onWebViewReady)
    val currentOnStateChange by rememberUpdatedState(onStateChange)
    val currentOnPageStartedClearError by rememberUpdatedState(onPageStartedClearError)
    val currentOnPageFinished by rememberUpdatedState(onPageFinished)
    val currentOnPageError by rememberUpdatedState(onPageError)
    val currentOnOpenNewTab by rememberUpdatedState(onOpenNewTab)
    val currentOnRequestRedirectPermission by rememberUpdatedState(onRequestRedirectPermission)
    val currentOnJsDialog by rememberUpdatedState(onJsDialog)
    val currentOnShowFileChooser by rememberUpdatedState(onShowFileChooser)
    val currentOnShowCustomView by rememberUpdatedState(onShowCustomView)
    val currentOnHideCustomView by rememberUpdatedState(onHideCustomView)
    val currentOnStartDownload by rememberUpdatedState(onStartDownload)
    val currentOnRenderProcessCrash by rememberUpdatedState(onRenderProcessCrash)
    val currentOnBlockedRequest by rememberUpdatedState(onBlockedRequest)
    val currentOnMediaDetected by rememberUpdatedState(onMediaDetected)
    val currentOnClearDetectedMedia by rememberUpdatedState(onClearDetectedMedia)
    val currentOnFindMatchesUpdated by rememberUpdatedState(onFindMatchesUpdated)
    val currentOnResetBlockedCount by rememberUpdatedState(onResetBlockedCount)
    val currentShieldsEnabled by rememberUpdatedState(shieldsEnabled)
    val currentShieldsDisabledHosts by rememberUpdatedState(shieldsDisabledHosts)
    val currentShieldsLevel by rememberUpdatedState(shieldsLevel)
    val currentShieldsHostAllowlist by rememberUpdatedState(shieldsHostAllowlist)
    val currentForceDarkWeb by rememberUpdatedState(forceDarkWeb)

    LaunchedEffect(pendingUrl, tabId, webViewGeneration) {
        val (url, _) = pendingUrl ?: return@LaunchedEffect
        val wv = webViewPool[tabId]?.webView ?: return@LaunchedEffect
        currentOnPageStartedClearError(tabId)
        wv.loadUrl(url)
        currentOnConsumePendingUrl()
    }

    fun createPooledEntry(entryTabId: String, entryIsSecret: Boolean, loadTarget: String): PooledWebViewEntry {
        var entry: PooledWebViewEntry? = null
        val webView = WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(android.graphics.Color.BLACK)
            isVerticalScrollBarEnabled = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            isNestedScrollingEnabled = true
            runCatching { setLayerType(View.LAYER_TYPE_HARDWARE, null) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false) }
            }
            @SuppressLint("ClickableViewAccessibility")
            setOnTouchListener { _, event ->
                autoScroller.onHostTouchEvent(event)
                false
            }
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = !entryIsSecret
                databaseEnabled = !entryIsSecret
                allowFileAccess = false
                allowContentAccess = false
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                saveFormData = false
                setSupportMultipleWindows(true)
                javaScriptCanOpenWindowsAutomatically = false
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                loadWithOverviewMode = true
                useWideViewPort = true
                textZoom = 100
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                cacheMode = if (entryIsSecret) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_CACHE_ELSE_NETWORK
                userAgentString = if (desktopSite) DESKTOP_USER_AGENT else null
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    offscreenPreRaster = true
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    safeBrowsingEnabled = true
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    isAlgorithmicDarkeningAllowed = darkMode
                }
            }
            val initialShieldsActive = BrowserShieldsEngine.isShieldsActiveForPage(
                loadTarget,
                currentShieldsEnabled,
                currentShieldsDisabledHosts
            )
            runCatching {
                val cm = CookieManager.getInstance()
                cm.setAcceptCookie(true)
                // Disable third-party tracking cookies when Shields are ON or in secret tabs;
                // keep first-party cookies active so logins and site preferences work properly.
                cm.setAcceptThirdPartyCookies(this, !entryIsSecret && !initialShieldsActive)
            }
            setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
                currentOnFindMatchesUpdated(activeMatchOrdinal, numberOfMatches)
            }
            addJavascriptInterface(
                object {
                    @JavascriptInterface
                    fun onMediaFound(url: String?, mime: String?, res: String?, title: String?) {
                        val safeUrl = url?.trim().orEmpty()
                        if (safeUrl.isEmpty()) return
                        post {
                            val pageUrl = this@apply.url.orEmpty()
                            val pageTitle = title?.takeIf { it.isNotBlank() } ?: this@apply.title.orEmpty()
                            currentOnMediaDetected(
                                entryTabId,
                                safeUrl,
                                pageTitle,
                                pageUrl,
                                mime?.takeIf { it.isNotBlank() },
                                res.orEmpty()
                            )
                        }
                    }
                },
                "GalaMediaSniffer"
            )
            setDownloadListener { url, userAgent, contentDisposition, mimeType, contentLength ->
                currentOnStartDownload(
                    url,
                    userAgent,
                    contentDisposition,
                    mimeType,
                    this.url,
                    contentLength,
                    entryIsSecret
                )
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    val isLoading = newProgress < 100
                    val currentUrl = view?.url
                    val currentEntry = entry
                    val shouldEmit = newProgress == 0 ||
                        newProgress == 100 ||
                        currentEntry == null ||
                        currentEntry.lastReportedLoading != isLoading ||
                        currentEntry.lastReportedUrl != currentUrl ||
                        abs(newProgress - currentEntry.lastReportedProgress) >= 5
                    if (!shouldEmit) return
                    currentEntry?.lastReportedProgress = newProgress
                    currentEntry?.lastReportedLoading = isLoading
                    currentEntry?.lastReportedUrl = currentUrl
                    currentOnStateChange(
                        entryTabId,
                        view?.title,
                        currentUrl,
                        newProgress,
                        isLoading,
                        view?.canGoBack() == true,
                        view?.canGoForward() == true,
                        false
                    )
                    if (newProgress >= 15 && currentEntry?.shieldsActive == true) {
                        val js = BrowserShieldsEngine.cosmeticFilterJsForLevel(currentShieldsLevel)
                        if (js.isNotEmpty()) view?.evaluateJavascript(js, null)
                    }
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    currentOnStateChange(
                        entryTabId,
                        title,
                        view?.url,
                        null,
                        null,
                        view?.canGoBack() == true,
                        view?.canGoForward() == true,
                        false
                    )
                }

                override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                    super.onReceivedIcon(view, icon)
                    BrowserTabSnapshotCache.putFavicon(
                        tabId = entryTabId,
                        url = view?.url.orEmpty(),
                        icon = icon,
                        isSecret = entryIsSecret
                    )
                }

                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: Message?
                ): Boolean {
                    if (!isUserGesture || resultMsg == null) return false
                    val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                    val tempWebView = runCatching { WebView(context) }.getOrNull() ?: return false
                    var handled = false
                    tempWebView.settings.apply {
                        javaScriptEnabled = false
                        allowFileAccess = false
                        allowContentAccess = false
                    }
                    tempWebView.webViewClient = object : WebViewClient() {
                        private fun dispatchOnce(targetUrl: String?) {
                            if (handled) return
                            handled = true
                            val safeUrl = targetUrl.orEmpty()
                            val scheme = runCatching { Uri.parse(safeUrl).scheme?.lowercase() }.getOrNull()
                            if (scheme == "http" || scheme == "https") {
                                val targetUri = runCatching { Uri.parse(safeUrl) }.getOrNull()
                                val blockedByShields = entry?.shieldsActive == true && targetUri != null &&
                                    BrowserShieldsEngine.shouldBlockRedirect(
                                        targetUri = targetUri,
                                        currentPageUrl = entry?.lastReportedUrl,
                                        hasGesture = isUserGesture,
                                        isRedirect = false,
                                        level = currentShieldsLevel,
                                        hostAllowlist = currentShieldsHostAllowlist
                                    )
                                if (blockedByShields) {
                                    currentOnBlockedRequest(
                                        entryTabId,
                                        BrowserShieldsEngine.normalizeHost(safeUrl),
                                        BlockedReason.POPUP,
                                        safeUrl
                                    )
                                } else {
                                    val sourceHost = BrowserShieldsEngine.normalizeHost(entry?.lastReportedUrl.orEmpty())
                                    val targetHost = BrowserShieldsEngine.normalizeHost(safeUrl)
                                    val isCrossSite = sourceHost.isNotEmpty() && targetHost.isNotEmpty() &&
                                        !BrowserShieldsEngine.isSameSite(sourceHost, targetHost)
                                    if (isCrossSite) {
                                        currentOnRequestRedirectPermission(
                                            BrowserRedirectRequest(
                                                tabId = entryTabId,
                                                sourceHost = sourceHost,
                                                targetUrl = safeUrl,
                                                opensNewTab = true,
                                                isSecret = entryIsSecret
                                            )
                                        )
                                    } else {
                                        currentOnOpenNewTab(safeUrl, entryIsSecret, entryTabId, false)
                                    }
                                }
                            }
                            tempWebView.post {
                                runCatching {
                                    tempWebView.stopLoading()
                                    tempWebView.webViewClient = NOOP_WEB_VIEW_CLIENT
                                    tempWebView.destroy()
                                }
                            }
                        }

                        override fun shouldOverrideUrlLoading(v: WebView?, request: WebResourceRequest?): Boolean {
                            dispatchOnce(request?.url?.toString())
                            return true
                        }

                        override fun onPageStarted(v: WebView?, url: String?, favicon: Bitmap?) {
                            dispatchOnce(url)
                        }
                    }
                    transport.webView = tempWebView
                    resultMsg.sendToTarget()
                    return true
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    if (filePathCallback == null) return false
                    return currentOnShowFileChooser(filePathCallback, fileChooserParams)
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (view != null) {
                        currentOnShowCustomView(view, callback)
                    } else {
                        runCatching { callback?.onCustomViewHidden() }
                    }
                }

                override fun onHideCustomView() {
                    currentOnHideCustomView()
                }

                override fun onGeolocationPermissionsShowPrompt(
                    origin: String?,
                    callback: GeolocationPermissions.Callback?
                ) {
                    callback?.invoke(origin, false, false)
                }

                override fun onPermissionRequest(request: PermissionRequest?) {
                    request?.deny()
                }

                override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                    currentOnJsDialog(
                        BrowserJsDialogRequest(
                            title = extractHost(url.orEmpty()),
                            message = message.orEmpty(),
                            isPrompt = false,
                            showCancel = false,
                            onConfirm = { result?.confirm() },
                            onCancel = { result?.cancel() }
                        )
                    )
                    return true
                }

                override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                    currentOnJsDialog(
                        BrowserJsDialogRequest(
                            title = extractHost(url.orEmpty()),
                            message = message.orEmpty(),
                            isPrompt = false,
                            showCancel = true,
                            onConfirm = { result?.confirm() },
                            onCancel = { result?.cancel() }
                        )
                    )
                    return true
                }

                override fun onJsPrompt(
                    view: WebView?,
                    url: String?,
                    message: String?,
                    defaultValue: String?,
                    result: JsPromptResult?
                ): Boolean {
                    currentOnJsDialog(
                        BrowserJsDialogRequest(
                            title = extractHost(url.orEmpty()),
                            message = message.orEmpty(),
                            isPrompt = true,
                            showCancel = true,
                            defaultValue = defaultValue.orEmpty(),
                            onConfirm = { value -> result?.confirm(value) },
                            onCancel = { result?.cancel() }
                        )
                    )
                    return true
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): android.webkit.WebResourceResponse? {
                    val activeEntry = entry
                    if (request != null) {
                        val reqUri = request.url
                        val reqUrl = reqUri?.toString().orEmpty()
                        val reqHost = BrowserShieldsEngine.normalizeHost(reqUri?.host ?: reqUrl)
                        if (activeEntry?.shieldsActive == true) {
                            val effectivePageHost = activeEntry.currentPageHost.ifBlank {
                                BrowserShieldsEngine.normalizeHost(
                                    request.requestHeaders?.get("Referer")
                                        ?: request.requestHeaders?.get("referer")
                                )
                            }
                            val reason = BrowserShieldsEngine.classifyBlockedRequest(
                                requestUrl = reqUrl,
                                requestHost = reqUri?.host,
                                pageHost = effectivePageHost,
                                isMainFrame = request.isForMainFrame,
                                level = currentShieldsLevel,
                                hostAllowlist = currentShieldsHostAllowlist,
                                isSubFrame = !request.isForMainFrame
                            )
                            if (reason != null) {
                                currentOnBlockedRequest(entryTabId, reqHost, reason, reqUrl)
                                return BrowserShieldsEngine.createEmptyBlockedResponse(reqUrl)
                            }
                        }
                        // Permanent passive network-layer video & stream sniffer (MP4, WebM, HLS, DASH)
                        if (!request.isForMainFrame && BrowserMediaSniffer.classifyMediaUrl(reqUrl) != null) {
                            val pageUrl = activeEntry?.lastReportedUrl.orEmpty()
                            currentOnMediaDetected(
                                entryTabId,
                                reqUrl,
                                "",
                                pageUrl,
                                null,
                                ""
                            )
                        }
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    if (handleExternalNavigation(context, view, request)) {
                        return true
                    }
                    val activeEntry = entry
                    val uri = request?.url
                    if (uri != null) {
                        val scheme = uri.scheme?.lowercase().orEmpty()
                        if (scheme == "http" || scheme == "https") {
                            val targetUrl = uri.toString()
                            if (activeEntry?.shieldsActive == true &&
                                BrowserShieldsEngine.shouldBlockRedirect(
                                    targetUri = uri,
                                    currentPageUrl = activeEntry.lastReportedUrl,
                                    hasGesture = request.hasGesture(),
                                    isRedirect = request.isRedirect,
                                    level = currentShieldsLevel,
                                    hostAllowlist = currentShieldsHostAllowlist
                                )
                            ) {
                                currentOnBlockedRequest(
                                    entryTabId,
                                    BrowserShieldsEngine.normalizeHost(targetUrl),
                                    BlockedReason.REDIRECT,
                                    targetUrl
                                )
                                return true
                            }
                            val sourceUrl = activeEntry?.lastReportedUrl.orEmpty()
                            val sourceHost = BrowserShieldsEngine.normalizeHost(sourceUrl)
                            val targetHost = BrowserShieldsEngine.normalizeHost(targetUrl)
                            val isCrossSite = sourceHost.isNotEmpty() && targetHost.isNotEmpty() &&
                                !BrowserShieldsEngine.isSameSite(sourceHost, targetHost)
                            if (isCrossSite && request.isForMainFrame && (request.isRedirect || !request.hasGesture())) {
                                currentOnRequestRedirectPermission(
                                    BrowserRedirectRequest(
                                        tabId = entryTabId,
                                        sourceHost = sourceHost,
                                        targetUrl = targetUrl,
                                        opensNewTab = false,
                                        isSecret = entryIsSecret
                                    )
                                )
                                return true
                            }
                        }
                    }
                    return false
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    val safeUrl = url.orEmpty()
                    val host = BrowserShieldsEngine.normalizeHost(safeUrl)
                    val prevHost = entry?.currentPageHost.orEmpty()
                    if (prevHost.isNotEmpty() && prevHost != host) {
                        currentOnClearDetectedMedia(entryTabId)
                    }
                    val activeEntry = entry
                    if (activeEntry != null && activeEntry.redirectOriginIndex >= 0 && safeUrl.isNotBlank()) {
                        if (safeUrl !in activeEntry.redirectedUrls) {
                            activeEntry.redirectedUrls.add(safeUrl)
                        }
                    }
                    val shieldsActive = BrowserShieldsEngine.isShieldsActiveForPage(
                        safeUrl,
                        currentShieldsEnabled,
                        currentShieldsDisabledHosts
                    )
                    entry?.currentPageHost = host
                    entry?.shieldsActive = shieldsActive
                    runCatching {
                        if (view != null) {
                            CookieManager.getInstance().setAcceptThirdPartyCookies(
                                view,
                                !entryIsSecret && !shieldsActive
                            )
                        }
                    }
                    if (shieldsActive &&
                        (safeUrl.startsWith("http://") || safeUrl.startsWith("https://"))
                    ) {
                        val js = BrowserShieldsEngine.cosmeticFilterJsForLevel(currentShieldsLevel)
                        if (js.isNotEmpty()) view?.evaluateJavascript(js, null)
                    }
                    currentOnResetBlockedCount(entryTabId)
                    currentOnPageStartedClearError(entryTabId)
                    entry?.lastReportedProgress = 12
                    entry?.lastReportedLoading = true
                    entry?.lastReportedUrl = url
                    currentOnStateChange(
                        entryTabId,
                        view?.title,
                        url,
                        12,
                        true,
                        view?.canGoBack() == true,
                        view?.canGoForward() == true,
                        false
                    )
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    val safeUrl = url.orEmpty()
                    val safeTitle = view?.title.orEmpty()
                    entry?.lastReportedProgress = 100
                    entry?.lastReportedLoading = false
                    entry?.lastReportedUrl = safeUrl
                    if (entry?.manualReloadPending == true && !entryIsSecret) {
                        entry?.manualReloadPending = false
                        view?.settings?.cacheMode = WebSettings.LOAD_CACHE_ELSE_NETWORK
                    }
                    val isWebUrl = safeUrl.startsWith("http://") || safeUrl.startsWith("https://")
                    if (isWebUrl) {
                        if (entry?.shieldsActive == true) {
                            val js = BrowserShieldsEngine.cosmeticFilterJsForLevel(currentShieldsLevel)
                            if (js.isNotEmpty()) view?.evaluateJavascript(js, null)
                        }
                        if (currentForceDarkWeb) {
                            view?.evaluateJavascript(BrowserJsTools.DARK_WEB_CSS_JS, null)
                        }
                        // Inject permanent Quetta-style Video Downloader sniffer
                        view?.evaluateJavascript(BrowserMediaSniffer.MEDIA_SNIFFER_JS, null)
                    }
                    currentOnStateChange(
                        entryTabId,
                        safeTitle,
                        safeUrl,
                        100,
                        false,
                        view?.canGoBack() == true,
                        view?.canGoForward() == true,
                        true
                    )
                    if (safeUrl.isNotBlank()) {
                        currentOnPageFinished(entryTabId, safeTitle, safeUrl)
                        if (!entryIsSecret && isWebUrl) {
                            // Capture GPU-accurate PixelCopy screenshot twice so slow images/fonts settle cleanly
                            listOf(420L, 1450L).forEach { delayMs ->
                                view?.postDelayed({
                                    if (entry?.isRendererDead != true && view.url == safeUrl) {
                                        BrowserTabSnapshotCache.capture(
                                            context = context,
                                            tabId = entryTabId,
                                            webView = view,
                                            isSecret = false,
                                            force = delayMs == 420L
                                        )
                                    }
                                }, delayMs)
                            }
                        }
                    }
                }

                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                    super.doUpdateVisitedHistory(view, url, isReload)
                    val safeUrl = url ?: view?.url
                    entry?.lastReportedUrl = safeUrl
                    currentOnStateChange(
                        entryTabId,
                        view?.title,
                        safeUrl,
                        null,
                        null,
                        view?.canGoBack() == true,
                        view?.canGoForward() == true,
                        false
                    )
                }

                override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                    handler?.cancel()
                    val failingUrl = error?.url.orEmpty().ifBlank { view?.url.orEmpty() }
                    currentOnPageError(
                        entryTabId,
                        BrowserPageError(
                            url = failingUrl,
                            message = "The site's security certificate could not be verified. Connection blocked for your safety.",
                            isSslError = true
                        )
                    )
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        val failingUrl = request.url?.toString().orEmpty()
                        val desc = error?.description?.toString().orEmpty()
                            .ifBlank { "Unable to reach this page. Check your connection and try again." }
                        currentOnPageError(
                            entryTabId,
                            BrowserPageError(
                                url = failingUrl,
                                message = desc,
                                isSslError = false
                            )
                        )
                    }
                }

                override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                    entry?.isRendererDead = true
                    currentOnRenderProcessCrash(entryTabId)
                    return true
                }
            }
        }
        val created = PooledWebViewEntry(
            tabId = entryTabId,
            isSecret = entryIsSecret,
            webView = webView,
            lastAppliedDesktopSite = desktopSite,
            lastAppliedDarkMode = darkMode,
            shieldsActive = BrowserShieldsEngine.isShieldsActiveForPage(
                loadTarget,
                currentShieldsEnabled,
                currentShieldsDisabledHosts
            ),
            currentPageHost = BrowserShieldsEngine.normalizeHost(loadTarget)
        )
        entry = created
        if (loadTarget.isNotBlank()) {
            webView.loadUrl(loadTarget)
        }
        return created
    }

    AndroidView(
        factory = { ctx ->
            FrameLayout(ctx).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
        },
        update = { container ->
            // Read generation so Compose re-runs update after renderer-crash recovery.
            @Suppress("UNUSED_EXPRESSION")
            webViewGeneration

            val existing = webViewPool[tabId]
            val entry = if (existing == null || existing.isRendererDead || existing.isSecret != isSecret) {
                if (existing != null) {
                    webViewPool.remove(tabId)
                    destroyPooledEntry(existing)
                }
                val created = createPooledEntry(tabId, isSecret, initialUrl)
                webViewPool[tabId] = created
                while (webViewPool.size > MAX_POOLED_WEBVIEWS) {
                    val oldestKey = webViewPool.keys.firstOrNull { it != tabId } ?: break
                    webViewPool.remove(oldestKey)?.let { destroyPooledEntry(it) }
                }
                created
            } else {
                existing
            }

            if (entry.lastAppliedDesktopSite != desktopSite) {
                entry.lastAppliedDesktopSite = desktopSite
                entry.webView.settings.userAgentString = if (desktopSite) DESKTOP_USER_AGENT else null
                entry.webView.reload()
            }
            if (entry.lastAppliedDarkMode != darkMode) {
                entry.lastAppliedDarkMode = darkMode
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    entry.webView.settings.isAlgorithmicDarkeningAllowed = darkMode
                }
            }
            val latestShieldsActive = BrowserShieldsEngine.isShieldsActiveForPage(
                entry.currentPageHost.ifBlank { initialUrl },
                shieldsEnabled,
                shieldsDisabledHosts
            )
            if (entry.shieldsActive != latestShieldsActive) {
                entry.shieldsActive = latestShieldsActive
                runCatching {
                    CookieManager.getInstance().setAcceptThirdPartyCookies(
                        entry.webView,
                        !entry.isSecret && !latestShieldsActive
                    )
                }
            }

            val currentChild = if (container.childCount > 0) container.getChildAt(0) as? WebView else null
            if (currentChild !== entry.webView) {
                currentChild?.let { prev ->
                    runCatching { prev.onPause() }
                }
                (entry.webView.parent as? ViewGroup)?.removeView(entry.webView)
                container.removeAllViews()
                container.addView(
                    entry.webView,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
                if (isLifecycleResumed) {
                    runCatching { entry.webView.onResume() }
                }
                currentOnWebViewReady(entry.webView)
                val restoredUrl = entry.webView.url
                if (!restoredUrl.isNullOrBlank()) {
                    currentOnStateChange(
                        tabId,
                        entry.webView.title,
                        restoredUrl,
                        entry.lastReportedProgress.takeIf { it >= 0 },
                        entry.lastReportedLoading,
                        entry.webView.canGoBack(),
                        entry.webView.canGoForward(),
                        false
                    )
                }
            }
        },
        modifier = modifier
    )
}

@Composable
private fun BrowserDockedSongBar(
    currentTrack: TrackEntity?,
    activeOnlineStream: ResolvedAudioStream?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    positionMs: Long,
    positionMsProvider: (() -> Long)? = null,
    durationMs: Long,
    accentColor: Color,
    onExpandNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onCloseOnlineStream: () -> Unit,
    onCollapse: () -> Unit
) {
    val title = activeOnlineStream?.title ?: currentTrack?.title.orEmpty()
    val artist = activeOnlineStream?.let {
        listOfNotNull(it.artist.takeIf { a -> a.isNotBlank() }, it.providerLabel.takeIf { p -> p.isNotBlank() })
            .joinToString(" · ")
    } ?: currentTrack?.artist.orEmpty()
    val totalMs = durationMs.coerceAtLeast(
        activeOnlineStream?.let { it.durationSeconds * 1000L } ?: currentTrack?.durationMs ?: 0L
    )
    // Sample positionMsProvider into a draw-phase-only Float state so neither BrowserScreen
    // nor BrowserDockedSongBar recomposes on 120ms music ticks.
    val initialProgress = if (totalMs > 0L) {
        ((positionMsProvider?.invoke() ?: positionMs).toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    var barProgress by remember(totalMs, currentTrack?.fingerprint, activeOnlineStream?.streamUrl) {
        mutableFloatStateOf(initialProgress)
    }
    LaunchedEffect(positionMsProvider, isPlaying, totalMs, positionMs) {
        if (positionMsProvider == null) {
            barProgress = if (totalMs > 0L) (positionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f
            return@LaunchedEffect
        }
        fun sampleNow() {
            barProgress = if (totalMs > 0L) {
                (positionMsProvider().toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
        }
        sampleNow()
        if (isPlaying && totalMs > 0L) {
            while (true) {
                kotlinx.coroutines.delay(120L)
                sampleNow()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0A0E14).copy(alpha = 0.92f))
            .testTag("browser_docked_song_bar")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(Color.White.copy(alpha = 0.12f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .graphicsLayer {
                        scaleX = barProgress
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .background(accentColor)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clickable(onClick = onExpandNowPlaying)
                .padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(0.8.dp, if (isPlaying) accentColor.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (activeOnlineStream != null) {
                    SubcomposeAsyncImage(
                        model = activeOnlineStream.thumbnailUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        error = {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
                        }
                    )
                } else if (currentTrack != null) {
                    TrackArtwork(
                        albumId = currentTrack.albumId,
                        title = currentTrack.title,
                        cornerRadius = 10.dp,
                        fingerprint = currentTrack.fingerprint,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title.ifBlank { "Now Playing" },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (artist.isNotBlank()) {
                    Text(
                        text = artist,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                        color = Color.White.copy(alpha = 0.66f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier.testTag("browser_song_bar_play_pause")
            ) {
                if (isBuffering) {
                    CircularProgressIndicator(
                        color = accentColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = accentColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            IconButton(
                onClick = onSkipNext,
                modifier = Modifier.testTag("browser_song_bar_next")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next track",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            if (activeOnlineStream != null) {
                IconButton(
                    onClick = onCloseOnlineStream,
                    modifier = Modifier.testTag("browser_song_bar_close")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close online player",
                        tint = GalaBrowserTextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            IconButton(
                onClick = onCollapse,
                modifier = Modifier.testTag("browser_song_bar_collapse")
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Collapse song bar",
                    tint = GalaBrowserTextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
