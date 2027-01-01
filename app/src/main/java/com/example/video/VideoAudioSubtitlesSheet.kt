package com.example.video

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VolumeUp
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.roundToInt

data class PlayerTrackOption(
    val id: String,
    val label: String,
    val subLabel: String,
    val language: String?,
    val groupIndex: Int,
    val trackIndex: Int,
    val isSelected: Boolean
)

/**
 * Compact right-side translucent Audio & Subtitles panel (`320dp` wide, full height, start corners
 * rounded `20dp`, `80%` background opacity `#CC0E131F` with crisp controls, subtle scrim, and
 * horizontal slide-in/out from the right edge).
 */
@Composable
fun VideoAudioSubtitlesSheet(
    visible: Boolean,
    audioTracks: List<PlayerTrackOption>,
    subtitleTracks: List<PlayerTrackOption>,
    audioBoostPct: Int,
    boostSupported: Boolean,
    subtitlesEnabled: Boolean,
    externalSubtitleName: String?,
    subtitleOffsetMs: Long,
    subtitleStyle: VideoSubtitleStyle,
    onSelectAudioTrack: (PlayerTrackOption?) -> Unit,
    onAudioBoostChange: (Int) -> Unit,
    onToggleSubtitles: (Boolean) -> Unit,
    onSelectSubtitleTrack: (PlayerTrackOption?) -> Unit,
    onPickExternalSubtitle: () -> Unit,
    onClearExternalSubtitle: () -> Unit,
    onAdjustSubtitleOffset: (Long) -> Unit,
    onResetSubtitleOffset: () -> Unit,
    onUpdateSubtitleStyle: (VideoSubtitleStyle) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(enabled = visible) { onDismiss() }

    var activeTab by remember { mutableIntStateOf(0) }
    val accent = Color(0xFF3B82F6)
    // 80% opacity strictly on panel background (#CC0E131F) — controls remain 100% sharp
    val panelBg = Color(0xFF0E131F).copy(alpha = 0.80f)
    val cardBg = Color(0xFF19202C).copy(alpha = 0.86f)
    val panelShape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 0.dp, bottomEnd = 0.dp)

    Box(modifier = Modifier.fillMaxSize()) {
        // Subtle scrim on left area so video remains clearly visible; tap outside dismisses panel.
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.22f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
                    .testTag("vp_audio_sub_scrim")
            )
        }

        // Right-side docked panel sliding horizontally from the end edge
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(animationSpec = tween(230)) { it } + fadeIn(tween(180)),
            exit = slideOutHorizontally(animationSpec = tween(190)) { it } + fadeOut(tween(140)),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Surface(
                shape = panelShape,
                color = Color.Transparent,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier
                    .width(320.dp)
                    .fillMaxHeight()
                    .clip(panelShape)
                    .background(panelBg)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("vp_audio_sub_panel")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .windowInsetsPadding(WindowInsets.displayCutout)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    // Compact header (no drag handle)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Audio & Subtitles",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("vp_audio_sub_close")
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Compact scrollable tab pills
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Audio", "Subtitles", "Style").forEachIndexed { idx, title ->
                            val selected = activeTab == idx
                            Surface(
                                onClick = { activeTab = idx },
                                shape = CircleShape,
                                color = if (selected) accent else cardBg,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) accent else Color.White.copy(alpha = 0.14f)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(38.dp)
                                    .testTag("vp_audio_sub_tab_${title.lowercase(Locale.US)}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                ) {
                                    Text(
                                        text = title,
                                        color = Color.White,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 12.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when (activeTab) {
                            0 -> {
                                // Audio Boost (100% -> 200%)
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = cardBg,
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.VolumeUp,
                                                    contentDescription = null,
                                                    tint = if (audioBoostPct > 100) accent else Color.White.copy(alpha = 0.85f),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = "Audio Boost",
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = Color.White
                                                )
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = "$audioBoostPct%",
                                                    color = if (audioBoostPct > 100) accent else Color.White.copy(alpha = 0.9f),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp
                                                )
                                                if (audioBoostPct > 100) {
                                                    TextButton(onClick = { onAudioBoostChange(100) }) {
                                                        Text("Reset", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                                                    }
                                                }
                                            }
                                        }
                                        if (boostSupported) {
                                            Slider(
                                                value = audioBoostPct.toFloat(),
                                                onValueChange = { onAudioBoostChange(it.toInt().coerceIn(100, 200)) },
                                                valueRange = 100f..200f,
                                                colors = SliderDefaults.colors(
                                                    thumbColor = accent,
                                                    activeTrackColor = accent,
                                                    inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                                                ),
                                                modifier = Modifier.testTag("vp_audio_boost_slider")
                                            )
                                            Text(
                                                text = "Boost quiet dialogue up to 200%.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White.copy(alpha = 0.65f)
                                            )
                                        } else {
                                            Text(
                                                text = "Loudness boost is unsupported on this device.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFFF59E0B)
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = "Audio Tracks",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                                val anyExplicitAudio = audioTracks.any { it.isSelected }
                                TrackOptionRow(
                                    title = "Auto (System / Preferred)",
                                    subtitle = "Default track selection",
                                    selected = !anyExplicitAudio,
                                    accent = accent,
                                    cardBg = cardBg,
                                    icon = Icons.Rounded.Audiotrack,
                                    onClick = { onSelectAudioTrack(null) }
                                )
                                if (audioTracks.isEmpty()) {
                                    Text(
                                        text = "No extra embedded audio tracks detected.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.6f),
                                        modifier = Modifier.padding(vertical = 2.dp)
                                    )
                                } else {
                                    audioTracks.forEach { track ->
                                        TrackOptionRow(
                                            title = track.label,
                                            subtitle = track.subLabel,
                                            selected = track.isSelected,
                                            accent = accent,
                                            cardBg = cardBg,
                                            icon = Icons.Rounded.Audiotrack,
                                            onClick = { onSelectAudioTrack(track) }
                                        )
                                    }
                                }
                            }

                            1 -> {
                                // Subtitles toggle
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = cardBg,
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Subtitles,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                "Show Subtitles",
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.sp,
                                                color = Color.White
                                            )
                                        }
                                        Switch(
                                            checked = subtitlesEnabled,
                                            onCheckedChange = onToggleSubtitles,
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = Color.White,
                                                checkedTrackColor = accent
                                            ),
                                            modifier = Modifier.testTag("vp_subtitles_toggle")
                                        )
                                    }
                                }

                                // External SRT / VTT loader
                                Button(
                                    onClick = onPickExternalSubtitle,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("vp_load_external_sub_button")
                                ) {
                                    Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        "Load .srt / .vtt file",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        maxLines = 1
                                    )
                                }

                                if (!externalSubtitleName.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = accent.copy(alpha = 0.2f),
                                        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("External active", style = MaterialTheme.typography.labelSmall, color = accent)
                                                Text(
                                                    text = externalSubtitleName,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(onClick = onClearExternalSubtitle) {
                                                Icon(
                                                    Icons.Rounded.Close,
                                                    contentDescription = "Remove external subtitle",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Real-time sync offset stepper
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = cardBg,
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                "Sync Offset",
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.sp,
                                                color = Color.White
                                            )
                                            val sec = subtitleOffsetMs / 1000.0
                                            Text(
                                                text = String.format(Locale.US, "%+.2fs", sec),
                                                color = if (subtitleOffsetMs != 0L) accent else Color.White.copy(alpha = 0.85f),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { onAdjustSubtitleOffset(-250L) },
                                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                            ) {
                                                Icon(Icons.Rounded.Remove, contentDescription = "Earlier 0.25s", tint = Color.White, modifier = Modifier.size(14.dp))
                                                Text("0.25s", color = Color.White, fontSize = 11.sp, maxLines = 1)
                                            }
                                            TextButton(
                                                onClick = onResetSubtitleOffset,
                                                enabled = subtitleOffsetMs != 0L,
                                                modifier = Modifier.height(48.dp)
                                            ) {
                                                Text(
                                                    "Reset",
                                                    fontSize = 11.sp,
                                                    color = if (subtitleOffsetMs != 0L) accent else Color.White.copy(alpha = 0.45f)
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = { onAdjustSubtitleOffset(250L) },
                                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                            ) {
                                                Icon(Icons.Rounded.Add, contentDescription = "Later 0.25s", tint = Color.White, modifier = Modifier.size(14.dp))
                                                Text("0.25s", color = Color.White, fontSize = 11.sp, maxLines = 1)
                                            }
                                        }
                                    }
                                }

                                if (subtitleTracks.isNotEmpty()) {
                                    Text(
                                        text = "Embedded Tracks",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.78f)
                                    )
                                    subtitleTracks.forEach { track ->
                                        TrackOptionRow(
                                            title = track.label,
                                            subtitle = track.subLabel,
                                            selected = track.isSelected && externalSubtitleName.isNullOrBlank(),
                                            accent = accent,
                                            cardBg = cardBg,
                                            icon = Icons.Rounded.Subtitles,
                                            onClick = { onSelectSubtitleTrack(track) }
                                        )
                                    }
                                }
                            }

                            2 -> {
                                // Live compact style preview (reflects both preset & custom dragged coordinates)
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFF070A10).copy(alpha = 0.9f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(74.dp)
                                ) {
                                    BoxWithConstraints(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(6.dp)
                                    ) {
                                        val density = LocalDensity.current
                                        val wPx = with(density) { maxWidth.toPx() }
                                        val hPx = with(density) { maxHeight.toPx() }
                                        val previewAlign = if (subtitleStyle.positionMode == SubtitlePositionMode.CUSTOM_DRAGGED) {
                                            Alignment.TopStart
                                        } else {
                                            when (subtitleStyle.position) {
                                                SubtitlePosition.TOP -> Alignment.TopCenter
                                                SubtitlePosition.MID_LOWER -> Alignment.Center
                                                SubtitlePosition.BOTTOM -> Alignment.BottomCenter
                                            }
                                        }
                                        val previewOffsetModifier = if (subtitleStyle.positionMode == SubtitlePositionMode.CUSTOM_DRAGGED) {
                                            Modifier.offset {
                                                IntOffset(
                                                    x = ((subtitleStyle.customX - 0.5f) * (wPx * 0.55f) + wPx * 0.16f)
                                                        .roundToInt()
                                                        .coerceIn(0, (wPx * 0.45f).roundToInt().coerceAtLeast(0)),
                                                    y = (subtitleStyle.customY * (hPx * 0.65f))
                                                        .roundToInt()
                                                        .coerceIn(0, (hPx * 0.65f).roundToInt().coerceAtLeast(0))
                                                )
                                            }
                                        } else Modifier

                                        Box(
                                            modifier = Modifier
                                                .align(previewAlign)
                                                .then(previewOffsetModifier)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color.Black.copy(alpha = subtitleStyle.background.alpha))
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = "Subtitle preview",
                                                color = Color(subtitleStyle.color.argb),
                                                fontSize = (subtitleStyle.size.fontSp * 0.85f).sp,
                                                lineHeight = (subtitleStyle.size.lineHeightSp * 0.85f).sp,
                                                fontWeight = FontWeight.Medium,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }

                                StyleChipRow(
                                    title = "Font size",
                                    items = SubtitleSize.entries,
                                    selected = subtitleStyle.size,
                                    label = { it.label },
                                    accent = accent,
                                    cardBg = cardBg,
                                    onSelect = { onUpdateSubtitleStyle(subtitleStyle.copy(size = it)) }
                                )
                                StyleChipRow(
                                    title = "Text color",
                                    items = SubtitleColorPreset.entries,
                                    selected = subtitleStyle.color,
                                    label = { it.label },
                                    accent = accent,
                                    cardBg = cardBg,
                                    swatchColor = { Color(it.argb) },
                                    onSelect = { onUpdateSubtitleStyle(subtitleStyle.copy(color = it)) }
                                )
                                StyleChipRow(
                                    title = "Background",
                                    items = SubtitleBgMode.entries,
                                    selected = subtitleStyle.background,
                                    label = { it.label },
                                    accent = accent,
                                    cardBg = cardBg,
                                    onSelect = { onUpdateSubtitleStyle(subtitleStyle.copy(background = it)) }
                                )

                                // Position presets + drag hint + Reset to Default
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (subtitleStyle.positionMode == SubtitlePositionMode.CUSTOM_DRAGGED) {
                                                "Position · Custom"
                                            } else {
                                                "Position"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White.copy(alpha = 0.85f)
                                        )
                                        TextButton(
                                            onClick = {
                                                onUpdateSubtitleStyle(
                                                    subtitleStyle.copy(
                                                        position = SubtitlePosition.BOTTOM,
                                                        positionMode = SubtitlePositionMode.PRESET,
                                                        customX = VideoSubtitleStyle.DEFAULT_CUSTOM_X,
                                                        customY = VideoSubtitleStyle.DEFAULT_CUSTOM_Y
                                                    )
                                                )
                                            },
                                            modifier = Modifier.testTag("vp_subtitle_reset_position")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.RestartAlt,
                                                contentDescription = "Reset subtitle position",
                                                tint = accent,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("Reset to Default", color = accent, fontSize = 11.sp, maxLines = 1)
                                        }
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        SubtitlePosition.entries.forEach { preset ->
                                            val isSelected = subtitleStyle.positionMode == SubtitlePositionMode.PRESET &&
                                                subtitleStyle.position == preset
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = {
                                                    onUpdateSubtitleStyle(
                                                        subtitleStyle.copy(
                                                            position = preset,
                                                            positionMode = SubtitlePositionMode.PRESET,
                                                            customX = VideoSubtitleStyle.DEFAULT_CUSTOM_X,
                                                            customY = when (preset) {
                                                                SubtitlePosition.TOP -> 0.14f
                                                                SubtitlePosition.MID_LOWER -> 0.68f
                                                                SubtitlePosition.BOTTOM -> VideoSubtitleStyle.DEFAULT_CUSTOM_Y
                                                            }
                                                        )
                                                    )
                                                },
                                                label = { Text(preset.label, fontSize = 12.sp, maxLines = 1) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = accent.copy(alpha = 0.28f),
                                                    selectedLabelColor = Color.White,
                                                    containerColor = cardBg,
                                                    labelColor = Color.White.copy(alpha = 0.85f)
                                                ),
                                                border = FilterChipDefaults.filterChipBorder(
                                                    enabled = true,
                                                    selected = isSelected,
                                                    borderColor = Color.White.copy(alpha = 0.16f),
                                                    selectedBorderColor = accent
                                                )
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Tip: Drag subtitles directly on the video to place them anywhere.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.62f)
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
private fun TrackOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    accent: Color,
    cardBg: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accent.copy(alpha = 0.2f) else cardBg,
        border = BorderStroke(1.dp, if (selected) accent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.1f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else Color.White.copy(alpha = 0.78f),
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (selected) {
                Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = accent, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun <T> StyleChipRow(
    title: String,
    items: List<T>,
    selected: T,
    label: (T) -> String,
    accent: Color,
    cardBg: Color,
    swatchColor: ((T) -> Color)? = null,
    onSelect: (T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.82f)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items.forEach { item ->
                val isSelected = item == selected
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelect(item) },
                    label = { Text(label(item), fontSize = 12.sp, maxLines = 1) },
                    leadingIcon = swatchColor?.let { colorFn ->
                        {
                            Box(
                                modifier = Modifier
                                    .size(11.dp)
                                    .clip(CircleShape)
                                    .background(colorFn(item))
                            )
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.28f),
                        selectedLabelColor = Color.White,
                        containerColor = cardBg,
                        labelColor = Color.White.copy(alpha = 0.86f)
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = Color.White.copy(alpha = 0.16f),
                        selectedBorderColor = accent
                    )
                )
            }
        }
    }
}
