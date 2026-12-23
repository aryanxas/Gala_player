package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenLockRotation
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.feedback.LocalUiFeedback
import com.example.ui.screens.BrowserThemeColors
import com.example.ui.screens.rememberBrowserThemeColors
import com.example.ui.theme.LocalGalaAtmosphere

/**
 * Chrome / Brave-style compact top-right popup menu anchored below the browser 3-dot ("⋮") button:
 *   - Top row: 4 small rounded quick-action cubes (Add tab, Download, Refresh, Auto scroll)
 *   - Scrollable icon-left list below: New secret tab, Downloads, Auto scroll, Star marked,
 *     Bookmark page, History, Translate tab, customizing controls, Settings, and Now playing.
 */
@Composable
fun BrowserOverflowMenu(
    darkModeEnabled: Boolean,
    keepAwakeEnabled: Boolean,
    rotationLocked: Boolean,
    isFullScreen: Boolean,
    isAutoScrollActive: Boolean,
    isDimmerActive: Boolean,
    hasActiveTrack: Boolean,
    isCurrentBookmarked: Boolean,
    onBookmark: () -> Unit,
    onReload: () -> Unit,
    onNewTab: () -> Unit,
    onNewIncognitoTab: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenHistory: () -> Unit,
    onTranslateTab: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onToggleFullScreen: () -> Unit,
    onToggleAutoScroll: () -> Unit,
    onToggleKeepAwake: () -> Unit,
    onToggleRotateLock: () -> Unit,
    onToggleDimmer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenClearData: () -> Unit,
    onGoStartPage: () -> Unit,
    onOpenMedia: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    browserTheme: BrowserThemeColors = rememberBrowserThemeColors(useSongTheme = false)
) {
    val atm = LocalGalaAtmosphere.current
    val feedback = LocalUiFeedback.current

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = browserTheme.drawer,
        border = BorderStroke(0.8.dp, browserTheme.divider),
        shadowElevation = 18.dp,
        tonalElevation = 10.dp,
        modifier = modifier
            .width(284.dp)
            .heightIn(max = 580.dp)
            .testTag("browser_overflow_menu")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top 4 small rounded quick-action cubes: Add tab, Download, Refresh, Auto scroll
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MenuQuickCube(
                    icon = Icons.Rounded.Add,
                    contentDescription = "Add tab",
                    active = false,
                    inactiveBg = browserTheme.surface,
                    onClick = {
                        feedback?.buttonTap()
                        onNewTab()
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("overflow_cube_add_tab")
                )
                MenuQuickCube(
                    icon = Icons.Outlined.Download,
                    contentDescription = "Downloads",
                    active = false,
                    inactiveBg = browserTheme.surface,
                    onClick = {
                        feedback?.buttonTap()
                        onOpenDownloads()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("overflow_cube_downloads")
                )
                MenuQuickCube(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = "Refresh page",
                    active = false,
                    inactiveBg = browserTheme.surface,
                    onClick = {
                        feedback?.buttonTap()
                        onReload()
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("overflow_cube_refresh")
                )
                MenuQuickCube(
                    icon = Icons.Rounded.TouchApp,
                    contentDescription = "Auto scroll",
                    active = isAutoScrollActive,
                    inactiveBg = browserTheme.surface,
                    onClick = {
                        feedback?.toggleChanged(!isAutoScrollActive)
                        onToggleAutoScroll()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("overflow_cube_auto_scroll")
                )
            }

            HorizontalDivider(color = browserTheme.divider, thickness = 0.7.dp)

            // Scrollable Chrome/Brave-style list with icon on the left
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 6.dp)
            ) {
                MenuListItem(
                    icon = Icons.Rounded.VisibilityOff,
                    label = "New secret tab",
                    iconTint = Color(0xFFC3B0FF),
                    onClick = {
                        feedback?.buttonTap()
                        onNewIncognitoTab()
                        onDismiss()
                    },
                    testTag = "overflow_new_secret_tab"
                )
                MenuListItem(
                    icon = Icons.Outlined.Download,
                    label = "Downloads",
                    onClick = {
                        feedback?.buttonTap()
                        onOpenDownloads()
                    },
                    testTag = "overflow_downloads"
                )
                MenuListItem(
                    icon = Icons.Rounded.TouchApp,
                    label = "Auto scroll",
                    active = isAutoScrollActive,
                    trailingBadge = if (isAutoScrollActive) "On" else null,
                    onClick = {
                        feedback?.toggleChanged(!isAutoScrollActive)
                        onToggleAutoScroll()
                    },
                    testTag = "overflow_auto_scroll"
                )
                MenuListItem(
                    icon = Icons.Rounded.Star,
                    label = "Star marked",
                    onClick = {
                        feedback?.buttonTap()
                        onOpenBookmarks()
                    },
                    testTag = "overflow_star_marked"
                )
                MenuListItem(
                    icon = if (isCurrentBookmarked) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                    label = if (isCurrentBookmarked) "Remove star" else "Star this page",
                    active = isCurrentBookmarked,
                    onClick = {
                        feedback?.toggleChanged(!isCurrentBookmarked)
                        onBookmark()
                    },
                    testTag = "overflow_bookmark_toggle"
                )
                MenuListItem(
                    icon = Icons.Outlined.History,
                    label = "History",
                    onClick = {
                        feedback?.buttonTap()
                        onOpenHistory()
                    },
                    testTag = "overflow_history"
                )
                MenuListItem(
                    icon = Icons.Rounded.Translate,
                    label = "Translate tab",
                    onClick = {
                        feedback?.buttonTap()
                        onTranslateTab()
                        onDismiss()
                    },
                    testTag = "overflow_translate_tab"
                )

                HorizontalDivider(
                    color = browserTheme.divider,
                    thickness = 0.7.dp,
                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 12.dp)
                )

                MenuListItem(
                    icon = Icons.Outlined.DarkMode,
                    label = "Dark mode",
                    active = darkModeEnabled,
                    trailingBadge = if (darkModeEnabled) "On" else "Off",
                    onClick = {
                        feedback?.toggleChanged(!darkModeEnabled)
                        onToggleDarkMode()
                    },
                    testTag = "overflow_dark_mode"
                )
                MenuListItem(
                    icon = if (isFullScreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                    label = if (isFullScreen) "Exit full screen" else "Full screen",
                    active = isFullScreen,
                    onClick = {
                        feedback?.buttonTap()
                        onToggleFullScreen()
                        onDismiss()
                    },
                    testTag = "overflow_fullscreen"
                )
                MenuListItem(
                    icon = Icons.Rounded.Coffee,
                    label = "Keep screen awake",
                    active = keepAwakeEnabled,
                    trailingBadge = if (keepAwakeEnabled) "On" else null,
                    onClick = {
                        feedback?.toggleChanged(!keepAwakeEnabled)
                        onToggleKeepAwake()
                    },
                    testTag = "overflow_keep_awake"
                )
                MenuListItem(
                    icon = if (rotationLocked) Icons.Rounded.ScreenLockRotation else Icons.Rounded.ScreenRotation,
                    label = if (rotationLocked) "Unlock rotation" else "Lock rotation",
                    active = rotationLocked,
                    trailingBadge = if (rotationLocked) "On" else null,
                    onClick = {
                        feedback?.toggleChanged(!rotationLocked)
                        onToggleRotateLock()
                    },
                    testTag = "overflow_rotation_lock"
                )
                MenuListItem(
                    icon = Icons.Rounded.Brightness6,
                    label = "Screen dimmer",
                    active = isDimmerActive,
                    trailingBadge = if (isDimmerActive) "On" else null,
                    onClick = {
                        feedback?.toggleChanged(!isDimmerActive)
                        onToggleDimmer()
                    },
                    testTag = "overflow_dimmer"
                )

                HorizontalDivider(
                    color = browserTheme.divider,
                    thickness = 0.7.dp,
                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 12.dp)
                )

                MenuListItem(
                    icon = Icons.Outlined.Settings,
                    label = "Settings",
                    onClick = {
                        feedback?.buttonTap()
                        onOpenSettings()
                    },
                    testTag = "overflow_settings"
                )
                MenuListItem(
                    icon = Icons.Rounded.Palette,
                    label = "Customize",
                    onClick = {
                        feedback?.buttonTap()
                        onOpenSettings()
                    },
                    testTag = "overflow_customize"
                )
                MenuListItem(
                    icon = Icons.Outlined.DeleteOutline,
                    label = "Clear browsing data",
                    onClick = {
                        feedback?.buttonTap()
                        onOpenClearData()
                    },
                    testTag = "overflow_clear_data"
                )
                MenuListItem(
                    icon = Icons.Outlined.Home,
                    label = "Browser start page",
                    onClick = {
                        feedback?.buttonTap()
                        onGoStartPage()
                        onDismiss()
                    },
                    testTag = "overflow_start_page"
                )
                MenuListItem(
                    icon = if (hasActiveTrack) Icons.Rounded.GraphicEq else Icons.Rounded.MusicNote,
                    label = "Now playing",
                    active = hasActiveTrack,
                    iconTint = if (hasActiveTrack) atm.primary else atm.textPrimary,
                    onClick = {
                        feedback?.buttonTap()
                        onOpenMedia()
                    },
                    testTag = "overflow_now_playing"
                )
            }
        }
    }
}

@Composable
private fun MenuQuickCube(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    inactiveBg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    Box(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) atm.primary.copy(alpha = 0.22f) else inactiveBg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) atm.primary else atm.textPrimary,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun MenuListItem(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    iconTint: Color? = null,
    trailingBadge: String? = null,
    onClick: () -> Unit,
    testTag: String
) {
    val atm = LocalGalaAtmosphere.current
    val resolvedTint = iconTint ?: if (active) atm.primary else atm.textSecondary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = resolvedTint,
            modifier = Modifier.size(21.dp)
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 15.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = if (active) atm.primary else atm.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailingBadge != null) {
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (active) atm.primary.copy(alpha = 0.20f) else atm.surfaceElevated)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = trailingBadge,
                    color = if (active) atm.primary else atm.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
