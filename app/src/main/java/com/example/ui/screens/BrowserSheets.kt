package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs
import com.example.browser.BrowserSecurityHelper
import com.example.browser.DownloadSpeedMetrics
import com.example.browser.HlsQualityOption
import com.example.browser.SniffSource
import com.example.browser.SniffedVideo
import com.example.data.local.BrowserDownloadEntity
import com.example.data.local.BrowserHistoryEntity
import com.example.data.local.BrowserShortcutEntity
import com.example.data.preferences.GalaPreferences
import com.example.ui.components.GalaSwitch
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.trackBackground
import com.example.ui.viewmodel.BrowserTab
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Immutable
data class BrowserThemeColors(
    val canvas: Color,
    val canvasTop: Color,
    val bar: Color,
    val surface: Color,
    val drawer: Color,
    val drawerFooter: Color,
    val divider: Color,
    val card: Color,
    val cardHeader: Color,
    val isSongThemed: Boolean
)

@Composable
fun rememberBrowserThemeColors(useSongTheme: Boolean): BrowserThemeColors {
    val atm = LocalGalaAtmosphere.current
    val target = if (useSongTheme) {
        BrowserThemeColors(
            canvas = lerp(Color(0xFF000000), atm.backgroundBase, 0.96f),
            canvasTop = lerp(Color(0xFF000000), atm.backgroundTop, 0.92f),
            bar = lerp(Color(0xFF040405), atm.backgroundTop, 0.80f),
            surface = lerp(Color(0xFF141416), atm.surfaceElevated, 0.88f),
            drawer = lerp(Color(0xFF0B0B0D), atm.surfaceCard, 0.94f),
            drawerFooter = lerp(Color(0xFF040405), atm.backgroundBase, 0.92f),
            divider = atm.hairline.copy(alpha = 0.78f),
            card = lerp(Color(0xFF101012), atm.surfaceCard, 0.92f),
            cardHeader = lerp(Color(0xFF171719), atm.surfaceElevated, 0.88f),
            isSongThemed = true
        )
    } else {
        BrowserThemeColors(
            canvas = Color(0xFF000000),
            canvasTop = Color(0xFF000000),
            bar = Color(0xFF000000),
            surface = Color(0xFF171719),
            drawer = Color(0xFF0E0E10),
            drawerFooter = Color(0xFF050506),
            divider = Color(0xFF242427),
            card = Color(0xFF101012),
            cardHeader = Color(0xFF171719),
            isSongThemed = false
        )
    }
    return BrowserThemeColors(
        canvas = animateColorAsState(target.canvas, tween(420), label = "brCanvas").value,
        canvasTop = animateColorAsState(target.canvasTop, tween(420), label = "brCanvasTop").value,
        bar = animateColorAsState(target.bar, tween(420), label = "brBar").value,
        surface = animateColorAsState(target.surface, tween(420), label = "brSurface").value,
        drawer = animateColorAsState(target.drawer, tween(420), label = "brDrawer").value,
        drawerFooter = animateColorAsState(target.drawerFooter, tween(420), label = "brFooter").value,
        divider = animateColorAsState(target.divider, tween(420), label = "brDivider").value,
        card = animateColorAsState(target.card, tween(420), label = "brCard").value,
        cardHeader = animateColorAsState(target.cardHeader, tween(420), label = "brCardHdr").value,
        isSongThemed = target.isSongThemed
    )
}

@Composable
fun BrowserFullScreenTabSwitcher(
    tabs: List<BrowserTab>,
    activeTabId: String,
    thumbnails: Map<String, Bitmap>,
    browserTheme: BrowserThemeColors = rememberBrowserThemeColors(useSongTheme = false),
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onNewIncognitoTab: () -> Unit,
    onCloseAll: () -> Unit,
    onDismiss: () -> Unit
) {
    com.example.ui.components.BrowserTabSwitcherContent(
        tabs = tabs,
        activeTabId = activeTabId,
        thumbnails = thumbnails,
        browserTheme = browserTheme,
        onSelectTab = onSelectTab,
        onCloseTab = onCloseTab,
        onNewTab = onNewTab,
        onNewIncognitoTab = onNewIncognitoTab,
        onCloseAll = onCloseAll,
        onDismiss = onDismiss
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserTabsSheet(
    tabs: List<BrowserTab>,
    activeTabId: String,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onNewIncognitoTab: () -> Unit,
    onCloseAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = atm.surfaceElevated,
        contentColor = atm.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Tabs (${tabs.size})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = atm.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onCloseAll,
                    modifier = Modifier.testTag("browser_tabs_close_all")
                ) {
                    Text("Close all", color = atm.textSecondary)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onNewTab,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = atm.primary,
                        contentColor = Color(0xFF04080C)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("browser_new_tab_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New tab", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onNewIncognitoTab,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, atm.hairline),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("browser_new_incognito_btn")
                ) {
                    Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = atm.textPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Private", color = atm.textPrimary)
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tabs, key = { it.id }) { tab ->
                    val isSelected = tab.id == activeTabId
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) atm.primary.copy(alpha = 0.14f) else atm.surfaceCard,
                        border = BorderStroke(
                            if (isSelected) 1.2.dp else 0.7.dp,
                            if (isSelected) atm.primary else atm.hairline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectTab(tab.id) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (tab.isIncognito) Color(0xFF2B2738)
                                        else atm.primary.copy(alpha = 0.16f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (tab.isIncognito) Icons.Rounded.VisibilityOff else Icons.Rounded.Public,
                                    contentDescription = null,
                                    tint = if (tab.isIncognito) Color(0xFFC9B8FF) else atm.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tab.title.ifBlank { if (tab.isIncognito) "Incognito" else "New Tab" },
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = atm.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (tab.url != null) BrowserSecurityHelper.extractDomain(tab.url)
                                    else if (tab.isIncognito) "Private start page" else "Start page",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = atm.textTertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onCloseTab(tab.id) },
                                modifier = Modifier.testTag("browser_close_tab_${tab.id}")
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Close tab",
                                    tint = atm.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SiteFaviconAvatar(
    title: String,
    url: String,
    accentHex: Long,
    size: androidx.compose.ui.unit.Dp,
    fontSize: androidx.compose.ui.unit.TextUnit = 14.sp,
    modifier: Modifier = Modifier
) {
    val host = remember(url) {
        val parsed = runCatching { android.net.Uri.parse(url.trim()) }.getOrNull()
        val scheme = parsed?.scheme?.lowercase()
        if (scheme == "http" || scheme == "https") {
            parsed.host?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && it.contains('.') }
        } else null
    }
    val faviconUrl = remember(host) {
        host?.let { "https://www.google.com/s2/favicons?sz=128&domain=$it" }
    }
    val fallback: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(accentHex)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = BrowserSecurityHelper.makeMonogram(title, url),
                style = TextStyle(
                    color = Color(0xFF04080C),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = fontSize
                )
            )
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(percent = 24)),
        contentAlignment = Alignment.Center
    ) {
        if (faviconUrl != null) {
            coil.compose.SubcomposeAsyncImage(
                model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                    .data(faviconUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = "Icon for ${title.ifBlank { url }}",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
                loading = { fallback() },
                error = { fallback() },
                success = { state ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = 0.94f))
                            .padding(size * 0.12f),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = state.painter,
                            contentDescription = "Icon for ${title.ifBlank { url }}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            )
        } else {
            fallback()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserBookmarksSheet(
    bookmarks: List<BrowserShortcutEntity>,
    currentUrl: String?,
    isCurrentBookmarked: Boolean,
    onToggleBookmarkCurrent: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onAddBookmark: () -> Unit,
    onEditBookmark: (BrowserShortcutEntity) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(bookmarks, query) {
        if (query.isBlank()) bookmarks
        else bookmarks.filter {
            it.title.contains(query, ignoreCase = true) || it.url.contains(query, ignoreCase = true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = atm.surfaceElevated,
        contentColor = atm.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Star, contentDescription = null, tint = atm.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Saved",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = atm.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onAddBookmark,
                    modifier = Modifier.testTag("browser_bookmarks_add")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = atm.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add", color = atm.primary)
                }
            }

            if (!currentUrl.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = atm.surfaceCard,
                    border = BorderStroke(0.8.dp, if (isCurrentBookmarked) atm.primary.copy(alpha = 0.55f) else atm.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onToggleBookmarkCurrent() }
                        .testTag("browser_bookmarks_toggle_current")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isCurrentBookmarked) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                            contentDescription = null,
                            tint = if (isCurrentBookmarked) atm.primary else atm.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isCurrentBookmarked) "Saved current page" else "Save current page",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = atm.textPrimary
                            )
                            Text(
                                text = currentUrl,
                                style = MaterialTheme.typography.bodySmall,
                                color = atm.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (bookmarks.size > 4) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search saved sites", color = atm.textTertiary) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = atm.textSecondary) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = atm.textSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = atm.surfaceCard,
                        unfocusedContainerColor = atm.surfaceCard,
                        focusedBorderColor = atm.primary.copy(alpha = 0.65f),
                        unfocusedBorderColor = atm.hairline,
                        focusedTextColor = atm.textPrimary,
                        unfocusedTextColor = atm.textPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("browser_bookmarks_search")
                )
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (bookmarks.isEmpty()) "No saved sites yet." else "No matching saved sites.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = atm.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.id }) { bm ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = atm.surfaceCard,
                            border = BorderStroke(0.7.dp, atm.hairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onOpenUrl(bm.url) }
                                .testTag("browser_bookmark_row_${bm.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SiteFaviconAvatar(
                                    title = bm.title,
                                    url = bm.url,
                                    accentHex = bm.accentHex,
                                    size = 36.dp,
                                    fontSize = 14.sp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = bm.title.ifBlank { bm.url },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = atm.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = bm.url,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = atm.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { onEditBookmark(bm) }) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "Edit ${bm.title}",
                                        tint = atm.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Remove ${bm.title}",
                                        tint = atm.textTertiary,
                                        modifier = Modifier.size(18.dp)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserHistorySheet(
    history: List<BrowserHistoryEntity>,
    onOpenUrl: (String) -> Unit,
    onDeleteItem: (Long) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(history, query) {
        if (query.isBlank()) history
        else history.filter {
            it.title.contains(query, ignoreCase = true) || it.url.contains(query, ignoreCase = true)
        }
    }
    val formatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = atm.surfaceElevated,
        contentColor = atm.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.History, contentDescription = null, tint = atm.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "History",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = atm.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (history.isNotEmpty()) {
                    TextButton(
                        onClick = onClearAll,
                        modifier = Modifier.testTag("browser_history_clear_all")
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = atm.secondary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear", color = atm.secondary)
                    }
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search history", color = atm.textTertiary) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = atm.textSecondary) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = atm.textSecondary)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = atm.surfaceCard,
                    unfocusedContainerColor = atm.surfaceCard,
                    focusedBorderColor = atm.primary.copy(alpha = 0.65f),
                    unfocusedBorderColor = atm.hairline,
                    focusedTextColor = atm.textPrimary,
                    unfocusedTextColor = atm.textPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("browser_history_search")
            )

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (history.isEmpty()) "No pages visited yet." else "No matches found.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = atm.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filtered, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenUrl(item.url) }
                                .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title.ifBlank { BrowserSecurityHelper.extractDomain(item.url) },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = atm.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${BrowserSecurityHelper.extractDomain(item.url)} · ${formatter.format(Date(item.visitedAtMs))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = atm.textTertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onDeleteItem(item.id) }) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Remove history item",
                                    tint = atm.textTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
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
fun BrowserDownloadsSheet(
    downloads: List<BrowserDownloadEntity>,
    activeMetrics: Map<Long, DownloadSpeedMetrics> = emptyMap(),
    onCancelDownload: (Long) -> Unit = {},
    onPlayAudio: (BrowserDownloadEntity) -> Unit,
    onOpenFile: (BrowserDownloadEntity) -> Unit,
    onDeleteRecord: (Long) -> Unit,
    onClearRecords: () -> Unit,
    onDismiss: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = atm.surfaceElevated,
        contentColor = atm.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Download, contentDescription = null, tint = atm.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Downloads",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = atm.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (downloads.isNotEmpty()) {
                    TextButton(
                        onClick = onClearRecords,
                        modifier = Modifier.testTag("browser_downloads_clear")
                    ) {
                        Text("Clear list", color = atm.textSecondary)
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = atm.primary.copy(alpha = 0.12f),
                border = BorderStroke(0.7.dp, atm.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = atm.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Saving to Downloads/Gala Player",
                        style = MaterialTheme.typography.labelLarge,
                        color = atm.primary
                    )
                }
            }

            if (downloads.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No downloads yet. Audio files you save will also appear in your Library.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = atm.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(downloads, key = { it.id }) { item ->
                        val isAudio = BrowserSecurityHelper.isAudioDownload(item.fileName, item.mimeType)
                        val isComplete = item.status == "COMPLETED"
                        val isFailed = item.status == "FAILED"
                        val progress = if (item.totalBytes > 0L) {
                            (item.bytesDownloaded.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f)
                        } else -1f

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = atm.surfaceCard,
                            border = BorderStroke(0.7.dp, atm.hairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                if (isFailed) Color(0xFF4A1F24)
                                                else atm.primary.copy(alpha = 0.14f)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                isFailed -> Icons.Rounded.ErrorOutline
                                                isAudio -> Icons.Rounded.AudioFile
                                                else -> Icons.Rounded.InsertDriveFile
                                            },
                                            contentDescription = null,
                                            tint = if (isFailed) Color(0xFFFF7A85) else atm.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        val metrics = activeMetrics[item.id]
                                        Text(
                                            text = item.fileName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = atm.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val detail = when (item.status) {
                                            "COMPLETED" -> {
                                                val size = if (item.bytesDownloaded > 0) BrowserSecurityHelper.formatByteSize(item.bytesDownloaded) else "Done"
                                                "$size · Downloads/${item.subfolder}"
                                            }
                                            "FAILED" -> "Download stopped"
                                            "RUNNING" -> {
                                                if (metrics != null) {
                                                    val speedStr = metrics.formattedSpeed()
                                                    val sizeStr = if (metrics.totalBytes > 0) {
                                                        "${BrowserSecurityHelper.formatByteSize(metrics.bytesDownloaded)} / ${BrowserSecurityHelper.formatByteSize(metrics.totalBytes)}"
                                                    } else if (metrics.bytesDownloaded > 0) {
                                                        BrowserSecurityHelper.formatByteSize(metrics.bytesDownloaded)
                                                    } else "${metrics.percent}%"
                                                    "$sizeStr · $speedStr · ${metrics.activeThreads}T"
                                                } else if (item.totalBytes > 0) {
                                                    "${BrowserSecurityHelper.formatByteSize(item.bytesDownloaded)} / ${BrowserSecurityHelper.formatByteSize(item.totalBytes)}"
                                                } else {
                                                    "Downloading…"
                                                }
                                            }
                                            else -> "Starting…"
                                        }
                                        Text(
                                            text = detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isFailed) Color(0xFFFF8E96) else if (!isComplete) atm.primary else atm.textTertiary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (!isComplete && !isFailed) {
                                        TextButton(onClick = { onCancelDownload(item.id) }) {
                                            Text("Cancel", color = Color(0xFFFF8E96))
                                        }
                                    } else {
                                        IconButton(onClick = { onDeleteRecord(item.id) }) {
                                            Icon(
                                                Icons.Rounded.Delete,
                                                contentDescription = "Remove download record",
                                                tint = atm.textTertiary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                if (!isComplete && !isFailed) {
                                    val metricPct = activeMetrics[item.id]?.percent
                                    val effectiveProgress = when {
                                        metricPct != null && metricPct > 0 -> (metricPct / 100f).coerceIn(0f, 1f)
                                        progress >= 0f -> progress
                                        else -> -1f
                                    }
                                    if (effectiveProgress >= 0f) {
                                        LinearProgressIndicator(
                                            progress = { effectiveProgress },
                                            color = atm.primary,
                                            trackColor = atm.trackBackground,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(50))
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            color = atm.primary,
                                            trackColor = atm.trackBackground,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(50))
                                        )
                                    }
                                }

                                if (isComplete) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (isAudio) {
                                            Button(
                                                onClick = { onPlayAudio(item) },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = atm.primary,
                                                    contentColor = Color(0xFF04080C)
                                                ),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Play in Gala", style = MaterialTheme.typography.labelLarge)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = { onOpenFile(item) },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(0.8.dp, atm.hairline),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = atm.textPrimary, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Open", color = atm.textPrimary, style = MaterialTheme.typography.labelLarge)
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

@Composable
fun BrowserShortcutDialog(
    existing: BrowserShortcutEntity?,
    onSave: (existingId: String?, title: String, url: String, accentHex: Long) -> Unit,
    onDelete: ((String) -> Unit)?,
    onDismiss: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var url by remember(existing) { mutableStateOf(existing?.url.orEmpty()) }
    var accentHex by remember(existing) {
        mutableLongStateOf(existing?.accentHex ?: BrowserSecurityHelper.ACCENT_PALETTE.first())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = atm.surfaceElevated,
        title = {
            Text(
                text = if (existing == null) "Add Speed Dial" else "Edit Shortcut",
                color = atm.textPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(24) },
                    label = { Text("Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shortcut_name_input")
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Website URL") },
                    placeholder = { Text("https://example.com") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shortcut_url_input")
                )
                Text("Badge color", style = MaterialTheme.typography.labelMedium, color = atm.textSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(BrowserSecurityHelper.ACCENT_PALETTE) { hex ->
                        val selected = accentHex == hex
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (selected) 2.5.dp else 0.dp,
                                    color = if (selected) Color.White else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { accentHex = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = "Selected color",
                                    tint = Color(0xFF04080C),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            Row {
                if (existing != null && onDelete != null) {
                    TextButton(onClick = { onDelete(existing.id) }) {
                        Text("Remove", color = Color(0xFFFF7A85))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = atm.textSecondary)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(existing?.id, title, url, accentHex) },
                enabled = url.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = atm.primary,
                    contentColor = Color(0xFF04080C)
                ),
                modifier = Modifier.testTag("shortcut_save_button")
            ) {
                Text(if (existing == null) "Add" else "Save")
            }
        }
    )
}

@Composable
fun BrowserClearDataDialog(
    onConfirm: (history: Boolean, cookies: Boolean, cache: Boolean, downloads: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    var clearHistory by remember { mutableStateOf(true) }
    var clearCookies by remember { mutableStateOf(true) }
    var clearCache by remember { mutableStateOf(true) }
    var clearDownloads by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = atm.surfaceElevated,
        title = {
            Text("Clear browsing data", color = atm.textPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ClearOptionRow("Browsing history", clearHistory) { clearHistory = it }
                ClearOptionRow("Cookies & site sessions", clearCookies) { clearCookies = it }
                ClearOptionRow("Cached web pages", clearCache) { clearCache = it }
                ClearOptionRow("Download list records", clearDownloads) { clearDownloads = it }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Files already saved in Downloads/Gala Player are kept safe on your device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = atm.textTertiary
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = atm.textSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(clearHistory, clearCookies, clearCache, clearDownloads) },
                enabled = clearHistory || clearCookies || clearCache || clearDownloads,
                colors = ButtonDefaults.buttonColors(
                    containerColor = atm.primary,
                    contentColor = Color(0xFF04080C)
                ),
                modifier = Modifier.testTag("browser_clear_confirm_button")
            ) {
                Text("Clear selected")
            }
        }
    )
}

@Composable
private fun ClearOptionRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val atm = LocalGalaAtmosphere.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable { onChange(!checked) }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onChange,
            colors = CheckboxDefaults.colors(
                checkedColor = atm.primary,
                checkmarkColor = Color(0xFF04080C),
                uncheckedColor = atm.textSecondary
            )
        )
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = atm.textPrimary)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserSettingsSheet(
    preferences: GalaPreferences,
    onSelectDownloadThreads: (Int) -> Unit = {},
    onSelectSearchEngine: (String) -> Unit,
    onToggleDarkMode: () -> Unit,
    onToggleDesktopDefault: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = atm.surfaceElevated,
        contentColor = atm.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                "Browser Settings",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = atm.textPrimary
            )

            Text("Search engine", style = MaterialTheme.typography.labelLarge, color = atm.textSecondary)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BrowserSecurityHelper.SEARCH_ENGINES.forEach { (name, template) ->
                    val selected = preferences.browserSearchEngine == template
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) atm.primary.copy(alpha = 0.14f) else atm.surfaceCard,
                        border = BorderStroke(
                            if (selected) 1.dp else 0.7.dp,
                            if (selected) atm.primary else atm.hairline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectSearchEngine(template) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (selected) atm.primary else atm.textPrimary,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            if (selected) {
                                Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = atm.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            SettingsSwitchRow("Force dark web pages", preferences.browserDarkModeEnabled) {
                onToggleDarkMode()
            }
            SettingsSwitchRow("Desktop site by default", preferences.browserDesktopSiteDefault) {
                onToggleDesktopDefault(it)
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = atm.surfaceCard,
                border = BorderStroke(0.7.dp, atm.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("High-speed download threads", style = MaterialTheme.typography.labelLarge, color = atm.textPrimary)
                    Text(
                        "Splits supported files into parallel connections like 1DM",
                        style = MaterialTheme.typography.bodySmall,
                        color = atm.textTertiary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(4, 8, 16).forEach { count ->
                            val active = preferences.browserDownloadThreads == count
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) atm.primary.copy(alpha = 0.2f) else atm.surfaceElevated,
                                border = BorderStroke(
                                    if (active) 1.dp else 0.7.dp,
                                    if (active) atm.primary else atm.hairline
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectDownloadThreads(count) }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                ) {
                                    Text(
                                        text = "$count threads",
                                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                                        color = if (active) atm.primary else atm.textPrimary,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = atm.surfaceCard,
                border = BorderStroke(0.7.dp, atm.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Download folder", style = MaterialTheme.typography.labelLarge, color = atm.textPrimary)
                    Text(
                        "Downloads/Gala Player",
                        style = MaterialTheme.typography.bodySmall,
                        color = atm.textTertiary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserSnifferSheet(
    pageUrl: String?,
    isExtractablePage: Boolean,
    isExtracting: Boolean,
    extractionError: String?,
    videos: List<SniffedVideo>,
    downloadProgress: Map<String, Int>,
    completedVideoIds: Set<String> = emptySet(),
    completedDownloads: List<BrowserDownloadEntity> = emptyList(),
    probingSizeIds: Set<String> = emptySet(),
    resolvingPlayVideoId: String? = null,
    parsingHlsVideoId: String? = null,
    onExtractPage: () -> Unit,
    onPlayVideo: (SniffedVideo) -> Unit = {},
    onDownloadVideo: (SniffedVideo) -> Unit,
    onOpenDownloaded: () -> Unit = {},
    onClearList: () -> Unit,
    onDismiss: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = atm.surfaceElevated,
        contentColor = atm.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Download, contentDescription = null, tint = atm.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Detected Media (${videos.size})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = atm.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (videos.isNotEmpty()) {
                    TextButton(
                        onClick = onClearList,
                        modifier = Modifier.testTag("sniffer_clear_btn")
                    ) {
                        Text("Clear", color = atm.textSecondary)
                    }
                }
            }

            // Extract Page action via youtubedl-android for YouTube / Instagram (or any supported URL)
            if (pageUrl != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isExtractablePage) atm.primary.copy(alpha = 0.14f) else atm.surfaceCard,
                    border = BorderStroke(
                        0.8.dp,
                        if (isExtractablePage) atm.primary.copy(alpha = 0.55f) else atm.hairline
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isExtractablePage) "YouTube / Instagram detected" else "Extract formats from page",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isExtractablePage) atm.primary else atm.textPrimary
                            )
                            Text(
                                text = BrowserSecurityHelper.extractDomain(pageUrl),
                                style = MaterialTheme.typography.bodySmall,
                                color = atm.textTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = onExtractPage,
                            enabled = !isExtracting,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = atm.primary,
                                contentColor = Color(0xFF04080C)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sniffer_extract_page_btn")
                        ) {
                            Text(if (isExtracting) "Extracting…" else "Extract Page", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (isExtracting) {
                LinearProgressIndicator(
                    color = atm.primary,
                    trackColor = atm.trackBackground,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                )
            }

            extractionError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFFF8E96)
                )
            }

            if (videos.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isExtractablePage) {
                            "Tap Extract Page above to inspect available formats."
                        } else {
                            "Play a video or audio stream on the page to detect downloadable media."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = atm.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(videos, key = { it.id }) { video ->
                        val activePct = downloadProgress[video.id]
                        val matchedDbDownload = remember(video, completedDownloads) {
                            val expectedSanitized = BrowserSecurityHelper.sanitizeFileName(
                                rawName = video.title,
                                url = video.url,
                                mimeType = video.mimeHint
                            )
                            completedDownloads.firstOrNull { dl ->
                                dl.status == "COMPLETED" && (
                                    (video.source != SniffSource.EXTRACTED && dl.url == video.url) ||
                                        (dl.url == video.url && dl.fileName.equals(expectedSanitized, ignoreCase = true)) ||
                                        (dl.url == video.url && video.formatId == null)
                                    )
                            }
                        }
                        val isDownloaded = completedVideoIds.contains(video.id) || matchedDbDownload != null
                        val effectiveSizeBytes = when {
                            video.fileSizeBytes > 0L -> video.fileSizeBytes
                            matchedDbDownload != null && matchedDbDownload.totalBytes > 0L -> matchedDbDownload.totalBytes
                            else -> -1L
                        }
                        val isProbingSize = probingSizeIds.contains(video.id) && effectiveSizeBytes <= 0L
                        val isResolvingPlay = resolvingPlayVideoId == video.id

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = atm.surfaceCard,
                            border = BorderStroke(
                                if (isDownloaded) 0.9.dp else 0.7.dp,
                                if (isDownloaded) Color(0xFF56F09F).copy(alpha = 0.45f) else atm.hairline
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (video.isAudioOnly) Color(0xFF1F2B24) else atm.primary.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = video.badgeLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (video.isAudioOnly) Color(0xFF56F09F) else atm.primary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = video.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = atm.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sizeLabel = when {
                                            effectiveSizeBytes > 0L -> BrowserSecurityHelper.formatByteSize(effectiveSizeBytes)
                                            isProbingSize -> "Checking size…"
                                            else -> "Size unknown"
                                        }
                                        val meta = buildList {
                                            add(video.source.label)
                                            video.resolution?.takeIf { it.isNotBlank() }?.let { add(it) }
                                            add(BrowserSecurityHelper.extractDomain(video.url))
                                        }.joinToString(" · ")
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = atm.textTertiary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (effectiveSizeBytes > 0L) atm.primary.copy(alpha = 0.13f) else Color(0xFF1E232B)
                                            ) {
                                                Text(
                                                    text = sizeLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (effectiveSizeBytes > 0L) atm.primary else atm.textSecondary,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                            if (isDownloaded) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = Color(0xFF143126)
                                                ) {
                                                    Text(
                                                        text = "Saved offline",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = Color(0xFF56F09F),
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Actions row: Play online + persistent Download / Downloaded control (48dp touch targets)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { onPlayVideo(video) },
                                        enabled = !isResolvingPlay,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(0.9.dp, atm.primary.copy(alpha = 0.6f)),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("sniffer_play_${video.id}")
                                    ) {
                                        if (isResolvingPlay) {
                                            CircularProgressIndicator(
                                                color = atm.primary,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = "Play online",
                                                tint = atm.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (isResolvingPlay) "Loading…" else "Play",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = atm.primary,
                                            maxLines = 1
                                        )
                                    }

                                    val isParsingThis = parsingHlsVideoId == video.id
                                    if (isDownloaded && activePct == null && !isParsingThis) {
                                        Button(
                                            onClick = onOpenDownloaded,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFF1A3A2E),
                                                contentColor = Color(0xFF56F09F)
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier
                                                .weight(1.15f)
                                                .heightIn(min = 48.dp)
                                                .testTag("sniffer_dl_${video.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Downloaded",
                                                tint = Color(0xFF56F09F),
                                                modifier = Modifier.size(17.dp)
                                            )
                                            Spacer(Modifier.width(5.dp))
                                            Text(
                                                text = "Downloaded",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    } else {
                                        Button(
                                            onClick = { onDownloadVideo(video) },
                                            enabled = activePct == null && !isParsingThis,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = atm.primary,
                                                contentColor = Color(0xFF04080C)
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier
                                                .weight(1.15f)
                                                .heightIn(min = 48.dp)
                                                .testTag("sniffer_dl_${video.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Download,
                                                contentDescription = null,
                                                modifier = Modifier.size(17.dp)
                                            )
                                            Spacer(Modifier.width(5.dp))
                                            Text(
                                                text = when {
                                                    isParsingThis -> "Loading…"
                                                    activePct != null -> "$activePct%"
                                                    else -> "Download"
                                                },
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }

                                // Compact captured header indicators
                                val headerTags = buildList {
                                    if (!video.referer.isNullOrBlank()) add("Referer")
                                    if (!video.origin.isNullOrBlank()) add("Origin")
                                    if (!video.userAgent.isNullOrBlank()) add("UA")
                                    if (!video.cookie.isNullOrBlank()) add("Cookie")
                                }
                                if (headerTags.isNotEmpty() && video.source != SniffSource.EXTRACTED) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        headerTags.forEach { tag ->
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color(0xFF1E232B)
                                            ) {
                                                Text(
                                                    text = tag,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = atm.textSecondary,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                if (activePct != null) {
                                    LinearProgressIndicator(
                                        progress = { (activePct / 100f).coerceIn(0f, 1f) },
                                        color = atm.primary,
                                        trackColor = atm.trackBackground,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(50))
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

@Composable
fun HlsQualityPickerDialog(
    videoTitle: String,
    variants: List<HlsQualityOption>,
    onSelect: (HlsQualityOption) -> Unit,
    onDismiss: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = atm.surfaceElevated,
        titleContentColor = atm.textPrimary,
        textContentColor = atm.textSecondary,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Select HLS Quality",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = atm.textPrimary
                )
                Text(
                    text = videoTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = atm.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(variants.size) { idx ->
                    val option = variants[idx]
                    val bitrateLabel = remember(option.bandwidth) {
                        if (option.bandwidth > 0L) {
                            val mbps = option.bandwidth / 1_000_000.0
                            if (mbps >= 1.0) String.format(Locale.US, "%.1f Mbps", mbps)
                            else "${option.bandwidth / 1000L} kbps"
                        } else ""
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = atm.surfaceCard,
                        border = BorderStroke(0.8.dp, atm.hairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelect(option) }
                            .testTag("hls_quality_option_$idx")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = atm.textPrimary
                                )
                                val subtitle = buildList {
                                    if (option.resolution.isNotBlank() && option.resolution != option.label) {
                                        add(option.resolution)
                                    }
                                    if (bitrateLabel.isNotBlank()) add(bitrateLabel)
                                }.joinToString(" · ")
                                if (subtitle.isNotBlank()) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = atm.textTertiary
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Download ${option.label}",
                                tint = atm.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("hls_quality_cancel_btn")
            ) {
                Text("Cancel", color = atm.textSecondary)
            }
        }
    )
}

@Composable
private fun SettingsSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = atm.textPrimary,
            modifier = Modifier.weight(1f)
        )
        GalaSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun BrowserReaderOverlay(
    title: String,
    content: String,
    url: String,
    onDismiss: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(atm.backgroundBase)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(atm.surfaceCard)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(start = 8.dp)) {
                    Text("Reader Mode", style = MaterialTheme.typography.labelMedium, color = atm.primary)
                    Text(
                        BrowserSecurityHelper.extractDomain(url),
                        style = MaterialTheme.typography.bodySmall,
                        color = atm.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("browser_reader_close")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close Reader Mode", tint = atm.textPrimary)
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = atm.textPrimary
                )
                Text(
                    text = content,
                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 27.sp),
                    color = atm.textPrimary.copy(alpha = 0.90f)
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
