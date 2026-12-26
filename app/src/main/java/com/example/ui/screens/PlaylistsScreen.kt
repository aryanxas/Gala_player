package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.PlaylistEntity
import com.example.data.local.TrackEntity
import com.example.ui.components.GalaMotion
import com.example.ui.components.TrackArtwork
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.crystalGlassRow
import com.example.ui.theme.crystalGlassSheet
import com.example.ui.theme.withGlassShadow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistsScreen(
    allLibraryTracks: List<TrackEntity>,
    userPlaylists: List<PlaylistEntity>,
    getTracksForPlaylist: (PlaylistEntity) -> List<TrackEntity>,
    currentTrack: TrackEntity?,
    isPlaying: Boolean,
    onPlayTrackList: (TrackEntity, List<TrackEntity>) -> Unit,
    onShufflePlaylist: (List<TrackEntity>) -> Unit,
    onCreatePlaylist: (String, String) -> Unit,
    onRenamePlaylist: (String, String, String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onAddTracksToPlaylist: (String, List<String>) -> Unit,
    onMoveTrackInPlaylist: (String, Int, Int) -> Unit,
    onRemoveFromPlaylist: (String, TrackEntity) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val glassTokens = LocalGlassTokens.current
    val manualPlaylists = remember(userPlaylists) { userPlaylists.filter { !it.isSmart } }

    var showCreateDialog by remember { mutableStateOf(false) }
    var openedPlaylistId by remember { mutableStateOf<String?>(null) }
    var playlistToRename by remember { mutableStateOf<PlaylistEntity?>(null) }
    var playlistToDelete by remember { mutableStateOf<PlaylistEntity?>(null) }
    var showAddSongsSheet by remember { mutableStateOf(false) }

    val openedPlaylist = remember(manualPlaylists, openedPlaylistId) {
        manualPlaylists.firstOrNull { it.id == openedPlaylistId }
    }

    AnimatedContent(
        targetState = openedPlaylist != null,
        transitionSpec = {
            GalaMotion.directionalTabTransition(forward = targetState)
        },
        label = "playlistsNav",
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) { isDetailOpen ->
        if (isDetailOpen && openedPlaylist != null) {
            val playlistTracks = getTracksForPlaylist(openedPlaylist)
            BackHandler {
                openedPlaylistId = null
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = contentPadding.calculateTopPadding() + 8.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { openedPlaylistId = null },
                        modifier = Modifier.testTag("playlist_detail_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to playlists",
                            tint = atm.textPrimary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = openedPlaylist.name,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = atm.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append("${playlistTracks.size} song${if (playlistTracks.size == 1) "" else "s"}")
                                if (openedPlaylist.description.isNotBlank()) {
                                    append(" · ${openedPlaylist.description}")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = atm.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { playlistToRename = openedPlaylist },
                        modifier = Modifier.testTag("playlist_rename_button")
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Rename playlist", tint = atm.textSecondary)
                    }
                    IconButton(
                        onClick = { playlistToDelete = openedPlaylist },
                        modifier = Modifier.testTag("playlist_detail_delete_button")
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete playlist", tint = atm.textSecondary)
                    }
                }

                // Action Row: Play all, Shuffle, Add songs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (playlistTracks.isNotEmpty()) {
                                onPlayTrackList(playlistTracks.first(), playlistTracks)
                            }
                        },
                        enabled = playlistTracks.isNotEmpty(),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = atm.primary,
                            contentColor = Color(0xFF04080C)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("playlist_play_all_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Play all", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { onShufflePlaylist(playlistTracks) },
                        enabled = playlistTracks.isNotEmpty(),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, atm.hairline),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("playlist_shuffle_button")
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle playlist", tint = atm.textPrimary, modifier = Modifier.size(18.dp))
                    }
                    OutlinedButton(
                        onClick = { showAddSongsSheet = true },
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, atm.primary.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("playlist_add_songs_button")
                    ) {
                        Icon(Icons.Rounded.LibraryAdd, contentDescription = null, tint = atm.primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Add songs", color = atm.primary, maxLines = 1)
                    }
                }

                // Tracks list with reorder and remove controls
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        bottom = contentPadding.calculateBottomPadding() + 20.dp,
                        start = 12.dp,
                        end = 12.dp,
                        top = 4.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (playlistTracks.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = atm.surfaceCard,
                                border = BorderStroke(0.8.dp, atm.hairline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 18.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.QueueMusic,
                                        contentDescription = null,
                                        tint = atm.primary,
                                        modifier = Modifier.size(38.dp)
                                    )
                                    Text(
                                        text = "This playlist is empty",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = atm.textPrimary
                                    )
                                    Text(
                                        text = "Tap Add songs to pick tracks from your library.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = atm.textSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Button(
                                        onClick = { showAddSongsSheet = true },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = atm.primary,
                                            contentColor = Color(0xFF04080C)
                                        ),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Add songs")
                                    }
                                }
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = playlistTracks,
                            key = { _, track -> track.fingerprint }
                        ) { index, track ->
                            val isCurrent = currentTrack?.fingerprint == track.fingerprint
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isCurrent) atm.primary.copy(alpha = 0.14f) else atm.surfaceCard.copy(alpha = 0.65f),
                                border = BorderStroke(
                                    width = if (isCurrent) 1.dp else 0.6.dp,
                                    color = if (isCurrent) atm.primary.copy(alpha = 0.55f) else atm.hairline.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPlayTrackList(track, playlistTracks) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TrackArtwork(
                                        albumId = track.albumId,
                                        title = track.title,
                                        cornerRadius = 9.dp,
                                        fingerprint = track.fingerprint,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = track.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (isCurrent) atm.primary else atm.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = track.artist,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = atm.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { onMoveTrackInPlaylist(openedPlaylist.id, index, index - 1) },
                                        enabled = index > 0
                                    ) {
                                        Icon(
                                            Icons.Rounded.ArrowUpward,
                                            contentDescription = "Move ${track.title} up",
                                            tint = if (index > 0) atm.textSecondary else atm.textTertiary.copy(alpha = 0.35f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onMoveTrackInPlaylist(openedPlaylist.id, index, index + 1) },
                                        enabled = index < playlistTracks.lastIndex
                                    ) {
                                        Icon(
                                            Icons.Rounded.ArrowDownward,
                                            contentDescription = "Move ${track.title} down",
                                            tint = if (index < playlistTracks.lastIndex) atm.textSecondary else atm.textTertiary.copy(alpha = 0.35f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRemoveFromPlaylist(openedPlaylist.id, track) }
                                    ) {
                                        Icon(
                                            Icons.Rounded.RemoveCircleOutline,
                                            contentDescription = "Remove ${track.title} from playlist",
                                            tint = atm.textTertiary,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Playlists list view
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = contentPadding.calculateTopPadding() + 8.dp,
                    bottom = contentPadding.calculateBottomPadding() + 20.dp,
                    start = 20.dp,
                    end = 20.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Playlists",
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold,
                                color = atm.textPrimary
                            )
                            Text(
                                text = if (manualPlaylists.isEmpty()) "Build your own song collections"
                                else "${manualPlaylists.size} playlist${if (manualPlaylists.size == 1) "" else "s"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = atm.textSecondary
                            )
                        }
                        Button(
                            onClick = { showCreateDialog = true },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = atm.primary,
                                contentColor = Color(0xFF04080C)
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("create_playlist_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("New", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                if (manualPlaylists.isEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(16.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .crystalGlassSheet(glassTokens, RoundedCornerShape(24.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 34.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(
                                                listOf(atm.primary.copy(alpha = 0.22f), atm.secondary.copy(alpha = 0.16f))
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.QueueMusic,
                                        contentDescription = null,
                                        tint = atm.primary,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                                Text(
                                    text = "No playlists yet",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = atm.textPrimary
                                )
                                Text(
                                    text = "Create playlists, add songs from your library, and reorder them anytime.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = atm.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Button(
                                    onClick = { showCreateDialog = true },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = atm.primary,
                                        contentColor = Color(0xFF04080C)
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("empty_create_playlist_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Create playlist")
                                }
                            }
                        }
                    }
                } else {
                    items(manualPlaylists, key = { it.id }) { pl ->
                        val list = getTracksForPlaylist(pl)
                        val coverTrack = list.firstOrNull()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize(animationSpec = GalaMotion.intSizeSpring())
                                .crystalGlassRow(glassTokens, RoundedCornerShape(20.dp))
                                .clickable { openedPlaylistId = pl.id }
                                .testTag("playlist_card_${pl.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (coverTrack != null) {
                                    TrackArtwork(
                                        albumId = coverTrack.albumId,
                                        title = pl.name,
                                        cornerRadius = 14.dp,
                                        fingerprint = coverTrack.fingerprint,
                                        modifier = Modifier.size(54.dp)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(atm.primary.copy(alpha = 0.22f), atm.secondary.copy(alpha = 0.16f))
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.QueueMusic,
                                            contentDescription = null,
                                            tint = atm.primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pl.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = atm.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append("${list.size} song${if (list.size == 1) "" else "s"}")
                                            if (pl.description.isNotBlank()) append(" · ${pl.description}")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = atm.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { playlistToRename = pl },
                                    modifier = Modifier.testTag("rename_playlist_${pl.id}")
                                ) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "Rename ${pl.name}",
                                        tint = atm.textTertiary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { playlistToDelete = pl },
                                    modifier = Modifier.testTag("delete_playlist_${pl.id}")
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Delete ${pl.name}",
                                        tint = atm.textTertiary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Create Playlist Dialog
    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill,
            title = { Text("New Playlist", color = atm.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Playlist name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("playlist_name_input")
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Description (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreatePlaylist(name, desc)
                            showCreateDialog = false
                        }
                    },
                    enabled = name.isNotBlank(),
                    modifier = Modifier.testTag("confirm_create_playlist_button")
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Rename Playlist Dialog
    playlistToRename?.let { pl ->
        var name by remember(pl.id) { mutableStateOf(pl.name) }
        var desc by remember(pl.id) { mutableStateOf(pl.description) }
        AlertDialog(
            onDismissRequest = { playlistToRename = null },
            containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill,
            title = { Text("Rename Playlist", color = atm.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Playlist name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Description (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onRenamePlaylist(pl.id, name, desc)
                            playlistToRename = null
                        }
                    },
                    enabled = name.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { playlistToRename = null }) { Text("Cancel") }
            }
        )
    }

    // Delete Confirmation Dialog
    playlistToDelete?.let { pl ->
        AlertDialog(
            onDismissRequest = { playlistToDelete = null },
            containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill,
            title = { Text("Delete \"${pl.name}\"?", color = atm.textPrimary) },
            text = {
                Text(
                    "This removes the playlist only. Your music files stay safely in your library.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = atm.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (openedPlaylistId == pl.id) openedPlaylistId = null
                        onDeletePlaylist(pl.id)
                        playlistToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { playlistToDelete = null }) { Text("Cancel") }
            }
        )
    }

    // Searchable Multi-Select Add Songs Bottom Sheet
    if (showAddSongsSheet && openedPlaylist != null) {
        val existingSet = remember(openedPlaylist.id, allLibraryTracks) {
            getTracksForPlaylist(openedPlaylist).map { it.fingerprint }.toSet()
        }
        var search by remember { mutableStateOf("") }
        var selected by remember { mutableStateOf(setOf<String>()) }
        val filtered = remember(allLibraryTracks, search) {
            val q = search.trim().lowercase()
            if (q.isEmpty()) allLibraryTracks
            else allLibraryTracks.filter {
                it.title.lowercase().contains(q) || it.artist.lowercase().contains(q)
            }
        }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        ModalBottomSheet(
            onDismissRequest = { showAddSongsSheet = false },
            sheetState = sheetState,
            containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill,
            contentColor = atm.textPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.78f)
                    .padding(horizontal = 18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Add songs to ${openedPlaylist.name}",
                        style = MaterialTheme.typography.titleLarge,
                        color = atm.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            onAddTracksToPlaylist(openedPlaylist.id, selected.toList())
                            showAddSongsSheet = false
                        },
                        enabled = selected.isNotEmpty(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = atm.primary,
                            contentColor = Color(0xFF04080C)
                        ),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(if (selected.isEmpty()) "Add" else "Add (${selected.size})")
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search songs or artists") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (filtered.isEmpty()) {
                        item {
                            Text(
                                text = "No matching songs found in your library.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = atm.textSecondary,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    } else {
                        items(filtered, key = { it.fingerprint }) { track ->
                            val alreadyAdded = track.fingerprint in existingSet
                            val isSelected = track.fingerprint in selected
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = !alreadyAdded) {
                                        selected = if (isSelected) selected - track.fingerprint
                                        else selected + track.fingerprint
                                    }
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TrackArtwork(
                                    albumId = track.albumId,
                                    title = track.title,
                                    cornerRadius = 8.dp,
                                    fingerprint = track.fingerprint,
                                    modifier = Modifier.size(42.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (alreadyAdded) atm.textTertiary else atm.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (alreadyAdded) "Already in playlist" else track.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (alreadyAdded) atm.primary.copy(alpha = 0.7f) else atm.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = when {
                                        alreadyAdded -> Icons.Rounded.CheckCircle
                                        isSelected -> Icons.Rounded.CheckCircle
                                        else -> Icons.Rounded.RadioButtonUnchecked
                                    },
                                    contentDescription = null,
                                    tint = when {
                                        alreadyAdded -> atm.primary.copy(alpha = 0.45f)
                                        isSelected -> atm.primary
                                        else -> atm.textTertiary
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
