package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import com.example.browser.BrowserTabSnapshotCache
import kotlinx.coroutines.delay
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.InvertColors
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import android.net.Uri
import com.example.data.local.BrowserDownloadEntity
import com.example.data.local.BrowserHistoryEntity
import com.example.data.local.BrowserShortcutEntity
import com.example.data.preferences.GalaPreferences
import com.example.ui.viewmodel.BrowserTabState
import kotlin.math.roundToInt

internal val GalaBrowserCyan = Color(0xFF28D7F7)
internal val GalaBrowserSecretPurple = Color(0xFFA78BFA)
internal val GalaBrowserSurface = Color(0xFF0A1116).copy(alpha = 0.84f)
internal val GalaBrowserCard = Color(0xFF0F1820).copy(alpha = 0.78f)
internal val GalaBrowserSheetBg = Color(0xFF0E161D).copy(alpha = 0.90f)
internal val GalaBrowserBorder = Color(0xFF7FD9EB).copy(alpha = 0.24f)
internal val GalaBrowserTextMuted = Color(0xFF9EAAB2)

internal val BROWSER_SEARCH_ENGINES = listOf(
    "Google" to "https://www.google.com/search?q=",
    "Brave Search" to "https://search.brave.com/search?q="
)

@Composable
internal fun BrowserOverflowMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    isCurrentPageStarred: Boolean,
    canReload: Boolean,
    darkModeEnabled: Boolean,
    autoScrollEnabled: Boolean,
    isFullscreen: Boolean,
    keepAwake: Boolean,
    rotationLocked: Boolean,
    shieldsActive: Boolean = true,
    shieldsBlockedCount: Int = 0,
    shieldsLevelLabel: String = "Max",
    detectedMediaCount: Int = 0,
    forceDarkWebEnabled: Boolean = false,
    onOpenShields: () -> Unit = {},
    onOpenVideoSniffer: () -> Unit = {},
    onSendToMediaDownloader: () -> Unit = {},
    onOpenFindInPage: () -> Unit = {},
    onOpenReaderMode: () -> Unit = {},
    onToggleForceDarkWeb: () -> Unit = {},
    onNewTab: () -> Unit,
    onNewSecretTab: () -> Unit,
    onDownloads: () -> Unit,
    onReload: () -> Unit,
    onToggleAutoScroll: () -> Unit,
    onOpenStarred: () -> Unit,
    onToggleStarCurrent: () -> Unit,
    onOpenHistory: () -> Unit,
    onTranslateTab: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onToggleKeepAwake: () -> Unit,
    onToggleLockRotation: () -> Unit,
    onOpenDimmer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCustomize: () -> Unit,
    onClearBrowsingData: () -> Unit,
    onGoStartPage: () -> Unit,
    onOpenNowPlaying: () -> Unit
) {
    if (!expanded) return
    Popup(
        alignment = Alignment.TopEnd,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true)
    ) {
        val glassTokens = com.example.ui.theme.LocalGlassTokens.current
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = glassTokens.modalFill,
            border = BorderStroke(1.dp, GalaBrowserCyan.copy(alpha = 0.56f)),
            shadowElevation = 16.dp,
            modifier = Modifier
                .padding(top = 56.dp, end = 10.dp)
                .width(276.dp)
                .heightIn(max = 560.dp)
                .testTag("browser_overflow_menu")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 10.dp)
            ) {
                // Top 4-button icon action strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OverflowTopActionButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = "New tab",
                        active = false,
                        onClick = { onDismiss(); onNewTab() },
                        modifier = Modifier.weight(1f)
                    )
                    OverflowTopActionButton(
                        icon = Icons.Rounded.Download,
                        contentDescription = "Downloads",
                        active = false,
                        onClick = { onDismiss(); onDownloads() },
                        modifier = Modifier.weight(1f)
                    )
                    OverflowTopActionButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = "Reload page",
                        active = false,
                        enabled = canReload,
                        onClick = { onDismiss(); onReload() },
                        modifier = Modifier.weight(1f)
                    )
                    OverflowTopActionButton(
                        icon = Icons.Rounded.TouchApp,
                        contentDescription = "Auto scroll",
                        active = autoScrollEnabled,
                        onClick = { onDismiss(); onToggleAutoScroll() },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OverflowMenuRow(
                    icon = Icons.Rounded.Shield,
                    label = "Shields / Ad Blocker",
                    iconTint = if (shieldsActive) GalaBrowserCyan else GalaBrowserTextMuted,
                    highlighted = shieldsActive,
                    trailingBadge = if (shieldsActive) {
                        if (shieldsBlockedCount > 0) "$shieldsLevelLabel · $shieldsBlockedCount" else shieldsLevelLabel
                    } else {
                        "Off"
                    },
                    onClick = { onDismiss(); onOpenShields() }
                )
                OverflowMenuRow(
                    icon = Icons.Rounded.VideoLibrary,
                    label = "Video Downloader",
                    iconTint = if (detectedMediaCount > 0) Color(0xFF34D399) else GalaBrowserCyan,
                    highlighted = detectedMediaCount > 0,
                    trailingBadge = if (detectedMediaCount > 0) "$detectedMediaCount found" else "Active",
                    onClick = { onDismiss(); onOpenVideoSniffer() }
                )
                if (canReload) {
                    OverflowMenuRow(
                        icon = Icons.Rounded.AutoAwesome,
                        label = "Send to Media Downloader",
                        iconTint = GalaBrowserCyan,
                        onClick = { onDismiss(); onSendToMediaDownloader() }
                    )
                    OverflowMenuRow(
                        icon = Icons.Rounded.Search,
                        label = "Find in page",
                        onClick = { onDismiss(); onOpenFindInPage() }
                    )
                    OverflowMenuRow(
                        icon = Icons.Rounded.MenuBook,
                        label = "Reader mode",
                        onClick = { onDismiss(); onOpenReaderMode() }
                    )
                }
                OverflowMenuRow(
                    icon = Icons.Rounded.VisibilityOff,
                    label = "New private tab",
                    iconTint = GalaBrowserSecretPurple,
                    onClick = { onDismiss(); onNewSecretTab() }
                )
                OverflowMenuRow(
                    icon = Icons.Rounded.Download,
                    label = "Downloads",
                    onClick = { onDismiss(); onDownloads() }
                )
                OverflowMenuRow(
                    icon = Icons.Rounded.TouchApp,
                    label = "Auto scroll",
                    highlighted = autoScrollEnabled,
                    trailingBadge = if (autoScrollEnabled) "On" else null,
                    onClick = { onDismiss(); onToggleAutoScroll() }
                )
                OverflowMenuRow(
                    icon = Icons.Rounded.Star,
                    label = "Star marked",
                    onClick = { onDismiss(); onOpenStarred() }
                )
                OverflowMenuRow(
                    icon = if (isCurrentPageStarred) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    label = if (isCurrentPageStarred) "Unstar this page" else "Star this page",
                    highlighted = isCurrentPageStarred,
                    onClick = { onDismiss(); onToggleStarCurrent() }
                )
                OverflowMenuRow(
                    icon = Icons.Rounded.History,
                    label = "History",
                    onClick = { onDismiss(); onOpenHistory() }
                )
                OverflowMenuRow(
                    icon = Icons.Rounded.Translate,
                    label = "Translate tab",
                    onClick = { onDismiss(); onTranslateTab() }
                )

                HorizontalDivider(
                    color = GalaBrowserCyan.copy(alpha = 0.25f),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )

                OverflowMenuRow(
                    icon = Icons.Rounded.DarkMode,
                    label = "Dark mode",
                    highlighted = darkModeEnabled,
                    trailingBadge = if (darkModeEnabled) "On" else "Off",
                    onClick = { onToggleDarkMode() }
                )
                OverflowMenuRow(
                    icon = Icons.Rounded.InvertColors,
                    label = "Force dark web CSS",
                    highlighted = forceDarkWebEnabled,
                    trailingBadge = if (forceDarkWebEnabled) "On" else "Off",
                    onClick = { onToggleForceDarkWeb() }
                )
                OverflowMenuRow(
                    icon = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    label = "Full screen",
                    highlighted = isFullscreen,
                    onClick = { onDismiss(); onToggleFullscreen() }
                )
                OverflowMenuRow(
                    icon = Icons.Rounded.LocalCafe,
                    label = "Keep screen awake",
                    highlighted = keepAwake,
                    trailingBadge = if (keepAwake) "On" else null,
                    onClick = { onToggleKeepAwake() }
                )
                OverflowMenuRow(
                    icon = Icons.Rounded.ScreenRotation,
                    label = "Lock rotation",
                    highlighted = rotationLocked,
                    trailingBadge = if (rotationLocked) "On" else null,
                    onClick = { onToggleLockRotation() }
                )
                OverflowMenuRow(
                    icon = Icons.Rounded.Contrast,
                    label = "Screen dimmer",
                    onClick = { onDismiss(); onOpenDimmer() }
                )

                HorizontalDivider(
                    color = GalaBrowserCyan.copy(alpha = 0.25f),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )

                OverflowMenuRow(
                    icon = Icons.Rounded.Settings,
                    label = "Settings",
                    onClick = { onDismiss(); onOpenSettings() }
                )
                OverflowMenuRow(
                    icon = Icons.Rounded.Palette,
                    label = "Customize",
                    onClick = { onDismiss(); onOpenCustomize() }
                )
                OverflowMenuRow(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Clear browsing data",
                    onClick = { onDismiss(); onClearBrowsingData() }
                )
                OverflowMenuRow(
                    icon = Icons.Rounded.Home,
                    label = "Browser start page",
                    onClick = { onDismiss(); onGoStartPage() }
                )
                OverflowMenuRow(
                    icon = Icons.Rounded.GraphicEq,
                    label = "Now playing",
                    highlighted = true,
                    onClick = { onDismiss(); onOpenNowPlaying() }
                )
            }
        }
    }
}

@Composable
private fun OverflowTopActionButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (active) Color(0xFF103340) else Color(0xFF141E26),
        border = if (active) BorderStroke(1.dp, GalaBrowserCyan.copy(alpha = 0.7f)) else null,
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = when {
                    !enabled -> Color.White.copy(alpha = 0.35f)
                    active -> GalaBrowserCyan
                    else -> Color.White
                },
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
private fun OverflowMenuRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    highlighted: Boolean = false,
    iconTint: Color? = null,
    trailingBadge: String? = null
) {
    val labelColor = if (highlighted) GalaBrowserCyan else Color(0xFFE9F0F4)
    val resolvedIconTint = iconTint ?: if (highlighted) GalaBrowserCyan else Color(0xFFD5E1E8)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = resolvedIconTint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailingBadge != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (highlighted) Color(0xFF0E2F3B) else Color(0xFF17222B),
                border = BorderStroke(
                    0.8.dp,
                    if (highlighted) GalaBrowserCyan.copy(alpha = 0.45f) else GalaBrowserBorder
                )
            ) {
                Text(
                    text = trailingBadge,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = if (highlighted) GalaBrowserCyan else GalaBrowserTextMuted,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
internal fun BrowserTabSwitcherOverlay(
    tabs: List<BrowserTabState>,
    activeTabId: String,
    snapshotVersion: Int = 0,
    recentlyClosedTabs: List<com.example.browser.ClosedTabEntry> = emptyList(),
    onRestoreClosedTab: (String) -> Unit = {},
    onClearRecentlyClosed: () -> Unit = {},
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onReorderTabs: (fromTabId: String, toTabId: String) -> Unit = { _, _ -> },
    onNewTab: () -> Unit,
    onNewSecretTab: () -> Unit,
    onCloseAllTabs: (secretOnly: Boolean?) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    // 0 = Normal, 1 = Private, 2 = All
    var tabFilterMode by remember { mutableStateOf(if (tabs.firstOrNull { it.id == activeTabId }?.isSecret == true) 1 else 0) }
    var showMenu by remember { mutableStateOf(false) }
    var showRecentlyClosed by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val edgeThresholdPx = with(density) { 88.dp.toPx() }
    val maxScrollStepPx = with(density) { 14.dp.toPx() }

    var draggingTabId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var dragPointerPos by remember { mutableStateOf(Offset.Zero) }
    var gridHeightPx by remember { mutableStateOf(0) }
    val latestOnReorderTabs by rememberUpdatedState(onReorderTabs)

    val normalCount = remember(tabs) { tabs.count { !it.isSecret } }
    val privateCount = remember(tabs) { tabs.count { it.isSecret } }
    val showSecretFilter = tabFilterMode == 1
    val filteredTabs = remember(tabs, searchQuery, tabFilterMode) {
        val scoped = when (tabFilterMode) {
            1 -> tabs.filter { it.isSecret }
            2 -> tabs
            else -> tabs.filterNot { it.isSecret }
        }
        val q = searchQuery.trim()
        if (q.isEmpty()) scoped
        else scoped.filter {
            it.title.contains(q, ignoreCase = true) || it.url.contains(q, ignoreCase = true)
        }
    }
    val canReorder = searchQuery.isBlank() && tabFilterMode != 2

    // Edge auto-scroll while dragging near top or bottom of tab grid
    LaunchedEffect(draggingTabId, gridHeightPx) {
        if (draggingTabId == null || gridHeightPx <= 0) return@LaunchedEffect
        while (draggingTabId != null) {
            val y = dragPointerPos.y
            val delta = when {
                y < edgeThresholdPx -> {
                    val ratio = ((edgeThresholdPx - y) / edgeThresholdPx).coerceIn(0.15f, 1f)
                    -maxScrollStepPx * ratio
                }
                y > gridHeightPx - edgeThresholdPx -> {
                    val ratio = ((y - (gridHeightPx - edgeThresholdPx)) / edgeThresholdPx).coerceIn(0.15f, 1f)
                    maxScrollStepPx * ratio
                }
                else -> 0f
            }
            if (delta != 0f) {
                gridState.scrollBy(delta)
            }
            delay(16L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("browser_tab_switcher")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar matching Screenshot 4
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF103340),
                    border = BorderStroke(1.dp, GalaBrowserCyan.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            if (showSecretFilter) onNewSecretTab() else onNewTab()
                            onDismiss()
                        }
                        .testTag("tab_switcher_new_tab")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "New tab",
                            tint = GalaBrowserCyan,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Segmented pill toggle: All · Normal · Private
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF070F15),
                    border = BorderStroke(0.8.dp, GalaBrowserBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        val pills = listOf(
                            Triple(2, "All", tabs.size),
                            Triple(0, "Normal", normalCount),
                            Triple(1, "Private", privateCount)
                        )
                        pills.forEach { (mode, label, count) ->
                            val selected = tabFilterMode == mode
                            val pillTint = if (mode == 1) GalaBrowserSecretPurple else GalaBrowserCyan
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) pillTint.copy(alpha = 0.22f) else Color.Transparent,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { tabFilterMode = mode }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 11.5.sp
                                        ),
                                        color = if (selected) pillTint else Color.White.copy(alpha = 0.78f)
                                    )
                                    Text(
                                        text = count.toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (selected) pillTint else GalaBrowserTextMuted
                                    )
                                }
                            }
                        }
                    }
                }

                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Tab options",
                            tint = Color.White
                        )
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill
                    ) {
                        DropdownMenuItem(
                            text = { Text("New tab", color = Color.White) },
                            leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, tint = GalaBrowserCyan) },
                            onClick = {
                                showMenu = false
                                onNewTab()
                                onDismiss()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("New secret tab", color = Color.White) },
                            leadingIcon = { Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = GalaBrowserSecretPurple) },
                            onClick = {
                                showMenu = false
                                onNewSecretTab()
                                onDismiss()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (showSecretFilter) "Close all secret tabs" else "Close all tabs",
                                    color = Color(0xFFFF6B81)
                                )
                            },
                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = Color(0xFFFF6B81)) },
                            onClick = {
                                showMenu = false
                                onCloseAllTabs(showSecretFilter)
                                onDismiss()
                            }
                        )
                    }
                }
            }

            // "Search your tabs" pill
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = Color(0xFF0A131A),
                border = BorderStroke(0.9.dp, Color(0xFF284652)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(48.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Search your tabs",
                            style = MaterialTheme.typography.bodyLarge,
                            color = GalaBrowserTextMuted
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
                        cursorBrush = SolidColor(GalaBrowserCyan),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Quick utility strip: + Private · Close all private · Recently closed
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF1A1228),
                    border = BorderStroke(0.8.dp, GalaBrowserSecretPurple.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(CircleShape)
                        .clickable {
                            onNewSecretTab()
                            onDismiss()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = GalaBrowserSecretPurple, modifier = Modifier.size(15.dp))
                        Text("+ Private", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = GalaBrowserSecretPurple)
                    }
                }
                if (privateCount > 0) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF28121A),
                        border = BorderStroke(0.8.dp, Color(0xFFFF6B81).copy(alpha = 0.45f)),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(CircleShape)
                            .clickable { onCloseAllTabs(true) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = Color(0xFFFF6B81), modifier = Modifier.size(15.dp))
                            Text("Close private ($privateCount)", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = Color(0xFFFF6B81))
                        }
                    }
                }
                if (recentlyClosedTabs.isNotEmpty()) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0E1B24),
                        border = BorderStroke(0.8.dp, GalaBrowserCyan.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(CircleShape)
                            .clickable { showRecentlyClosed = !showRecentlyClosed }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, tint = GalaBrowserCyan, modifier = Modifier.size(15.dp))
                            Text("Closed (${recentlyClosedTabs.size})", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = GalaBrowserCyan)
                        }
                    }
                }
            }

            if (showRecentlyClosed && recentlyClosedTabs.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0B141C),
                    border = BorderStroke(0.8.dp, GalaBrowserBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Recently closed", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Color.White, modifier = Modifier.weight(1f))
                            TextButton(onClick = { onClearRecentlyClosed(); showRecentlyClosed = false }) {
                                Text("Clear", color = GalaBrowserTextMuted, fontSize = 11.sp)
                            }
                        }
                        recentlyClosedTabs.take(5).forEach { closed ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onRestoreClosedTab(closed.id)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Restore, contentDescription = null, tint = GalaBrowserCyan, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(closed.title.ifBlank { extractHost(closed.url) }, color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(extractHost(closed.url), color = GalaBrowserTextMuted, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (filteredTabs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (showSecretFilter) "No secret tabs open" else "No matching tabs",
                        style = MaterialTheme.typography.bodyMedium,
                        color = GalaBrowserTextMuted
                    )
                }
            } else {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .onSizeChanged { gridHeightPx = it.height }
                        .pointerInput(canReorder, showSecretFilter) {
                            if (!canReorder) return@pointerInput
                            detectDragGesturesAfterLongPress(
                                onDragStart = { startOffset ->
                                    val hit = gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                        startOffset.x.toInt() in info.offset.x..(info.offset.x + info.size.width) &&
                                            startOffset.y.toInt() in info.offset.y..(info.offset.y + info.size.height)
                                    }
                                    val hitKey = hit?.key as? String ?: return@detectDragGesturesAfterLongPress
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    draggingTabId = hitKey
                                    dragOffset = Offset.Zero
                                    dragPointerPos = startOffset
                                },
                                onDragEnd = {
                                    draggingTabId = null
                                    dragOffset = Offset.Zero
                                },
                                onDragCancel = {
                                    draggingTabId = null
                                    dragOffset = Offset.Zero
                                },
                                onDrag = { change, amount ->
                                    val activeId = draggingTabId ?: return@detectDragGesturesAfterLongPress
                                    change.consume()
                                    dragOffset += amount
                                    dragPointerPos = change.position
                                    val overItem = gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                        change.position.x.toInt() in info.offset.x..(info.offset.x + info.size.width) &&
                                            change.position.y.toInt() in info.offset.y..(info.offset.y + info.size.height)
                                    }
                                    val targetId = overItem?.key as? String
                                    if (targetId != null && targetId != activeId) {
                                        latestOnReorderTabs(activeId, targetId)
                                        dragOffset = Offset.Zero
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            )
                        }
                ) {
                    items(filteredTabs, key = { it.id }) { tab ->
                        val isActive = tab.id == activeTabId
                        val isDragging = tab.id == draggingTabId
                        val accent = if (tab.isSecret) GalaBrowserSecretPurple else GalaBrowserCyan
                        val snapshotBitmap = remember(tab.id, tab.url, tab.isSecret, snapshotVersion) {
                            if (tab.url.isBlank()) null
                            else if (tab.isSecret) BrowserTabSnapshotCache.get(tab.id)
                            else BrowserTabSnapshotCache.getForTab(tab.id, tab.url)
                        }
                        val faviconBitmap = remember(tab.id, tab.url, snapshotVersion) {
                            if (tab.url.isBlank()) null else BrowserTabSnapshotCache.getFavicon(tab.id, tab.url)
                        }
                        val cardBg = when {
                            isActive && !tab.isSecret -> Color(0xFFF4F6F9)
                            tab.isSecret -> Color(0xFF150E24)
                            else -> Color(0xFF1E2228)
                        }
                        val headerTextColor = if (isActive && !tab.isSecret) Color(0xFF111418) else Color.White
                        val headerCloseTint = if (isActive && !tab.isSecret) Color(0xFF1F252E) else Color.White.copy(alpha = 0.85f)
                        val dragModifier = if (isDragging) {
                            Modifier
                                .zIndex(10f)
                                .graphicsLayer {
                                    translationX = dragOffset.x
                                    translationY = dragOffset.y
                                    scaleX = 1.05f
                                    scaleY = 1.05f
                                    shadowElevation = 18.dp.toPx()
                                }
                        } else {
                            Modifier.animateItem()
                        }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = cardBg,
                            border = BorderStroke(
                                width = if (isDragging) 2.5.dp else if (isActive) 2.5.dp else 0.9.dp,
                                color = when {
                                    isDragging -> accent
                                    isActive && !tab.isSecret -> Color.White
                                    isActive && tab.isSecret -> GalaBrowserSecretPurple
                                    tab.isSecret -> GalaBrowserSecretPurple.copy(alpha = 0.42f)
                                    else -> Color.White.copy(alpha = 0.12f)
                                }
                            ),
                            modifier = Modifier
                                .then(dragModifier)
                                .fillMaxWidth()
                                .height(238.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(enabled = draggingTabId == null) {
                                    onSelectTab(tab.id)
                                    onDismiss()
                                }
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, end = 0.dp, top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (faviconBitmap != null && !tab.isSecret) {
                                        Image(
                                            bitmap = faviconBitmap.asImageBitmap(),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (tab.isSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Public,
                                            contentDescription = null,
                                            tint = if (isActive && !tab.isSecret) Color(0xFF1A73E8) else accent,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(7.dp))
                                    Text(
                                        text = tab.title.ifBlank { if (tab.isSecret) "Secret Tab" else "New Tab" },
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = headerTextColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onCloseTab(tab.id) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Close tab",
                                            tint = headerCloseTint,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(start = 4.dp, end = 4.dp, bottom = 4.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF0C1015))
                                ) {
                                    if (snapshotBitmap != null && tab.url.isNotBlank()) {
                                        Image(
                                            bitmap = snapshotBitmap.asImageBitmap(),
                                            contentDescription = tab.title.ifBlank { extractHost(tab.url) },
                                            contentScale = ContentScale.Crop,
                                            alignment = Alignment.TopCenter,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Column(
                                            modifier = Modifier
                                                .align(Alignment.CenterStart)
                                                .padding(horizontal = 14.dp, vertical = 18.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            if (tab.url.isNotBlank()) {
                                                Text(
                                                    text = extractHost(tab.url),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = accent,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(0.92f)
                                                    .height(10.dp)
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(Color(0xFF202A33))
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(0.92f)
                                                    .height(10.dp)
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(Color(0xFF202A33))
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(0.56f)
                                                    .height(10.dp)
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(Color(0xFF202A33))
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BrowserSettingsSheet(
    prefs: GalaPreferences,
    onSelectSearchEngine: (String) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onToggleDesktopSite: (Boolean) -> Unit,
    onToggleShields: (Boolean) -> Unit = {},
    onToggleBottomToolbar: (Boolean) -> Unit = {},
    onToggleForceDarkWeb: (Boolean) -> Unit = {},
    onOpenShields: () -> Unit = {},
    onSelectDownloadThreads: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill,
        contentColor = Color.White,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFF7B8E98))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Browser Settings",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Search engine",
                style = MaterialTheme.typography.bodyMedium,
                color = GalaBrowserTextMuted
            )

            BROWSER_SEARCH_ENGINES.forEach { (name, template) ->
                val selected = prefs.browserSearchEngine == template
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) Color(0xFF0E242D) else GalaBrowserSurface,
                    border = if (selected) BorderStroke(1.2.dp, GalaBrowserCyan) else BorderStroke(0.6.dp, GalaBrowserBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectSearchEngine(template) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                            color = if (selected) GalaBrowserCyan else Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = GalaBrowserCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Force dark web pages",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = prefs.browserDarkModeEnabled,
                    onCheckedChange = onToggleDarkMode,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = GalaBrowserCyan,
                        uncheckedThumbColor = Color(0xFF9EAAB2),
                        uncheckedTrackColor = Color(0xFF1D2C35)
                    )
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Desktop site by default",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = prefs.browserDesktopSiteDefault,
                    onCheckedChange = onToggleDesktopSite,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = GalaBrowserCyan,
                        uncheckedThumbColor = Color(0xFF9EAAB2),
                        uncheckedTrackColor = Color(0xFF1D2C35)
                    )
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Shields ad & tracker blocker",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = prefs.browserShieldsEnabled,
                    onCheckedChange = onToggleShields,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = GalaBrowserCyan,
                        uncheckedThumbColor = Color(0xFF9EAAB2),
                        uncheckedTrackColor = Color(0xFF1D2C35)
                    ),
                    modifier = Modifier.testTag("settings_shields_switch")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Bottom address bar",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = prefs.browserBottomToolbar,
                    onCheckedChange = onToggleBottomToolbar,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = GalaBrowserCyan,
                        uncheckedThumbColor = Color(0xFF9EAAB2),
                        uncheckedTrackColor = Color(0xFF1D2C35)
                    ),
                    modifier = Modifier.testTag("settings_bottom_toolbar_switch")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Dark web pages (CSS invert)",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = prefs.browserForceDarkWeb,
                    onCheckedChange = onToggleForceDarkWeb,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = GalaBrowserCyan,
                        uncheckedThumbColor = Color(0xFF9EAAB2),
                        uncheckedTrackColor = Color(0xFF1D2C35)
                    ),
                    modifier = Modifier.testTag("settings_force_dark_web_switch")
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = GalaBrowserSurface,
                border = BorderStroke(0.8.dp, GalaBrowserCyan.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        onDismiss()
                        onOpenShields()
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = GalaBrowserCyan, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Shields level", style = MaterialTheme.typography.titleSmall, color = Color.White)
                        Text("Low · Medium · Max · Ultra", style = MaterialTheme.typography.bodySmall, color = GalaBrowserTextMuted)
                    }
                    Text(prefs.browserShieldsLevel.label, color = GalaBrowserCyan, fontWeight = FontWeight.Bold)
                }
            }

            // High-speed parallel HTTP Range download threads (used by FastDownloadEngine)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = GalaBrowserSurface,
                border = BorderStroke(0.8.dp, GalaBrowserBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "High-speed download threads",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = "Splits HTTP Range-supported files into parallel chunks with pause & resume",
                        style = MaterialTheme.typography.bodySmall,
                        color = GalaBrowserTextMuted
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(4, 8, 16).forEach { count ->
                            val selected = prefs.browserDownloadThreads == count
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) Color(0xFF0D2C38) else Color(0xFF101920),
                                border = BorderStroke(
                                    width = if (selected) 1.2.dp else 0.7.dp,
                                    color = if (selected) GalaBrowserCyan else GalaBrowserBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelectDownloadThreads(count) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "$count threads",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) GalaBrowserCyan else Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = GalaBrowserSurface,
                border = BorderStroke(0.8.dp, GalaBrowserBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Download folder",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = "Downloads/Gala Player",
                        style = MaterialTheme.typography.bodySmall,
                        color = GalaBrowserTextMuted
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BrowserHistorySheet(
    history: List<BrowserHistoryEntity>,
    snapshotVersion: Int = 0,
    onOpenUrl: (String) -> Unit,
    onDeleteItem: (Long) -> Unit,
    onDeleteItems: (List<Long>) -> Unit = {},
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var query by remember { mutableStateOf("") }
    var showClearMenu by remember { mutableStateOf(false) }
    val nowMs = remember { System.currentTimeMillis() }
    val oneHourMs = 3_600_000L
    val startOfTodayMs = remember(nowMs) {
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        cal.timeInMillis
    }
    val startOfYesterdayMs = startOfTodayMs - 86_400_000L

    val filtered = remember(history, query) {
        val q = query.trim()
        if (q.isEmpty()) history
        else history.filter { it.title.contains(q, ignoreCase = true) || it.url.contains(q, ignoreCase = true) }
    }
    LaunchedEffect(filtered) {
        BrowserTabSnapshotCache.preloadHistorySnapshots(
            context = context,
            urls = filtered.take(50).map { it.url }
        )
    }
    val todayItems = remember(filtered, startOfTodayMs) { filtered.filter { it.visitedAtMs >= startOfTodayMs } }
    val yesterdayItems = remember(filtered, startOfTodayMs, startOfYesterdayMs) {
        filtered.filter { it.visitedAtMs in startOfYesterdayMs until startOfTodayMs }
    }
    val earlierItems = remember(filtered, startOfYesterdayMs) { filtered.filter { it.visitedAtMs < startOfYesterdayMs } }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "History",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                if (history.isNotEmpty()) {
                    Box {
                        TextButton(onClick = { showClearMenu = true }) {
                            Text("Clear…", color = GalaBrowserCyan)
                        }
                        DropdownMenu(
                            expanded = showClearMenu,
                            onDismissRequest = { showClearMenu = false },
                            containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill
                        ) {
                            DropdownMenuItem(
                                text = { Text("Last hour", color = Color.White) },
                                onClick = {
                                    showClearMenu = false
                                    onDeleteItems(history.filter { it.visitedAtMs >= nowMs - oneHourMs }.map { it.id })
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Today", color = Color.White) },
                                onClick = {
                                    showClearMenu = false
                                    onDeleteItems(history.filter { it.visitedAtMs >= startOfTodayMs }.map { it.id })
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("All history", color = Color(0xFFFF6B81)) },
                                onClick = {
                                    showClearMenu = false
                                    onClearAll()
                                }
                            )
                        }
                    }
                }
            }
            if (history.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF0A131A),
                    border = BorderStroke(0.8.dp, GalaBrowserBorder),
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = GalaBrowserTextMuted, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                            cursorBrush = SolidColor(GalaBrowserCyan),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (query.isEmpty()) Text("Search history", color = GalaBrowserTextMuted, fontSize = 14.sp)
                                    inner()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            if (filtered.isEmpty()) {
                Text(
                    if (history.isEmpty()) "No browsing history yet." else "No matching history entries.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = GalaBrowserTextMuted,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    if (todayItems.isNotEmpty()) {
                        item(key = "hdr_today") { HistorySectionHeader("Today") }
                        items(todayItems, key = { it.id }) { entry -> HistoryRowItem(entry, snapshotVersion, onOpenUrl, onDeleteItem, onDismiss) }
                    }
                    if (yesterdayItems.isNotEmpty()) {
                        item(key = "hdr_yesterday") { HistorySectionHeader("Yesterday") }
                        items(yesterdayItems, key = { it.id }) { entry -> HistoryRowItem(entry, snapshotVersion, onOpenUrl, onDeleteItem, onDismiss) }
                    }
                    if (earlierItems.isNotEmpty()) {
                        item(key = "hdr_earlier") { HistorySectionHeader("Earlier") }
                        items(earlierItems, key = { it.id }) { entry -> HistoryRowItem(entry, snapshotVersion, onOpenUrl, onDeleteItem, onDismiss) }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun HistorySectionHeader(label: String) {
    Text(
        text = label.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp),
        color = GalaBrowserCyan,
        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
    )
}

@Composable
private fun HistoryRowItem(
    entry: BrowserHistoryEntity,
    snapshotVersion: Int,
    onOpenUrl: (String) -> Unit,
    onDeleteItem: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val thumb = remember(entry.url, snapshotVersion) {
        BrowserTabSnapshotCache.getForUrl(entry.url)
    }
    val favicon = remember(entry.url, snapshotVersion) {
        BrowserTabSnapshotCache.getFavicon("", entry.url)
    }
    val displayUrl = remember(entry.url) {
        entry.url.removePrefix("https://").removePrefix("http://")
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onOpenUrl(entry.url); onDismiss() }
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(76.dp)
                .height(54.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF141B22))
                .border(0.7.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb.asImageBitmap(),
                    contentDescription = entry.title.ifBlank { extractHost(entry.url) },
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (favicon != null) {
                Image(
                    bitmap = favicon.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = null,
                    tint = GalaBrowserCyan.copy(alpha = 0.7f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title.ifBlank { extractHost(entry.url) },
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = displayUrl,
                style = MaterialTheme.typography.labelSmall,
                color = GalaBrowserTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = { onDeleteItem(entry.id) }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.Close, contentDescription = "Remove history item", tint = GalaBrowserTextMuted, modifier = Modifier.size(18.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BrowserStarredSheet(
    shortcuts: List<BrowserShortcutEntity>,
    onOpenUrl: (String) -> Unit,
    onDelete: (String) -> Unit,
    onAddClick: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(shortcuts, query) {
        val q = query.trim()
        if (q.isEmpty()) shortcuts
        else shortcuts.filter { it.title.contains(q, ignoreCase = true) || it.url.contains(q, ignoreCase = true) }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Star marked",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { onDismiss(); onAddClick() }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = GalaBrowserCyan, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add", color = GalaBrowserCyan)
                }
            }
            if (shortcuts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF0A131A),
                    border = BorderStroke(0.8.dp, GalaBrowserBorder),
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = GalaBrowserTextMuted, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                            cursorBrush = SolidColor(GalaBrowserCyan),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (query.isEmpty()) Text("Search bookmarks", color = GalaBrowserTextMuted, fontSize = 14.sp)
                                    inner()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            if (filtered.isEmpty()) {
                Text(
                    if (shortcuts.isEmpty()) "No starred pages yet." else "No matching bookmarks.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = GalaBrowserTextMuted,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(filtered, key = { it.id }) { sc ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenUrl(sc.url); onDismiss() }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Star, contentDescription = null, tint = GalaBrowserCyan, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sc.title, style = MaterialTheme.typography.bodyMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(extractHost(sc.url), style = MaterialTheme.typography.labelSmall, color = GalaBrowserTextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { onDelete(sc.id) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove bookmark", tint = GalaBrowserTextMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BrowserDownloadsSheet(
    downloads: List<BrowserDownloadEntity>,
    onDeleteItem: (Long) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Downloads",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                if (downloads.isNotEmpty()) {
                    TextButton(onClick = onClearAll) {
                        Text("Clear list", color = GalaBrowserCyan)
                    }
                }
            }
            Text(
                "Saved to Downloads/Gala Player",
                style = MaterialTheme.typography.labelSmall,
                color = GalaBrowserTextMuted
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (downloads.isEmpty()) {
                Text(
                    "No browser downloads recorded yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = GalaBrowserTextMuted,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(downloads, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, tint = GalaBrowserCyan, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.fileName, style = MaterialTheme.typography.bodyMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val detailText = when {
                                    item.status.equals("COMPLETED", ignoreCase = true) && item.totalBytes > 0L ->
                                        "Completed · ${formatDownloadBytes(item.totalBytes)}"
                                    item.bytesDownloaded > 0L && item.totalBytes > 0L ->
                                        "${item.status} · ${formatDownloadBytes(item.bytesDownloaded)} / ${formatDownloadBytes(item.totalBytes)}"
                                    item.bytesDownloaded > 0L ->
                                        "${item.status} · ${formatDownloadBytes(item.bytesDownloaded)}"
                                    else -> item.status
                                }
                                Text(detailText, style = MaterialTheme.typography.labelSmall, color = GalaBrowserTextMuted)
                            }
                            IconButton(onClick = { onDeleteItem(item.id) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove download entry", tint = GalaBrowserTextMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private fun formatDownloadBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return "%.1f MB".format(mb)
    return "%.2f GB".format(mb / 1024.0)
}

@Composable
internal fun BrowserAddShortcutDialog(
    initialTitle: String = "",
    initialUrl: String = "",
    onConfirm: (title: String, url: String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var url by remember { mutableStateOf(initialUrl) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill,
        title = { Text("Add shortcut", color = Color.White) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (url.isNotBlank()) onConfirm(title, url)
            }) { Text("Add", color = GalaBrowserCyan) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = GalaBrowserTextMuted) }
        }
    )
}

@Composable
internal fun BrowserJsDialog(
    title: String,
    message: String,
    isPrompt: Boolean,
    showCancel: Boolean,
    defaultPromptValue: String = "",
    onConfirm: (String) -> Unit,
    onCancel: () -> Unit
) {
    var inputValue by remember(defaultPromptValue, message) { mutableStateOf(defaultPromptValue) }
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill,
        title = {
            Text(
                text = title.ifBlank { "Page message" },
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (message.isNotBlank()) {
                    Text(text = message, color = GalaBrowserTextMuted, style = MaterialTheme.typography.bodyMedium)
                }
                if (isPrompt) {
                    OutlinedTextField(
                        value = inputValue,
                        onValueChange = { inputValue = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(inputValue) }) {
                Text("OK", color = GalaBrowserCyan)
            }
        },
        dismissButton = if (showCancel) {
            {
                TextButton(onClick = onCancel) {
                    Text("Cancel", color = GalaBrowserTextMuted)
                }
            }
        } else {
            null
        }
    )
}

@Composable
internal fun ScreenDimmerControlCard(
    brightness: Float,
    onBrightnessChange: (Float) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = GalaBrowserSurface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, GalaBrowserCyan.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Contrast, contentDescription = null, tint = GalaBrowserCyan, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Screen dimmer · ${(brightness * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close dimmer", tint = GalaBrowserTextMuted, modifier = Modifier.size(18.dp))
                }
            }
            Slider(
                value = brightness,
                onValueChange = onBrightnessChange,
                valueRange = 0.2f..1.0f,
                colors = SliderDefaults.colors(
                    thumbColor = GalaBrowserCyan,
                    activeTrackColor = GalaBrowserCyan,
                    inactiveTrackColor = GalaBrowserBorder
                )
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BrowserShieldsSheet(
    siteHost: String,
    globalEnabled: Boolean,
    siteEnabled: Boolean,
    pageBlockedCount: Int,
    totalBlockedCount: Int,
    onToggleSite: (Boolean) -> Unit,
    onToggleGlobal: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val active = globalEnabled && siteEnabled
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill,
        contentColor = Color.White,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFF7B8E98))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (active) GalaBrowserCyan.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.08f))
                        .border(
                            width = 1.dp,
                            color = if (active) GalaBrowserCyan.copy(alpha = 0.6f) else GalaBrowserBorder,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = if (active) GalaBrowserCyan else GalaBrowserTextMuted,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (active) "Shields are UP" else "Shields are DOWN",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (active) Color.White else GalaBrowserTextMuted
                    )
                    Text(
                        text = if (siteHost.isNotBlank()) siteHost else "All websites",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (active) GalaBrowserCyan else GalaBrowserTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Live counters row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ShieldsStatTile(
                    label = "Blocked on page",
                    value = pageBlockedCount.toString(),
                    accent = if (active) GalaBrowserCyan else GalaBrowserTextMuted,
                    modifier = Modifier.weight(1f)
                )
                ShieldsStatTile(
                    label = "Session total",
                    value = totalBlockedCount.toString(),
                    accent = Color.White,
                    modifier = Modifier.weight(1f)
                )
            }

            // Per-site toggle (shown when on a real website)
            if (siteHost.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = GalaBrowserSurface,
                    border = BorderStroke(0.8.dp, if (active) GalaBrowserCyan.copy(alpha = 0.4f) else GalaBrowserBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Protect this site",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Text(
                                text = if (globalEnabled) {
                                    "Toggle ads, trackers & 3rd-party cookies for $siteHost"
                                } else {
                                    "Turn on global Shields below to enable protection"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = GalaBrowserTextMuted
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = siteEnabled,
                            enabled = globalEnabled,
                            onCheckedChange = onToggleSite,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.Black,
                                checkedTrackColor = GalaBrowserCyan,
                                uncheckedThumbColor = Color(0xFF9EAAB2),
                                uncheckedTrackColor = Color(0xFF1D2C35)
                            ),
                            modifier = Modifier.testTag("shields_site_switch")
                        )
                    }
                }
            }

            // Global toggle
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = GalaBrowserSurface,
                border = BorderStroke(0.8.dp, GalaBrowserBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Global Shields",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Text(
                            text = "Ads, trackers, pop-ups, cosmetic filtering & 3rd-party cookies",
                            style = MaterialTheme.typography.bodySmall,
                            color = GalaBrowserTextMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = globalEnabled,
                        onCheckedChange = onToggleGlobal,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = GalaBrowserCyan,
                            uncheckedThumbColor = Color(0xFF9EAAB2),
                            uncheckedTrackColor = Color(0xFF1D2C35)
                        ),
                        modifier = Modifier.testTag("shields_global_switch")
                    )
                }
            }

            // Active protection summary
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF0A141B),
                border = BorderStroke(0.6.dp, GalaBrowserBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val statusSuffix = if (active) "Active" else "Paused"
                    Text(
                        text = "Protections · $statusSuffix",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) GalaBrowserCyan else GalaBrowserTextMuted
                    )
                    Text(
                        text = "• O(1) ad & tracker domain blocking\n• Cosmetic CSS banner & overlay hiding\n• Automatic pop-up & redirect guard\n• Third-party cookies blocked (first-party kept)",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFB5C4CE),
                        lineHeight = 18.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun ShieldsStatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = GalaBrowserSurface,
        border = BorderStroke(0.8.dp, GalaBrowserBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = accent,
                modifier = Modifier.testTag("shields_stat_${label.lowercase().replace(' ', '_')}")
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = GalaBrowserTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal fun extractHost(url: String): String {
    return runCatching {
        Uri.parse(url).host?.removePrefix("www.")?.takeIf { it.isNotBlank() } ?: url
    }.getOrDefault(url)
}
