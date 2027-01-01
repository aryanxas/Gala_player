package com.example.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.example.share.ActiveDownloadMetric
import com.example.share.DownloadTelemetryPolicy
import com.example.ui.components.PreloadStopSlider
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.TrackEntity
import com.example.model.TrackUtils
import com.example.online.OnlineTrack
import com.example.online.SavedSongEntry
import com.example.online.SavedSongIdPolicy
import com.example.ui.components.TrackArtwork
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.crystalGlassRow
import java.util.Locale

enum class PinnedPlaylistKind(val title: String) {
    PLAYED_SONGS("Played Songs"),
    LIKED_SONGS("Liked Songs"),
    SAVED_OFFLINE("Saved in Memory")
}

sealed interface PlaylistSongItem {
    val stableKey: String
    val title: String
    val artist: String
    val durationMs: Long

    data class Online(val track: OnlineTrack) : PlaylistSongItem {
        override val stableKey: String = "online_${SavedSongIdPolicy.stableTrackId(track.pageUrl)}"
        override val title: String = track.title
        override val artist: String = track.artist
        override val durationMs: Long = track.durationSeconds * 1000L
    }

    data class Local(val track: TrackEntity) : PlaylistSongItem {
        override val stableKey: String = "local_${track.fingerprint}"
        override val title: String = track.title
        override val artist: String = track.artist
        override val durationMs: Long = track.durationMs
    }
}

/**
 * Merges online recent tracks and local tracks with `lastPlayedMs > 0`, deduplicated and capped at [limit].
 */
fun buildPlayedSongsList(
    onlineRecent: List<OnlineTrack>,
    localTracks: List<TrackEntity>,
    limit: Int = 10
): List<PlaylistSongItem> {
    val onlineItems = onlineRecent.map { PlaylistSongItem.Online(it) }
    val localItems = localTracks
        .filter { it.lastPlayedMs > 0L }
        .sortedByDescending { it.lastPlayedMs }
        .map { PlaylistSongItem.Local(it) }

    val seenTitleArtist = HashSet<String>()
    val result = ArrayList<PlaylistSongItem>(limit)
    // Prefer online recents order first, then fill with local recents (or interleave via simple dedupe)
    for (item in onlineItems) {
        if (result.size >= limit) break
        val key = "${item.title.trim().lowercase()}|${item.artist.trim().lowercase()}"
        if (seenTitleArtist.add(key)) result.add(item)
    }
    for (item in localItems) {
        if (result.size >= limit) break
        val key = "${item.title.trim().lowercase()}|${item.artist.trim().lowercase()}"
        if (seenTitleArtist.add(key)) result.add(item)
    }
    return result.take(limit)
}

fun buildLikedSongsList(
    onlineLiked: List<OnlineTrack>,
    localTracks: List<TrackEntity>
): List<PlaylistSongItem> {
    val seen = HashSet<String>()
    val out = ArrayList<PlaylistSongItem>()
    for (t in onlineLiked) {
        val key = "o:${SavedSongIdPolicy.stableTrackId(t.pageUrl)}"
        if (seen.add(key)) out.add(PlaylistSongItem.Online(t))
    }
    for (t in localTracks.filter { it.isFavorite }) {
        val key = "l:${t.fingerprint}"
        if (seen.add(key)) out.add(PlaylistSongItem.Local(t))
    }
    return out
}

fun formatBytesMb(bytes: Long): String {
    val mb = bytes / (1024f * 1024f)
    return if (mb >= 100f) String.format(Locale.US, "%.0f MB", mb)
    else String.format(Locale.US, "%.1f MB", mb)
}

@Composable
fun PinnedPlaylistCard(
    kind: PinnedPlaylistKind,
    subtitle: String,
    badgeText: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val glassTokens = LocalGlassTokens.current
    val (icon: ImageVector, gradientColors: List<Color>, tint: Color) = when (kind) {
        PinnedPlaylistKind.PLAYED_SONGS -> Triple(
            Icons.Rounded.History,
            listOf(Color(0xFFFFB74D).copy(alpha = 0.28f), atm.primary.copy(alpha = 0.18f)),
            Color(0xFFFFCA68)
        )
        PinnedPlaylistKind.LIKED_SONGS -> Triple(
            Icons.Rounded.Favorite,
            listOf(Color(0xFFFF5C8A).copy(alpha = 0.30f), Color(0xFFB388FF).copy(alpha = 0.18f)),
            Color(0xFFFF789E)
        )
        PinnedPlaylistKind.SAVED_OFFLINE -> Triple(
            Icons.Rounded.SaveAlt,
            listOf(Color(0xFF34D399).copy(alpha = 0.28f), atm.secondary.copy(alpha = 0.18f)),
            Color(0xFF4ADE80)
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .crystalGlassRow(glassTokens, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("pinned_playlist_${kind.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.linearGradient(gradientColors)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = kind.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = atm.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = CircleShape,
                        color = atm.primary.copy(alpha = 0.16f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = "Pinned",
                                tint = atm.primary,
                                modifier = Modifier.size(10.dp)
                            )
                            Text(
                                text = "Pinned",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                fontWeight = FontWeight.SemiBold,
                                color = atm.primary
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = atm.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!badgeText.isNullOrBlank()) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.10f),
                    border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.16f))
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = atm.textPrimary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

/**
 * Sleek compact 15-stop preload slider (Off · 1..15) designed to sit cleanly at the top bar
 * of Playlists without cluttering the list below.
 */
@Composable
fun PlaylistTopBarPreloadSlider(
    preloadCount: Int,
    savedCount: Int,
    isPreloading: Boolean,
    preloadStatus: String?,
    onSelectPreloadCount: (Int) -> Unit,
    onPreloadNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val stopLabel = DownloadTelemetryPolicy.preloadStopLabel(preloadCount)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = atm.surfaceCard.copy(alpha = 0.72f),
        border = BorderStroke(0.7.dp, atm.hairline.copy(alpha = 0.75f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("playlist_top_preload_slider_bar")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (preloadCount > 0) "Preload: $stopLabel · 50%" else "Preload: Off",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = if (preloadCount > 0) atm.primary else atm.textPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
                val info = preloadStatus ?: if (savedCount > 0) "$savedCount saved" else "Next songs audio"
                Text(
                    text = info,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isPreloading) atm.primary else atm.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (preloadCount > 0) {
                    TextButton(
                        onClick = onPreloadNow,
                        enabled = !isPreloading,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("preload_now_button")
                    ) {
                        if (isPreloading) {
                            CircularProgressIndicator(
                                color = atm.primary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp)
                            )
                        } else {
                            Text(
                                text = "Save $preloadCount",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = atm.primary
                            )
                        }
                    }
                }
            }
            PreloadStopSlider(
                preloadCount = preloadCount,
                onSelectPreloadCount = onSelectPreloadCount,
                accentColor = atm.primary,
                testTag = "playlist_preload_15stop_slider"
            )
        }
    }
}

@Composable
fun PlaylistSongRow(
    item: PlaylistSongItem,
    isCurrent: Boolean,
    isSavedInMemory: Boolean,
    isDownloading: Boolean,
    downloadProgress: Float,
    downloadMetric: ActiveDownloadMetric? = null,
    onPlay: () -> Unit,
    onDownloadOrRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isCurrent) atm.primary.copy(alpha = 0.14f) else atm.surfaceCard.copy(alpha = 0.65f),
        border = BorderStroke(
            width = if (isCurrent) 1.dp else 0.6.dp,
            color = if (isCurrent) atm.primary.copy(alpha = 0.55f) else atm.hairline.copy(alpha = 0.6f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (item) {
                is PlaylistSongItem.Online -> {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(Color.White.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (item.track.thumbnailUrl.isNotBlank()) {
                            AsyncImage(
                                model = item.track.thumbnailUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = atm.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                is PlaylistSongItem.Local -> {
                    TrackArtwork(
                        albumId = item.track.albumId,
                        title = item.title,
                        cornerRadius = 9.dp,
                        fingerprint = item.track.fingerprint,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isCurrent) atm.primary else atm.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = if (isDownloading) {
                    val pct = ((downloadMetric?.progress ?: downloadProgress) * 100f).toInt().coerceIn(0, 100)
                    val telemetry = downloadMetric?.let {
                        DownloadTelemetryPolicy.formatSpeedAndEta(it.speedBytesPerSec, it.etaSeconds)
                    }.orEmpty()
                    buildString {
                        append("Saving $pct%")
                        if (telemetry.isNotBlank()) append(" · $telemetry")
                    }
                } else {
                    buildString {
                        append(item.artist.ifBlank { "Unknown" })
                        if (item.durationMs > 0L) append(" · ${TrackUtils.formatDuration(item.durationMs)}")
                        if (item is PlaylistSongItem.Online && isSavedInMemory) append(" · Saved")
                    }
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        isDownloading -> atm.primary
                        isSavedInMemory && item is PlaylistSongItem.Online -> Color(0xFF4ADE80)
                        else -> atm.textSecondary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isDownloading) {
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { (downloadMetric?.progress ?: downloadProgress).coerceIn(0.04f, 1f) },
                        color = atm.primary,
                        trackColor = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(50))
                    )
                }
            }
            when (item) {
                is PlaylistSongItem.Online -> {
                    IconButton(
                        onClick = onDownloadOrRemove,
                        enabled = !isDownloading,
                        modifier = Modifier.testTag("song_download_${item.stableKey}")
                    ) {
                        when {
                            isDownloading -> {
                                CircularProgressIndicator(
                                    progress = { downloadProgress.coerceIn(0.08f, 1f) },
                                    color = atm.primary,
                                    strokeWidth = 2.4.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            isSavedInMemory -> {
                                Icon(
                                    imageVector = Icons.Rounded.DownloadDone,
                                    contentDescription = "Saved in internal memory — tap to remove",
                                    tint = Color(0xFF4ADE80),
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            else -> {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "Save ${item.title} to internal memory",
                                    tint = atm.textSecondary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                }
                is PlaylistSongItem.Local -> {
                    IconButton(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier.testTag("song_local_saved_${item.stableKey}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OfflinePin,
                            contentDescription = "Stored on device",
                            tint = Color(0xFF4ADE80).copy(alpha = 0.85f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AddSongByIdDialog(
    onSaveById: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    var input by remember { mutableStateOf("") }
    val valid = remember(input) { SavedSongIdPolicy.normalizeInputToUrl(input) != null }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocalGlassTokens.current.modalFill,
        icon = {
            Icon(
                imageVector = Icons.Rounded.AddLink,
                contentDescription = null,
                tint = atm.primary
            )
        },
        title = { Text("Save song by ID", color = atm.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Paste a YouTube video ID (like -YlmnPh-6rE) or full song link to download it into app memory for offline playback.",
                    style = MaterialTheme.typography.bodySmall,
                    color = atm.textSecondary
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("Song ID or URL") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_song_by_id_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (valid) {
                        onSaveById(input.trim())
                        onDismiss()
                    }
                },
                enabled = valid,
                modifier = Modifier.testTag("confirm_add_song_by_id_button")
            ) { Text("Download") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun RemoveSavedSongDialog(
    entry: SavedSongEntry,
    onConfirmRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocalGlassTokens.current.modalFill,
        title = { Text("Remove saved copy?", color = atm.textPrimary) },
        text = {
            Text(
                text = "Delete \"${entry.title}\" (${formatBytesMb(entry.sizeBytes)}) from internal app memory?",
                style = MaterialTheme.typography.bodyMedium,
                color = atm.textSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirmRemove()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) { Text("Remove") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
