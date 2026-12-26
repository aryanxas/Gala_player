package com.example.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.local.BrowserShortcutEntity
import com.example.data.local.TrackEntity
import com.example.feedback.LocalUiFeedback
import com.example.online.ResolvedAudioStream
import com.example.ui.components.TrackArtwork
import com.example.ui.easteregg.LocalSecretEggController
import com.example.ui.viewmodel.BrowserViewModel
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

/**
 * Clean, extractor-free in-app web browser matching the original Gala Browser UI.
 * Pure black start page, circular cyan-ringed Speed Dial grid, scrollable 17-item overflow menu,
 * full-screen tab switcher, Browser Settings modal sheet, and collapsible frosted-glass song bar.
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
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val view = LocalView.current
    val feedback = LocalUiFeedback.current
    val secretEgg = LocalSecretEggController.current
    val keyboard = LocalSoftwareKeyboardController.current

    val prefs by browserViewModel.preferences.collectAsStateWithLifecycle()
    val shortcuts by browserViewModel.shortcuts.collectAsStateWithLifecycle()
    val history by browserViewModel.history.collectAsStateWithLifecycle()
    val downloads by browserViewModel.downloads.collectAsStateWithLifecycle()
    val tabs by browserViewModel.tabs.collectAsStateWithLifecycle()
    val activeTabId by browserViewModel.activeTabId.collectAsStateWithLifecycle()
    val pendingUrl by browserViewModel.pendingUrl.collectAsStateWithLifecycle()
    val autoScrollEnabled by browserViewModel.autoScrollEnabled.collectAsStateWithLifecycle()
    val autoScrollSpeed by browserViewModel.autoScrollSpeed.collectAsStateWithLifecycle()
    val isFullscreen by browserViewModel.isFullscreen.collectAsStateWithLifecycle()
    val toolbarCollapsed by browserViewModel.toolbarCollapsed.collectAsStateWithLifecycle()
    val showDimmerOverlay by browserViewModel.showDimmerOverlay.collectAsStateWithLifecycle()

    val activeTab = remember(tabs, activeTabId) {
        tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()
    }
    var addressText by remember(activeTab.id, activeTab.url) {
        mutableStateOf(activeTab.url)
    }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var webViewGeneration by remember { mutableIntStateOf(0) }

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showTabSwitcher by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showStarredSheet by remember { mutableStateOf(false) }
    var showDownloadsSheet by remember { mutableStateOf(false) }
    var showAddBookmarkDialog by remember { mutableStateOf(false) }
    var shortcutToDelete by remember { mutableStateOf<BrowserShortcutEntity?>(null) }
    var showClearDataDialog by remember { mutableStateOf(false) }
    var showOnlineBubbleControls by remember { mutableStateOf(false) }

    var bubbleOffsetX by remember { mutableFloatStateOf(0f) }
    var bubbleOffsetY by remember { mutableFloatStateOf(0f) }

    val isBookmarked = remember(shortcuts, activeTab.url) {
        activeTab.url.isNotBlank() && shortcuts.any { it.url == activeTab.url }
    }
    val chromeAccent = if (activeTab.isSecret) GalaBrowserSecretPurple else GalaBrowserCyan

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

    // Gentle auto-scroll ticker when enabled
    LaunchedEffect(autoScrollEnabled, autoScrollSpeed, activeTab.id, activeTab.url) {
        if (autoScrollEnabled && activeTab.url.isNotBlank()) {
            while (true) {
                val px = (3f * autoScrollSpeed).roundToInt().coerceAtLeast(1)
                webViewRef?.evaluateJavascript("window.scrollBy(0, $px);", null)
                delay(32L)
            }
        }
    }

    BackHandler {
        val wv = webViewRef
        when {
            showTabSwitcher -> showTabSwitcher = false
            showDimmerOverlay -> browserViewModel.setShowDimmerOverlay(false)
            isFullscreen -> browserViewModel.setFullscreen(false)
            activeTab.url.isNotBlank() && wv?.canGoBack() == true -> wv.goBack()
            activeTab.url.isNotBlank() -> browserViewModel.goHome()
            else -> onExitBrowser()
        }
    }

    fun submitAddress(raw: String) {
        keyboard?.hide()
        if (secretEgg?.tryBrowserCode(raw) == true) {
            addressText = ""
            return
        }
        val target = browserViewModel.resolveInputToUrl(raw, prefs.browserSearchEngine)
        if (target.isNotBlank()) {
            browserViewModel.requestLoadUrl(target)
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
        val statusBarTop = androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navBaseTint = androidx.compose.ui.graphics.lerp(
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
        val topBarMatchedTint = navBaseTint
        Column(modifier = Modifier.fillMaxSize()) {
            // Attached Full-Width Rectangular Frosted Glass Top Bar (flush to top/left/right; sits above WebView -> zero overlap)
            AnimatedVisibility(
                visible = !isFullscreen && !toolbarCollapsed,
                enter = com.example.ui.components.GalaMotion.sectionExpandEnter(),
                exit = com.example.ui.components.GalaMotion.sectionShrinkExit()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(topBarMatchedTint)
                        .background(glassTokens.sheenBrush())
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 2.dp, end = 2.dp, top = statusBarTop + 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Gala white transparent logo button (exits Browser back to Home)
                        IconButton(
                            onClick = {
                                feedback?.buttonTap()
                                onExitBrowser()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("browser_exit_logo_button")
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_gala_browser_g),
                                contentDescription = "Back to Gala Player",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        // Translucent glass pill address bar with cyan border & white G logo
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = glassTokens.searchFill.copy(alpha = maxOf(glassTokens.searchFill.alpha, 0.44f)),
                            border = BorderStroke(1.dp, chromeAccent.copy(alpha = 0.56f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 12.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (activeTab.isSecret) {
                                    Icon(
                                        imageVector = Icons.Rounded.VisibilityOff,
                                        contentDescription = "Secret tab",
                                        tint = GalaBrowserSecretPurple,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Image(
                                        painter = painterResource(R.drawable.ic_gala_browser_hex_g),
                                        contentDescription = "Gala Browser",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                BasicTextField(
                                    value = addressText,
                                    onValueChange = { addressText = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        color = Color.White,
                                        fontSize = 15.sp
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
                                                    text = if (activeTab.isSecret) "Search privately or URL" else "Search Gala or type URL",
                                                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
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
                                        .testTag("browser_address_input")
                                )
                                if (addressText.isNotEmpty() || activeTab.isLoading) {
                                    IconButton(
                                        onClick = {
                                            if (activeTab.isLoading) {
                                                webViewRef?.stopLoading()
                                            } else {
                                                addressText = ""
                                            }
                                        },
                                        modifier = Modifier.testTag("browser_address_action")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = if (activeTab.isLoading) "Stop loading" else "Clear address",
                                            tint = GalaBrowserTextMuted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Tab count square badge [ 1 ]
                        IconButton(
                            onClick = {
                                feedback?.buttonTap()
                                showTabSwitcher = true
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("browser_tabs_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .border(
                                        width = 1.7.dp,
                                        color = if (activeTab.isSecret) GalaBrowserSecretPurple else Color.White,
                                        shape = RoundedCornerShape(6.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tabs.size.coerceAtMost(99).toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    ),
                                    color = if (activeTab.isSecret) GalaBrowserSecretPurple else Color.White
                                )
                            }
                        }

                        // + New tab button
                        IconButton(
                            onClick = {
                                feedback?.buttonTap()
                                browserViewModel.newTab()
                            },
                            modifier = Modifier.testTag("browser_new_tab_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "New tab",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        // ⋮ Overflow menu button
                        IconButton(
                            onClick = {
                                feedback?.buttonTap()
                                showOverflowMenu = true
                            },
                            modifier = Modifier.testTag("browser_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Browser menu",
                                tint = Color.White,
                                modifier = Modifier.size(23.dp)
                            )
                        }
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
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.75.dp)
                            .background(Color.White.copy(alpha = 0.14f))
                    )
                }
            }

            // Main Viewport positioned cleanly below the rectangular top bar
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
                    key(activeTab.id, webViewGeneration) {
                        BrowserWebViewPane(
                            tabId = activeTab.id,
                            initialUrl = activeTab.url,
                            pendingUrl = pendingUrl,
                            desktopSite = prefs.browserDesktopSiteDefault,
                            darkMode = prefs.browserDarkModeEnabled,
                            isSecret = activeTab.isSecret,
                            onConsumePendingUrl = { browserViewModel.clearPendingUrl() },
                            onWebViewReady = { webViewRef = it },
                            onStateChange = { title, url, progress, loading, back, fwd ->
                                browserViewModel.updateTabState(
                                    tabId = activeTab.id,
                                    title = title,
                                    url = url,
                                    progress = progress,
                                    isLoading = loading,
                                    canGoBack = back,
                                    canGoForward = fwd
                                )
                            },
                            onPageFinished = { title, url ->
                                browserViewModel.recordHistory(activeTab.id, title, url)
                            },
                            onRenderProcessCrash = {
                                webViewRef = null
                                webViewGeneration++
                                onShowMessage("Web page reloaded after a graphics reset")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }
                }
            }
        }

            // Translucent downward chevron handle below top bar
            if (!isFullscreen) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 10.dp, top = 6.dp)
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(glassTokens.dockFill.copy(alpha = 0.52f))
                        .border(0.7.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .clickable {
                            feedback?.buttonTap()
                            browserViewModel.setToolbarCollapsed(!toolbarCollapsed)
                        }
                        .testTag("browser_collapse_chevron"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = if (toolbarCollapsed) "Expand toolbar" else "Collapse toolbar",
                        tint = Color.White.copy(alpha = 0.90f),
                        modifier = Modifier.size(19.dp)
                    )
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
                color = GalaBrowserSurface.copy(alpha = 0.85f),
                border = BorderStroke(0.8.dp, GalaBrowserCyan.copy(alpha = 0.5f)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = 12.dp)
                    .size(48.dp)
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

        // Floating auto-scroll bar when active
        AnimatedVisibility(
            visible = autoScrollEnabled && activeTab.url.isNotBlank(),
            enter = com.example.ui.components.GalaMotion.panelFadeEnter(),
            exit = com.example.ui.components.GalaMotion.panelFadeExit(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (!showOnlineBubbleControls && (currentTrack != null || activeOnlineStream != null)) 78.dp else 26.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = GalaBrowserSurface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, GalaBrowserCyan.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Auto scroll", style = MaterialTheme.typography.labelMedium, color = GalaBrowserCyan)
                    TextButton(onClick = { browserViewModel.setAutoScrollSpeed(autoScrollSpeed - 0.5f) }) {
                        Text("-", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Text("${autoScrollSpeed.let { "%.1fx".format(it) }}", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    TextButton(onClick = { browserViewModel.setAutoScrollSpeed(autoScrollSpeed + 0.5f) }) {
                        Text("+", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { browserViewModel.setAutoScrollEnabled(false) }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Stop auto scroll", tint = GalaBrowserCyan, modifier = Modifier.size(18.dp))
                    }
                }
            }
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
            onNewTab = { browserViewModel.newTab(isSecret = false) },
            onNewSecretTab = { browserViewModel.newTab(isSecret = true) },
            onDownloads = { showDownloadsSheet = true },
            onReload = { webViewRef?.reload() },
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
                onSelectTab = browserViewModel::selectTab,
                onCloseTab = browserViewModel::closeTab,
                onNewTab = { browserViewModel.newTab(isSecret = false) },
                onNewSecretTab = { browserViewModel.newTab(isSecret = true) },
                onCloseAllTabs = browserViewModel::closeAllTabs,
                onDismiss = { showTabSwitcher = false }
            )
        }
    }

    // Browser Settings Bottom Sheet (Screenshot 5)
    if (showSettingsSheet) {
        BrowserSettingsSheet(
            prefs = prefs,
            onSelectSearchEngine = browserViewModel::setSearchEngine,
            onToggleDarkMode = browserViewModel::setDarkModeEnabled,
            onToggleDesktopSite = { enabled ->
                browserViewModel.setDesktopSite(enabled)
                webViewRef?.reload()
            },
            onSelectDownloadThreads = browserViewModel::setDownloadThreads,
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showHistorySheet) {
        BrowserHistorySheet(
            history = history,
            onOpenUrl = browserViewModel::requestLoadUrl,
            onDeleteItem = browserViewModel::deleteHistoryItem,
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

    if (showDownloadsSheet) {
        BrowserDownloadsSheet(
            downloads = downloads,
            onDeleteItem = browserViewModel::deleteDownloadRecord,
            onClearAll = browserViewModel::clearAllDownloadRecords,
            onDismiss = { showDownloadsSheet = false }
        )
    }

    if (showAddBookmarkDialog) {
        BrowserAddShortcutDialog(
            onConfirm = { title, url ->
                browserViewModel.addShortcut(title, url)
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
            text = { Text("This clears browser history, cookies, and WebView cache.", color = GalaBrowserTextMuted) },
            confirmButton = {
                TextButton(onClick = {
                    browserViewModel.clearBrowsingData()
                    webViewRef?.clearCache(true)
                    showClearDataDialog = false
                    onShowMessage("Cleared browsing data")
                }) { Text("Clear", color = GalaBrowserCyan) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDataDialog = false }) { Text("Cancel", color = GalaBrowserTextMuted) }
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
            if (faviconUrl != null) {
                SubcomposeAsyncImage(
                    model = faviconUrl,
                    contentDescription = shortcut.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    loading = {
                        SpeedDialFallbackBadge(title = shortcut.title, accent = fallbackAccent)
                    },
                    error = {
                        SpeedDialFallbackBadge(title = shortcut.title, accent = fallbackAccent)
                    }
                )
            } else {
                SpeedDialFallbackBadge(title = shortcut.title, accent = fallbackAccent)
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun BrowserWebViewPane(
    tabId: String,
    initialUrl: String,
    pendingUrl: Pair<String, Long>?,
    desktopSite: Boolean,
    darkMode: Boolean,
    isSecret: Boolean,
    onConsumePendingUrl: () -> Unit,
    onWebViewReady: (WebView?) -> Unit,
    onStateChange: (title: String?, url: String?, progress: Int?, isLoading: Boolean?, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    onPageFinished: (title: String, url: String) -> Unit,
    onRenderProcessCrash: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var webViewHolder by remember(tabId) { mutableStateOf<WebView?>(null) }

    LaunchedEffect(pendingUrl, webViewHolder) {
        val (url, _) = pendingUrl ?: return@LaunchedEffect
        val wv = webViewHolder ?: return@LaunchedEffect
        if (wv.url != url) {
            wv.loadUrl(url)
        }
        onConsumePendingUrl()
    }

    LaunchedEffect(desktopSite, darkMode, webViewHolder) {
        val wv = webViewHolder ?: return@LaunchedEffect
        wv.settings.userAgentString = if (desktopSite) DESKTOP_USER_AGENT else null
        wv.settings.useWideViewPort = true
        wv.settings.loadWithOverviewMode = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wv.settings.isAlgorithmicDarkeningAllowed = darkMode
        }
    }

    DisposableEffect(tabId) {
        onDispose {
            webViewHolder?.let { wv ->
                wv.stopLoading()
                if (isSecret) {
                    wv.clearHistory()
                    wv.clearCache(true)
                }
                wv.destroy()
            }
            webViewHolder = null
            onWebViewReady(null)
        }
    }

    AndroidView(
        factory = {
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(android.graphics.Color.BLACK)
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = !isSecret
                    databaseEnabled = false
                    setSupportZoom(true)
                    builtInZoomControls = true
                    displayZoomControls = false
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    textZoom = 100
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    cacheMode = if (isSecret) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
                    userAgentString = if (desktopSite) DESKTOP_USER_AGENT else null
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        isAlgorithmicDarkeningAllowed = darkMode
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        onStateChange(
                            view?.title,
                            view?.url,
                            newProgress,
                            newProgress < 100,
                            view?.canGoBack() == true,
                            view?.canGoForward() == true
                        )
                    }

                    override fun onReceivedTitle(view: WebView?, title: String?) {
                        onStateChange(
                            title,
                            view?.url,
                            null,
                            null,
                            view?.canGoBack() == true,
                            view?.canGoForward() == true
                        )
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        val uri = request?.url ?: return false
                        val scheme = uri.scheme?.lowercase().orEmpty()
                        if (scheme == "http" || scheme == "https" || scheme == "about") {
                            return false
                        }
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                        }
                        return true
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        onStateChange(
                            view?.title,
                            url,
                            12,
                            true,
                            view?.canGoBack() == true,
                            view?.canGoForward() == true
                        )
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        val safeUrl = url.orEmpty()
                        val safeTitle = view?.title.orEmpty()
                        onStateChange(
                            safeTitle,
                            safeUrl,
                            100,
                            false,
                            view?.canGoBack() == true,
                            view?.canGoForward() == true
                        )
                        if (safeUrl.isNotBlank()) {
                            onPageFinished(safeTitle, safeUrl)
                        }
                    }

                    override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                        onRenderProcessCrash()
                        return true
                    }
                }
                loadUrl(initialUrl)
                webViewHolder = this
                onWebViewReady(this)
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
    val progress = if (totalMs > 0L) (positionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f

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
            if (progress > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(2.dp)
                        .background(accentColor)
                )
            }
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
