package com.example.video

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

data class PlayerTrackOption(
    val id: String,
    val label: String,
    val subLabel: String,
    val language: String?,
    val groupIndex: Int,
    val trackIndex: Int,
    val isSelected: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoAudioSubtitlesSheet(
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeTab by remember { mutableIntStateOf(0) }
    val accent = Color(0xFF3B82F6)
    val sheetBg = Color(0xFF10141D)
    val cardBg = Color(0xFF19202C)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetBg,
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 22.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Audio & Subtitles",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("vp_audio_sub_close")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White.copy(alpha = 0.8f))
                }
            }

            // Tab pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Audio", "Subtitles", "Style").forEachIndexed { idx, title ->
                    val selected = activeTab == idx
                    Surface(
                        onClick = { activeTab = idx },
                        shape = CircleShape,
                        color = if (selected) accent else cardBg,
                        border = BorderStroke(1.dp, if (selected) accent else Color.White.copy(alpha = 0.12f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("vp_audio_sub_tab_${title.lowercase(Locale.US)}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = title,
                                color = Color.White,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 13.sp,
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
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (activeTab) {
                    0 -> {
                        // Audio Boost (100% -> 200%)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = cardBg,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.VolumeUp,
                                            contentDescription = null,
                                            tint = if (audioBoostPct > 100) accent else Color.White.copy(alpha = 0.8f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = "Audio Boost",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color.White
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "$audioBoostPct%",
                                            color = if (audioBoostPct > 100) accent else Color.White.copy(alpha = 0.85f),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                        if (audioBoostPct > 100) {
                                            TextButton(onClick = { onAudioBoostChange(100) }) {
                                                Text("Reset", color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp)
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
                                            inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                                        ),
                                        modifier = Modifier.testTag("vp_audio_boost_slider")
                                    )
                                    Text(
                                        text = "Amplifies quiet dialogue up to 200% in real time.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.56f)
                                    )
                                } else {
                                    Text(
                                        text = "Audio loudness boost is not supported by this device's audio hardware.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFF59E0B)
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Audio Tracks",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        val anyExplicitAudio = audioTracks.any { it.isSelected }
                        TrackOptionRow(
                            title = "Auto (System / Preferred)",
                            subtitle = "Use default video track selection",
                            selected = !anyExplicitAudio,
                            accent = accent,
                            icon = Icons.Rounded.Audiotrack,
                            onClick = { onSelectAudioTrack(null) }
                        )
                        if (audioTracks.isEmpty()) {
                            Text(
                                text = "No extra embedded audio tracks detected.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.52f),
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        } else {
                            audioTracks.forEach { track ->
                                TrackOptionRow(
                                    title = track.label,
                                    subtitle = track.subLabel,
                                    selected = track.isSelected,
                                    accent = accent,
                                    icon = Icons.Rounded.Audiotrack,
                                    onClick = { onSelectAudioTrack(track) }
                                )
                            }
                        }
                    }

                    1 -> {
                        // Subtitles toggle
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = cardBg,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Subtitles, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                    Text("Show Subtitles", fontWeight = FontWeight.SemiBold, color = Color.White)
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
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("vp_load_external_sub_button")
                        ) {
                            Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Load subtitle file (.srt / .vtt)", fontWeight = FontWeight.SemiBold)
                        }

                        if (!externalSubtitleName.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = accent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("External subtitle active", style = MaterialTheme.typography.labelSmall, color = accent)
                                        Text(
                                            text = externalSubtitleName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = onClearExternalSubtitle) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove external subtitle", tint = Color.White)
                                    }
                                }
                            }
                        }

                        // Real-time sync offset stepper
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = cardBg,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Subtitle Sync Offset", fontWeight = FontWeight.SemiBold, color = Color.White)
                                    val sec = subtitleOffsetMs / 1000.0
                                    Text(
                                        text = String.format(Locale.US, "%+.2fs", sec),
                                        color = if (subtitleOffsetMs != 0L) accent else Color.White.copy(alpha = 0.78f),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onAdjustSubtitleOffset(-250L) },
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Remove, contentDescription = "Earlier 0.25s", tint = Color.White, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("0.25s", color = Color.White)
                                    }
                                    TextButton(
                                        onClick = onResetSubtitleOffset,
                                        enabled = subtitleOffsetMs != 0L,
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Reset", color = if (subtitleOffsetMs != 0L) accent else Color.White.copy(alpha = 0.4f))
                                    }
                                    OutlinedButton(
                                        onClick = { onAdjustSubtitleOffset(250L) },
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Later 0.25s", tint = Color.White, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("0.25s", color = Color.White)
                                    }
                                }
                            }
                        }

                        if (subtitleTracks.isNotEmpty()) {
                            Text(
                                text = "Embedded Tracks",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                            subtitleTracks.forEach { track ->
                                TrackOptionRow(
                                    title = track.label,
                                    subtitle = track.subLabel,
                                    selected = track.isSelected && externalSubtitleName.isNullOrBlank(),
                                    accent = accent,
                                    icon = Icons.Rounded.Subtitles,
                                    onClick = { onSelectSubtitleTrack(track) }
                                )
                            }
                        }
                    }

                    2 -> {
                        // Live style preview
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF070A10),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp)
                        ) {
                            Box(
                                contentAlignment = when (subtitleStyle.position) {
                                    SubtitlePosition.TOP -> Alignment.TopCenter
                                    SubtitlePosition.MID_LOWER -> Alignment.Center
                                    SubtitlePosition.BOTTOM -> Alignment.BottomCenter
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.Black.copy(alpha = subtitleStyle.background.alpha))
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "Sample subtitle preview line",
                                        color = Color(subtitleStyle.color.argb),
                                        fontSize = subtitleStyle.size.fontSp.sp,
                                        lineHeight = subtitleStyle.size.lineHeightSp.sp,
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
                            onSelect = { onUpdateSubtitleStyle(subtitleStyle.copy(size = it)) }
                        )
                        StyleChipRow(
                            title = "Text color",
                            items = SubtitleColorPreset.entries,
                            selected = subtitleStyle.color,
                            label = { it.label },
                            accent = accent,
                            swatchColor = { Color(it.argb) },
                            onSelect = { onUpdateSubtitleStyle(subtitleStyle.copy(color = it)) }
                        )
                        StyleChipRow(
                            title = "Background",
                            items = SubtitleBgMode.entries,
                            selected = subtitleStyle.background,
                            label = { it.label },
                            accent = accent,
                            onSelect = { onUpdateSubtitleStyle(subtitleStyle.copy(background = it)) }
                        )
                        StyleChipRow(
                            title = "Position",
                            items = SubtitlePosition.entries,
                            selected = subtitleStyle.position,
                            label = { it.label },
                            accent = accent,
                            onSelect = { onUpdateSubtitleStyle(subtitleStyle.copy(position = it)) }
                        )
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
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accent.copy(alpha = 0.16f) else Color(0xFF19202C),
        border = BorderStroke(1.dp, if (selected) accent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.08f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else Color.White.copy(alpha = 0.72f),
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        color = Color.White.copy(alpha = 0.58f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (selected) {
                Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = accent, modifier = Modifier.size(20.dp))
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
    swatchColor: ((T) -> Color)? = null,
    onSelect: (T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White.copy(alpha = 0.75f)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items.forEach { item ->
                val isSelected = item == selected
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelect(item) },
                    label = { Text(label(item), maxLines = 1) },
                    leadingIcon = swatchColor?.let { colorFn ->
                        {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(colorFn(item))
                            )
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.24f),
                        selectedLabelColor = Color.White,
                        containerColor = Color(0xFF19202C),
                        labelColor = Color.White.copy(alpha = 0.8f)
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = Color.White.copy(alpha = 0.14f),
                        selectedBorderColor = accent
                    )
                )
            }
        }
    }
}
