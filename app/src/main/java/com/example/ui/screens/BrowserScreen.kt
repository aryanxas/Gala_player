package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.View
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenLockRotation
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.animation.core.tween
import androidx.compose.ui.res.painterResource
import coil.compose.AsyncImage
import com.example.R
import com.example.feedback.LocalUiFeedback
import com.example.ui.components.BrowserOverflowMenu
import com.example.ui.components.LocalCustomAppLogo
import java.io.File
import com.example.ui.easteregg.LocalSecretEggController
import com.example.ui.easteregg.SecretEggMode
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.view.HapticFeedbackConstants
import com.example.browser.BrowserSecurityHelper
import com.example.browser.SniffedVideo
import com.example.browser.VideoLongPressHelper
import com.example.browser.VideoSnifferBridge
import com.example.browser.VideoSnifferJsBridge
import com.example.data.local.BrowserDownloadEntity
import com.example.data.local.BrowserShortcutEntity
import com.example.ui.components.BrowserAutoScrollOverlay
import com.example.ui.components.GalaMotion
import com.example.ui.components.GalaSlider
import com.example.ui.components.VideoLongPressPromptOverlay
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.trackBackground
import com.example.ui.viewmodel.BrowserModal
import com.example.ui.viewmodel.BrowserTab
import com.example.ui.viewmodel.BrowserViewModel
import com.example.ui.viewmodel.LongPressPromptState
import org.json.JSONTokener

private const val MOBILE_USER_AGENT_SUFFIX = ""
private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

private const val FORCE_DARK_CSS_JS = """
(function() {
  var id = 'gala_dark_style';
  var existing = document.getElementById(id);
  if (existing) return;
  var style = document.createElement('style');
  style.id = id;
  style.textContent = 'html { background: #0B0E11 !important; color-scheme: dark !important; } body { background-color: #0B0E11 !important; color: #E8ECEF !important; }';
  document.head && document.head.appendChild(style);
})();
"""

private const val REMOVE_DARK_CSS_JS = """
(function() {
  var el = document.getElementById('gala_dark_style');
  if (el) el.remove();
})();
"""

private const val EXTRACT_READER_TEXT_JS = """
(function() {
  var main = document.querySelector('article') || document.querySelector('main') || document.body;
  var raw = main ? (main.innerText || '') : '';
  return raw.slice(0, 24000);
})();
"""

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BrowserScreen(
    browserViewModel: BrowserViewModel,
    isOfflineMode: Boolean,
    hasActiveTrack: Boolean,
    onGoOnline: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onImportDownloadedAudio: (Uri) -> Unit,
    onRescanLibrary: () -> Unit,
    onShowMessage: (String) -> Unit,
    onChromeHiddenChange: (Boolean) -> Unit,
    onExitBrowser: () -> Unit = {},
    miniPlayerSlot: (@Composable () -> Unit)? = null,
    onOutsideTapMiniPlayer: () -> Unit = {},
    onTouchInsideMiniPlayer: () -> Unit = {},
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val context = LocalContext.current
    val activity = context as? Activity
    val focusManager = LocalFocusManager.current
    val secretEgg = LocalSecretEggController.current

    val prefs by browserViewModel.preferences.collectAsStateWithLifecycle()
    val browserTheme = rememberBrowserThemeColors(useSongTheme = hasActiveTrack && prefs.dynamicArtEnabled)
    val tabs by browserViewModel.tabs.collectAsStateWithLifecycle()
    val activeTab by browserViewModel.activeTab.collectAsStateWithLifecycle()
    val shortcuts by browserViewModel.shortcuts.collectAsStateWithLifecycle()
    val history by browserViewModel.history.collectAsStateWithLifecycle()
    val downloads by browserViewModel.downloads.collectAsStateWithLifecycle()
    val isDrawerExpanded by browserViewModel.isDrawerExpanded.collectAsStateWithLifecycle()
    val isFullScreen by browserViewModel.isFullScreen.collectAsStateWithLifecycle()
    val isDimmerVisible by browserViewModel.isDimmerVisible.collectAsStateWithLifecycle()
    val isSpeedDialExpanded by browserViewModel.isSpeedDialExpanded.collectAsStateWithLifecycle()
    val activeModal by browserViewModel.activeModal.collectAsStateWithLifecycle()
    val editingShortcut by browserViewModel.editingShortcut.collectAsStateWithLifecycle()
    val sniffedVideosMap by browserViewModel.sniffedVideosByTab.collectAsStateWithLifecycle()
    val snifferDownloadProgress by browserViewModel.snifferDownloadProgress.collectAsStateWithLifecycle()
    val isExtractingPage by browserViewModel.isExtractingPage.collectAsStateWithLifecycle()
    val extractionError by browserViewModel.extractionError.collectAsStateWithLifecycle()
    val activeDownloadMetrics by browserViewModel.activeDownloadMetrics.collectAsStateWithLifecycle()
    val pendingHlsSelection by browserViewModel.pendingHlsSelection.collectAsStateWithLifecycle()
    val isParsingHls by browserViewModel.isParsingHls.collectAsStateWithLifecycle()
    val downloadedSnifferIds by browserViewModel.downloadedSnifferIds.collectAsStateWithLifecycle()
    val probingSizeIds by browserViewModel.probingSizeIds.collectAsStateWithLifecycle()
    val resolvingPlayVideoId by browserViewModel.resolvingPlayVideoId.collectAsStateWithLifecycle()
    val playingOnlineVideo by browserViewModel.playingOnlineVideo.collectAsStateWithLifecycle()
    val longPressPrompt by browserViewModel.longPressPrompt.collectAsStateWithLifecycle()

    // Retractable Auto Scroll floating controller state
    var isAutoScrollVisible by remember { mutableStateOf(false) }
    var isAutoScrollPlaying by remember { mutableStateOf(false) }
    var autoScrollSpeed by remember { mutableFloatStateOf(1.0f) }

    val activeSniffedVideos = remember(sniffedVideosMap, activeTab.id) {
        sniffedVideosMap[activeTab.id].orEmpty()
    }
    val isExtractablePage = remember(activeTab.url) {
        VideoSnifferBridge.isExtractablePageUrl(activeTab.url)
    }

    // Inform GalaApp to hide floating Mini Player / draggable Home dot during fullscreen, drawer, tab grid, or reader
    LaunchedEffect(isFullScreen, isDrawerExpanded, activeModal) {
        onChromeHiddenChange(
            isFullScreen || isDrawerExpanded || activeModal == BrowserModal.READER || activeModal == BrowserModal.TABS
        )
    }
    DisposableEffect(Unit) {
        onDispose { onChromeHiddenChange(false) }
    }

    // Keep-screen-awake and rotation-lock scoped to BrowserScreen lifecycle
    DisposableEffect(prefs.browserKeepAwake, prefs.browserRotationLocked) {
        if (prefs.browserKeepAwake) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        if (prefs.browserRotationLocked) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = prevOrientation
        }
    }

    // Toast / snackbar messages from BrowserViewModel
    LaunchedEffect(Unit) {
        browserViewModel.statusMessage.collect { onShowMessage(it) }
    }

    // Auto-rescan MediaStore when an audio file finishes downloading into Downloads/Gala Player
    LaunchedEffect(Unit) {
        browserViewModel.audioDownloadCompleted.collect { _ ->
            onRescanLibrary()
        }
    }

    // Listen to Android DownloadManager completion broadcasts (Android 13+ safe NOT_EXPORTED)
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == DownloadManager.ACTION_DOWNLOAD_COMPLETE) {
                    val dmId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                    if (dmId > 0L) {
                        browserViewModel.handleSystemDownloadComplete(dmId)
                    }
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    // Android 7–9 storage permission for DownloadManager destination folder
    var pendingDownload by remember { mutableStateOf<PendingDownload?>(null) }
    val legacyStorageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val req = pendingDownload
        pendingDownload = null
        if (granted && req != null) {
            browserViewModel.enqueueDownload(
                url = req.url,
                userAgent = req.userAgent,
                contentDisposition = req.contentDisposition,
                mimeType = req.mimeType
            )
        } else if (!granted) {
            onShowMessage("Storage permission needed to save to Downloads/Gala Player")
        }
    }

    val requestSafeDownload: (String, String?, String?, String?) -> Unit = { url, ua, cd, mime ->
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingDownload = PendingDownload(url, ua, cd, mime)
            legacyStorageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            browserViewModel.enqueueDownload(url, ua, cd, mime)
        }
    }

    // Per-tab WebView instances & Chrome-style thumbnails retained while tab exists
    val webViews = remember { mutableStateMapOf<String, WebView>() }
    val tabThumbnails = remember { mutableStateMapOf<String, Bitmap>() }

    val captureThumbnail: (String) -> Unit = { tabId ->
        val wv = webViews[tabId]
        if (wv != null && wv.width > 0 && wv.height > 0) {
            runCatching {
                val targetW = 360
                val scale = targetW.toFloat() / wv.width.toFloat()
                // Match the tab switcher preview card aspect ratio (0.84f) so headers aren't cropped
                val idealH = (targetW / 0.84f).toInt()
                val scaledViewH = (wv.height * scale).toInt().coerceAtLeast(220)
                val targetH = idealH.coerceAtMost(scaledViewH)
                val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.RGB_565)
                val canvas = Canvas(bmp)
                canvas.drawColor(android.graphics.Color.BLACK)
                canvas.scale(scale, scale)
                canvas.translate(-wv.scrollX.toFloat(), -wv.scrollY.toFloat())
                wv.draw(canvas)
                val old = tabThumbnails.put(tabId, bmp)
                if (old != null && old !== bmp && !old.isRecycled) old.recycle()
            }
        }
    }

    LaunchedEffect(Unit) {
        browserViewModel.closedTabIds.collect { tabId ->
            webViews.remove(tabId)?.apply {
                stopLoading()
                destroy()
            }
            tabThumbnails.remove(tabId)?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    LaunchedEffect(Unit) {
        browserViewModel.clearWebViewCacheSignal.collect {
            webViews.values.forEach { wv ->
                runCatching { wv.clearCache(true) }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViews.values.forEach { wv ->
                runCatching {
                    wv.stopLoading()
                    wv.destroy()
                }
            }
            webViews.clear()
            tabThumbnails.values.forEach { if (!it.isRecycled) it.recycle() }
            tabThumbnails.clear()
        }
    }

    // Omnibox text synced with active tab URL when not actively typing
    var omniboxText by remember { mutableStateOf("") }
    var isOmniboxFocused by remember { mutableStateOf(false) }
    LaunchedEffect(activeTab.id, activeTab.url, isOmniboxFocused) {
        if (!isOmniboxFocused) {
            omniboxText = activeTab.url.orEmpty()
        }
    }

    val isBookmarked = remember(shortcuts, activeTab.url) {
        activeTab.url != null && shortcuts.any { it.url == activeTab.url }
    }

    // Re-apply dark mode CSS across active WebView when toggled
    LaunchedEffect(prefs.browserDarkModeEnabled, activeTab.id) {
        webViews[activeTab.id]?.let { wv ->
            applyDarkMode(wv, prefs.browserDarkModeEnabled)
        }
    }

    // Dispatch tab action tokens (reload/stop/back/forward/desktop/reader/print) to active WebView
    LaunchedEffect(activeTab.reloadToken) {
        if (activeTab.reloadToken > 0) webViews[activeTab.id]?.reload()
    }
    LaunchedEffect(activeTab.stopToken) {
        if (activeTab.stopToken > 0) webViews[activeTab.id]?.stopLoading()
    }

    // Smooth frame-synced WebView auto-scrolling with fractional pixel accumulator
    LaunchedEffect(isAutoScrollVisible, isAutoScrollPlaying, autoScrollSpeed, activeTab.id, activeTab.url) {
        if (!isAutoScrollVisible || !isAutoScrollPlaying || activeTab.url == null) return@LaunchedEffect
        var lastFrameNanos = 0L
        var pixelCarry = 0f
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos != 0L) {
                    val dtSec = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    val wv = webViews[activeTab.id]
                    if (wv != null) {
                        if (!wv.canScrollVertically(1)) {
                            isAutoScrollPlaying = false
                        } else {
                            pixelCarry += (75f * autoScrollSpeed) * dtSec
                            val wholePx = pixelCarry.toInt()
                            if (wholePx != 0) {
                                wv.scrollBy(0, wholePx)
                                pixelCarry -= wholePx
                            }
                        }
                    }
                }
                lastFrameNanos = frameNanos
            }
        }
    }
    LaunchedEffect(activeTab.backToken) {
        if (activeTab.backToken > 0) {
            webViews[activeTab.id]?.let { wv ->
                if (wv.canGoBack()) wv.goBack() else browserViewModel.goHome()
            }
        }
    }
    LaunchedEffect(activeTab.forwardToken) {
        if (activeTab.forwardToken > 0) {
            webViews[activeTab.id]?.let { wv -> if (wv.canGoForward()) wv.goForward() }
        }
    }
    LaunchedEffect(activeTab.desktopToken) {
        if (activeTab.desktopToken > 0) {
            webViews[activeTab.id]?.let { wv ->
                configureDesktopUserAgent(wv, activeTab.isDesktopSite)
                if (activeTab.url != null) wv.reload()
            }
        }
    }
    LaunchedEffect(activeTab.readerRequestToken) {
        if (activeTab.readerRequestToken > 0) {
            val wv = webViews[activeTab.id]
            val tabId = activeTab.id
            val tabTitle = activeTab.title
            wv?.evaluateJavascript(EXTRACT_READER_TEXT_JS) { rawJson ->
                val text = decodeJsString(rawJson)
                browserViewModel.setReaderContent(tabId, tabTitle, text)
            }
        }
    }
    LaunchedEffect(activeTab.printRequestToken) {
        if (activeTab.printRequestToken > 0) {
            webViews[activeTab.id]?.let { wv ->
                runCatching {
                    val pm = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                    val jobName = "Gala_${activeTab.title.take(24).replace(Regex("[^A-Za-z0-9]"), "_")}"
                    pm?.print(jobName, wv.createPrintDocumentAdapter(jobName), PrintAttributes.Builder().build())
                }.onFailure {
                    onShowMessage("Printing is unavailable on this device")
                }
            }
        }
    }

    // Intercept Back press intelligently
    BackHandler(
        enabled = activeModal != BrowserModal.NONE ||
            longPressPrompt !is LongPressPromptState.Hidden ||
            isDrawerExpanded ||
            isDimmerVisible ||
            isFullScreen ||
            activeTab.url != null
    ) {
        when {
            activeModal != BrowserModal.NONE -> browserViewModel.closeModal()
            longPressPrompt !is LongPressPromptState.Hidden -> browserViewModel.dismissLongPressPrompt()
            isDrawerExpanded -> browserViewModel.setDrawerExpanded(false)
            isDimmerVisible -> browserViewModel.hideDimmer()
            isFullScreen -> browserViewModel.exitFullScreen()
            activeTab.canGoBack -> browserViewModel.triggerBack()
            activeTab.url != null -> browserViewModel.goHome()
        }
    }

    var rootOriginInWindow by remember { mutableStateOf(Offset.Zero) }
    var miniPlayerRectInWindow by remember { mutableStateOf<Rect?>(null) }

    val isProtocol69Active = secretEgg?.activeMode == SecretEggMode.PROTOCOL_69
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (isProtocol69Active) Color.Transparent else browserTheme.canvas)
            .onGloballyPositioned { coords -> rootOriginInWindow = coords.positionInRoot() }
            .pointerInput(miniPlayerSlot != null) {
                if (miniPlayerSlot == null) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val down = event.changes.firstOrNull { it.changedToDownIgnoreConsumed() }
                        if (down != null) {
                            val pointInRoot = rootOriginInWindow + down.position
                            val insideBar = miniPlayerRectInWindow?.contains(pointInRoot) == true
                            if (insideBar) {
                                onTouchInsideMiniPlayer()
                            } else {
                                onOutsideTapMiniPlayer()
                            }
                        }
                    }
                }
            }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar (hidden in fullscreen)
            AnimatedVisibility(
                visible = !isFullScreen,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isProtocol69Active) browserTheme.bar.copy(alpha = 0.72f) else browserTheme.bar)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val feedback = LocalUiFeedback.current

                        // Gala Player brand mark (tap to return Home, hold for browser start page)
                        val customLogoPath = LocalCustomAppLogo.current
                        val customLogoFile = remember(customLogoPath) {
                            customLogoPath?.let { File(it) }?.takeIf { it.exists() }
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .combinedClickable(
                                    onClick = {
                                        feedback?.buttonTap()
                                        onExitBrowser()
                                    },
                                    onLongClick = {
                                        feedback?.buttonTap()
                                        browserViewModel.goHome()
                                    }
                                )
                                .testTag("browser_nav_home"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black),
                                contentAlignment = Alignment.Center
                            ) {
                                if (customLogoFile != null) {
                                    AsyncImage(
                                        model = customLogoFile,
                                        contentDescription = "Gala Home (hold for browser start page)",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Image(
                                        painter = painterResource(id = R.drawable.gala_app_logo),
                                        contentDescription = "Gala Home (hold for browser start page)",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }

                        // Brave-inspired Pill Omnibox with 2D colorful Gala Browser logo on the left
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (activeTab.isIncognito) Color(0xFF1F1A2B) else browserTheme.surface,
                            border = BorderStroke(
                                width = if (isOmniboxFocused) 1.2.dp else 0.7.dp,
                                color = when {
                                    isOmniboxFocused -> atm.primary
                                    activeTab.isIncognito -> Color(0xFF7D65B8)
                                    else -> browserTheme.divider
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 12.dp, end = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (activeTab.isIncognito) {
                                    Icon(
                                        Icons.Rounded.VisibilityOff,
                                        contentDescription = "Incognito",
                                        tint = Color(0xFFC9B8FF),
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Image(
                                        painter = painterResource(id = R.drawable.ic_gala_browser_color),
                                        contentDescription = "Gala Browser",
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                    if (omniboxText.isEmpty()) {
                                        Text(
                                            text = "Search Gala or type URL",
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Normal
                                            ),
                                            color = atm.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Start,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    BasicTextField(
                                        value = omniboxText,
                                        onValueChange = { omniboxText = it },
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            color = atm.textPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Normal
                                        ),
                                        cursorBrush = SolidColor(atm.primary),
                                        keyboardOptions = KeyboardOptions(
                                            imeAction = ImeAction.Go,
                                            keyboardType = KeyboardType.Uri
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onGo = {
                                                focusManager.clearFocus()
                                                if (secretEgg?.tryBrowserCode(omniboxText) == true) {
                                                    omniboxText = ""
                                                } else {
                                                    browserViewModel.navigate(omniboxText)
                                                }
                                            }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged { isOmniboxFocused = it.isFocused }
                                            .testTag("browser_omnibox_input")
                                    )
                                }
                                if (omniboxText.isNotEmpty() && isOmniboxFocused) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Clear address",
                                        tint = atm.textSecondary,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clickable { omniboxText = "" }
                                    )
                                }
                            }
                        }

                        // Tab Switcher Button
                        IconButton(
                            onClick = {
                                feedback?.buttonTap()
                                captureThumbnail(activeTab.id)
                                browserViewModel.openModal(BrowserModal.TABS)
                            },
                            modifier = Modifier.testTag("browser_tabs_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .border(1.7.dp, atm.textPrimary, RoundedCornerShape(6.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (tabs.size > 99) "∞" else tabs.size.toString(),
                                    style = TextStyle(
                                        color = atm.textPrimary,
                                        fontSize = if (tabs.size > 9) 9.sp else 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }

                        // New Tab "+" Button
                        IconButton(
                            onClick = {
                                feedback?.buttonTap()
                                captureThumbnail(activeTab.id)
                                browserViewModel.newTab()
                            },
                            modifier = Modifier.testTag("browser_new_tab_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "New tab",
                                tint = atm.textPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        // Three-dot ("⋮") Chrome/Brave-style Menu right next to "+"
                        IconButton(
                            onClick = {
                                feedback?.buttonTap()
                                browserViewModel.toggleDrawer()
                            },
                            modifier = Modifier.testTag("browser_drawer_toggle")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Browser menu",
                                tint = atm.textPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // Slim loading bar
                    if (activeTab.isLoading && activeTab.progress in 1..99) {
                        LinearProgressIndicator(
                            progress = { activeTab.progress / 100f },
                            color = atm.primary,
                            trackColor = Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                        )
                    }

                    // Offline mode banner
                    if (isOfflineMode) {
                        Surface(
                            color = browserTheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.7.dp, atm.secondary.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = atm.secondary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Offline Mode is on",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = atm.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onGoOnline) {
                                    Text("Go Online", color = atm.primary, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            // Content Area: Start Page or WebView
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (activeTab.url == null) {
                    BrowserStartPage(
                        shortcuts = shortcuts,
                        isIncognito = activeTab.isIncognito,
                        isExpanded = isSpeedDialExpanded,
                        browserTheme = browserTheme,
                        onToggleExpanded = browserViewModel::toggleSpeedDialExpanded,
                        onOpenShortcut = { sc -> browserViewModel.navigate(sc.url) },
                        onEditShortcut = browserViewModel::startEditShortcut,
                        onAddShortcut = { browserViewModel.openModal(BrowserModal.ADD_SHORTCUT) },
                        bottomPadding = contentPadding.calculateBottomPadding()
                    )
                } else {
                    val tabSnapshot = activeTab
                    var pullFraction by remember(tabSnapshot.id) { mutableFloatStateOf(0f) }
                    val indicatorAlpha by animateFloatAsState(
                        targetValue = when {
                            tabSnapshot.isLoading && pullFraction > 0.1f -> 1f
                            pullFraction > 0.04f -> pullFraction.coerceIn(0f, 1f)
                            else -> 0f
                        },
                        label = "ptrAlpha"
                    )
                    val indicatorOffsetPx = (pullFraction * 120f).coerceIn(0f, 140f)
                    Box(modifier = Modifier.fillMaxSize()) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                val wv = webViews.getOrPut(tabSnapshot.id) {
                                    createHardenedWebView(
                                        context = ctx,
                                        tab = tabSnapshot,
                                        darkModeEnabled = { prefs.browserDarkModeEnabled },
                                        onVideoSniffed = { video ->
                                            browserViewModel.onVideoSniffed(tabSnapshot.id, video)
                                        },
                                        onYouTubePageChanged = { ytUrl, ytTitle, ua ->
                                            browserViewModel.onYouTubePageDetected(tabSnapshot.id, ytUrl, ytTitle, ua)
                                        },
                                        onVideoLongPressed = { payloadJson, ua ->
                                            browserViewModel.onVideoLongPressed(tabSnapshot.id, payloadJson, ua)
                                        },
                                        onPageScrolled = {
                                            browserViewModel.onWebViewScrolled()
                                        },
                                        onPageStarted = { url -> browserViewModel.onPageStarted(tabSnapshot.id, url) },
                                        onProgress = { prog -> browserViewModel.onProgressChanged(tabSnapshot.id, prog) },
                                        onPageFinished = { url, title, back, fwd ->
                                            browserViewModel.onPageFinished(tabSnapshot.id, url, title, back, fwd)
                                            captureThumbnail(tabSnapshot.id)
                                        },
                                        onNavState = { back, fwd -> browserViewModel.onNavStateUpdated(tabSnapshot.id, back, fwd) },
                                        onTitle = { title -> browserViewModel.onTitleReceived(tabSnapshot.id, title) },
                                        onDownload = { url, ua, cd, mime ->
                                            requestSafeDownload(url, ua, cd, mime)
                                        },
                                        onBlockedScheme = {
                                            onShowMessage("Blocked unsupported link type")
                                        }
                                    ).also { created ->
                                        tabSnapshot.url?.let { if (BrowserSecurityHelper.isSafeHttpUrl(it)) created.loadUrl(it) }
                                    }
                                }
                                (wv.parent as? android.view.ViewGroup)?.removeView(wv)
                                PullToRefreshWebViewFrame(
                                    context = ctx,
                                    webView = wv,
                                    onPullProgress = { fraction -> pullFraction = fraction },
                                    onRefresh = { browserViewModel.triggerReload() }
                                )
                            },
                            update = { frame ->
                                val wv = frame.webView
                                val currentUrl = tabSnapshot.url
                                if (currentUrl != null &&
                                    BrowserSecurityHelper.isSafeHttpUrl(currentUrl) &&
                                    wv.url.isNullOrBlank() &&
                                    tabSnapshot.isLoading
                                ) {
                                    wv.loadUrl(currentUrl)
                                }
                            }
                        )

                        if (indicatorAlpha > 0.02f) {
                            Surface(
                                shape = CircleShape,
                                color = browserTheme.surface,
                                border = BorderStroke(1.dp, atm.primary.copy(alpha = 0.65f)),
                                shadowElevation = 6.dp,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 10.dp)
                                    .size(40.dp)
                                    .graphicsLayer {
                                        alpha = indicatorAlpha
                                        translationY = indicatorOffsetPx
                                        val s = (0.65f + pullFraction * 0.35f).coerceIn(0.65f, 1.05f)
                                        scaleX = s
                                        scaleY = s
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (pullFraction >= 1f || tabSnapshot.isLoading) {
                                        CircularProgressIndicator(
                                            color = atm.primary,
                                            strokeWidth = 2.4.dp,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "Pull to refresh",
                                            tint = atm.primary,
                                            modifier = Modifier
                                                .size(22.dp)
                                                .graphicsLayer { rotationZ = pullFraction * 300f }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Brightness Dimmer Scrim Overlay
                val dimAlpha by animateFloatAsState(
                    targetValue = (1f - prefs.browserBrightness).coerceIn(0f, 0.78f),
                    animationSpec = GalaMotion.floatSpring(),
                    label = "browserDimAlpha"
                )
                if (dimAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = dimAlpha }
                            .background(Color.Black)
                    )
                }

                // Dimmer Quick Control Bar
                androidx.compose.animation.AnimatedVisibility(
                    visible = isDimmerVisible && !isDrawerExpanded,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = browserTheme.surface,
                        border = BorderStroke(0.8.dp, browserTheme.divider)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Brightness6, contentDescription = null, tint = atm.primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            GalaSlider(
                                value = prefs.browserBrightness,
                                onValueChange = browserViewModel::setBrightness,
                                valueRange = 0.22f..1.0f,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = browserViewModel::hideDimmer) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close brightness slider", tint = atm.textSecondary)
                            }
                        }
                    }
                }

                // Floating Exit Fullscreen Pill
                androidx.compose.animation.AnimatedVisibility(
                    visible = isFullScreen,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 24.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = browserTheme.surface.copy(alpha = 0.92f),
                        border = BorderStroke(0.9.dp, atm.primary.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { browserViewModel.exitFullScreen() }
                            .testTag("browser_exit_fullscreen")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.FullscreenExit,
                                contentDescription = "Exit full screen",
                                tint = atm.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Quetta-style Floating Video Download Badge with live detected count
                androidx.compose.animation.AnimatedVisibility(
                    visible = !isDrawerExpanded && activeTab.url != null && (activeSniffedVideos.isNotEmpty() || isExtractablePage),
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = 16.dp,
                            bottom = if (isFullScreen) 84.dp else 14.dp
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .testTag("browser_sniffer_fab")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = browserTheme.surface,
                            border = BorderStroke(1.3.dp, atm.primary),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .size(50.dp)
                                .align(Alignment.BottomStart)
                                .clip(CircleShape)
                                .clickable { browserViewModel.openModal(BrowserModal.SNIFFER) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "Detected downloadable media (${activeSniffedVideos.size})",
                                    tint = atm.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        if (activeSniffedVideos.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .align(Alignment.TopEnd)
                                    .clip(CircleShape)
                                    .background(atm.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (activeSniffedVideos.size > 99) "99+" else activeSniffedVideos.size.toString(),
                                    style = TextStyle(
                                        color = Color(0xFF04080C),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                )
                            }
                        }
                    }
                }

                // Retractable floating Auto Scroll finger circle & vertical speed slider
                androidx.compose.animation.AnimatedVisibility(
                    visible = isAutoScrollVisible && !isDrawerExpanded,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.CenterEnd)
                ) {
                    BrowserAutoScrollOverlay(
                        isPlaying = isAutoScrollPlaying,
                        speed = autoScrollSpeed,
                        onSpeedChange = { autoScrollSpeed = it },
                        onTogglePlaying = {
                            if (activeTab.url == null) {
                                onShowMessage("Open a webpage first to auto-scroll")
                            } else {
                                isAutoScrollPlaying = !isAutoScrollPlaying
                            }
                        },
                        onClose = {
                            isAutoScrollPlaying = false
                            isAutoScrollVisible = false
                        }
                    )
                }
            }

            // Music Player Bar neatly above system navigation bar (no docked browser bottom bar)
            if (!isFullScreen && miniPlayerSlot != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (browserTheme.isSongThemed) browserTheme.bar else browserTheme.canvas)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .onGloballyPositioned { coords ->
                            miniPlayerRectInWindow = Rect(coords.positionInRoot(), coords.size.toSize())
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    miniPlayerSlot()
                }
            } else if (!isFullScreen) {
                Spacer(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars))
            }
        }

        // Scrim behind Chrome/Brave-style 3-dot popup menu
        AnimatedVisibility(
            visible = isDrawerExpanded,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(120))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { browserViewModel.setDrawerExpanded(false) }
                    )
            )
        }

        // Chrome/Brave-style 3-dot ("⋮") popup menu anchored at top-right right below the "⋮" button
        AnimatedVisibility(
            visible = isDrawerExpanded,
            enter = androidx.compose.animation.scaleIn(
                initialScale = 0.88f,
                transformOrigin = TransformOrigin(1f, 0f),
                animationSpec = tween(170)
            ) + fadeIn(tween(140)),
            exit = androidx.compose.animation.scaleOut(
                targetScale = 0.90f,
                transformOrigin = TransformOrigin(1f, 0f),
                animationSpec = tween(120)
            ) + fadeOut(tween(100)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 56.dp, end = 8.dp)
        ) {
            BrowserOverflowMenu(
                browserTheme = browserTheme,
                darkModeEnabled = prefs.browserDarkModeEnabled,
                keepAwakeEnabled = prefs.browserKeepAwake,
                rotationLocked = prefs.browserRotationLocked,
                isFullScreen = isFullScreen,
                isAutoScrollActive = isAutoScrollVisible,
                isDimmerActive = prefs.browserBrightness < 0.99f,
                hasActiveTrack = hasActiveTrack,
                isCurrentBookmarked = isBookmarked,
                onBookmark = {
                    if (!activeTab.url.isNullOrBlank()) {
                        browserViewModel.toggleBookmarkForActiveTab()
                    } else {
                        browserViewModel.openModal(BrowserModal.ADD_SHORTCUT)
                    }
                    browserViewModel.setDrawerExpanded(false)
                },
                onReload = {
                    webViews[activeTab.id]?.reload()
                },
                onNewTab = {
                    captureThumbnail(activeTab.id)
                    browserViewModel.newTab()
                },
                onNewIncognitoTab = {
                    captureThumbnail(activeTab.id)
                    browserViewModel.openNewIncognitoTab()
                },
                onOpenDownloads = {
                    browserViewModel.setDrawerExpanded(false)
                    browserViewModel.syncDownloads()
                    browserViewModel.openModal(BrowserModal.DOWNLOADS)
                },
                onOpenBookmarks = {
                    browserViewModel.setDrawerExpanded(false)
                    browserViewModel.openModal(BrowserModal.BOOKMARKS)
                },
                onOpenHistory = {
                    browserViewModel.setDrawerExpanded(false)
                    browserViewModel.openModal(BrowserModal.HISTORY)
                },
                onTranslateTab = {
                    val currentUrl = activeTab.url
                    if (!currentUrl.isNullOrBlank()) {
                        val encoded = android.net.Uri.encode(currentUrl)
                        browserViewModel.navigate("https://translate.google.com/translate?sl=auto&tl=en&u=$encoded")
                    } else {
                        onShowMessage("Open a webpage first to translate it")
                    }
                },
                onToggleDarkMode = browserViewModel::toggleDarkMode,
                onToggleFullScreen = browserViewModel::toggleFullScreen,
                onToggleAutoScroll = {
                    val enable = !isAutoScrollVisible
                    isAutoScrollVisible = enable
                    isAutoScrollPlaying = enable && activeTab.url != null
                    browserViewModel.setDrawerExpanded(false)
                    if (enable && activeTab.url == null) {
                        onShowMessage("Open a webpage and tap the finger icon to start scrolling")
                    }
                },
                onToggleKeepAwake = browserViewModel::toggleKeepAwake,
                onToggleRotateLock = browserViewModel::toggleRotationLocked,
                onToggleDimmer = browserViewModel::toggleDimmer,
                onOpenSettings = {
                    browserViewModel.setDrawerExpanded(false)
                    browserViewModel.openModal(BrowserModal.SETTINGS)
                },
                onOpenClearData = {
                    browserViewModel.setDrawerExpanded(false)
                    browserViewModel.openModal(BrowserModal.CLEAR_DATA)
                },
                onGoStartPage = browserViewModel::goHome,
                onOpenMedia = {
                    browserViewModel.setDrawerExpanded(false)
                    onOpenNowPlaying()
                },
                onDismiss = { browserViewModel.setDrawerExpanded(false) }
            )
        }

        // Modals & Overlays
        when (activeModal) {
            BrowserModal.TABS -> BrowserFullScreenTabSwitcher(
                tabs = tabs,
                activeTabId = activeTab.id,
                thumbnails = tabThumbnails,
                browserTheme = browserTheme,
                onSelectTab = { id ->
                    captureThumbnail(activeTab.id)
                    browserViewModel.switchTab(id)
                },
                onCloseTab = browserViewModel::closeTab,
                onNewTab = {
                    captureThumbnail(activeTab.id)
                    browserViewModel.newTab()
                },
                onNewIncognitoTab = {
                    captureThumbnail(activeTab.id)
                    browserViewModel.openNewIncognitoTab()
                },
                onCloseAll = { browserViewModel.closeAllTabs(false) },
                onDismiss = browserViewModel::closeModal
            )

            BrowserModal.HISTORY -> BrowserHistorySheet(
                history = history,
                onOpenUrl = { url -> browserViewModel.navigate(url) },
                onDeleteItem = browserViewModel::deleteHistoryItem,
                onClearAll = browserViewModel::clearHistory,
                onDismiss = browserViewModel::closeModal
            )

            BrowserModal.BOOKMARKS -> BrowserBookmarksSheet(
                bookmarks = shortcuts,
                currentUrl = activeTab.url,
                isCurrentBookmarked = isBookmarked,
                onToggleBookmarkCurrent = browserViewModel::toggleBookmarkForActiveTab,
                onOpenUrl = { url -> browserViewModel.navigate(url) },
                onAddBookmark = { browserViewModel.openModal(BrowserModal.ADD_SHORTCUT) },
                onEditBookmark = browserViewModel::startEditShortcut,
                onDeleteBookmark = browserViewModel::deleteShortcut,
                onDismiss = browserViewModel::closeModal
            )

            BrowserModal.DOWNLOADS -> BrowserDownloadsSheet(
                downloads = downloads,
                activeMetrics = activeDownloadMetrics,
                onCancelDownload = browserViewModel::cancelActiveDownload,
                onPlayAudio = { record ->
                    val uri = parseLocalUriOrNull(record)
                    if (uri != null) {
                        onImportDownloadedAudio(uri)
                        browserViewModel.closeModal()
                    } else {
                        onRescanLibrary()
                        onShowMessage("Scanning Downloads/Gala Player for ${record.fileName}")
                    }
                },
                onOpenFile = { record ->
                    val uri = parseLocalUriOrNull(record)
                    if (uri != null) {
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, record.mimeType.ifBlank { "*/*" })
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        runCatching { context.startActivity(intent) }
                            .onFailure { onShowMessage("No app found to open ${record.fileName}") }
                    } else {
                        onShowMessage("File not available yet")
                    }
                },
                onDeleteRecord = browserViewModel::deleteDownloadRecord,
                onClearRecords = browserViewModel::clearDownloadRecords,
                onDismiss = browserViewModel::closeModal
            )

            BrowserModal.ADD_SHORTCUT -> BrowserShortcutDialog(
                existing = null,
                onSave = browserViewModel::saveShortcut,
                onDelete = null,
                onDismiss = browserViewModel::closeModal
            )

            BrowserModal.EDIT_SHORTCUT -> BrowserShortcutDialog(
                existing = editingShortcut,
                onSave = browserViewModel::saveShortcut,
                onDelete = browserViewModel::deleteShortcut,
                onDismiss = browserViewModel::closeModal
            )

            BrowserModal.CLEAR_DATA -> BrowserClearDataDialog(
                onConfirm = browserViewModel::clearSelectedData,
                onDismiss = browserViewModel::closeModal
            )

            BrowserModal.SETTINGS -> BrowserSettingsSheet(
                preferences = prefs,
                onSelectDownloadThreads = browserViewModel::setDownloadThreads,
                onSelectSearchEngine = browserViewModel::setSearchEngine,
                onToggleDarkMode = browserViewModel::toggleDarkMode,
                onToggleDesktopDefault = browserViewModel::setDesktopSiteDefault,
                onDismiss = browserViewModel::closeModal
            )

            BrowserModal.SNIFFER -> BrowserSnifferSheet(
                pageUrl = activeTab.url,
                isExtractablePage = isExtractablePage,
                isExtracting = isExtractingPage,
                extractionError = extractionError,
                videos = activeSniffedVideos,
                downloadProgress = snifferDownloadProgress,
                completedVideoIds = downloadedSnifferIds,
                completedDownloads = downloads,
                probingSizeIds = probingSizeIds,
                resolvingPlayVideoId = resolvingPlayVideoId,
                parsingHlsVideoId = isParsingHls,
                onExtractPage = {
                    val ua = webViews[activeTab.id]?.settings?.userAgentString
                    browserViewModel.extractActivePageWithYoutubeDl(ua)
                },
                onPlayVideo = browserViewModel::playSniffedVideoOnline,
                onDownloadVideo = browserViewModel::downloadSniffedVideo,
                onOpenDownloaded = { browserViewModel.openModal(BrowserModal.DOWNLOADS) },
                onClearList = browserViewModel::clearSniffedVideosForActiveTab,
                onDismiss = browserViewModel::closeModal
            )

            BrowserModal.READER -> BrowserReaderOverlay(
                title = activeTab.readerTitle,
                content = activeTab.readerText,
                url = activeTab.url.orEmpty(),
                onDismiss = browserViewModel::closeModal
            )

            BrowserModal.NONE -> Unit
        }

        if (activeModal == BrowserModal.NONE && !isDrawerExpanded) {
            VideoLongPressPromptOverlay(
                state = longPressPrompt,
                bottomPadding = when {
                    isFullScreen -> 16.dp
                    miniPlayerSlot != null -> 84.dp
                    else -> 12.dp
                },
                onDownloadClick = browserViewModel::downloadLongPressedVideo,
                onOpenDetectedMedia = browserViewModel::openDetectedMediaFromPrompt,
                onDismiss = browserViewModel::dismissLongPressPrompt,
                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
            )
        }

        pendingHlsSelection?.let { pending ->
            HlsQualityPickerDialog(
                videoTitle = pending.video.title,
                variants = pending.variants,
                onSelect = browserViewModel::confirmHlsQualitySelection,
                onDismiss = browserViewModel::dismissHlsQualitySelection
            )
        }

        playingOnlineVideo?.let { onlineVideo ->
            com.example.ui.components.OnlineMediaPlayerDialog(
                video = onlineVideo,
                onDismiss = browserViewModel::dismissOnlinePlayer
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BrowserStartPage(
    shortcuts: List<BrowserShortcutEntity>,
    isIncognito: Boolean,
    isExpanded: Boolean,
    browserTheme: BrowserThemeColors,
    onToggleExpanded: () -> Unit,
    onOpenShortcut: (BrowserShortcutEntity) -> Unit,
    onEditShortcut: (BrowserShortcutEntity) -> Unit,
    onAddShortcut: () -> Unit,
    bottomPadding: androidx.compose.ui.unit.Dp
) {
    val atm = LocalGalaAtmosphere.current
    val pageBackground = if (browserTheme.isSongThemed) {
        Brush.verticalGradient(
            colors = listOf(
                browserTheme.canvasTop,
                browserTheme.canvas,
                browserTheme.bar
            )
        )
    } else {
        Brush.verticalGradient(listOf(browserTheme.canvas, browserTheme.canvas))
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBackground)
            .verticalScroll(rememberScrollState())
            .padding(top = 4.dp, bottom = bottomPadding + 16.dp)
            .animateContentSize(animationSpec = GalaMotion.intSizeSpring())
    ) {
        // Collapsible chevron bar matching the screenshot
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onToggleExpanded,
                modifier = Modifier.testTag("browser_speed_dial_collapse")
            ) {
                Icon(
                    imageVector = if (isExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                    contentDescription = if (isExpanded) "Collapse shortcuts" else "Expand shortcuts",
                    tint = atm.textSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
            if (isIncognito) {
                Text(
                    "Private tab",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFC9B8FF)
                )
            }
        }

        AnimatedVisibility(visible = isExpanded) {
            val allItems: List<BrowserShortcutEntity?> = remember(shortcuts) {
                shortcuts + listOf(null) // null represents the "Add" shortcut tile
            }
            val rows = remember(allItems) { allItems.chunked(4) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        rowItems.forEach { sc ->
                            if (sc != null) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .combinedClickable(
                                            onClick = { onOpenShortcut(sc) },
                                            onLongClick = { onEditShortcut(sc) }
                                        )
                                        .padding(vertical = 6.dp, horizontal = 2.dp)
                                        .testTag("browser_shortcut_${sc.id}")
                                ) {
                                        Box(
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(CircleShape)
                                                .background(browserTheme.surface)
                                                .border(0.8.dp, browserTheme.divider, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            SiteFaviconAvatar(
                                                title = sc.title,
                                                url = sc.url,
                                                accentHex = sc.accentHex,
                                                size = 34.dp,
                                                fontSize = 15.sp
                                            )
                                        }
                                    Spacer(Modifier.height(7.dp))
                                    Text(
                                        text = sc.title,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            letterSpacing = 0.sp,
                                            lineHeight = 14.sp
                                        ),
                                        color = atm.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable(onClick = onAddShortcut)
                                        .padding(vertical = 6.dp, horizontal = 2.dp)
                                        .testTag("browser_add_shortcut_button")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(CircleShape)
                                            .background(browserTheme.surface)
                                            .border(0.8.dp, browserTheme.divider, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Add,
                                            contentDescription = "Add shortcut",
                                            tint = atm.textPrimary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(7.dp))
                                    Text(
                                        text = "Add",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            letterSpacing = 0.sp,
                                            lineHeight = 14.sp
                                        ),
                                        color = atm.textSecondary,
                                        maxLines = 1,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                        repeat((4 - rowItems.size).coerceAtLeast(0)) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        if (isIncognito) {
            Spacer(Modifier.height(28.dp))
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF171321),
                border = BorderStroke(0.8.dp, Color(0xFF4A3B75)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.VisibilityOff,
                        contentDescription = null,
                        tint = Color(0xFFC9B8FF),
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "You're browsing privately",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = atm.textPrimary
                        )
                        Text(
                            "Pages visited in this tab aren't saved to History.",
                            style = MaterialTheme.typography.bodySmall,
                            color = atm.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowserBottomDrawer(
    darkModeEnabled: Boolean,
    keepAwakeEnabled: Boolean,
    rotationLocked: Boolean,
    isFullScreen: Boolean,
    isAutoScrollActive: Boolean,
    isDimmerActive: Boolean,
    hasActiveTrack: Boolean,
    isCurrentBookmarked: Boolean,
    canBookmarkCurrent: Boolean,
    browserTheme: BrowserThemeColors,
    onToggleRotateLock: () -> Unit,
    onToggleKeepAwake: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onToggleBookmarkCurrent: () -> Unit,
    onOpenDownloads: () -> Unit,
    onToggleFullScreen: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onOpenClearData: () -> Unit,
    onToggleAutoScroll: () -> Unit,
    onToggleDimmer: () -> Unit,
    onOpenMedia: () -> Unit,
    onCollapse: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = browserTheme.drawer,
        border = BorderStroke(0.7.dp, browserTheme.divider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top micro-strip (Rotate, Keep Awake, Tabs, Settings)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleRotateLock, modifier = Modifier.testTag("drawer_rotate_lock")) {
                    Icon(
                        imageVector = if (rotationLocked) Icons.Rounded.ScreenLockRotation else Icons.Rounded.ScreenRotation,
                        contentDescription = if (rotationLocked) "Unlock rotation" else "Lock portrait rotation",
                        tint = if (rotationLocked) atm.primary else atm.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onToggleKeepAwake, modifier = Modifier.testTag("drawer_keep_awake")) {
                    Icon(
                        Icons.Rounded.Coffee,
                        contentDescription = "Keep screen awake",
                        tint = if (keepAwakeEnabled) atm.primary else atm.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onOpenTabs, modifier = Modifier.testTag("drawer_tabs")) {
                    Icon(
                        Icons.Rounded.ViewAgenda,
                        contentDescription = "Open tab switcher",
                        tint = atm.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("drawer_settings")) {
                    Icon(
                        Icons.Outlined.Settings,
                        contentDescription = "Browser settings",
                        tint = atm.textPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            HorizontalDivider(color = atm.trackBackground.copy(alpha = 0.65f), thickness = 0.6.dp)

            // Action Grid Row 1 (5 items)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                DrawerGridItem(Icons.Outlined.History, "History", false, onOpenHistory, Modifier.weight(1f))
                DrawerGridItem(Icons.Outlined.Download, "Downloads", false, onOpenDownloads, Modifier.weight(1f))
                DrawerGridItem(
                    if (isFullScreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                    "Full screen",
                    isFullScreen,
                    onToggleFullScreen,
                    Modifier.weight(1f)
                )
                DrawerGridItem(Icons.Outlined.DarkMode, "Dark mode", darkModeEnabled, onToggleDarkMode, Modifier.weight(1f))
                DrawerGridItem(Icons.Outlined.DeleteOutline, "Clear data", false, onOpenClearData, Modifier.weight(1f))
            }

            // Action Grid Row 2 (Auto scroll, Saved sites, spacers, collapse handle)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.Start
            ) {
                DrawerGridItem(
                    Icons.Rounded.TouchApp,
                    "Auto scroll",
                    isAutoScrollActive,
                    onToggleAutoScroll,
                    Modifier.weight(1f).testTag("drawer_auto_scroll_btn")
                )
                DrawerGridItem(
                    Icons.Rounded.Star,
                    "Saved",
                    false,
                    onOpenBookmarks,
                    Modifier.weight(1f).testTag("drawer_bookmarks_btn")
                )
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onCollapse),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.ExpandMore,
                        contentDescription = "Collapse menu",
                        tint = atm.textSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            HorizontalDivider(color = browserTheme.divider, thickness = 0.6.dp)

            // Footer Utility Strip (Screen dimmer & Now playing)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(browserTheme.drawerFooter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FooterIcon(Icons.Rounded.Brightness6, "Screen dimmer", isDimmerActive, onToggleDimmer)
                FooterIcon(
                    if (hasActiveTrack) Icons.Rounded.GraphicEq else Icons.Rounded.MusicNote,
                    "Now playing",
                    hasActiveTrack,
                    onOpenMedia
                )
            }
        }
    }
}

@Composable
private fun DrawerGridItem(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    Column(
        modifier = modifier
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 1.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) atm.primary else atm.textPrimary,
            modifier = Modifier.size(23.dp)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                letterSpacing = 0.sp,
                lineHeight = 13.sp
            ),
            color = if (active) atm.primary else atm.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun FooterIcon(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) atm.primary else atm.textPrimary,
            modifier = Modifier.size(20.dp)
        )
    }
}

private data class PendingDownload(
    val url: String,
    val userAgent: String?,
    val contentDisposition: String?,
    val mimeType: String?
)

@SuppressLint("SetJavaScriptEnabled")
private fun createHardenedWebView(
    context: Context,
    tab: BrowserTab,
    darkModeEnabled: () -> Boolean,
    onVideoSniffed: (SniffedVideo) -> Unit,
    onYouTubePageChanged: (url: String, title: String, userAgent: String?) -> Unit = { _, _, _ -> },
    onVideoLongPressed: (payloadJson: String, userAgent: String?) -> Unit = { _, _ -> },
    onPageScrolled: () -> Unit = {},
    onPageStarted: (String) -> Unit,
    onProgress: (Int) -> Unit,
    onPageFinished: (url: String, title: String, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    onNavState: (canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    onTitle: (String) -> Unit,
    onDownload: (url: String, ua: String?, cd: String?, mime: String?) -> Unit,
    onBlockedScheme: () -> Unit
): WebView {
    return WebView(context).apply {
        setBackgroundColor(android.graphics.Color.BLACK)
        setLayerType(View.LAYER_TYPE_HARDWARE, null)

        var latestPageUrl: String? = tab.url
        var latestPageTitle: String? = tab.title
        val cachedUserAgent = runCatching { WebSettings.getDefaultUserAgent(context) }.getOrNull()

        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = !tab.isIncognito
            databaseEnabled = !tab.isIncognito
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = true
            cacheMode = if (tab.isIncognito) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
            if (tab.isDesktopSite) {
                userAgentString = DESKTOP_USER_AGENT
            }
            @Suppress("DEPRECATION")
            saveFormData = false
        }

        val activeUserAgent = settings.userAgentString ?: cachedUserAgent

        // Cookie isolation
        val cm = CookieManager.getInstance()
        cm.setAcceptThirdPartyCookies(this, false)

        // Minimal hardened JS bridge strictly accepting http/https media URLs & video long-press payloads
        val jsBridge = VideoSnifferJsBridge(
            onCandidateUrl = { candidateUrl ->
                VideoSnifferBridge.inspectDomUrl(
                    rawUrl = candidateUrl,
                    pageUrl = latestPageUrl,
                    pageTitle = latestPageTitle,
                    userAgent = activeUserAgent
                )?.let(onVideoSniffed)
            },
            onLongPressPayload = { payloadJson ->
                post {
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    val liveUa = settings.userAgentString ?: cachedUserAgent
                    onVideoLongPressed(payloadJson, liveUa)
                }
            },
            onPageScrolledCallback = {
                post { onPageScrolled() }
            },
            onYouTubePageCallback = { ytUrl, ytTitle ->
                post {
                    latestPageUrl = ytUrl
                    if (ytTitle.isNotBlank()) latestPageTitle = ytTitle
                    val liveUa = settings.userAgentString ?: cachedUserAgent
                    onYouTubePageChanged(ytUrl, ytTitle, liveUa)
                }
            }
        )
        addJavascriptInterface(jsBridge, VideoSnifferBridge.JS_BRIDGE_NAME)

        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return true
                return if (BrowserSecurityHelper.isSafeHttpUrl(url)) {
                    false
                } else {
                    onBlockedScheme()
                    true
                }
            }

            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                if (request == null) return null

                // Automatic HLS / direct MP4 media sniffer (safe off main thread, always returns null)
                VideoSnifferBridge.inspectRequest(
                    request = request,
                    pageUrl = latestPageUrl,
                    pageTitle = latestPageTitle,
                    defaultUserAgent = activeUserAgent
                )?.let(onVideoSniffed)

                return null
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                if (url.isNullOrBlank()) return
                latestPageUrl = url
                if (VideoSnifferBridge.extractYouTubeVideoId(url) != null) {
                    val liveTitle = view?.title?.takeIf { it.isNotBlank() } ?: latestPageTitle.orEmpty()
                    val liveUa = view?.settings?.userAgentString ?: activeUserAgent
                    onYouTubePageChanged(url, liveTitle, liveUa)
                    view?.evaluateJavascript(VideoSnifferBridge.MUTATION_OBSERVER_JS, null)
                }
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                if (url != null) {
                    latestPageUrl = url
                    onPageStarted(url)
                    if (VideoSnifferBridge.extractYouTubeVideoId(url) != null) {
                        val liveUa = view?.settings?.userAgentString ?: activeUserAgent
                        onYouTubePageChanged(url, latestPageTitle.orEmpty(), liveUa)
                    }
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (view != null) {
                    latestPageUrl = url ?: latestPageUrl
                    latestPageTitle = view.title?.takeIf { it.isNotBlank() } ?: latestPageTitle
                    applyDarkMode(view, darkModeEnabled())

                    // Inject MutationObserver + YouTube SPA listener
                    runCatching { view.evaluateJavascript(VideoSnifferBridge.MUTATION_OBSERVER_JS, null) }
                    // Inject 500ms video long-press detector (uses elementsFromPoint for overlay layers)
                    runCatching { view.evaluateJavascript(VideoLongPressHelper.VIDEO_LONG_PRESS_JS, null) }

                    if (url != null && VideoSnifferBridge.extractYouTubeVideoId(url) != null) {
                        val liveUa = view.settings.userAgentString ?: activeUserAgent
                        onYouTubePageChanged(url, view.title.orEmpty(), liveUa)
                    }

                    if (url != null) {
                        onPageFinished(url, view.title.orEmpty(), view.canGoBack(), view.canGoForward())
                    } else {
                        onNavState(view.canGoBack(), view.canGoForward())
                    }
                }
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: android.webkit.RenderProcessGoneDetail?
            ): Boolean {
                runCatching {
                    view?.stopLoading()
                    view?.removeAllViews()
                }
                return true
            }
        }

        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                onProgress(newProgress)
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) {
                    latestPageTitle = title
                    onTitle(title)
                }
            }
        }

        setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            if (BrowserSecurityHelper.isSafeHttpUrl(url)) {
                onDownload(url, userAgent, contentDisposition, mimeType)
            } else {
                onBlockedScheme()
            }
        }
    }
}

private fun configureDesktopUserAgent(webView: WebView, desktop: Boolean) {
    val defaultUa = runCatching { WebSettings.getDefaultUserAgent(webView.context) }.getOrNull().orEmpty()
    webView.settings.userAgentString = if (desktop) DESKTOP_USER_AGENT else defaultUa + MOBILE_USER_AGENT_SUFFIX
}

private fun applyDarkMode(webView: WebView, enabled: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        runCatching { webView.settings.isAlgorithmicDarkeningAllowed = enabled }
    }
    val js = if (enabled) FORCE_DARK_CSS_JS else REMOVE_DARK_CSS_JS
    runCatching { webView.evaluateJavascript(js, null) }
}

private fun decodeJsString(rawJson: String?): String {
    if (rawJson.isNullOrBlank() || rawJson == "null") return ""
    return runCatching {
        val parsed = JSONTokener(rawJson).nextValue()
        parsed as? String ?: ""
    }.getOrDefault("")
}

private fun parseLocalUriOrNull(record: BrowserDownloadEntity): Uri? {
    val raw = record.localUri
    if (raw.isBlank()) return null
    val parsed = runCatching { Uri.parse(raw) }.getOrNull() ?: return null
    return parsed.takeIf { it.scheme == "content" || it.scheme == "file" }
}

private class PullToRefreshWebViewFrame(
    context: Context,
    val webView: WebView,
    private val onPullProgress: (Float) -> Unit,
    private val onRefresh: () -> Unit
) : android.widget.FrameLayout(context) {
    private val touchSlop = android.view.ViewConfiguration.get(context).scaledTouchSlop
    private val triggerDistancePx = 96f * context.resources.displayMetrics.density
    private var startX = 0f
    private var startY = 0f
    private var tracking = false
    private var pulling = false
    private var currentPullPx = 0f

    init {
        addView(
            webView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
    }

    override fun onInterceptTouchEvent(ev: android.view.MotionEvent): Boolean {
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                startX = ev.x
                startY = ev.y
                currentPullPx = 0f
                pulling = false
                tracking = !webView.canScrollVertically(-1)
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                if (!tracking) return false
                if (webView.canScrollVertically(-1)) {
                    tracking = false
                    return false
                }
                val dx = ev.x - startX
                val dy = ev.y - startY
                if (dy > touchSlop * 1.4f && dy > kotlin.math.abs(dx) * 1.3f) {
                    pulling = true
                    return true
                }
            }
            android.view.MotionEvent.ACTION_UP,
            android.view.MotionEvent.ACTION_CANCEL -> {
                tracking = false
                pulling = false
                currentPullPx = 0f
                onPullProgress(0f)
            }
        }
        return false
    }

    override fun onTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (!pulling) return super.onTouchEvent(ev)
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_MOVE -> {
                val dy = (ev.y - startY).coerceAtLeast(0f)
                // Gentle resistance curve after pulling past threshold
                currentPullPx = if (dy <= triggerDistancePx) dy * 0.85f
                else triggerDistancePx * 0.85f + (dy - triggerDistancePx) * 0.35f
                onPullProgress((currentPullPx / (triggerDistancePx * 0.85f)).coerceIn(0f, 1.25f))
                return true
            }
            android.view.MotionEvent.ACTION_UP -> {
                val shouldRefresh = currentPullPx >= triggerDistancePx * 0.85f
                pulling = false
                tracking = false
                currentPullPx = 0f
                onPullProgress(0f)
                if (shouldRefresh) {
                    onRefresh()
                }
                return true
            }
            android.view.MotionEvent.ACTION_CANCEL -> {
                pulling = false
                tracking = false
                currentPullPx = 0f
                onPullProgress(0f)
                return true
            }
        }
        return super.onTouchEvent(ev)
    }
}
