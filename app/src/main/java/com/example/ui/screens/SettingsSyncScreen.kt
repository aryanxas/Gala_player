package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.TrackEntity
import com.example.data.preferences.GalaPreferences
import com.example.data.preferences.UiScalePreset
import com.example.model.AtmosphereMode
import com.example.model.VisualizerStyle
import com.example.ui.components.GalaMotion
import com.example.ui.components.GalaSwitch
import com.example.ui.components.StudioAppUpdatesCard
import com.example.ui.components.StudioSoundAndHapticsSection
import com.example.ui.theme.LauncherIconStyle
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.activeOutline
import com.example.ui.theme.isBorderless
import com.example.ui.viewmodel.AppUpdateUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsSyncScreen(
    preferences: GalaPreferences,
    trackCount: Int,
    onSelectAtmosphere: (AtmosphereMode) -> Unit,
    onSelectUiScale: (UiScalePreset) -> Unit = {},
    activeFontLabel: String = "System Default",
    activeFontScopeLabel: String = "Whole App",
    onOpenFonts: () -> Unit = {},
    activeGlassLabel: String = "Balanced Glass · 18% · 16px",
    onOpenGlassStudio: () -> Unit = {},
    onToggleDynamicArt: (Boolean) -> Unit,
    onToggleSwipeToChange: (Boolean) -> Unit = {},
    onToggleOfflineMode: (Boolean) -> Unit,
    onSelectVisualizerStyle: (VisualizerStyle) -> Unit,
    onResetStudio: () -> Unit,
    onScanDevice: () -> Unit,
    onImportFiles: () -> Unit,
    onReanalyzeAll: () -> Unit,
    onDeleteHistoryAndReset: () -> Unit = {},
    updateState: AppUpdateUiState = AppUpdateUiState.Idle,
    onCheckUpdates: () -> Unit = {},
    onOpenAvailableUpdate: () -> Unit = {},
    onSaveUpdateRepo: (String) -> Boolean = { true },
    onToggleAutoCheckUpdates: (Boolean) -> Unit = {},
    hiddenTracks: List<TrackEntity> = emptyList(),
    onUnhideTrack: (String) -> Unit = {},
    onUnhideAllTracks: () -> Unit = {},
    customAppLogoPath: String? = null,
    onPickCustomAppLogo: () -> Unit = {},
    onResetCustomAppLogo: () -> Unit = {},
    onSelectLauncherIconStyle: (LauncherIconStyle) -> Unit = {},
    onToggleSoundMaster: (Boolean) -> Unit = {},
    onToggleSoundButtons: (Boolean) -> Unit = {},
    onToggleSoundTabs: (Boolean) -> Unit = {},
    onToggleSoundTogglesSliders: (Boolean) -> Unit = {},
    onToggleSoundTrackChange: (Boolean) -> Unit = {},
    onToggleSoundBassFull: (Boolean) -> Unit = {},
    onToggleHapticsMaster: (Boolean) -> Unit = {},
    onToggleHapticButtons: (Boolean) -> Unit = {},
    onToggleHapticTabs: (Boolean) -> Unit = {},
    onToggleHapticTogglesSliders: (Boolean) -> Unit = {},
    onToggleHapticTrackChange: (Boolean) -> Unit = {},
    onToggleProtocol69: (Boolean) -> Unit = {},
    custom69Slides: List<com.example.ui.easteregg.Protocol69Slide> = emptyList(),
    onAddProtocol69Photos: () -> Unit = {},
    onRemoveProtocol69Photo: (String) -> Unit = {},
    onClearProtocol69Photos: () -> Unit = {},
    onShuffleNextProtocol69: () -> Unit = {},
    onOpenMusicTaste: () -> Unit = {},
    onOpenPerfDiagnostics: () -> Unit = {},
    onClearCaches: () -> Unit = {},
    onSelectVideoQuality: (com.example.playback.VideoQualityPreference) -> Unit = {},
    onSelectAudioQuality: (com.example.playback.AudioQualityPreference) -> Unit = {},
    offlineCacheUsedBytes: Long = 0L,
    onSelectOfflineCacheMaxMb: (Int) -> Unit = {},
    onSelectEarbudSingleTap: (com.example.playback.EarbudTapAction) -> Unit = {},
    onSelectEarbudDoubleTap: (com.example.playback.EarbudTapAction) -> Unit = {},
    onSelectEarbudTripleTap: (com.example.playback.EarbudTapAction) -> Unit = {},
    onBack: (() -> Unit)? = null,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    if (onBack != null) {
        BackHandler { onBack() }
    }
    val atm = LocalGalaAtmosphere.current
    val glassTokens = com.example.ui.theme.LocalGlassTokens.current
    val feedback = com.example.feedback.LocalUiFeedback.current
    var activeHelpTopic by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showHiddenTracksDialog by remember { mutableStateOf(false) }
    var showDeleteHistoryDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 26.dp,
            start = 20.dp,
            end = 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("studio_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = atm.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Studio",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = atm.textPrimary
                    )
                }
                TextButton(
                    onClick = {
                        feedback?.buttonTap()
                        onResetStudio()
                    },
                    modifier = Modifier.testTag("studio_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = "Reset Studio settings",
                        tint = atm.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset", color = atm.primary, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // UI Density / Scale selector (Compact 85%, Balanced 92%, Default 100%, Large 110%)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "UI Density / Scale",
                        style = MaterialTheme.typography.titleLarge,
                        color = atm.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${preferences.uiScalePreset.label} · ${preferences.uiScalePreset.percentLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = atm.primary
                    )
                }
                Text(
                    text = "Clamps oversized system Display/Font zoom so songs and Speed dial stay sleek on every phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = atm.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    UiScalePreset.entries.forEach { preset ->
                        val selected = preferences.uiScalePreset == preset
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) atm.primary else Color.White.copy(alpha = 0.08f),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    feedback?.tabSwitch()
                                    onSelectUiScale(preset)
                                }
                                .testTag("ui_scale_${preset.name.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) Color(0xFF04080C) else atm.textPrimary,
                                    maxLines = 1
                                )
                                Text(
                                    text = preset.percentLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) Color(0xFF04080C).copy(alpha = 0.78f) else atm.textTertiary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Appearance > Glassmorphism Studio entry row
        item {
            val glassTokens = com.example.ui.theme.LocalGlassTokens.current
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassTokens.sheetFill, RoundedCornerShape(14.dp))
                    .background(glassTokens.sheenBrush(), RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        feedback?.buttonTap()
                        onOpenGlassStudio()
                    }
                    .testTag("settings_open_glass_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Appearance · Glassmorphism",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = glassTokens.textPrimary
                        )
                        Text(
                            text = activeGlassLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = glassTokens.accentCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Studio ›",
                        style = MaterialTheme.typography.labelLarge,
                        color = glassTokens.textSecondary
                    )
                }
            }
        }

        // Appearance > Fonts entry row
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = glassTokens.sheetFill,
                border = if (atm.isBorderless) null else BorderStroke(0.8.dp, glassTokens.rimTopColor.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        feedback?.buttonTap()
                        onOpenFonts()
                    }
                    .testTag("settings_open_fonts_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Appearance · Fonts",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = atm.textPrimary
                        )
                        Text(
                            text = "$activeFontLabel · $activeFontScopeLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = atm.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Preview ›",
                        style = MaterialTheme.typography.labelLarge,
                        color = atm.textSecondary
                    )
                }
            }
        }

        // Three Switchable Dark Atmospheres — thin sleek bars
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Palette, contentDescription = null, tint = atm.primary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    "Dark Theme Atmospheres",
                    style = MaterialTheme.typography.titleLarge,
                    color = atm.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                HelpInfoButton(
                    contentDescription = "About Dark Theme Atmospheres",
                    testTag = "help_atmospheres",
                    onClick = {
                        activeHelpTopic = "Dark Theme Atmospheres" to
                            "Switch between dark color themes. When Dynamic album-art theme is enabled, the entire player adapts to the current song's cover colors."
                    }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                AtmosphereMode.entries.forEach { mode ->
                    val selected = mode == preferences.atmosphereMode
                    val previewColors = when (mode) {
                        AtmosphereMode.VELVET -> listOf(Color(0xFF05070A), Color(0xFF0D2530), Color(0xFF00E5FF))
                        AtmosphereMode.OLED_NEON -> listOf(Color(0xFF000000), Color(0xFF0D1418), Color(0xFF00F0D5))
                        AtmosphereMode.MATTE_CHARCOAL -> listOf(Color(0xFF181615), Color(0xFF2D2724), Color(0xFFE7CFC0))
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                feedback?.buttonTap()
                                onSelectAtmosphere(mode)
                            }
                            .testTag("atmosphere_card_${mode.name.lowercase()}"),
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) atm.primary.copy(alpha = 0.16f) else atm.surfaceCard,
                        border = if (atm.isBorderless) null else BorderStroke(
                            width = if (selected) 1.2.dp else 0.7.dp,
                            color = if (selected) atm.activeOutline(atm.primary) else atm.hairline
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(30.dp)
                                    .height(16.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Brush.horizontalGradient(previewColors))
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = mode.displayName,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (selected) atm.primary else atm.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            if (selected) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = "Active theme",
                                    tint = atm.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            SettingsToggleRow(
                title = "Dynamic album-art theme",
                checked = preferences.dynamicArtEnabled,
                onCheckedChange = onToggleDynamicArt
            )
            Spacer(modifier = Modifier.height(8.dp))
            SettingsToggleRow(
                title = "Swipe to change",
                checked = preferences.swipeToChangeEnabled,
                onCheckedChange = onToggleSwipeToChange
            )
            if (preferences.protocol69Unlocked) {
                Spacer(modifier = Modifier.height(8.dp))
                Box(modifier = Modifier.testTag("studio_toggle_69_effect")) {
                    SettingsToggleRow(
                        title = "THE 69 Effect",
                        checked = preferences.protocol69Enabled,
                        onCheckedChange = onToggleProtocol69
                    )
                }
                if (preferences.protocol69Enabled) {
                    val totalCount = com.example.ui.easteregg.PROTOCOL_69_SLIDES.size + custom69Slides.size
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(atm.surfaceElevated)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "$totalCount rotating images (${custom69Slides.size} custom + ${com.example.ui.easteregg.PROTOCOL_69_SLIDES.size} built-in)",
                            style = MaterialTheme.typography.bodySmall,
                            color = atm.textSecondary
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = onAddProtocol69Photos,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = atm.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("protocol69_add_photos_button")
                            ) {
                                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add photos", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onShuffleNextProtocol69,
                                shape = RoundedCornerShape(12.dp),
                                border = if (atm.isBorderless) null else BorderStroke(0.8.dp, atm.hairline),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("protocol69_shuffle_next_button")
                            ) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = "Next shuffled theme", tint = atm.primary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Next", style = MaterialTheme.typography.labelLarge, color = atm.textPrimary, maxLines = 1)
                            }
                        }
                        if (custom69Slides.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(custom69Slides, key = { it.id }) { slide ->
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(atm.surfaceCard)
                                    ) {
                                        slide.filePath?.let { path ->
                                            coil.compose.AsyncImage(
                                                model = java.io.File(path),
                                                contentDescription = "Custom 69 Effect photo",
                                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        IconButton(
                                            onClick = { onRemoveProtocol69Photo(slide.id) },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .testTag("protocol69_remove_${slide.id}")
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.Black.copy(alpha = 0.72f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Remove photo",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            TextButton(
                                onClick = onClearProtocol69Photos,
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .height(48.dp)
                                    .testTag("protocol69_clear_photos_button")
                            ) {
                                Text("Clear custom photos", color = atm.textSecondary, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }

        // Sound (first) & Haptics (second) Feedback Controls
        item {
            StudioSoundAndHapticsSection(
                preferences = preferences,
                onToggleSoundMaster = onToggleSoundMaster,
                onToggleSoundButtons = onToggleSoundButtons,
                onToggleSoundTabs = onToggleSoundTabs,
                onToggleSoundTogglesSliders = onToggleSoundTogglesSliders,
                onToggleSoundTrackChange = onToggleSoundTrackChange,
                onToggleSoundBassFull = onToggleSoundBassFull,
                onToggleHapticsMaster = onToggleHapticsMaster,
                onToggleHapticButtons = onToggleHapticButtons,
                onToggleHapticTabs = onToggleHapticTabs,
                onToggleHapticTogglesSliders = onToggleHapticTogglesSliders,
                onToggleHapticTrackChange = onToggleHapticTrackChange
            )
        }

        // App Logo & Home Screen Icon Picker
        item {
            val selectedIconStyle = remember(preferences.launcherIconStyle) {
                LauncherIconStyle.fromId(preferences.launcherIconStyle)
            }
            val customLogoFile = remember(customAppLogoPath) {
                customAppLogoPath?.takeIf { it.isNotBlank() }?.let { java.io.File(it) }
            }
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = glassTokens.sheetFill,
                border = if (atm.isBorderless) null else BorderStroke(0.8.dp, glassTokens.rimTopColor.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = GalaMotion.intSizeSpring())
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = atm.primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "App Logo & Icon",
                            style = MaterialTheme.typography.titleLarge,
                            color = atm.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        HelpInfoButton(
                            contentDescription = "About App Logo & Home Screen Icon",
                            testTag = "help_app_logo",
                            onClick = {
                                activeHelpTopic = "App Logo & Icon" to
                                    "Android does not let apps replace their home-screen launcher bitmap with a gallery photo at runtime. Your picked photo updates the logo inside Gala Player (Home header & Studio preview), while the 2 built-in styles switch your home-screen app icon."
                            }
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(atm.surfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            if (customLogoFile != null) {
                                coil.compose.AsyncImage(
                                    model = customLogoFile,
                                    contentDescription = "Custom in-app logo preview",
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                androidx.compose.foundation.Image(
                                    painter = androidx.compose.ui.res.painterResource(selectedIconStyle.previewRes),
                                    contentDescription = "Current Gala Player logo",
                                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black)
                                        .padding(6.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = if (customLogoFile != null) "Custom in-app photo" else "Default Gala logo",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = atm.textPrimary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onPickCustomAppLogo,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = atm.primary,
                                        contentColor = Color(0xFF04080C)
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("pick_custom_logo_button")
                                ) {
                                    Text("Upload photo", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                }
                                if (customLogoFile != null) {
                                    OutlinedButton(
                                        onClick = onResetCustomAppLogo,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, atm.hairline),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("reset_custom_logo_button")
                                    ) {
                                        Text("Reset", color = atm.textPrimary, style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        text = "Home screen icon",
                        style = MaterialTheme.typography.labelLarge,
                        color = atm.textSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LauncherIconStyle.entries.forEach { style ->
                            val isSelected = style == selectedIconStyle
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isSelected) atm.primary.copy(alpha = 0.14f) else atm.surfaceElevated)
                                    .clickable { onSelectLauncherIconStyle(style) }
                                    .padding(vertical = 8.dp, horizontal = 4.dp)
                                    .testTag("launcher_icon_style_${style.id.lowercase()}"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.Black),
                                    contentAlignment = Alignment.Center
                                ) {
                                    androidx.compose.foundation.Image(
                                        painter = androidx.compose.ui.res.painterResource(style.previewRes),
                                        contentDescription = "${style.label} icon style",
                                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(5.dp)
                                    )
                                }
                                Text(
                                    text = style.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) atm.primary else atm.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Visualizer Customization
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = glassTokens.sheetFill,
                border = if (atm.isBorderless) null else BorderStroke(0.8.dp, glassTokens.rimTopColor.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = GalaMotion.intSizeSpring())
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = atm.secondary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "Live Beat Visualizer",
                            style = MaterialTheme.typography.titleLarge,
                            color = atm.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        HelpInfoButton(
                            contentDescription = "About Live Beat Visualizer",
                            testTag = "help_visualizer",
                            onClick = {
                                activeHelpTopic = "Live Beat Visualizer" to
                                    "Reacts to real decoded audio frequencies in real time with zero microphone permission required."
                            }
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        VisualizerStyle.entries.forEach { style ->
                            val selected = preferences.visualizerStyle == style
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectVisualizerStyle(style) },
                                label = { Text(style.displayName, style = MaterialTheme.typography.labelLarge) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = atm.primary.copy(alpha = 0.22f),
                                    selectedLabelColor = atm.primary
                                )
                            )
                        }
                    }
                }
            }
        }

        // Library Maintenance Card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = glassTokens.sheetFill,
                border = if (atm.isBorderless) null else BorderStroke(0.8.dp, glassTokens.rimTopColor.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Local Library ($trackCount tracks)",
                            style = MaterialTheme.typography.titleLarge,
                            color = atm.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        HelpInfoButton(
                            contentDescription = "About Local Library",
                            testTag = "help_local_library",
                            onClick = {
                                activeHelpTopic = "Local Library" to
                                    "Pull down on Home or Library to spin the vinyl disc and scan device storage, or add audio files directly without broad storage permissions. Offline Mode pauses online music search/streaming and automatic update checks."
                            }
                        )
                    }
                    SettingsToggleRow(
                        title = "Offline Mode",
                        checked = preferences.offlineMode,
                        onCheckedChange = onToggleOfflineMode
                    )
                    OutlinedButton(
                        onClick = onImportFiles,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, atm.hairline)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Files")
                    }
                    if (hiddenTracks.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { showHiddenTracksDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("manage_hidden_tracks_btn"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, atm.hairline)
                        ) {
                            Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Hidden songs (${hiddenTracks.size})")
                        }
                    }
                    TextButton(onClick = onReanalyzeAll, modifier = Modifier.fillMaxWidth()) {
                        Text("Re-analyze BPM & Energy for all tracks", color = atm.primary)
                    }
                }
            }
        }

        // Search History & Fresh Reset Card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = glassTokens.sheetFill,
                border = if (atm.isBorderless) null else BorderStroke(0.8.dp, glassTokens.rimTopColor.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Icon(
                            Icons.Rounded.DeleteSweep,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Search History & Data",
                            style = MaterialTheme.typography.titleLarge,
                            color = atm.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        HelpInfoButton(
                            contentDescription = "About Search History & Data",
                            testTag = "help_delete_history_reset",
                            onClick = {
                                activeHelpTopic = "Search History & Data" to
                                    "Deletes your search history, listening history, and the hidden .galaprefer preference file so Gala Player resets all song recommendations fresh."
                            }
                        )
                    }
                    Text(
                        "Clear search history, delete the .galaprefer file, and reset song recommendations fresh.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = atm.textSecondary
                    )
                    OutlinedButton(
                        onClick = { showDeleteHistoryDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("studio_delete_history_reset_btn"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
                    ) {
                        Icon(
                            Icons.Rounded.DeleteSweep,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "Delete history & reset songs",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        // Earbud & Headset Controls Card
        item {
            val tapOptions = remember {
                listOf(
                    com.example.playback.EarbudTapAction.PLAY_PAUSE,
                    com.example.playback.EarbudTapAction.PAUSE_STOP,
                    com.example.playback.EarbudTapAction.NEXT,
                    com.example.playback.EarbudTapAction.PREVIOUS,
                    com.example.playback.EarbudTapAction.SEEK_FORWARD_10S,
                    com.example.playback.EarbudTapAction.SEEK_BACK_10S,
                    com.example.playback.EarbudTapAction.NONE
                )
            }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = atm.surfaceCard.copy(alpha = 0.90f),
                border = BorderStroke(0.8.dp, atm.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Earbud & Headset Controls",
                        style = MaterialTheme.typography.titleLarge,
                        color = atm.textPrimary
                    )
                    Text(
                        "Configure single, double, and triple-tap actions for Bluetooth earbuds and wired headsets.",
                        style = MaterialTheme.typography.bodySmall,
                        color = atm.textSecondary
                    )
                    listOf(
                        Triple("Single tap", preferences.earbudSingleTapAction, onSelectEarbudSingleTap),
                        Triple("Double tap", preferences.earbudDoubleTapAction, onSelectEarbudDoubleTap),
                        Triple("Triple tap", preferences.earbudTripleTapAction, onSelectEarbudTripleTap)
                    ).forEachIndexed { idx, (label, selected, onSelect) ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = atm.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    selected.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = atm.primary
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                tapOptions.forEach { option ->
                                    val isChosen = option == selected
                                    Surface(
                                        onClick = {
                                            feedback?.buttonTap()
                                            onSelect(option)
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isChosen) atm.primary else Color.White.copy(alpha = 0.08f),
                                        border = BorderStroke(
                                            0.8.dp,
                                            if (isChosen) atm.primary else Color.White.copy(alpha = 0.14f)
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("earbud_tap_${idx}_${option.name.lowercase()}")
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                option.shortLabel,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isChosen) Color(0xFF061117) else atm.textPrimary,
                                                maxLines = 1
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

        // Storage & Diagnostics Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = atm.surfaceCard.copy(alpha = 0.90f),
                border = BorderStroke(0.8.dp, atm.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            feedback?.buttonTap()
                            onClearCaches()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("studio_clear_cache_btn")
                    ) {
                        Text("Clear Cache", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            feedback?.buttonTap()
                            onOpenPerfDiagnostics()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("studio_open_perf_diag_btn")
                    ) {
                        Text("Diagnostics", maxLines = 1)
                    }
                }
            }
        }

        // Independent Audio & Video Quality Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = atm.surfaceCard.copy(alpha = 0.90f),
                border = BorderStroke(0.8.dp, atm.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Audio & Video Quality",
                        style = MaterialTheme.typography.titleLarge,
                        color = atm.textPrimary
                    )
                    Text(
                        "Audio quality is always chosen independently of video resolution. Lower-resolution sources are never upscaled or labeled HD, and Bluetooth codecs follow device capabilities.",
                        style = MaterialTheme.typography.bodySmall,
                        color = atm.textSecondary
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Video Quality",
                                style = MaterialTheme.typography.titleSmall,
                                color = atm.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                preferences.videoQualityPreference.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = atm.primary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            com.example.playback.VideoQualityPreference.entries.forEach { preset ->
                                val selected = preferences.videoQualityPreference == preset
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) atm.primary else Color.White.copy(alpha = 0.08f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            feedback?.tabSwitch()
                                            onSelectVideoQuality(preset)
                                        }
                                        .testTag("video_quality_${preset.name.lowercase()}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            preset.shortLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) Color(0xFF061117) else atm.textPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Audio Quality",
                                style = MaterialTheme.typography.titleSmall,
                                color = atm.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                preferences.audioQualityPreference.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = atm.primary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            com.example.playback.AudioQualityPreference.entries.forEach { preset ->
                                val selected = preferences.audioQualityPreference == preset
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) atm.primary else Color.White.copy(alpha = 0.08f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            feedback?.tabSwitch()
                                            onSelectAudioQuality(preset)
                                        }
                                        .testTag("audio_quality_${preset.name.lowercase()}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            preset.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) Color(0xFF061117) else atm.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Offline Media Cache size cap + live usage
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val usedMb = offlineCacheUsedBytes / (1024f * 1024f)
                        val capLabel = if (preferences.offlineMediaCacheMaxMb >= 1024) {
                            "${preferences.offlineMediaCacheMaxMb / 1024} GB"
                        } else {
                            "${preferences.offlineMediaCacheMaxMb} MB"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Offline Media Cache",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = atm.textPrimary
                                )
                                Text(
                                    String.format(java.util.Locale.US, "%.1f MB used of %s cap", usedMb, capLabel),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = atm.textSecondary
                                )
                            }
                            TextButton(
                                onClick = {
                                    feedback?.buttonTap()
                                    onClearCaches()
                                },
                                modifier = Modifier.testTag("offline_cache_clear_button")
                            ) {
                                Text("Clear", color = atm.primary)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            com.example.data.preferences.AppPreferencesRepository.CACHE_SIZE_OPTIONS_MB.forEach { mb ->
                                val selected = preferences.offlineMediaCacheMaxMb == mb
                                val label = if (mb >= 1024) "${mb / 1024} GB" else "$mb MB"
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) atm.primary else Color.White.copy(alpha = 0.08f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            feedback?.tabSwitch()
                                            onSelectOfflineCacheMaxMb(mb)
                                        }
                                        .testTag("offline_cache_cap_$mb")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) Color(0xFF061117) else atm.textPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // In-App Updates Card (repository locked & hidden)
        item {
            StudioAppUpdatesCard(
                preferences = preferences,
                updateState = updateState,
                onCheckUpdates = onCheckUpdates,
                onOpenAvailableUpdate = onOpenAvailableUpdate,
                onToggleAutoCheck = onToggleAutoCheckUpdates,
                onShowHelp = {
                    activeHelpTopic = "App Update" to
                        "Checks for official Gala Player updates and lets you download and install them directly inside the app when you confirm."
                }
            )
        }
    }

    activeHelpTopic?.let { (title, body) ->
        AlertDialog(
            onDismissRequest = { activeHelpTopic = null },
            containerColor = glassTokens.modalFill,
            title = { Text(title, color = atm.textPrimary, fontWeight = FontWeight.Bold) },
            text = { Text(body, style = MaterialTheme.typography.bodyMedium, color = atm.textSecondary) },
            confirmButton = {
                TextButton(onClick = { activeHelpTopic = null }) {
                    Text("Got it", color = atm.primary)
                }
            }
        )
    }

    if (showHiddenTracksDialog) {
        AlertDialog(
            onDismissRequest = { showHiddenTracksDialog = false },
            containerColor = glassTokens.modalFill,
            title = { Text("Hidden songs (${hiddenTracks.size})", color = atm.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                if (hiddenTracks.isEmpty()) {
                    Text("No hidden songs.", style = MaterialTheme.typography.bodyMedium, color = atm.textSecondary)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        hiddenTracks.forEach { track ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = atm.surfaceCard,
                                border = BorderStroke(0.7.dp, atm.hairline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            track.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = atm.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            track.artist,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = atm.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { onUnhideTrack(track.fingerprint) },
                                        modifier = Modifier.testTag("unhide_track_${track.fingerprint}")
                                    ) {
                                        Icon(
                                            Icons.Rounded.Visibility,
                                            contentDescription = "Unhide ${track.title}",
                                            tint = atm.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            dismissButton = {
                if (hiddenTracks.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            onUnhideAllTracks()
                            showHiddenTracksDialog = false
                        }
                    ) { Text("Restore all", color = atm.primary) }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHiddenTracksDialog = false }) {
                    Text("Done", color = atm.textPrimary)
                }
            }
        )
    }

    if (showDeleteHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteHistoryDialog = false },
            containerColor = glassTokens.modalFill,
            title = {
                Text(
                    "Delete history & reset?",
                    color = atm.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    "This deletes your search history, listening history, and the hidden .galaprefer file. Gala Player will restart fresh with new song recommendations.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = atm.textSecondary
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteHistoryDialog = false },
                    modifier = Modifier.testTag("cancel_delete_history_reset_btn")
                ) {
                    Text("Cancel", color = atm.textPrimary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteHistoryDialog = false
                        onDeleteHistoryAndReset()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_history_reset_btn")
                ) {
                    Text("Delete & Reset")
                }
            }
        )
    }
}

@Composable
private fun HelpInfoButton(
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    IconButton(
        onClick = onClick,
        modifier = Modifier.testTag(testTag)
    ) {
        Icon(
            imageVector = Icons.Outlined.HelpOutline,
            contentDescription = contentDescription,
            tint = atm.textTertiary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = atm.textPrimary)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = atm.textSecondary)
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        GalaSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
