package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.browser.BlockedEvent
import com.example.browser.FindInPageState
import com.example.browser.ReaderModeState
import com.example.browser.ReaderTheme
import com.example.browser.ShieldsLevel
import com.example.browser.SniffedMediaItem
import com.example.browser.SniffedMediaKind
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.OutfitFontFamily

/**
 * Upgraded Global Shields sheet with 4 adjustable protection modes (Low / Medium / Max / Ultra),
 * Global vs This Site scope switch, and live expandable Blocked Activity log with one-tap host allowlist.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BrowserShieldsSheetV2(
    siteHost: String,
    globalEnabled: Boolean,
    siteEnabled: Boolean,
    globalLevel: ShieldsLevel,
    siteOverrideLevel: ShieldsLevel?,
    pageBlockedCount: Int,
    totalBlockedCount: Int,
    blockedEvents: List<BlockedEvent>,
    hostAllowlist: Set<String>,
    onToggleSite: (Boolean) -> Unit,
    onToggleGlobal: (Boolean) -> Unit,
    onSelectGlobalLevel: (ShieldsLevel) -> Unit,
    onSelectSiteLevel: (ShieldsLevel?) -> Unit,
    onToggleAllowlistHost: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val active = globalEnabled && siteEnabled
    val effectiveLevel = siteOverrideLevel ?: globalLevel
    var editThisSiteOnly by remember(siteHost, siteOverrideLevel) {
        mutableStateOf(siteHost.isNotBlank() && siteOverrideLevel != null)
    }
    var showBlockedLog by remember { mutableStateOf(false) }

    val tierAccent = shieldsLevelColor(effectiveLevel, active)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LocalGlassTokens.current.modalFill,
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(tierAccent.copy(alpha = 0.16f))
                        .border(1.2.dp, tierAccent.copy(alpha = 0.65f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = tierAccent,
                        modifier = Modifier.size(23.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (active) "Shields UP" else "Shields DOWN",
                            fontFamily = OutfitFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = if (active) Color.White else GalaBrowserTextMuted
                        )
                        if (active) {
                            Surface(
                                shape = CircleShape,
                                color = tierAccent.copy(alpha = 0.18f),
                                border = BorderStroke(0.8.dp, tierAccent.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = effectiveLevel.label.uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    ),
                                    color = tierAccent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = if (siteHost.isNotBlank()) siteHost else "Global protection",
                        style = MaterialTheme.typography.bodySmall,
                        color = tierAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Live counters
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = GalaBrowserSurface,
                    border = BorderStroke(0.8.dp, GalaBrowserBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(
                            text = pageBlockedCount.toString(),
                            fontFamily = OutfitFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp,
                            color = tierAccent
                        )
                        Text("Blocked on page", style = MaterialTheme.typography.labelSmall, color = GalaBrowserTextMuted)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = GalaBrowserSurface,
                    border = BorderStroke(0.8.dp, GalaBrowserBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(
                            text = totalBlockedCount.toString(),
                            fontFamily = OutfitFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp,
                            color = Color.White
                        )
                        Text("Session total", style = MaterialTheme.typography.labelSmall, color = GalaBrowserTextMuted)
                    }
                }
            }

            // 4-mode aggressiveness selector: Low · Medium · Max · Ultra
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = GalaBrowserSurface,
                border = BorderStroke(0.8.dp, tierAccent.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Shield mode",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        if (siteHost.isNotBlank()) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFF0A141C),
                                border = BorderStroke(0.7.dp, GalaBrowserBorder)
                            ) {
                                Row(modifier = Modifier.padding(2.dp)) {
                                    ScopeChip(
                                        label = "Global",
                                        selected = !editThisSiteOnly,
                                        accent = tierAccent,
                                        onClick = { editThisSiteOnly = false }
                                    )
                                    ScopeChip(
                                        label = "This site",
                                        selected = editThisSiteOnly,
                                        accent = tierAccent,
                                        onClick = { editThisSiteOnly = true }
                                    )
                                }
                            }
                        }
                    }

                    val shownLevel = if (editThisSiteOnly) (siteOverrideLevel ?: globalLevel) else globalLevel
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ShieldsLevel.entries.forEach { level ->
                            val isSelected = shownLevel == level
                            val chipColor = shieldsLevelColor(level, active = true)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) chipColor.copy(alpha = 0.22f) else Color(0xFF0E1720),
                                border = BorderStroke(
                                    width = if (isSelected) 1.3.dp else 0.7.dp,
                                    color = if (isSelected) chipColor else GalaBrowserBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = globalEnabled) {
                                        if (editThisSiteOnly && siteHost.isNotBlank()) {
                                            onSelectSiteLevel(level)
                                        } else {
                                            onSelectGlobalLevel(level)
                                        }
                                    }
                                    .testTag("shields_mode_${level.name.lowercase()}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = level.label,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 13.sp
                                        ),
                                        color = if (isSelected) chipColor else Color.White.copy(alpha = 0.85f),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = shownLevel.shortDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFB5C4CE)
                    )

                    if (editThisSiteOnly && siteOverrideLevel != null) {
                        TextButton(
                            onClick = { onSelectSiteLevel(null) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("Reset site to global (${globalLevel.label})", color = GalaBrowserCyan, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Per-site toggle
            if (siteHost.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = GalaBrowserSurface,
                    border = BorderStroke(0.8.dp, if (active) tierAccent.copy(alpha = 0.38f) else GalaBrowserBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Protect this site", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Text(
                                text = "Toggle blocking & 3rd-party cookies on $siteHost",
                                style = MaterialTheme.typography.bodySmall,
                                color = GalaBrowserTextMuted
                            )
                        }
                        Switch(
                            checked = siteEnabled,
                            enabled = globalEnabled,
                            onCheckedChange = onToggleSite,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.Black,
                                checkedTrackColor = tierAccent,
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
                        Text("Global Shields", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text(
                            text = "Ads, trackers, pop-ups, overlays & redirect guard",
                            style = MaterialTheme.typography.bodySmall,
                            color = GalaBrowserTextMuted
                        )
                    }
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

            // Expandable Blocked Activity log with one-tap host allowlist
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF0A141B),
                border = BorderStroke(0.7.dp, GalaBrowserBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { showBlockedLog = !showBlockedLog }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Blocked activity (${blockedEvents.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (showBlockedLog) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle blocked log",
                            tint = GalaBrowserTextMuted
                        )
                    }
                    AnimatedVisibility(visible = showBlockedLog) {
                        if (blockedEvents.isEmpty()) {
                            Text(
                                text = "Nothing blocked on this page yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = GalaBrowserTextMuted,
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                blockedEvents.take(15).forEach { evt ->
                                    val isAllowed = evt.host in hostAllowlist
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF101C25))
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = evt.host,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = evt.reason.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = tierAccent.copy(alpha = 0.85f)
                                            )
                                        }
                                        TextButton(
                                            onClick = { onToggleAllowlistHost(evt.host) },
                                            modifier = Modifier.heightIn(min = 40.dp)
                                        ) {
                                            Text(
                                                text = if (isAllowed) "Allowed" else "Allow",
                                                color = if (isAllowed) Color(0xFF34D399) else GalaBrowserCyan,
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
    }
}

@Composable
private fun ScopeChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (selected) accent.copy(alpha = 0.22f) else Color.Transparent,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 11.sp
            ),
            color = if (selected) accent else GalaBrowserTextMuted,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

internal fun shieldsLevelColor(level: ShieldsLevel, active: Boolean): Color {
    if (!active) return GalaBrowserTextMuted
    return when (level) {
        ShieldsLevel.LOW -> Color(0xFF60A5FA)
        ShieldsLevel.MEDIUM -> Color(0xFF34D399)
        ShieldsLevel.MAX -> GalaBrowserCyan
        ShieldsLevel.ULTRA -> Color(0xFFA78BFA)
    }
}

/**
 * Compact docked Find-in-Page bar with match counter and Previous/Next navigation.
 */
@Composable
internal fun BrowserFindInPageBar(
    state: FindInPageState,
    accent: Color,
    onQueryChange: (String) -> Unit,
    onFindPrevious: () -> Unit,
    onFindNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color(0xFF0A1219),
        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("browser_find_in_page_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(start = 12.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            BasicTextField(
                value = state.query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                cursorBrush = SolidColor(accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onFindNext() }),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (state.query.isEmpty()) {
                            Text("Find in page", color = GalaBrowserTextMuted, fontSize = 14.sp)
                        }
                        inner()
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("find_in_page_input")
            )
            if (state.query.isNotEmpty()) {
                Text(
                    text = "${state.activeMatch}/${state.totalMatches}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (state.totalMatches > 0) accent else Color(0xFFFB7185),
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }
            IconButton(onClick = onFindPrevious, enabled = state.totalMatches > 0) {
                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Previous match", tint = Color.White)
            }
            IconButton(onClick = onFindNext, enabled = state.totalMatches > 0) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Next match", tint = Color.White)
            }
            IconButton(onClick = onClose, modifier = Modifier.testTag("find_in_page_close")) {
                Icon(Icons.Rounded.Close, contentDescription = "Close find in page", tint = GalaBrowserTextMuted)
            }
        }
    }
}

/**
 * Quick Copy / Paste / Clear action strip shown directly below the address bar when focused.
 */
@Composable
internal fun BrowserUrlQuickBar(
    fullUrl: String,
    hasText: Boolean,
    accent: Color,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF070C12).copy(alpha = 0.98f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (fullUrl.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF0E1822),
                border = BorderStroke(0.7.dp, accent.copy(alpha = 0.34f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onCopy)
                    .testTag("browser_full_url_preview")
            ) {
                Text(
                    text = fullUrl,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    ),
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QuickActionChip(Icons.Rounded.ContentCopy, "Copy URL", enabled = hasText, accent = accent, onClick = onCopy)
            QuickActionChip(Icons.Rounded.ContentPaste, "Paste & Go", enabled = true, accent = accent, onClick = onPaste)
            if (hasText) {
                QuickActionChip(Icons.Rounded.Close, "Clear", enabled = true, accent = GalaBrowserTextMuted, onClick = onClear)
            }
        }
    }
}

@Composable
private fun QuickActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = Color(0xFF101922),
        border = BorderStroke(0.7.dp, accent.copy(alpha = if (enabled) 0.42f else 0.14f)),
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) accent else GalaBrowserTextMuted.copy(alpha = 0.4f),
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (enabled) Color.White else GalaBrowserTextMuted.copy(alpha = 0.4f)
            )
        }
    }
}

/**
 * Full-screen distraction-free article reader with Obsidian / Sepia / Paper themes and font scaling.
 */
@Composable
internal fun BrowserReaderModeOverlay(
    state: ReaderModeState,
    onSelectTheme: (ReaderTheme) -> Unit,
    onAdjustFontSize: (Int) -> Unit,
    onClose: () -> Unit
) {
    val bg = when (state.theme) {
        ReaderTheme.OBSIDIAN -> Color(0xFF0A0D12)
        ReaderTheme.SEPIA -> Color(0xFFF4ECD8)
        ReaderTheme.PAPER -> Color(0xFFFAFAFA)
    }
    val fg = when (state.theme) {
        ReaderTheme.OBSIDIAN -> Color(0xFFE8EDF2)
        ReaderTheme.SEPIA -> Color(0xFF3E3122)
        ReaderTheme.PAPER -> Color(0xFF1A1D21)
    }
    val muted = fg.copy(alpha = 0.62f)
    val accent = when (state.theme) {
        ReaderTheme.OBSIDIAN -> GalaBrowserCyan
        ReaderTheme.SEPIA -> Color(0xFF8B5E34)
        ReaderTheme.PAPER -> Color(0xFF0284C7)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("browser_reader_mode_overlay")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close reader mode", tint = fg)
                }
                Icon(Icons.Rounded.MenuBook, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (state.readingMinutes > 0) "Reader · ${state.readingMinutes} min read" else "Reader mode",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = fg,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { onAdjustFontSize(-1) }) {
                    Text("A-", color = fg, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = { onAdjustFontSize(1) }) {
                    Text("A+", color = accent, fontWeight = FontWeight.Bold)
                }
            }

            // Theme pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReaderTheme.entries.forEach { theme ->
                    val selected = state.theme == theme
                    Surface(
                        shape = CircleShape,
                        color = if (selected) accent.copy(alpha = 0.2f) else fg.copy(alpha = 0.08f),
                        border = BorderStroke(if (selected) 1.2.dp else 0.6.dp, if (selected) accent else fg.copy(alpha = 0.16f)),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onSelectTheme(theme) }
                    ) {
                        Text(
                            text = theme.label,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                            color = if (selected) accent else fg,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = fg.copy(alpha = 0.12f), modifier = Modifier.padding(top = 8.dp))

            when {
                state.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator(color = accent)
                            Text("Extracting article…", color = muted, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                !state.errorMessage.isNullOrBlank() -> {
                    Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = state.errorMessage,
                            color = muted,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 22.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (state.title.isNotBlank()) {
                            com.example.ui.components.FormattedText(
                                text = state.title,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                fontSize = (state.fontSizeSp + 8).sp,
                                lineHeight = (state.fontSizeSp + 14).sp,
                                color = fg
                            )
                        }
                        if (state.byline.isNotBlank()) {
                            com.example.ui.components.FormattedText(
                                text = state.byline,
                                style = MaterialTheme.typography.labelMedium,
                                color = muted
                            )
                        }
                        state.paragraphs.forEach { para ->
                            com.example.ui.components.FormattedText(
                                text = para,
                                fontFamily = FontFamily.Serif,
                                fontSize = state.fontSizeSp.sp,
                                lineHeight = (state.fontSizeSp + 10).sp,
                                color = fg
                            )
                        }
                        Spacer(modifier = Modifier.height(32.dp))
                    }
                }
            }
        }
    }
}

/**
 * Permanent built-in Quetta-style Video Downloader Sheet.
 * Displays all videos, HLS/M3U8, DASH/MPD, and audio streams automatically detected on the current tab,
 * plus one-tap handoff to the high-quality social/YT media downloader.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BrowserMediaSnifferSheet(
    pageUrl: String,
    pageTitle: String,
    detectedMedia: List<SniffedMediaItem>,
    accent: Color,
    onRescan: () -> Unit,
    onDownloadItem: (SniffedMediaItem) -> Unit,
    onPlayItem: (SniffedMediaItem) -> Unit,
    onCopyUrl: (String) -> Unit,
    onOpenFullMediaDownloader: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LocalGlassTokens.current.modalFill,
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
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.16f))
                        .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VideoLibrary,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Video Downloader",
                        fontFamily = OutfitFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                        color = Color.White
                    )
                    Text(
                        text = if (detectedMedia.isEmpty()) "Built-in sniffer · watching page streams"
                        else "${detectedMedia.size} media stream${if (detectedMedia.size == 1) "" else "s"} detected",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (detectedMedia.isNotEmpty()) accent else GalaBrowserTextMuted
                    )
                }
                IconButton(onClick = onRescan, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Rescan page for videos", tint = accent)
                }
            }

            // Built-in high-quality page downloader card (YouTube / Instagram / Facebook / TikTok / any URL)
            if (pageUrl.startsWith("http://") || pageUrl.startsWith("https://")) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0E1D28),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            onDismiss()
                            onOpenFullMediaDownloader(pageUrl)
                        }
                        .testTag("sniffer_open_full_downloader")
                ) {
                    Row(
                        modifier = Modifier
                            .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.14f), Color.Transparent)))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Download page media (Best Quality)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            Text(
                                text = pageTitle.ifBlank { extractHost(pageUrl) },
                                style = MaterialTheme.typography.labelSmall,
                                color = GalaBrowserTextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(Icons.Rounded.Download, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // Detected stream list
            if (detectedMedia.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0A131A),
                    border = BorderStroke(0.7.dp, GalaBrowserBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Videocam, contentDescription = null, tint = GalaBrowserTextMuted, modifier = Modifier.size(28.dp))
                        Text(
                            text = "No videos detected yet",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                        Text(
                            text = "Start playing a video on the page and tap Rescan. MP4, WebM, HLS (M3U8), and DASH streams appear here automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = GalaBrowserTextMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(detectedMedia, key = { it.url }) { item ->
                        val kindColor = when (item.kind) {
                            SniffedMediaKind.VIDEO -> Color(0xFF34D399)
                            SniffedMediaKind.HLS -> Color(0xFF28D7F7)
                            SniffedMediaKind.DASH -> Color(0xFFA78BFA)
                            SniffedMediaKind.AUDIO -> Color(0xFFFBBF24)
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF0C161F),
                            border = BorderStroke(0.8.dp, kindColor.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(kindColor.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (item.kind == SniffedMediaKind.AUDIO) Icons.Rounded.GraphicEq else Icons.Rounded.Videocam,
                                            contentDescription = null,
                                            tint = kindColor,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = kindColor.copy(alpha = 0.18f)
                                            ) {
                                                Text(
                                                    text = item.formatLabel,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 10.sp
                                                    ),
                                                    color = kindColor,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            if (item.resolutionHint.isNotBlank()) {
                                                Text(
                                                    text = item.resolutionHint,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White
                                                )
                                            }
                                            if (item.isLiveStream) {
                                                Text(
                                                    text = "LIVE",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = Color(0xFFFB7185)
                                                )
                                            }
                                            Text(
                                                text = item.host,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = GalaBrowserTextMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = { onDownloadItem(item) },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = accent,
                                            contentColor = Color(0xFF04080C)
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp)
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (item.isPlaylistStream) "Download Stream" else "Download",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.5.sp
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFF15222E),
                                        modifier = Modifier
                                            .height(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onPlayItem(item) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Play stream", tint = Color.White, modifier = Modifier.size(18.dp))
                                            Text("Play", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                    IconButton(
                                        onClick = { onCopyUrl(item.url) },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy media URL", tint = GalaBrowserTextMuted, modifier = Modifier.size(17.dp))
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

/**
 * Bottom permission pop-up asking the user before allowing a cross-site redirect.
 */
@Composable
internal fun BrowserRedirectPermissionBanner(
    sourceHost: String,
    targetUrl: String,
    opensNewTab: Boolean,
    accent: Color,
    onAllow: () -> Unit,
    onBlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    val targetHost = remember(targetUrl) { extractHost(targetUrl) }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF0D151F).copy(alpha = 0.97f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.58f)),
        shadowElevation = 14.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .testTag("browser_redirect_permission_popup")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (opensNewTab) "Allow redirect to new tab?" else "Allow redirect?",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    Text(
                        text = if (sourceHost.isNotBlank()) "$sourceHost → $targetHost" else targetHost,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onBlock,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Block redirect", tint = GalaBrowserTextMuted, modifier = Modifier.size(18.dp))
                }
            }
            Text(
                text = targetUrl,
                style = MaterialTheme.typography.labelSmall.copy(lineHeight = 15.sp),
                color = GalaBrowserTextMuted,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF1A222D),
                    border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onBlock)
                        .testTag("redirect_popup_block_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("Block", color = Color.White, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                    }
                }
                Button(
                    onClick = onAllow,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = Color(0xFF04080C)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("redirect_popup_allow_button")
                ) {
                    Text(
                        text = if (opensNewTab) "Open tab" else "Allow",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * Compact JS utilities for Reader Mode extraction and Force Dark Web CSS injection.
 */
object BrowserJsTools {
    const val READER_EXTRACTOR_JS: String = """
        (function(){
          try {
            var root = document.querySelector('article, main, [role="main"]') || document.body;
            var titleEl = document.querySelector('h1') || document.querySelector('title');
            var title = (titleEl ? titleEl.innerText : document.title || '').trim();
            var bylineEl = document.querySelector('[rel="author"], .author, .byline, [itemprop="author"]');
            var byline = (bylineEl ? bylineEl.innerText : '').trim().slice(0, 80);
            function extractInline(el) {
              var out = '';
              el.childNodes.forEach(function(node) {
                if (node.nodeType === 3) {
                  out += node.nodeValue || '';
                } else if (node.nodeType === 1) {
                  var tag = (node.tagName || '').toLowerCase();
                  if (tag === 'b' || tag === 'strong') {
                    out += '<b>' + extractInline(node) + '</b>';
                  } else if (tag === 'i' || tag === 'em') {
                    out += '<i>' + extractInline(node) + '</i>';
                  } else if (tag === 'br') {
                    out += '\n';
                  } else if (tag !== 'script' && tag !== 'style') {
                    out += extractInline(node);
                  }
                }
              });
              return out;
            }
            var nodes = root ? root.querySelectorAll('p, h2, h3, blockquote, li') : [];
            var paras = [];
            for (var i = 0; i < nodes.length; i++) {
              var txt = extractInline(nodes[i]).replace(/[ \t]+/g, ' ').trim();
              if (txt.length >= 28 && paras.length < 180) {
                paras.push(txt);
              }
            }
            return JSON.stringify({ title: title, byline: byline, paragraphs: paras });
          } catch(e) {
            return JSON.stringify({ title: document.title || '', byline: '', paragraphs: [] });
          }
        })();
    """

    const val DARK_WEB_CSS_JS: String = """
        (function(){
          if (document.getElementById('__gala_dark_web_css')) return;
          var st = document.createElement('style');
          st.id = '__gala_dark_web_css';
          st.textContent = 'html{background:#0b0e13!important;filter:invert(0.92) hue-rotate(180deg)!important;}' +
            'img,video,picture,canvas,svg,[style*="background-image"]{filter:invert(1) hue-rotate(180deg)!important;}';
          (document.head || document.documentElement).appendChild(st);
        })();
    """

    const val DARK_WEB_REMOVE_JS: String = """
        (function(){
          var el = document.getElementById('__gala_dark_web_css');
          if (el && el.parentNode) el.parentNode.removeChild(el);
        })();
    """
}
