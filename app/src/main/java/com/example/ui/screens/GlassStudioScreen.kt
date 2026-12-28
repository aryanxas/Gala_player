package com.example.ui.screens

import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.feedback.LocalUiFeedback
import com.example.ui.components.GalaSwitch
import com.example.ui.theme.FrostedGlassBackdropLayer
import com.example.ui.theme.GlassConfig
import com.example.ui.theme.GlassPreset
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.GlassWallpaperBackdrop
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.LocalGlassBackdropState
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.crystalGlassChrome
import com.example.ui.theme.crystalGlassRim
import com.example.ui.theme.crystalGlassRow
import com.example.ui.theme.crystalGlassSheet
import com.example.ui.theme.glassBackdropSource
import com.example.ui.theme.rememberGlassBackdropState
import com.example.ui.theme.withGlassShadow
import kotlin.math.roundToInt

@Composable
fun GlassStudioScreen(
    config: GlassConfig,
    onSelectPreset: (GlassPreset) -> Unit,
    onSurfaceAlphaChange: (Float) -> Unit,
    onBlurRadiusChange: (Float) -> Unit,
    onWallpaperDimChange: (Float) -> Unit,
    onRimIntensityChange: (Float) -> Unit,
    onToggleGrain: (Boolean) -> Unit,
    onToggleDynamicCoverAccent: (Boolean) -> Unit,
    onToggleAutoReduceBlur: (Boolean) -> Unit,
    onPickWallpaper: (Uri) -> Unit,
    onResetWallpaper: () -> Unit,
    onResetDefaults: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val atm = LocalGalaAtmosphere.current
    val tokens = LocalGlassTokens.current
    val feedback = LocalUiFeedback.current

    val wallpaperPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPickWallpaper(uri)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        val glassEnabled = config.blurRadiusDp > 0.5f

        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    feedback?.buttonTap()
                    onBack()
                },
                modifier = Modifier.testTag("glass_studio_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = tokens.textPrimary
                )
            }
            Spacer(modifier = Modifier.width(2.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Glassmorphism",
                    style = MaterialTheme.typography.titleLarge.withGlassShadow(tokens),
                    color = tokens.textPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (glassEnabled) {
                        "On · ${(config.surfaceAlpha * 100).roundToInt()}% tint"
                    } else {
                        "Off · Solid tint"
                    },
                    style = MaterialTheme.typography.labelSmall.withGlassShadow(tokens),
                    color = tokens.accentCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = {
                    feedback?.buttonTap()
                    onResetDefaults()
                },
                modifier = Modifier.testTag("glass_studio_reset_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = "Reset Glass Defaults",
                    tint = tokens.accentCyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Reset", color = tokens.accentCyan, maxLines = 1)
            }
        }

        // Pinned Live Crystal Glass Preview Card
        LiveGlassPreviewCard(
            config = config,
            tokens = tokens,
            fallbackTop = atm.backgroundTop,
            fallbackBase = atm.backgroundBase,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        )

        Spacer(modifier = Modifier.height(6.dp))

        // Simplified controls: On/Off + Tint only (blur is locked to match bottom bar)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 6.dp,
                bottom = 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .crystalGlassSheet(tokens, RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlassToggleRow(
                        title = "Glassmorphism",
                        subtitle = if (glassEnabled) {
                            "Frosted blur locked to the bottom bar style"
                        } else {
                            "Turn on for frosted blur across bars and panels"
                        },
                        checked = glassEnabled,
                        onCheckedChange = { enabled ->
                            onBlurRadiusChange(
                                if (enabled) com.example.ui.theme.LOCKED_BOTTOM_BAR_BLUR_DP else 0f
                            )
                        },
                        tokens = tokens,
                        testTag = "glass_toggle_enabled"
                    )
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .crystalGlassSheet(tokens, RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Tint",
                        style = MaterialTheme.typography.titleMedium.withGlassShadow(tokens),
                        color = tokens.textPrimary,
                        fontWeight = FontWeight.Bold
                    )

                    GlassStudioSliderRow(
                        label = "Glass Tint Strength",
                        valueText = "${(config.surfaceAlpha * 100).roundToInt()}%",
                        value = config.surfaceAlpha.coerceIn(0.06f, 0.48f),
                        valueRange = 0.06f..0.48f,
                        onValueChange = onSurfaceAlphaChange,
                        tokens = tokens,
                        testTag = "glass_slider_tint"
                    )

                    GlassToggleRow(
                        title = "Dynamic Cover Tint",
                        subtitle = "Tint accents softly from the playing track artwork",
                        checked = config.dynamicCoverAccent,
                        onCheckedChange = onToggleDynamicCoverAccent,
                        tokens = tokens,
                        testTag = "glass_toggle_dynamic_accent"
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveGlassPreviewCard(
    config: GlassConfig,
    tokens: GlassTokens,
    fallbackTop: Color,
    fallbackBase: Color,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(22.dp)
    val previewBackdrop = rememberGlassBackdropState()
    Box(
        modifier = modifier
            .height(178.dp)
            .clip(shape)
            .border(1.dp, tokens.bevelBrush(isActive = false), shape)
    ) {
        // Real Z0 + Z1 preview backdrop captured for live Gaussian frosted blur inside the preview pills
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassBackdropSource(previewBackdrop)
        ) {
            GlassWallpaperBackdrop(
                wallpaperPath = config.wallpaperPath,
                dimAlpha = config.wallpaperDimAlpha,
                antiBandingGrain = config.antiBandingGrain,
                fallbackTop = if (config.wallpaperPath == null) Color(0xFF0E2B3A) else fallbackTop,
                fallbackBase = if (config.wallpaperPath == null) Color(0xFF1A102A) else fallbackBase
            )

            // Vivid cyan + amber orbs behind preview glass when no custom photo is set so blur pops immediately
            if (config.wallpaperPath == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    tokens.accentCyan.copy(alpha = 0.42f),
                                    Color(0xFF7C3AED).copy(alpha = 0.24f),
                                    Color.Transparent
                                ),
                                radius = 340f
                            )
                        )
                )
            }
        }

        CompositionLocalProvider(LocalGlassBackdropState provides previewBackdrop) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Sample Z3 Floating Header Pill with real live GPU blur
            val pillShape = RoundedCornerShape(50)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .crystalGlassRim(
                        tokens = tokens,
                        shape = pillShape,
                        elevation = 4.dp
                    )
            ) {
                FrostedGlassBackdropLayer(
                    tokens = tokens,
                    shape = pillShape,
                    tintFill = tokens.headerFill,
                    modifier = Modifier.matchParentSize()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(tokens.accentCyan.copy(alpha = 0.22f))
                        .border(1.dp, tokens.accentCyan.copy(alpha = 0.65f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = tokens.accentCyan,
                        modifier = Modifier.size(12.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Gala Player",
                    style = MaterialTheme.typography.titleSmall.withGlassShadow(tokens),
                    color = tokens.textPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = tokens.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = tokens.pillUnselectedFill,
                    border = BorderStroke(0.8.dp, tokens.rimTopColor)
                ) {
                    Text(
                        text = tokens.fallbackReason ?: "Live",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = tokens.accentCyan,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            }

            // Sample Mood Chips
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .crystalGlassChrome(
                            tokens = tokens,
                            shape = RoundedCornerShape(50),
                            fill = tokens.pillUnselectedFill,
                            elevation = 0.dp
                        )
                        .padding(horizontal = 11.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Calm",
                        style = MaterialTheme.typography.labelSmall.withGlassShadow(tokens),
                        color = tokens.textPrimary,
                        maxLines = 1
                    )
                }
                Box(
                    modifier = Modifier
                        .crystalGlassChrome(
                            tokens = tokens,
                            shape = RoundedCornerShape(50),
                            fill = tokens.pillActiveFill,
                            isActive = true,
                            elevation = 0.dp
                        )
                        .padding(horizontal = 11.dp, vertical = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = tokens.accentCyan,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "Focused",
                            style = MaterialTheme.typography.labelSmall.withGlassShadow(tokens).copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = tokens.accentCyan,
                            maxLines = 1
                        )
                    }
                }
            }

            // Sample Z2 Scroll-Safe Song Row with non-clipping Artist · BPM · Duration + SC badge
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .crystalGlassRow(tokens, RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(tokens.accentCyan.copy(alpha = 0.35f), Color(0xFF0E172A))
                            )
                        )
                        .border(0.8.dp, tokens.activeRimTopColor, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = tokens.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Vazio Funk",
                            style = MaterialTheme.typography.titleSmall.withGlassShadow(tokens),
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = tokens.onlineBadgeFill,
                            border = BorderStroke(0.8.dp, tokens.onlineBadgeBorder)
                        ) {
                            Text(
                                text = "YT",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = tokens.onlineBadgeText,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Prey, SXID",
                            style = MaterialTheme.typography.bodySmall.withGlassShadow(tokens),
                            color = tokens.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            text = " · 133 BPM · 1:45",
                            style = MaterialTheme.typography.bodySmall.withGlassShadow(tokens),
                            color = tokens.textMuted,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun GlassStudioSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    tokens: GlassTokens,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.withGlassShadow(tokens),
                color = tokens.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = tokens.accentCyan
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = tokens.accentCyan,
                activeTrackColor = tokens.accentCyan,
                inactiveTrackColor = Color.White.copy(alpha = 0.16f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    }
}

@Composable
private fun GlassToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tokens: GlassTokens,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.withGlassShadow(tokens),
                color = tokens.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        GalaSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
