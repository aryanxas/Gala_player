package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.youtube.YouTubeMusicRepository
import com.example.data.youtube.YouTubeTrack
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.isBorderless
import com.example.ui.theme.trackBackground

@Composable
fun YouTubeResultRow(
    track: YouTubeTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onPlayNow: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    modifier: Modifier = Modifier,
    isPreviewLoading: Boolean = false,
    isPreviewPlaying: Boolean = false,
    previewProgress: Float = 0f,
    onTogglePreview: (() -> Unit)? = null,
    trailingRemove: (() -> Unit)? = null
) {
    val atm = LocalGalaAtmosphere.current
    var menuExpanded by remember { mutableStateOf(false) }
    val viewsText = remember(track.viewCount) { YouTubeMusicRepository.formatViews(track.viewCount) }
    val highlighted = isCurrent || isPreviewPlaying

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (highlighted) atm.primary.copy(alpha = 0.14f) else Color.Transparent,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onPlayNow)
            .testTag("yt_track_row_${track.videoId}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Thumbnail with duration overlay
            Box(
                modifier = Modifier
                    .width(74.dp)
                    .height(52.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(atm.surfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                if (track.thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                        model = track.thumbnailUrl,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.SmartDisplay,
                        contentDescription = null,
                        tint = atm.primary.copy(alpha = 0.7f),
                        modifier = Modifier.size(22.dp)
                    )
                }
                if (isCurrent) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = atm.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                if (track.durationFormatted.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = Color.Black.copy(alpha = 0.78f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(3.dp)
                    ) {
                        Text(
                            text = track.durationFormatted,
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold
                    ),
                    color = if (isCurrent) atm.primary else atm.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(track.channelTitle)
                        if (viewsText.isNotBlank()) {
                            append(" · ")
                            append(viewsText)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = atm.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (track.badges.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        track.badges.take(2).forEach { badge ->
                            val isWarning = badge == "No Embed"
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (isWarning) {
                                    atm.secondary.copy(alpha = 0.16f)
                                } else {
                                    atm.primary.copy(alpha = 0.14f)
                                },
                                border = if (atm.isBorderless) null else BorderStroke(
                                    0.5.dp,
                                    if (isWarning) atm.secondary.copy(alpha = 0.4f) else atm.primary.copy(alpha = 0.3f)
                                )
                            ) {
                                Text(
                                    text = badge,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isWarning) atm.secondary else atm.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (onTogglePreview != null) {
                IconButton(
                    onClick = onTogglePreview,
                    modifier = Modifier.testTag("yt_preview_button_${track.videoId}")
                ) {
                    when {
                        isPreviewLoading -> CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = atm.primary
                        )
                        isPreviewPlaying -> Icon(
                            imageVector = Icons.Rounded.StopCircle,
                            contentDescription = "Stop preview for ${track.title}",
                            tint = atm.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        else -> Icon(
                            imageVector = Icons.Rounded.Headphones,
                            contentDescription = "Preview ${track.title}",
                            tint = atm.primary.copy(alpha = 0.85f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("yt_track_menu_${track.videoId}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More actions for ${track.title}",
                        tint = atm.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = atm.surfaceElevated
                ) {
                    if (onTogglePreview != null) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (isPreviewPlaying) "Stop preview" else "Preview 30s",
                                    color = atm.textPrimary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    if (isPreviewPlaying) Icons.Rounded.StopCircle else Icons.Rounded.Headphones,
                                    null,
                                    tint = atm.primary
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onTogglePreview()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Play now", color = atm.textPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, tint = atm.primary) },
                        onClick = {
                            menuExpanded = false
                            onPlayNow()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Play next", color = atm.textPrimary) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = atm.textPrimary) },
                        onClick = {
                            menuExpanded = false
                            onPlayNext()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Add to queue", color = atm.textPrimary) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null, tint = atm.textPrimary) },
                        onClick = {
                            menuExpanded = false
                            onAddToQueue()
                        }
                    )
                    if (trailingRemove != null) {
                        DropdownMenuItem(
                            text = { Text("Remove from queue", color = atm.secondary) },
                            onClick = {
                                menuExpanded = false
                                trailingRemove()
                            }
                        )
                    }
                }
            }
        }
            if (isPreviewPlaying) {
                LinearProgressIndicator(
                    progress = { previewProgress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp),
                    color = atm.primary,
                    trackColor = atm.trackBackground
                )
            }
        }
    }
}
