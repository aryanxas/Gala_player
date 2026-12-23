package com.example.ui.components

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.browser.BrowserSecurityHelper
import com.example.ui.viewmodel.BrowserTab
import com.example.feedback.LocalUiFeedback
import com.example.ui.screens.BrowserThemeColors
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.activeOutline
import com.example.ui.theme.trackBackground
import kotlinx.coroutines.launch
import kotlin.math.abs

private enum class TabSwitcherMode {
    ALL_TABS,
    GROUPS
}

/**
 * Modern minimalist browser tab switcher featuring:
 * - Top bar with rounded-square white "+" button, centered segmented pill (live tab count badge / groups grid),
 *   and overflow menu ("⋮") for New tab, New private tab, Close all, and Back.
 * - Full-width pill search bar ("Search your tabs") with instant filtering.
 * - 2-column grid of rounded tab cards with inset preview thumbnails, skeleton placeholders for empty tabs,
 *   bright active-tab framing, header close "×" button, and swipe-left/right to close.
 */
@Composable
fun BrowserTabSwitcherContent(
    tabs: List<BrowserTab>,
    activeTabId: String,
    thumbnails: Map<String, Bitmap>,
    browserTheme: BrowserThemeColors,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onNewIncognitoTab: () -> Unit,
    onCloseAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    val feedback = LocalUiFeedback.current

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var viewMode by rememberSaveable { mutableStateOf(TabSwitcherMode.ALL_TABS) }
    var menuExpanded by remember { mutableStateOf(false) }

    BackHandler {
        if (searchQuery.isNotBlank()) {
            searchQuery = ""
        } else if (viewMode == TabSwitcherMode.GROUPS) {
            viewMode = TabSwitcherMode.ALL_TABS
        } else {
            onDismiss()
        }
    }

    val filteredTabs = remember(tabs, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) tabs
        else tabs.filter { tab ->
            tab.title.contains(q, ignoreCase = true) ||
                tab.url.orEmpty().contains(q, ignoreCase = true)
        }
    }

    val groupedTabs = remember(filteredTabs) {
        filteredTabs.groupBy { tab ->
            when {
                tab.isIncognito -> "Private"
                tab.url.isNullOrBlank() -> "New tabs"
                else -> BrowserSecurityHelper.extractDomain(tab.url).ifBlank { "New tabs" }
            }
        }.entries.sortedByDescending { it.value.size }
    }

    val backdropBrush = Brush.verticalGradient(
        colors = listOf(
            lerp(atm.backgroundBase, atm.backgroundTop, 0.85f),
            atm.backgroundBase
        )
    )
    val pillContainerColor = atm.surfaceCard
    val pillSelectedColor = lerp(atm.surfaceElevated, atm.primary, 0.24f)
    val searchBarColor = atm.surfaceElevated
    val newTabBg = lerp(atm.surfaceElevated, atm.primary, 0.26f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(backdropBrush)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        val columns = if (maxWidth >= 600.dp) GridCells.Adaptive(minSize = 176.dp) else GridCells.Fixed(2)

        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: [+]   [ [count] | ⊞ ]   [⋮]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Soft song-themed "+" new tab button
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = newTabBg,
                    border = BorderStroke(0.7.dp, atm.activeOutline(atm.primary.copy(alpha = 0.45f))),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            feedback?.buttonTap()
                            onNewTab()
                        }
                        .testTag("browser_new_tab_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "New tab",
                            tint = atm.primary,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }

                Spacer(Modifier.weight(1f))

                // Centered segmented pill: [count] | [grid groups]
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = pillContainerColor,
                    border = BorderStroke(0.7.dp, atm.hairline)
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        val allSelected = viewMode == TabSwitcherMode.ALL_TABS
                        val allBg by animateColorAsState(
                            targetValue = if (allSelected) pillSelectedColor else Color.Transparent,
                            animationSpec = tween(180),
                            label = "tabModeAllBg"
                        )
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(allBg)
                                .clickable {
                                    if (!allSelected) feedback?.tabSwitch()
                                    viewMode = TabSwitcherMode.ALL_TABS
                                }
                                .padding(horizontal = 14.dp)
                                .testTag("browser_tab_mode_all"),
                            contentAlignment = Alignment.Center
                        ) {
                            val badgeColor = if (allSelected) atm.primary else atm.textSecondary
                            Box(
                                modifier = Modifier
                                    .size(21.dp)
                                    .border(1.5.dp, badgeColor, RoundedCornerShape(5.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (tabs.size > 99) "∞" else tabs.size.toString(),
                                    color = badgeColor,
                                    fontSize = if (tabs.size > 9) 9.sp else 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }

                        val groupsSelected = viewMode == TabSwitcherMode.GROUPS
                        val groupsBg by animateColorAsState(
                            targetValue = if (groupsSelected) pillSelectedColor else Color.Transparent,
                            animationSpec = tween(180),
                            label = "tabModeGroupsBg"
                        )
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(groupsBg)
                                .clickable {
                                    if (!groupsSelected) feedback?.tabSwitch()
                                    viewMode = TabSwitcherMode.GROUPS
                                }
                                .padding(horizontal = 14.dp)
                                .testTag("browser_tab_mode_groups"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GridView,
                                contentDescription = "Group tabs by site",
                                tint = if (groupsSelected) atm.primary else atm.textSecondary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.weight(1f))

                // Right overflow menu (⋮)
                Box {
                    IconButton(
                        onClick = {
                            feedback?.buttonTap()
                            menuExpanded = true
                        },
                        modifier = Modifier.testTag("browser_tabs_more_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Tab options",
                            tint = atm.textPrimary
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        modifier = Modifier.background(atm.surfaceElevated)
                    ) {
                        DropdownMenuItem(
                            text = { Text("New tab", color = atm.textPrimary) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = atm.textPrimary)
                            },
                            onClick = {
                                menuExpanded = false
                                feedback?.buttonTap()
                                onNewTab()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("New private tab", color = Color(0xFFD5C7FF)) },
                            leadingIcon = {
                                Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = Color(0xFFC0A9FF))
                            },
                            onClick = {
                                menuExpanded = false
                                feedback?.buttonTap()
                                onNewIncognitoTab()
                            }
                        )
                        HorizontalDivider(color = atm.trackBackground.copy(alpha = 0.65f))
                        DropdownMenuItem(
                            text = { Text("Close all tabs", color = Color(0xFFFF98A2)) },
                            leadingIcon = {
                                Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = Color(0xFFFF8692))
                            },
                            onClick = {
                                menuExpanded = false
                                feedback?.buttonTap()
                                onCloseAll()
                            },
                            modifier = Modifier.testTag("browser_tabs_close_all")
                        )
                        DropdownMenuItem(
                            text = { Text("Done", color = atm.primary) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Close, contentDescription = null, tint = atm.primary)
                            },
                            onClick = {
                                menuExpanded = false
                                feedback?.buttonTap()
                                onDismiss()
                            },
                            modifier = Modifier.testTag("browser_tabs_done_btn")
                        )
                    }
                }
            }

            // Full-width pill search bar: "Search your tabs"
            Surface(
                shape = RoundedCornerShape(50),
                color = searchBarColor,
                border = BorderStroke(0.7.dp, atm.hairline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .height(48.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 18.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search your tabs",
                                color = atm.textSecondary,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 16.sp
                                )
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = atm.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Normal
                            ),
                            cursorBrush = SolidColor(atm.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("browser_tabs_search_input")
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                feedback?.buttonTap()
                                searchQuery = ""
                            },
                            modifier = Modifier.testTag("browser_tabs_search_clear")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = atm.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Main grid content
            AnimatedContent(
                targetState = viewMode,
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                },
                modifier = Modifier.weight(1f),
                label = "tabSwitcherModeContent"
            ) { mode ->
                if (filteredTabs.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "No matching tabs",
                                style = MaterialTheme.typography.titleMedium,
                                color = atm.textSecondary
                            )
                            TextButton(onClick = {
                                feedback?.buttonTap()
                                searchQuery = ""
                            }) {
                                Text("Clear search", color = atm.primary)
                            }
                        }
                    }
                } else if (mode == TabSwitcherMode.ALL_TABS) {
                    LazyVerticalGrid(
                        columns = columns,
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        gridItems(filteredTabs, key = { it.id }) { tab ->
                            val isSelected = tab.id == activeTabId
                            val thumb = thumbnails[tab.id]?.takeIf { !it.isRecycled }
                            ModernTabPreviewCard(
                                tab = tab,
                                isSelected = isSelected,
                                thumbnail = thumb,
                                browserTheme = browserTheme,
                                onSelect = {
                                    feedback?.buttonTap()
                                    onSelectTab(tab.id)
                                },
                                onClose = {
                                    feedback?.buttonTap()
                                    onCloseTab(tab.id)
                                }
                            )
                        }
                    }
                } else {
                    // Grouped-by-site overview grid
                    LazyVerticalGrid(
                        columns = columns,
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        gridItems(groupedTabs, key = { it.key }) { (groupName, groupList) ->
                            val groupHasActive = groupList.any { it.id == activeTabId }
                            TabGroupSummaryCard(
                                groupName = groupName,
                                tabs = groupList,
                                thumbnails = thumbnails,
                                browserTheme = browserTheme,
                                isActiveGroup = groupHasActive,
                                onClick = {
                                    feedback?.buttonTap()
                                    if (groupList.size == 1) {
                                        onSelectTab(groupList.first().id)
                                    } else {
                                        searchQuery = if (groupName == "New tabs" || groupName == "Private") "" else groupName
                                        viewMode = TabSwitcherMode.ALL_TABS
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModernTabPreviewCard(
    tab: BrowserTab,
    isSelected: Boolean,
    thumbnail: Bitmap?,
    browserTheme: BrowserThemeColors,
    onSelect: () -> Unit,
    onClose: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    val scope = rememberCoroutineScope()
    val offsetX = remember(tab.id) { Animatable(0f) }
    var cardWidthPx by remember(tab.id) { mutableStateOf(400f) }
    var isDismissing by remember(tab.id) { mutableStateOf(false) }

    val draggableState = rememberDraggableState { delta ->
        if (!isDismissing) {
            scope.launch { offsetX.snapTo(offsetX.value + delta) }
        }
    }
    val swipeProgress = (abs(offsetX.value) / cardWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)

    val outerColor = when {
        isSelected && tab.isIncognito -> lerp(atm.surfaceElevated, Color(0xFFA78BFA), 0.28f)
        isSelected -> lerp(atm.surfaceElevated, atm.primary, 0.26f)
        tab.isIncognito -> Color(0xFF1F1A2B)
        else -> atm.surfaceCard
    }
    val headerTextColor = when {
        isSelected && tab.isIncognito -> Color(0xFFEDE7FF)
        isSelected -> atm.textPrimary
        else -> atm.textPrimary.copy(alpha = 0.90f)
    }
    val closeTint = if (isSelected) atm.textPrimary.copy(alpha = 0.78f) else atm.textSecondary
    val iconTint = when {
        isSelected && tab.isIncognito -> Color(0xFFCBB6FF)
        isSelected -> atm.primary
        tab.isIncognito -> Color(0xFFB49CFF)
        else -> atm.textSecondary
    }
    val titleText = tab.title.ifBlank { if (tab.isIncognito) "Private tab" else "New tab" }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { size ->
                if (size.width > 0) cardWidthPx = size.width.toFloat()
            }
            .clip(RoundedCornerShape(20.dp))
    ) {
        // Red delete reveal while swiping
        if (abs(offsetX.value) > 4f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color(0xFF4F1B22).copy(alpha = (0.35f + swipeProgress * 0.65f).coerceIn(0f, 1f)))
                    .padding(horizontal = 16.dp),
                contentAlignment = if (offsetX.value >= 0f) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = null,
                    tint = Color(0xFFFF8E96).copy(alpha = (0.45f + swipeProgress * 0.55f).coerceIn(0f, 1f)),
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = outerColor,
            border = if (isSelected) {
                BorderStroke(1.0.dp, atm.activeOutline(if (tab.isIncognito) Color(0xFFA78BFA).copy(alpha = 0.6f) else atm.primary.copy(alpha = 0.55f)))
            } else {
                BorderStroke(0.6.dp, atm.hairline)
            },
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = offsetX.value
                    rotationZ = (offsetX.value / cardWidthPx.coerceAtLeast(1f)) * 8f
                    alpha = (1f - swipeProgress * 0.55f).coerceIn(0.25f, 1f)
                }
                .draggable(
                    state = draggableState,
                    orientation = Orientation.Horizontal,
                    enabled = !isDismissing,
                    onDragStopped = { velocity ->
                        val threshold = cardWidthPx * 0.36f
                        val shouldDismiss = abs(offsetX.value) > threshold || abs(velocity) > 950f
                        if (shouldDismiss) {
                            isDismissing = true
                            val dir = when {
                                offsetX.value > 0f -> 1f
                                offsetX.value < 0f -> -1f
                                velocity >= 0f -> 1f
                                else -> -1f
                            }
                            scope.launch {
                                offsetX.animateTo(
                                    targetValue = dir * cardWidthPx * 1.25f,
                                    animationSpec = tween(170)
                                )
                                onClose()
                            }
                        } else {
                            scope.launch {
                                offsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                        }
                    }
                )
                .clip(RoundedCornerShape(20.dp))
                .clickable(enabled = !isDismissing, onClick = onSelect)
                .testTag("browser_tab_card_${tab.id}")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header: [icon] [title] [×]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (tab.isIncognito) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(16.dp)
                        )
                    } else if (!tab.url.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) atm.primary.copy(alpha = 0.22f) else atm.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = BrowserSecurityHelper.makeMonogram(tab.title, tab.url.orEmpty()),
                                color = atm.primary,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = headerTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("browser_tab_close_${tab.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close $titleText",
                            tint = closeTint,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }

                // Inset rounded preview window
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = 6.dp, bottom = 6.dp)
                        .aspectRatio(0.84f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (tab.isIncognito) Color(0xFF14111D) else atm.backgroundBase),
                    contentAlignment = Alignment.Center
                ) {
                    if (thumbnail != null) {
                        Image(
                            bitmap = thumbnail.asImageBitmap(),
                            contentDescription = "Preview of $titleText",
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        // Soft song-tinted skeleton placeholder bars matching minimalist new-tab card preview
                        val skeletonBg = if (tab.isIncognito) Color(0xFF14111D) else atm.backgroundBase
                        val skeletonBar = when {
                            tab.isIncognito -> Color(0xFF2B243D)
                            isSelected -> lerp(atm.surfaceElevated, atm.primary, 0.16f)
                            else -> lerp(atm.surfaceCard, atm.primary, 0.07f)
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(skeletonBg)
                                .padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.Start
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.92f)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(skeletonBar)
                            )
                            Spacer(Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.92f)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(skeletonBar)
                            )
                            Spacer(Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.56f)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(skeletonBar)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabGroupSummaryCard(
    groupName: String,
    tabs: List<BrowserTab>,
    thumbnails: Map<String, Bitmap>,
    browserTheme: BrowserThemeColors,
    isActiveGroup: Boolean,
    onClick: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    val outerColor = if (isActiveGroup) lerp(atm.surfaceElevated, atm.primary, 0.26f) else atm.surfaceCard
    val textColor = if (isActiveGroup) atm.textPrimary else atm.textPrimary.copy(alpha = 0.90f)
    val subTextColor = if (isActiveGroup) atm.primary else atm.textSecondary

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = outerColor,
        border = if (isActiveGroup) {
            BorderStroke(1.0.dp, atm.activeOutline(atm.primary.copy(alpha = 0.55f)))
        } else {
            BorderStroke(0.6.dp, atm.hairline)
        },
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("browser_tab_group_$groupName")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = groupName,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = tabs.size.toString(),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = subTextColor
                )
            }

            // Mini 2×2 preview collage
            val previewTabs = tabs.take(4)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 6.dp, bottom = 6.dp)
                    .aspectRatio(0.84f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(atm.backgroundBase)
                    .padding(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                for (row in 0..1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        for (col in 0..1) {
                            val item = previewTabs.getOrNull(row * 2 + col)
                            val bmp = item?.let { thumbnails[it.id]?.takeIf { b -> !b.isRecycled } }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(lerp(atm.surfaceCard, atm.primary, 0.08f)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        alignment = Alignment.TopCenter,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else if (item != null) {
                                    Text(
                                        text = BrowserSecurityHelper.makeMonogram(item.title, item.url.orEmpty()),
                                        color = atm.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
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
