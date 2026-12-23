package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.preferences.GalaPreferences
import com.example.feedback.LocalUiFeedback
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.activeOutline
import com.example.ui.theme.isBorderless
import com.example.ui.theme.trackBackground
import kotlin.math.roundToInt

/**
 * Studio & Sync controls for Gala Player's Sound (first) and Haptics (second) feedback systems.
 * Both cards default to collapsed. Each header places the master On/Off switch directly
 * between the section name and the expand/collapse arrow.
 */
@Composable
fun StudioSoundAndHapticsSection(
    preferences: GalaPreferences,
    onToggleSoundMaster: (Boolean) -> Unit,
    onToggleSoundButtons: (Boolean) -> Unit,
    onToggleSoundTabs: (Boolean) -> Unit,
    onToggleSoundTogglesSliders: (Boolean) -> Unit,
    onToggleSoundTrackChange: (Boolean) -> Unit,
    onToggleSoundBassFull: (Boolean) -> Unit,
    onToggleHapticsMaster: (Boolean) -> Unit,
    onToggleHapticBassBeat: (Boolean) -> Unit,
    onBassIntensityChange: (Float) -> Unit,
    onToggleHapticButtons: (Boolean) -> Unit,
    onToggleHapticTabs: (Boolean) -> Unit,
    onToggleHapticTogglesSliders: (Boolean) -> Unit,
    onToggleHapticTrackChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val feedback = LocalUiFeedback.current

    var soundExpanded by rememberSaveable { mutableStateOf(false) }
    var hapticsExpanded by rememberSaveable { mutableStateOf(false) }

    val activeSoundCount = listOf(
        preferences.soundOnButtons,
        preferences.soundOnTabs,
        preferences.soundOnTogglesSliders,
        preferences.soundOnTrackChange,
        preferences.soundOnBassFull
    ).count { it }

    val activeHapticCount = listOf(
        preferences.hapticOnBassBeat,
        preferences.hapticOnButtons,
        preferences.hapticOnTabs,
        preferences.hapticOnTogglesSliders,
        preferences.hapticOnTrackChange
    ).count { it }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. SOUND CARD (FIRST)
        CollapsibleFeedbackCard(
            icon = Icons.AutoMirrored.Rounded.VolumeUp,
            title = "Sound",
            subtitle = if (preferences.soundEffectsEnabled) {
                "$activeSoundCount of 5 active · Glass ticks"
            } else {
                "All sounds off"
            },
            masterChecked = preferences.soundEffectsEnabled,
            onMasterCheckedChange = { checked ->
                if (!checked) feedback?.toggleChanged(false)
                onToggleSoundMaster(checked)
            },
            expanded = soundExpanded,
            onToggleExpand = {
                feedback?.buttonTap()
                soundExpanded = !soundExpanded
            },
            cardTestTag = "studio_sound_card",
            masterSwitchTestTag = "studio_sound_master_switch",
            expandButtonTestTag = "studio_sound_expand_button"
        ) {
            val enabled = preferences.soundEffectsEnabled
            FeedbackSubToggleRow(
                label = "Button taps",
                subtitle = "Soft crystal tick on buttons & cards",
                checked = preferences.soundOnButtons,
                masterEnabled = enabled,
                testTag = "sound_toggle_buttons",
                onCheckedChange = {
                    feedback?.toggleChanged(it)
                    onToggleSoundButtons(it)
                }
            )
            FeedbackSubToggleRow(
                label = "Tab switches",
                subtitle = "Airy glass shimmer across navigation",
                checked = preferences.soundOnTabs,
                masterEnabled = enabled,
                testTag = "sound_toggle_tabs",
                onCheckedChange = {
                    feedback?.toggleChanged(it)
                    onToggleSoundTabs(it)
                }
            )
            FeedbackSubToggleRow(
                label = "Toggles & sliders",
                subtitle = "Micro glass blip and slider detents",
                checked = preferences.soundOnTogglesSliders,
                masterEnabled = enabled,
                testTag = "sound_toggle_sliders",
                onCheckedChange = {
                    feedback?.toggleChanged(it)
                    onToggleSoundTogglesSliders(it)
                }
            )
            FeedbackSubToggleRow(
                label = "Track changes & swipes",
                subtitle = "Ascending / descending harmonic chime",
                checked = preferences.soundOnTrackChange,
                masterEnabled = enabled,
                testTag = "sound_toggle_track_change",
                onCheckedChange = {
                    feedback?.toggleChanged(it)
                    onToggleSoundTrackChange(it)
                }
            )
            FeedbackSubToggleRow(
                label = "100% Bass Boost clip",
                subtitle = "Play special sound when bass hits max",
                checked = preferences.soundOnBassFull,
                masterEnabled = enabled,
                testTag = "sound_toggle_bass_full",
                onCheckedChange = {
                    feedback?.toggleChanged(it)
                    onToggleSoundBassFull(it)
                }
            )
        }

        // 2. HAPTICS CARD (SECOND)
        CollapsibleFeedbackCard(
            icon = Icons.Rounded.Vibration,
            title = "Haptics",
            subtitle = if (preferences.hapticsEnabled) {
                "$activeHapticCount of 5 active · Bass ${(preferences.bassVibrationIntensity * 100f).roundToInt()}%"
            } else {
                "All haptics off"
            },
            masterChecked = preferences.hapticsEnabled,
            onMasterCheckedChange = { checked ->
                if (!checked) feedback?.toggleChanged(false)
                onToggleHapticsMaster(checked)
            },
            expanded = hapticsExpanded,
            onToggleExpand = {
                feedback?.buttonTap()
                hapticsExpanded = !hapticsExpanded
            },
            cardTestTag = "studio_haptics_card",
            masterSwitchTestTag = "studio_haptics_master_switch",
            expandButtonTestTag = "studio_haptics_expand_button"
        ) {
            val enabled = preferences.hapticsEnabled
            val bassSliderEnabled = enabled && preferences.hapticOnBassBeat
            FeedbackSubToggleRow(
                label = "Bass beat vibration",
                subtitle = "Runs when app is open or screen is off",
                checked = preferences.hapticOnBassBeat,
                masterEnabled = enabled,
                testTag = "haptic_toggle_bass_beat",
                onCheckedChange = {
                    feedback?.toggleChanged(it)
                    onToggleHapticBassBeat(it)
                }
            )

            // Continuous bass vibration intensity slider
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .alpha(if (bassSliderEnabled) 1f else 0.42f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Bass intensity",
                        style = MaterialTheme.typography.labelLarge,
                        color = atm.textSecondary
                    )
                    Text(
                        text = "${(preferences.bassVibrationIntensity * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = atm.primary
                    )
                }
                Slider(
                    value = preferences.bassVibrationIntensity,
                    onValueChange = onBassIntensityChange,
                    valueRange = 0.15f..1.0f,
                    enabled = bassSliderEnabled,
                    colors = SliderDefaults.colors(
                        thumbColor = atm.primary,
                        activeTrackColor = atm.primary,
                        inactiveTrackColor = atm.surfaceElevated,
                        disabledThumbColor = atm.textTertiary,
                        disabledActiveTrackColor = atm.textTertiary.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("haptic_bass_intensity_slider")
                )
            }

            HorizontalDivider(color = atm.trackBackground.copy(alpha = 0.65f), thickness = 0.7.dp)

            FeedbackSubToggleRow(
                label = "Button taps",
                subtitle = "Crisp pulse on buttons & cards",
                checked = preferences.hapticOnButtons,
                masterEnabled = enabled,
                testTag = "haptic_toggle_buttons",
                onCheckedChange = {
                    feedback?.toggleChanged(it)
                    onToggleHapticButtons(it)
                }
            )
            FeedbackSubToggleRow(
                label = "Tab switches",
                subtitle = "Subtle nudge when changing tabs",
                checked = preferences.hapticOnTabs,
                masterEnabled = enabled,
                testTag = "haptic_toggle_tabs",
                onCheckedChange = {
                    feedback?.toggleChanged(it)
                    onToggleHapticTabs(it)
                }
            )
            FeedbackSubToggleRow(
                label = "Toggles & sliders",
                subtitle = "Tactile click on switches & detents",
                checked = preferences.hapticOnTogglesSliders,
                masterEnabled = enabled,
                testTag = "haptic_toggle_sliders",
                onCheckedChange = {
                    feedback?.toggleChanged(it)
                    onToggleHapticTogglesSliders(it)
                }
            )
            FeedbackSubToggleRow(
                label = "Track changes & swipes",
                subtitle = "Distinct bump on next/previous song",
                checked = preferences.hapticOnTrackChange,
                masterEnabled = enabled,
                testTag = "haptic_toggle_track_change",
                onCheckedChange = {
                    feedback?.toggleChanged(it)
                    onToggleHapticTrackChange(it)
                }
            )
        }
    }
}

@Composable
private fun CollapsibleFeedbackCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    masterChecked: Boolean,
    onMasterCheckedChange: (Boolean) -> Unit,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    cardTestTag: String,
    masterSwitchTestTag: String,
    expandButtonTestTag: String,
    content: @Composable () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "feedback_arrow_rotation"
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = atm.surfaceCard,
        border = if (atm.isBorderless) null else BorderStroke(
            width = 0.8.dp,
            color = atm.hairline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(cardTestTag)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Exact header order: [Icon] [Name] ... [Master On/Off Switch] [Collapse Arrow]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (masterChecked) atm.primary else atm.textTertiary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = atm.textPrimary
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (masterChecked) atm.textSecondary else atm.textTertiary
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier.testTag(masterSwitchTestTag),
                    contentAlignment = Alignment.Center
                ) {
                    GalaSwitch(
                        checked = masterChecked,
                        onCheckedChange = onMasterCheckedChange,
                        playFeedback = false
                    )
                }
                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier.testTag(expandButtonTestTag)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = if (expanded) "Collapse $title options" else "Expand $title options",
                        tint = atm.textSecondary,
                        modifier = Modifier
                            .size(24.dp)
                            .rotate(arrowRotation)
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(
                    animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                ) + fadeIn(),
                exit = shrinkVertically(
                    animationSpec = spring(dampingRatio = 0.90f, stiffness = Spring.StiffnessMedium)
                ) + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = atm.trackBackground.copy(alpha = 0.65f), thickness = 0.7.dp)
                    Spacer(modifier = Modifier.height(2.dp))
                    content()
                }
            }
        }
    }
}

@Composable
private fun FeedbackSubToggleRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    masterEnabled: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (masterEnabled) 1f else 0.42f)
            .clickable(enabled = masterEnabled) { onCheckedChange(!checked) }
            .padding(vertical = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = atm.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = atm.textSecondary
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        GalaSwitch(
            checked = checked,
            enabled = masterEnabled,
            onCheckedChange = onCheckedChange,
            playFeedback = false
        )
    }
}
