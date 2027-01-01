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
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.OfflinePin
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.GalaApplication
import com.example.data.local.PlaylistEntity
import com.example.data.local.TrackEntity
import com.example.online.OnlineTrack
import com.example.online.SavedSongEntry
import com.example.online.SavedSongIdPolicy
import com.example.share.ActiveDownloadMetric
import com.example.share.ShareFormatCategory
import com.example.ui.components.ActiveShareDownloadsStrip
import com.example.ui.components.GalaMotion
import com.example.ui.components.NoMediaLoopVideo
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
    onlineRecentTracks: List<OnlineTrack> = emptyList(),
    onlineLikedTracks: List<OnlineTrack> = emptyList(),
    savedSongEntries: List<SavedSongEntry> = emptyList(),
    downloadingSongIds: Set<String> = emptySet(),
    downloadProgressById: Map<String, Float> = emptyMap(),
    downloadMetricsById: Map<String, ActiveDownloadMetric> = emptyMap(),
    isPreloadingSongs: Boolean = false,
    preloadStatus: String? = null,
    preloadFullCount: Int = 0,
    activeOnlineStreamPageUrl: String? = null,
    onPlayOnlineTrack: (OnlineTrack, List<OnlineTrack>) -> Unit = { _, _ -> },
    onDownloadOnlineTrack: (OnlineTrack) -> Unit = {},
    onRemoveSavedSong: (String) -> Unit = {},
    onSaveSongById: (String) -> Unit = {},
    onSelectPreloadFullCount: (Int) -> Unit = {},
    onPreloadSongsFully: (List<OnlineTrack>, Int) -> Unit = { _, _ -> },
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val shareDownloadManager = remember(context) {
        (context.applicationContext as? GalaApplication)?.shareMediaDownloadManager
    }
    val allShareTasks = shareDownloadManager?.tasks?.collectAsStateWithLifecycle()?.value.orEmpty()
    val musicShareTasks = remember(allShareTasks) {
        allShareTasks.filter { it.category == ShareFormatCategory.MUSIC }
    }
    val atm = LocalGalaAtmosphere.current
    val glassTokens = LocalGlassTokens.current
    val manualPlaylists = remember(userPlaylists) { userPlaylists.filter { !it.isSmart } }

    val playedSongs = remember(onlineRecentTracks, allLibraryTracks) {
        buildPlayedSongsList(onlineRecent = onlineRecentTracks, localTracks = allLibraryTracks, limit = 10)
    }
    val likedSongs = remember(onlineLikedTracks, allLibraryTracks) {
        buildLikedSongsList(onlineLiked = onlineLikedTracks, localTracks = allLibraryTracks)
    }
    val savedSongItems = remember(savedSongEntries) {
        savedSongEntries.map { PlaylistSongItem.Online(it.toOnlineTrack()) }
    }
    val savedById = remember(savedSongEntries) {
        savedSongEntries.associateBy { it.trackId }
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var showAddByIdDialog by remember { mutableStateOf(false) }
    var entryToRemoveOffline by remember { mutableStateOf<SavedSongEntry?>(null) }
    var openedPlaylistId by remember { mutableStateOf<String?>(null) }
    var openedPinnedKind by remember { mutableStateOf<PinnedPlaylistKind?>(null) }
    var playlistToRename by remember { mutableStateOf<PlaylistEntity?>(null) }
    var playlistToDelete by remember { mutableStateOf<PlaylistEntity?>(null) }
    var showAddSongsSheet by remember { mutableStateOf(false) }

    val openedPlaylist = remember(manualPlaylists, openedPlaylistId) {
        manualPlaylists.firstOrNull { it.id == openedPlaylistId }
    }

    val playlistTracksById = remember(manualPlaylists, allLibraryTracks, getTracksForPlaylist) {
        manualPlaylists.associate { pl -> pl.id to getTracksForPlaylist(pl) }
    }

    val hasDetailOpen = openedPlaylist != null || openedPinnedKind != null

    AnimatedContent(
        targetState = hasDetailOpen,
        transitionSpec = {
            GalaMotion.subviewSlideTransition(forward = targetState)
        },
        label = "playlistsNav",
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) { isDetailOpen ->
        if (isDetailOpen && openedPinnedKind != null) {
            val pinnedKind = openedPinnedKind!!
            val items = when (pinnedKind) {
                PinnedPlaylistKind.PLAYED_SONGS -> playedSongs
                PinnedPlaylistKind.LIKED_SONGS -> likedSongs
                PinnedPlaylistKind.SAVED_OFFLINE -> savedSongItems
            }
            val onlineTracksInList = remember(items) {
                items.filterIsInstance<PlaylistSongItem.Online>().map { it.track }
            }
            val localTracksInList = remember(items) {
                items.filterIsInstance<PlaylistSongItem.Local>().map { it.track }
            }
            val savedBytesInList = remember(onlineTracksInList, savedById) {
                onlineTracksInList.mapNotNull { savedById[SavedSongIdPolicy.stableTrackId(it.pageUrl)]?.sizeBytes }.sum()
            }
            val savedCountInList = remember(onlineTracksInList, savedById) {
                onlineTracksInList.count { savedById.containsKey(SavedSongIdPolicy.stableTrackId(it.pageUrl)) }
            }

            BackHandler {
                openedPinnedKind = null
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
                        onClick = { openedPinnedKind = null },
                        modifier = Modifier.testTag("pinned_playlist_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to playlists",
                            tint = atm.textPrimary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pinnedKind.title,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = atm.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append("${items.size} song${if (items.size == 1) "" else "s"}")
                                if (pinnedKind == PinnedPlaylistKind.PLAYED_SONGS) append(" · last 10")
                                if (savedBytesInList > 0L) append(" · ${formatBytesMb(savedBytesInList)} saved")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = atm.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { showAddByIdDialog = true },
                        modifier = Modifier.testTag("playlist_add_by_id_icon_button")
                    ) {
                        Icon(
                            Icons.Rounded.AddLink,
                            contentDescription = "Add song by ID",
                            tint = atm.primary
                        )
                    }
                }

                // Action Row: Play all, Shuffle, Add by ID
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val first = items.firstOrNull() ?: return@Button
                            when (first) {
                                is PlaylistSongItem.Online -> onPlayOnlineTrack(first.track, onlineTracksInList)
                                is PlaylistSongItem.Local -> onPlayTrackList(first.track, localTracksInList)
                            }
                        },
                        enabled = items.isNotEmpty(),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = atm.primary,
                            contentColor = Color(0xFF04080C)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pinned_play_all_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Play all", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            if (localTracksInList.isNotEmpty() && onlineTracksInList.isEmpty()) {
                                onShufflePlaylist(localTracksInList)
                            } else if (onlineTracksInList.isNotEmpty()) {
                                val shuffled = onlineTracksInList.shuffled()
                                onPlayOnlineTrack(shuffled.first(), shuffled)
                            }
                        },
                        enabled = items.isNotEmpty(),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, atm.hairline),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("pinned_shuffle_button")
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle playlist", tint = atm.textPrimary, modifier = Modifier.size(18.dp))
                    }
                    OutlinedButton(
                        onClick = { showAddByIdDialog = true },
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, atm.primary.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("playlist_add_by_id_button")
                    ) {
                        Icon(Icons.Rounded.AddLink, contentDescription = null, tint = atm.primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Add ID", color = atm.primary, maxLines = 1)
                    }
                }

                // Compact 4-stop preload slider right inside the playlist top area
                if (pinnedKind != PinnedPlaylistKind.SAVED_OFFLINE) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        PlaylistTopBarPreloadSlider(
                            preloadCount = preloadFullCount,
                            savedCount = savedCountInList,
                            isPreloading = isPreloadingSongs,
                            preloadStatus = preloadStatus,
                            onSelectPreloadCount = onSelectPreloadFullCount,
                            onPreloadNow = {
                                onPreloadSongsFully(onlineTracksInList, preloadFullCount)
                            }
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        bottom = contentPadding.calculateBottomPadding() + 20.dp,
                        start = 12.dp,
                        end = 12.dp,
                        top = 6.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (items.isEmpty()) {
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
                                        text = when (pinnedKind) {
                                            PinnedPlaylistKind.PLAYED_SONGS -> "No played songs yet"
                                            PinnedPlaylistKind.LIKED_SONGS -> "No liked songs yet"
                                            PinnedPlaylistKind.SAVED_OFFLINE -> "No saved songs yet"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = atm.textPrimary
                                    )
                                    Text(
                                        text = "Tap any song to play, or use Add ID to download a song straight into internal memory.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = atm.textSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        items(
                            items = items,
                            key = { it.stableKey }
                        ) { songItem ->
                            val onlineTrack = (songItem as? PlaylistSongItem.Online)?.track
                            val stableId = onlineTrack?.let { SavedSongIdPolicy.stableTrackId(it.pageUrl) }
                            val savedEntry = stableId?.let { savedById[it] }
                            val isCurrent = when (songItem) {
                                is PlaylistSongItem.Online -> activeOnlineStreamPageUrl == songItem.track.pageUrl
                                is PlaylistSongItem.Local -> currentTrack?.fingerprint == songItem.track.fingerprint
                            }
                            PlaylistSongRow(
                                item = songItem,
                                isCurrent = isCurrent,
                                isSavedInMemory = savedEntry != null,
                                isDownloading = stableId != null && stableId in downloadingSongIds,
                                downloadProgress = stableId?.let { downloadProgressById[it] } ?: 0f,
                                downloadMetric = stableId?.let { downloadMetricsById[it] },
                                onPlay = {
                                    when (songItem) {
                                        is PlaylistSongItem.Online -> onPlayOnlineTrack(songItem.track, onlineTracksInList)
                                        is PlaylistSongItem.Local -> onPlayTrackList(songItem.track, localTracksInList)
                                    }
                                },
                                onDownloadOrRemove = {
                                    if (onlineTrack != null) {
                                        if (savedEntry != null) {
                                            entryToRemoveOffline = savedEntry
                                        } else {
                                            onDownloadOnlineTrack(onlineTrack)
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        } else if (isDetailOpen && openedPlaylist != null) {
            val playlistTracks = playlistTracksById[openedPlaylist.id].orEmpty()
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
                                        onClick = {},
                                        enabled = false
                                    ) {
                                        Icon(
                                            Icons.Rounded.OfflinePin,
                                            contentDescription = "Stored on device",
                                            tint = Color(0xFF4ADE80).copy(alpha = 0.85f),
                                            modifier = Modifier.size(19.dp)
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
                        IconButton(
                            onClick = { showAddByIdDialog = true },
                            modifier = Modifier.testTag("playlists_root_add_by_id_button")
                        ) {
                            Icon(
                                Icons.Rounded.AddLink,
                                contentDescription = "Save song by ID",
                                tint = atm.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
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

                // Compact 4-stop preload slider cleanly at the top bar area
                item(key = "playlists_top_bar_preload_slider") {
                    val playedOnline = remember(playedSongs) {
                        playedSongs.filterIsInstance<PlaylistSongItem.Online>().map { it.track }
                    }
                    PlaylistTopBarPreloadSlider(
                        preloadCount = preloadFullCount,
                        savedCount = savedSongEntries.size,
                        isPreloading = isPreloadingSongs,
                        preloadStatus = preloadStatus,
                        onSelectPreloadCount = onSelectPreloadFullCount,
                        onPreloadNow = {
                            onPreloadSongsFully(playedOnline, preloadFullCount)
                        }
                    )
                }

                if (musicShareTasks.isNotEmpty()) {
                    item(key = "playlists_music_share_downloads") {
                        ActiveShareDownloadsStrip(
                            tasks = musicShareTasks,
                            accentColor = atm.primary,
                            onDismissTask = { id -> shareDownloadManager?.dismissTask(id) }
                        )
                    }
                }

                // Pinned quick-access smart playlists at the very top
                item(key = "pinned_played_songs_card") {
                    val savedPlayedCount = remember(playedSongs, savedById) {
                        playedSongs.filterIsInstance<PlaylistSongItem.Online>()
                            .count { savedById.containsKey(SavedSongIdPolicy.stableTrackId(it.track.pageUrl)) }
                    }
                    PinnedPlaylistCard(
                        kind = PinnedPlaylistKind.PLAYED_SONGS,
                        subtitle = if (playedSongs.isEmpty()) {
                            "Saves your last 10 played songs"
                        } else {
                            buildString {
                                append("Last ${playedSongs.size} of 10 played")
                                if (savedPlayedCount > 0) append(" · $savedPlayedCount saved")
                            }
                        },
                        badgeText = if (playedSongs.isNotEmpty()) "${playedSongs.size}/10" else null,
                        onClick = { openedPinnedKind = PinnedPlaylistKind.PLAYED_SONGS }
                    )
                }

                item(key = "pinned_liked_songs_card") {
                    val savedLikedCount = remember(likedSongs, savedById) {
                        likedSongs.filterIsInstance<PlaylistSongItem.Online>()
                            .count { savedById.containsKey(SavedSongIdPolicy.stableTrackId(it.track.pageUrl)) }
                    }
                    PinnedPlaylistCard(
                        kind = PinnedPlaylistKind.LIKED_SONGS,
                        subtitle = if (likedSongs.isEmpty()) {
                            "Your favorite & liked songs in one place"
                        } else {
                            buildString {
                                append("${likedSongs.size} liked song${if (likedSongs.size == 1) "" else "s"}")
                                if (savedLikedCount > 0) append(" · $savedLikedCount saved")
                            }
                        },
                        badgeText = if (likedSongs.isNotEmpty()) "${likedSongs.size}" else null,
                        onClick = { openedPinnedKind = PinnedPlaylistKind.LIKED_SONGS }
                    )
                }

                item(key = "pinned_saved_songs_card") {
                    val totalSavedBytes = remember(savedSongEntries) {
                        savedSongEntries.sumOf { it.sizeBytes.coerceAtLeast(0L) }
                    }
                    PinnedPlaylistCard(
                        kind = PinnedPlaylistKind.SAVED_OFFLINE,
                        subtitle = if (savedSongEntries.isEmpty()) {
                            "Tap download on any song or add by ID"
                        } else {
                            "${savedSongEntries.size} offline song${if (savedSongEntries.size == 1) "" else "s"} · ${formatBytesMb(totalSavedBytes)}"
                        },
                        badgeText = if (savedSongEntries.isNotEmpty()) "${savedSongEntries.size}" else "ID",
                        onClick = { openedPinnedKind = PinnedPlaylistKind.SAVED_OFFLINE }
                    )
                }

                item(key = "your_playlists_section_header") {
                    Text(
                        text = "YOUR PLAYLISTS",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = atm.textTertiary,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }

                if (manualPlaylists.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .crystalGlassSheet(glassTokens, RoundedCornerShape(24.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 26.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                NoMediaLoopVideo(
                                    height = 140.dp,
                                    cornerRadius = 20.dp
                                )
                                Text(
                                    text = "No custom playlists yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = atm.textPrimary
                                )
                                Text(
                                    text = "Create your own playlists to group and reorder songs anytime.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = atm.textSecondary,
                                    textAlign = TextAlign.Center
                                )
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
                        val list = playlistTracksById[pl.id].orEmpty()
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

    // Add song by YouTube ID or URL dialog
    if (showAddByIdDialog) {
        AddSongByIdDialog(
            onSaveById = onSaveSongById,
            onDismiss = { showAddByIdDialog = false }
        )
    }

    // Confirm remove saved offline song dialog
    entryToRemoveOffline?.let { entry ->
        RemoveSavedSongDialog(
            entry = entry,
            onConfirmRemove = { onRemoveSavedSong(entry.trackId) },
            onDismiss = { entryToRemoveOffline = null }
        )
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
        val existingSet = remember(openedPlaylist.id, playlistTracksById) {
            playlistTracksById[openedPlaylist.id].orEmpty().map { it.fingerprint }.toSet()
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
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                NoMediaLoopVideo(height = 160.dp, cornerRadius = 20.dp)
                                Text(
                                    text = "No matching songs found in your library.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = atm.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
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
