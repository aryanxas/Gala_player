package com.example.ui.screens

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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotInterested
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.model.TrackUtils
import com.example.online.OnlinePlaylist
import com.example.online.OnlineService
import com.example.online.OnlineTrack
import com.example.online.formatPlayCount
import com.example.ui.components.MinimalWaveformGlyph
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.withGlassShadow

@Composable
fun OnlineSourceBadge(
    service: OnlineService,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassTokens.current
    Surface(
        shape = RoundedCornerShape(5.dp),
        color = glass.onlineBadgeFill,
        border = BorderStroke(0.8.dp, glass.onlineBadgeBorder),
        modifier = modifier
    ) {
        Text(
            text = "YT",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 8.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.4.sp
            ),
            color = glass.onlineBadgeText,
            modifier = Modifier.padding(horizontal = 4.5.dp, vertical = 1.5.dp)
        )
    }
}

/**
 * Screenshot 2 style 3x3 Speed Dial tile: clean square rounded artwork,
 * soft bottom gradient scrim, and bold white title overlaid at bottom-left.
 */
@Composable
fun OnlineSpeedDialTile(
    track: OnlineTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .clickable(onClick = onClick)
            .testTag("online_speed_dial_${track.pageUrl.hashCode()}")
    ) {
        if (track.thumbnailUrl.isNotBlank()) {
            AsyncImage(
                model = track.thumbnailUrl,
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = atm.textSecondary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.55f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.78f)
                    )
                )
        )
        if (isCurrent) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
                    contentDescription = "Active track",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Text(
            text = track.title,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp)
        )
    }
}

/**
 * Screenshot 3 style horizontal mini recent-song tile: 78dp artwork + 1-line title.
 */
@Composable
fun OnlineMiniRecentCard(
    track: OnlineTrack,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    Column(
        modifier = modifier
            .width(78.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .testTag("online_recent_thumb_${track.pageUrl.hashCode()}")
    ) {
        Box(
            modifier = Modifier
                .size(78.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = 0.08f)),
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
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = atm.textTertiary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium
            ),
            color = atm.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Screenshot 2 style Featured Release Hero Banner ("New from <Artist>"):
 * left title, meta, circular play button + right flush square cover artwork.
 */
@Composable
fun OnlineFeaturedReleaseCard(
    track: OnlineTrack,
    headerLabel: String,
    isResolving: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                if (track.thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                        model = track.thumbnailUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = headerLabel,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = atm.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .clickable(enabled = !isResolving, onClick = onClick)
                .testTag("online_featured_release")
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            ),
                            color = atm.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = buildList {
                            add(track.artist.ifBlank { "YT Music" })
                            val plays = formatPlayCount(track.viewCount)
                            if (plays.isNotBlank()) add(plays)
                        }.joinToString(" · ")
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = atm.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isResolving -> CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                            isCurrent && isPlaying -> Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = "Playing",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            else -> Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play ${track.title}",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .width(148.dp)
                        .fillMaxHeight()
                        .background(Color.White.copy(alpha = 0.06f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (track.thumbnailUrl.isNotBlank()) {
                        AsyncImage(
                            model = track.thumbnailUrl,
                            contentDescription = "Artwork for ${track.title}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = atm.textTertiary,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Screenshot 4 style Search Top Result card:
 * sleek dark rounded panel (no heavy border), thumbnail + song info + overflow menu,
 * and two equal-width pill buttons ("Play" solid white + "Save"/"Saved" dark outlined).
 */
@Composable
fun OnlineTopResultCard(
    track: OnlineTrack,
    isResolving: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    onPlay: () -> Unit,
    onToggleLike: () -> Unit,
    onAddToQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    var showMenu by remember { mutableStateOf(false) }
    val meta = buildList {
        add("Song")
        if (track.artist.isNotBlank()) add(track.artist)
        if (track.durationSeconds > 0L) add(TrackUtils.formatDuration(track.durationSeconds * 1000L))
        val plays = formatPlayCount(track.viewCount)
        if (plays.isNotBlank()) add(plays)
    }.joinToString(" · ")

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .clickable(enabled = !isResolving, onClick = onPlay)
            .padding(start = 14.dp, end = 6.dp, top = 14.dp, bottom = 14.dp)
            .testTag("online_top_result_card"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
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
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = atm.textTertiary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                if (isCurrent && isPlaying) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.48f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = "Playing",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.5.sp
                    ),
                    color = atm.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = atm.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.testTag("online_top_result_more")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More options for ${track.title}",
                        tint = atm.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    containerColor = LocalGlassTokens.current.modalFill
                ) {
                    DropdownMenuItem(
                        text = { Text("Add to Up Next", color = Color.White) },
                        leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, contentDescription = null, tint = Color.White) },
                        onClick = { showMenu = false; onAddToQueue() }
                    )
                    DropdownMenuItem(
                        text = { Text(if (isLiked) "Remove from liked" else "Save to liked", color = Color.White) },
                        leadingIcon = {
                            Icon(
                                if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = null,
                                tint = if (isLiked) LocalGlassTokens.current.accentCyan else Color.White
                            )
                        },
                        onClick = { showMenu = false; onToggleLike() }
                    )
                }
            }
        }

        val glassTokens = LocalGlassTokens.current
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onPlay,
                enabled = !isResolving,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = glassTokens.pillActiveFill,
                    contentColor = glassTokens.textPrimary
                ),
                border = BorderStroke(1.dp, glassTokens.activeRimTopColor),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("online_top_result_play")
            ) {
                if (isResolving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = glassTokens.accentCyan
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Play", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            }
            OutlinedButton(
                onClick = onToggleLike,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("online_top_result_save")
            ) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.PlaylistAddCheck else Icons.Rounded.PlaylistAdd,
                    contentDescription = null,
                    tint = if (isLiked) glassTokens.accentCyan else Color.White,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isLiked) "Saved" else "Save",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White
                )
            }
        }
    }
}

/**
 * Clean borderless square track tile for horizontal carousels (zero corner badge clutter).
 */
@Composable
fun OnlineSquareTrackCard(
    track: OnlineTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isResolving: Boolean,
    isLiked: Boolean,
    onToggleLike: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    Column(
        modifier = modifier
            .width(142.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = !isResolving, onClick = onClick)
            .testTag("online_card_${track.pageUrl.hashCode()}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.06f))
        ) {
            if (track.thumbnailUrl.isNotBlank()) {
                val ctx = androidx.compose.ui.platform.LocalContext.current
                val density = androidx.compose.ui.platform.LocalDensity.current
                val thumbPx = remember(density) { with(density) { 142.dp.roundToPx() } }
                val req = remember(track.thumbnailUrl, thumbPx) {
                    coil.request.ImageRequest.Builder(ctx)
                        .data(track.thumbnailUrl)
                        .size(thumbPx)
                        .memoryCacheKey("${track.thumbnailUrl}_$thumbPx")
                        .diskCacheKey(track.thumbnailUrl)
                        .crossfade(true)
                        .build()
                }
                AsyncImage(
                    model = req,
                    contentDescription = "Artwork for ${track.title}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = atm.textTertiary,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            if (isResolving || (isCurrent && isPlaying)) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isResolving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = "Playing",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (isCurrent) atm.primary else atm.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = track.artist.ifBlank { "YT Music" },
            style = MaterialTheme.typography.labelSmall,
            color = atm.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Clean borderless square playlist tile for horizontal carousels.
 */
@Composable
fun OnlinePlaylistCard(
    playlist: OnlinePlaylist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    Column(
        modifier = modifier
            .width(142.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag("online_playlist_${playlist.pageUrl.hashCode()}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.06f))
        ) {
            if (playlist.thumbnailUrl.isNotBlank()) {
                AsyncImage(
                    model = playlist.thumbnailUrl,
                    contentDescription = "Playlist cover for ${playlist.title}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QueueMusic,
                        contentDescription = null,
                        tint = atm.textSecondary,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = playlist.title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = atm.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val sub = buildList {
            if (playlist.creator.isNotBlank()) add(playlist.creator)
            if (playlist.trackCount > 0L) add("${playlist.trackCount} tracks")
        }.joinToString(" · ")
        Text(
            text = sub.ifBlank { "Playlist" },
            style = MaterialTheme.typography.labelSmall,
            color = atm.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Screenshot 4 style flat borderless playlist result row.
 */
@Composable
fun OnlinePlaylistRow(
    playlist: OnlinePlaylist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp)
            .testTag("online_playlist_row_${playlist.pageUrl.hashCode()}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            if (playlist.thumbnailUrl.isNotBlank()) {
                AsyncImage(
                    model = playlist.thumbnailUrl,
                    contentDescription = playlist.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.QueueMusic,
                    contentDescription = null,
                    tint = atm.textSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                ),
                color = atm.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(1.dp))
            val meta = buildList {
                add("Playlist")
                if (playlist.creator.isNotBlank()) add(playlist.creator)
                if (playlist.trackCount > 0L) add("${playlist.trackCount} tracks")
            }.joinToString(" · ")
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = atm.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Screenshot 1 & 4 style ultra-clean flat borderless track row:
 * NO card box, NO corner badges on artwork, crisp 2-line text, single trailing 3-dot menu.
 */
@Composable
fun OnlineTrackRow(
    track: OnlineTrack,
    isResolving: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean = false,
    showSongPrefix: Boolean = false,
    isSavedOffline: Boolean = false,
    isDownloading: Boolean = false,
    downloadProgress: Float = 0f,
    onDownloadClick: (() -> Unit)? = null,
    onToggleLike: (() -> Unit)? = null,
    onAddToQueue: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    var showMenu by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (isCurrent) Color.White.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(enabled = !isResolving, onClick = onClick)
            .padding(start = 2.dp, end = 0.dp, top = 6.dp, bottom = 6.dp)
            .testTag("online_track_row_${track.pageUrl.hashCode()}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            if (track.thumbnailUrl.isNotBlank()) {
                AsyncImage(
                    model = track.thumbnailUrl,
                    contentDescription = "Artwork for ${track.title}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = atm.textTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }
            if (isResolving) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.50f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                }
            } else if (isCurrent && isPlaying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Playing",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            val glassTokens = LocalGlassTokens.current
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    ).withGlassShadow(glassTokens),
                    color = if (isCurrent) atm.primary else glassTokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                OnlineSourceBadge(service = track.service)
            }
            Spacer(modifier = Modifier.height(1.dp))
            val plays = formatPlayCount(track.viewCount)
            val dur = if (track.durationSeconds > 0L) TrackUtils.formatDuration(track.durationSeconds * 1000L) else ""
            val suffix = buildList {
                if (plays.isNotBlank()) add(plays)
                if (dur.isNotBlank()) add(dur)
            }.joinToString(" · ")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (showSongPrefix) "Song · ${track.artist.ifBlank { "YT Music" }}" else track.artist.ifBlank { "YT Music" },
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp).withGlassShadow(glassTokens),
                    color = glassTokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (suffix.isNotBlank()) {
                    Text(
                        text = " · $suffix",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp).withGlassShadow(glassTokens),
                        color = glassTokens.textSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
        if (onDownloadClick != null) {
            IconButton(
                onClick = onDownloadClick,
                enabled = !isDownloading,
                modifier = Modifier.testTag("online_track_download_${track.pageUrl.hashCode()}")
            ) {
                when {
                    isDownloading -> CircularProgressIndicator(
                        progress = { downloadProgress.coerceIn(0.08f, 1f) },
                        color = atm.primary,
                        strokeWidth = 2.2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    isSavedOffline -> Icon(
                        imageVector = Icons.Rounded.DownloadDone,
                        contentDescription = "Saved offline",
                        tint = Color(0xFF4ADE80),
                        modifier = Modifier.size(20.dp)
                    )
                    else -> Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Save to internal memory",
                        tint = atm.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        Box {
            IconButton(
                onClick = { showMenu = true },
                modifier = Modifier.testTag("online_more_${track.pageUrl.hashCode()}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Options for ${track.title}",
                    tint = atm.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                containerColor = LocalGlassTokens.current.modalFill
            ) {
                DropdownMenuItem(
                    text = { Text("Add to Up Next", color = Color.White) },
                    leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, contentDescription = null, tint = Color.White) },
                    onClick = { showMenu = false; onAddToQueue() }
                )
                if (onToggleLike != null) {
                    DropdownMenuItem(
                        text = { Text(if (isLiked) "Remove from liked" else "Save to liked", color = Color.White) },
                        leadingIcon = {
                            Icon(
                                if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = null,
                                tint = if (isLiked) LocalGlassTokens.current.accentCyan else Color.White
                            )
                        },
                        onClick = { showMenu = false; onToggleLike() }
                    )
                }
            }
        }
    }
}

@Composable
fun OnlineStateCard(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(horizontal = 22.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = atm.textPrimary,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = atm.textPrimary,
            textAlign = TextAlign.Center
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = atm.textSecondary,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Clean, zero-overdraw song row for the redesigned "Trending songs for you" feed:
 * rounded square thumbnail, crisp title, artist & play count subtitle, subtle tapered
 * waveform glyph on the right, and a three-dot overflow menu.
 */
@Composable
fun OnlineTrendingCleanRow(
    track: OnlineTrack,
    isResolving: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean = false,
    onToggleLike: (() -> Unit)? = null,
    onAddToQueue: () -> Unit,
    onRemoveFromHistory: (() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showWaveform: Boolean = true,
    waveformWidthDp: androidx.compose.ui.unit.Dp = 56.dp
) {
    var showMenu by remember { mutableStateOf(false) }
    val plays = formatPlayCount(track.viewCount)
    val subtitle = buildList {
        add(track.artist.ifBlank { "YT Music" })
        if (plays.isNotBlank()) add(plays)
    }.joinToString(" · ")

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isCurrent) Color.White.copy(alpha = 0.06f) else Color.Transparent)
            .clickable(enabled = !isResolving, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp)
            .testTag("online_trending_row_${track.pageUrl.hashCode()}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.06f)),
            contentAlignment = Alignment.Center
        ) {
            if (track.thumbnailUrl.isNotBlank()) {
                val ctx = androidx.compose.ui.platform.LocalContext.current
                val density = androidx.compose.ui.platform.LocalDensity.current
                val thumbPx = remember(density) { with(density) { 48.dp.roundToPx() } }
                val req = remember(track.thumbnailUrl, thumbPx) {
                    coil.request.ImageRequest.Builder(ctx)
                        .data(track.thumbnailUrl)
                        .size(thumbPx)
                        .memoryCacheKey("${track.thumbnailUrl}_$thumbPx")
                        .diskCacheKey(track.thumbnailUrl)
                        .crossfade(true)
                        .build()
                }
                AsyncImage(
                    model = req,
                    contentDescription = "Artwork for ${track.title}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color(0xFF7D869B),
                    modifier = Modifier.size(20.dp)
                )
            }
            if (isResolving) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.52f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFF53D6C0)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.5.sp
                ),
                color = if (isCurrent) Color(0xFF8BE5D6) else Color(0xFFF3F6FA),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp
                ),
                color = Color(0xFF9EA6B8),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (showWaveform) {
            Spacer(modifier = Modifier.width(6.dp))
            MinimalWaveformGlyph(
                isPlaying = isPlaying,
                isActive = isCurrent,
                modifier = Modifier.width(waveformWidthDp)
            )
        }
        Box {
            IconButton(
                onClick = { showMenu = true },
                modifier = Modifier.testTag("online_trending_more_${track.pageUrl.hashCode()}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Options for ${track.title}",
                    tint = Color(0xFFA7B0C2),
                    modifier = Modifier.size(19.dp)
                )
            }
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                containerColor = LocalGlassTokens.current.modalFill
            ) {
                DropdownMenuItem(
                    text = { Text("Add to Up Next", color = Color.White) },
                    leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, contentDescription = null, tint = Color.White) },
                    onClick = { showMenu = false; onAddToQueue() }
                )
                if (onToggleLike != null) {
                    DropdownMenuItem(
                        text = { Text(if (isLiked) "Remove from liked" else "Save to liked", color = Color.White) },
                        leadingIcon = {
                            Icon(
                                if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = null,
                                tint = if (isLiked) LocalGlassTokens.current.accentCyan else Color.White
                            )
                        },
                        onClick = { showMenu = false; onToggleLike() }
                    )
                }
                if (onRemoveFromHistory != null) {
                    DropdownMenuItem(
                        text = { Text("Hide from recommendations", color = Color.White) },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.NotInterested,
                                contentDescription = null,
                                tint = Color(0xFFFF8A80)
                            )
                        },
                        onClick = { showMenu = false; onRemoveFromHistory() }
                    )
                }
            }
        }
    }
}

@Composable
internal fun OnlineMixMosaicCard(
    shelf: com.example.online.OnlineMixShelf,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalGlassTokens.current
    val shape = RoundedCornerShape(16.dp)
    val artworks = remember(shelf.tracks) {
        shelf.tracks
            .mapNotNull { it.thumbnailUrl.takeIf { url -> url.isNotBlank() } }
            .distinct()
            .take(4)
    }
    Column(
        modifier = modifier
            .width(156.dp)
            .clip(shape)
            .background(glass.tileFrameFill)
            .border(0.8.dp, glass.rimTopColor.copy(alpha = 0.24f), shape)
            .clickable(onClick = onClick)
            .padding(10.dp)
            .testTag("online_mix_mosaic_${shelf.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(11.dp))
                .background(Color(0xFF151922))
        ) {
            if (artworks.size >= 4) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        AsyncImage(
                            model = artworks[0],
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        AsyncImage(
                            model = artworks[1],
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        AsyncImage(
                            model = artworks[2],
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        AsyncImage(
                            model = artworks[3],
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }
            } else if (artworks.isNotEmpty()) {
                AsyncImage(
                    model = artworks.first(),
                    contentDescription = shelf.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.QueueMusic,
                    contentDescription = null,
                    tint = Color(0xFF6B778C),
                    modifier = Modifier
                        .size(40.dp)
                        .align(Alignment.Center)
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(0xB8090C12)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Open ${shelf.title}",
                    tint = Color(0xFF00E5FF),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = shelf.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                ),
                color = Color(0xFFF3F6FA),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = shelf.subtitle.ifBlank { "${shelf.tracks.size} tracks" },
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                color = Color(0xFF9EA6B8),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}


