package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.example.data.local.EqPresetEntity
import com.example.playback.EqHardwareState
import com.example.ui.components.GalaMotion
import com.example.ui.components.GalaSlider
import com.example.ui.components.GalaSwitch
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.activeOutline
import com.example.ui.theme.crystalGlassChrome
import com.example.ui.theme.crystalGlassSheet
import com.example.ui.theme.withGlassShadow
import java.util.Locale

private val ReverbOptions = listOf(
    0 to "None",
    1 to "Small Room",
    2 to "Medium Room",
    3 to "Large Room",
    4 to "Medium Hall",
    5 to "Large Hall",
    6 to "Plate"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqualizerScreen(
    eqEnabled: Boolean,
    presets: List<EqPresetEntity>,
    activePresetId: String,
    bandLevels: List<Int>,
    bassBoost: Int,
    virtualizer: Int,
    reverbPreset: Int,
    playbackSpeed: Float,
    hardwareState: EqHardwareState,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqPresetEntity) -> Unit,
    onUpdateBand: (Int, Int) -> Unit,
    onUpdateBass: (Int) -> Unit,
    onUpdateVirtualizer: (Int) -> Unit,
    onUpdateReverb: (Int) -> Unit,
    onChangePlaybackSpeed: (Float) -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onDeletePreset: (EqPresetEntity) -> Unit,
    onBack: (() -> Unit)? = null,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    if (onBack != null) {
        BackHandler { onBack() }
    }
    val atm = LocalGalaAtmosphere.current
    val glassTokens = LocalGlassTokens.current
    val feedback = com.example.feedback.LocalUiFeedback.current
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetsExpanded by rememberSaveable { mutableStateOf(false) }
    val activePreset = remember(presets, activePresetId) {
        presets.firstOrNull { it.id == activePresetId } ?: presets.firstOrNull()
    }
    val arrowRotation by animateFloatAsState(
        targetValue = if (presetsExpanded) 180f else 0f,
        animationSpec = tween(220),
        label = "presetsArrowRotation"
    )
    val displayLabels = remember(hardwareState.bandLabels, bandLevels.size) {
        if (hardwareState.bandLabels.size == bandLevels.size) hardwareState.bandLabels
        else listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz")
    }
    val minMb = hardwareState.minLevelMb.coerceAtMost(-1200).toFloat()
    val maxMb = hardwareState.maxLevelMb.coerceAtLeast(1200).toFloat()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
            start = 20.dp,
            end = 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Header + Master Toggle
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("eq_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to player",
                            tint = atm.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Equalizer",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = atm.textPrimary
                    )
                    Text(
                        "Hardware AudioFX tuning & presets",
                        style = MaterialTheme.typography.bodyMedium,
                        color = atm.textSecondary
                    )
                }
                GalaSwitch(
                    checked = eqEnabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("eq_master_switch")
                )
            }
        }

        if (hardwareState.statusNote != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = atm.secondary.copy(alpha = 0.14f),
                    border = BorderStroke(0.8.dp, atm.activeOutline(atm.secondary.copy(alpha = 0.4f)))
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = atm.secondary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(hardwareState.statusNote, style = MaterialTheme.typography.bodyMedium, color = atm.textPrimary)
                    }
                }
            }
        }

        // Sound Profiles (collapsed by default behind a single active-preset bar with expand/collapse arrow)
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Sound Profiles", style = MaterialTheme.typography.titleLarge, color = atm.textPrimary, modifier = Modifier.weight(1f))
                TextButton(
                    onClick = {
                        feedback?.buttonTap()
                        showSaveDialog = true
                    },
                    modifier = Modifier.testTag("eq_save_preset_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Save Custom")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .crystalGlassSheet(glassTokens, RoundedCornerShape(18.dp))
                    .clickable {
                        feedback?.buttonTap()
                        presetsExpanded = !presetsExpanded
                    }
                    .testTag("eq_presets_toggle_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Equalizer,
                        contentDescription = null,
                        tint = atm.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = activePreset?.name ?: "Select profile",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = atm.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (presetsExpanded) "Hide" else "${presets.size} presets",
                        style = MaterialTheme.typography.labelSmall,
                        color = atm.textTertiary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = if (presetsExpanded) "Collapse sound profiles" else "Expand sound profiles",
                        tint = atm.primary,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer { rotationZ = arrowRotation }
                    )
                }
            }
            AnimatedVisibility(
                visible = presetsExpanded,
                enter = expandVertically(animationSpec = GalaMotion.intSizeSpring()) + fadeIn(tween(180)),
                exit = shrinkVertically(animationSpec = GalaMotion.intSizeSpring()) + fadeOut(tween(140))
            ) {
                FlowRow(
                    modifier = Modifier.padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presets.forEach { preset ->
                        val selected = preset.id == activePresetId
                        Box(
                            modifier = Modifier
                                .crystalGlassChrome(
                                    tokens = glassTokens,
                                    shape = RoundedCornerShape(16.dp),
                                    fill = if (selected) glassTokens.pillActiveFill else glassTokens.pillUnselectedFill,
                                    isActive = selected,
                                    elevation = 0.dp
                                )
                                .clickable {
                                    feedback?.buttonTap()
                                    onSelectPreset(preset)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 14.dp, end = if (preset.isBuiltIn) 14.dp else 4.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.Equalizer,
                                    contentDescription = null,
                                    tint = if (selected) atm.primary else atm.textTertiary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    preset.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) atm.primary else atm.textPrimary
                                )
                                if (!preset.isBuiltIn) {
                                    IconButton(onClick = { onDeletePreset(preset) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete ${preset.name}", tint = atm.textTertiary, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Slowed <-> Speed up (coupled tape speed & pitch)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = GalaMotion.intSizeSpring())
                    .crystalGlassSheet(glassTokens, RoundedCornerShape(24.dp))
            ) {
                Column(
                    modifier = Modifier
                        .background(Brush.horizontalGradient(listOf(atm.glowPrimary.copy(alpha = 0.14f), Color.Transparent)))
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Slowed",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (playbackSpeed < 0.98f) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (playbackSpeed < 0.98f) atm.primary else atm.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (kotlin.math.abs(playbackSpeed - 1.0f) < 0.01f) atm.surfaceElevated else atm.primary.copy(alpha = 0.20f),
                            border = BorderStroke(
                                0.7.dp,
                                if (kotlin.math.abs(playbackSpeed - 1.0f) < 0.01f) atm.hairline else atm.activeOutline(atm.primary.copy(alpha = 0.65f))
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { onChangePlaybackSpeed(1.0f) }
                                .testTag("eq_speed_reset_pill")
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.2fx", playbackSpeed),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (kotlin.math.abs(playbackSpeed - 1.0f) < 0.01f) atm.textPrimary else atm.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                            Text(
                                text = "Speed up",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (playbackSpeed > 1.02f) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (playbackSpeed > 1.02f) atm.primary else atm.textSecondary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    val speedSteps = remember { listOf(0.60f, 0.70f, 0.80f, 0.90f, 1.00f, 1.10f, 1.20f, 1.30f, 1.40f) }
                    val centerIdx = 4
                    val currentIdx = remember(playbackSpeed) {
                        var best = centerIdx
                        var bestDiff = Float.MAX_VALUE
                        speedSteps.forEachIndexed { idx, v ->
                            val diff = kotlin.math.abs(v - playbackSpeed)
                            if (diff < bestDiff) {
                                bestDiff = diff
                                best = idx
                            }
                        }
                        best
                    }
                    val canSlow = currentIdx > 0
                    val canFast = currentIdx < speedSteps.lastIndex

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("eq_speed_pitch_slider"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Left click button (slow down — 4 clicks to reach 0.60x)
                        Surface(
                            shape = CircleShape,
                            color = if (canSlow) atm.surfaceElevated else atm.surfaceElevated.copy(alpha = 0.45f),
                            border = BorderStroke(
                                0.8.dp,
                                if (currentIdx < centerIdx) atm.activeOutline(atm.primary.copy(alpha = 0.6f)) else atm.hairline
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(enabled = canSlow) {
                                    onChangePlaybackSpeed(speedSteps[currentIdx - 1])
                                }
                                .testTag("eq_speed_slower_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Remove,
                                    contentDescription = "Slow down",
                                    tint = if (canSlow) atm.textPrimary else atm.textTertiary.copy(alpha = 0.35f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // 9-step visual bar (4 left, center 1.00x, 4 right) — tap any step directly
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(atm.surfaceElevated)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                speedSteps.forEachIndexed { idx, stepVal ->
                                    val isCenter = idx == centerIdx
                                    val isCurrent = idx == currentIdx
                                    val isFilled = when {
                                        currentIdx < centerIdx -> idx in currentIdx..centerIdx
                                        currentIdx > centerIdx -> idx in centerIdx..currentIdx
                                        else -> isCenter
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clickable { onChangePlaybackSpeed(stepVal) }
                                            .testTag("eq_speed_step_$idx"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(
                                                    width = when {
                                                        isCurrent -> 16.dp
                                                        isCenter -> 4.dp
                                                        else -> 8.dp
                                                    },
                                                    height = when {
                                                        isCurrent -> 16.dp
                                                        isCenter -> 16.dp
                                                        else -> 8.dp
                                                    }
                                                )
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        isCurrent -> atm.primary
                                                        isFilled -> atm.primary.copy(alpha = 0.65f)
                                                        isCenter -> atm.textSecondary.copy(alpha = 0.6f)
                                                        else -> atm.surfaceElevated
                                                    }
                                                )
                                        )
                                    }
                                }
                            }
                        }

                        // Right click button (speed up — 4 clicks to reach 1.40x)
                        Surface(
                            shape = CircleShape,
                            color = if (canFast) atm.surfaceElevated else atm.surfaceElevated.copy(alpha = 0.45f),
                            border = BorderStroke(
                                0.8.dp,
                                if (currentIdx > centerIdx) atm.activeOutline(atm.primary.copy(alpha = 0.6f)) else atm.hairline
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(enabled = canFast) {
                                    onChangePlaybackSpeed(speedSteps[currentIdx + 1])
                                }
                                .testTag("eq_speed_faster_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Speed up",
                                    tint = if (canFast) atm.textPrimary else atm.textTertiary.copy(alpha = 0.35f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Multi-Band Vertical Sliders Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = GalaMotion.intSizeSpring())
                    .crystalGlassSheet(glassTokens, RoundedCornerShape(26.dp))
            ) {
                Column(
                    modifier = Modifier
                        .background(Brush.verticalGradient(listOf(atm.glowPrimary.copy(alpha = 0.16f), Color.Transparent)))
                        .padding(horizontal = 14.dp, vertical = 20.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        bandLevels.forEachIndexed { idx, levelMb ->
                            val dbLabel = String.format(Locale.US, "%+.0fdB", levelMb / 100.0)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = dbLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (eqEnabled) atm.primary else atm.textTertiary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                VerticalSlider(
                                    value = levelMb.toFloat().coerceIn(minMb, maxMb),
                                    onValueChange = { onUpdateBand(idx, it.toInt()) },
                                    valueRange = minMb..maxMb,
                                    enabled = eqEnabled,
                                    modifier = Modifier.height(176.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = displayLabels.getOrElse(idx) { "—" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = atm.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bass Boost & Virtualizer Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(animationSpec = GalaMotion.intSizeSpring())
                    .crystalGlassSheet(glassTokens, RoundedCornerShape(24.dp))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Bass Boost", style = MaterialTheme.typography.titleMedium, color = atm.textPrimary, modifier = Modifier.weight(1f))
                            Text("${(bassBoost / 10)}%", style = MaterialTheme.typography.labelMedium, color = atm.primary)
                        }
                        GalaSlider(
                            value = bassBoost.toFloat(),
                            onValueChange = { onUpdateBass(it.toInt()) },
                            valueRange = 0f..1000f,
                            enabled = eqEnabled,
                            activeColor = atm.primary,
                            inactiveColor = atm.surfaceElevated
                        )
                    }
                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Spatial Virtualizer", style = MaterialTheme.typography.titleMedium, color = atm.textPrimary, modifier = Modifier.weight(1f))
                            Text("${(virtualizer / 10)}%", style = MaterialTheme.typography.labelMedium, color = atm.secondary)
                        }
                        GalaSlider(
                            value = virtualizer.toFloat(),
                            onValueChange = { onUpdateVirtualizer(it.toInt()) },
                            valueRange = 0f..1000f,
                            enabled = eqEnabled,
                            activeColor = atm.secondary,
                            inactiveColor = atm.surfaceElevated
                        )
                    }
                }
            }
        }

        // Reverb Presets
        item {
            Text("Room Acoustics (Reverb)", style = MaterialTheme.typography.titleLarge, color = atm.textPrimary)
            Text(
                "Saved with preset · Hardware PresetReverb is currently unavailable on-device",
                style = MaterialTheme.typography.bodySmall,
                color = atm.textTertiary
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ReverbOptions.forEach { (id, label) ->
                    val selected = reverbPreset == id
                    FilterChip(
                        selected = selected,
                        enabled = eqEnabled,
                        onClick = { onUpdateReverb(id) },
                        label = { Text(label, style = MaterialTheme.typography.labelLarge) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = glassTokens.pillActiveFill,
                            selectedLabelColor = glassTokens.accentCyan,
                            containerColor = glassTokens.pillUnselectedFill,
                            labelColor = glassTokens.textSecondary
                        )
                    )
                }
            }
        }
    }

    if (showSaveDialog) {
        var presetName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill,
            title = { Text("Save Custom EQ Preset", color = atm.textPrimary) },
            text = {
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    label = { Text("Preset name (e.g. Studio Headphones)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (presetName.isNotBlank()) {
                            onSaveCustomPreset(presetName)
                            showSaveDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = atm.primary, contentColor = Color(0xFF04080C))
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun VerticalSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        enabled = enabled,
        colors = SliderDefaults.colors(
            thumbColor = atm.primary,
            activeTrackColor = atm.primary,
            inactiveTrackColor = atm.hairline
        ),
        modifier = modifier
            .graphicsLayer {
                rotationZ = 270f
                transformOrigin = TransformOrigin(0f, 0f)
            }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    Constraints(
                        minWidth = constraints.minHeight,
                        maxWidth = constraints.maxHeight,
                        minHeight = constraints.minWidth,
                        maxHeight = constraints.maxWidth
                    )
                )
                layout(placeable.height, placeable.width) {
                    placeable.place(-placeable.width, 0)
                }
            }
    )
}
