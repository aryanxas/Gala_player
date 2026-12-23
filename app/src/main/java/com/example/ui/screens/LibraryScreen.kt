package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.TrackEntity
import com.example.data.repository.AnalysisProgress
import com.example.data.youtube.LibrarySearchFilter
import com.example.data.youtube.YouTubeTrack
import com.example.model.SortOption
import com.example.ui.components.EmptyLibraryHero
import com.example.ui.components.GalaMotion
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackRowItem
import com.example.ui.components.VinylPullToRefreshContainer
import com.example.ui.components.YouTubeResultRow
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.activeOutline
import com.example.ui.theme.isBorderless
import com.example.ui.theme.trackBackground
import com.example.ui.viewmodel.YouTubeSearchState

private enum class LibraryTab(val label: String) {
    SONGS("Songs"),
    BPM("BPM"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    FOLDERS("Folders")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    allTracks: List<TrackEntity>,
    filteredTracks: List<TrackEntity>,
    currentTrack: TrackEntity?,
    isPlaying: Boolean,
    isScanning: Boolean,
    searchQuery: String,
    sortOption: SortOption,
    bpmFilterRange: IntRange?,
    analysisProgress: AnalysisProgress,
    onSearchChange: (String) -> Unit,
    onSortChange: (SortOption) -> Unit,
    onBpmFilterChange: (IntRange?) -> Unit,
    onScanDevice: () -> Unit,
    onImportFiles: () -> Unit,
    onStartAnalysis: (Boolean) -> Unit,
    onPauseAnalysis: () -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onTrackMore: (TrackEntity) -> Unit,
    onOpenStudio: () -> Unit = {},
    searchFilter: LibrarySearchFilter = LibrarySearchFilter.ALL,
    youtubeSearchState: YouTubeSearchState = YouTubeSearchState.Idle,
    currentYouTubeVideoId: String? = null,
    isYouTubePlaying: Boolean = false,
    onSearchFilterChange: (LibrarySearchFilter) -> Unit = {},
    onYouTubeSearchSubmit: () -> Unit = {},
    onYouTubeLoadMore: () -> Unit = {},
    onPlayYouTubeTrack: (YouTubeTrack, List<YouTubeTrack>) -> Unit = { _, _ -> },
    onPlayYouTubeNext: (YouTubeTrack) -> Unit = {},
    onAddYouTubeToQueue: (YouTubeTrack) -> Unit = {},
    onSaveYouTubeApiKey: (String) -> Unit = {},
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    var activeTab by remember { mutableStateOf(LibraryTab.SONGS) }
    var showSortSheet by remember { mutableStateOf(false) }
    var showYouTubeKeyDialog by remember { mutableStateOf(false) }
    var youtubeKeyInput by remember { mutableStateOf("") }
    var showKeyText by remember { mutableStateOf(false) }

    val pendingCount = remember(allTracks) { allTracks.count { it.bpm == null } }
    val bpmGroups = remember(filteredTracks) {
        listOf(
            "Slow & Calm (< 95 BPM)" to filteredTracks.filter { (it.bpm ?: 0) in 1..94 }.sortedBy { it.bpm },
            "Warm Groove (95–120 BPM)" to filteredTracks.filter { (it.bpm ?: 0) in 95..120 }.sortedBy { it.bpm },
            "High Energy (121–145 BPM)" to filteredTracks.filter { (it.bpm ?: 0) in 121..145 }.sortedBy { it.bpm },
            "Sprint & Peak (146+ BPM)" to filteredTracks.filter { (it.bpm ?: 0) >= 146 }.sortedBy { it.bpm },
            "Not Yet Analyzed" to filteredTracks.filter { it.bpm == null }
        ).filter { it.second.isNotEmpty() }
    }
    val groupedAlbums = remember(filteredTracks) {
        filteredTracks.groupBy { it.album }.entries.sortedBy { it.key.lowercase() }
    }
    val groupedArtists = remember(filteredTracks) {
        filteredTracks.groupBy { it.artist }.entries.sortedBy { it.key.lowercase() }
    }
    val groupedFolders = remember(filteredTracks) {
        filteredTracks.groupBy { it.folderName }.entries.sortedBy { it.key.lowercase() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding() + 8.dp)
    ) {
        // Pinned Library Header (no physical refresh button — pull down reveals 33 RPM vinyl)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(atm.backgroundTop.copy(alpha = 0.96f))
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Library",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = atm.textPrimary,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onImportFiles,
                modifier = Modifier.testTag("library_import_button")
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = "Pick audio files", tint = atm.textPrimary, modifier = Modifier.size(22.dp))
            }
            IconButton(
                onClick = { showSortSheet = true },
                modifier = Modifier.testTag("library_sort_button")
            ) {
                Icon(Icons.Rounded.Sort, contentDescription = "Sort tracks", tint = atm.textPrimary, modifier = Modifier.size(22.dp))
            }
            IconButton(
                onClick = onOpenStudio,
                modifier = Modifier.testTag("library_studio_button")
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = "Open Studio & Sync", tint = atm.textPrimary, modifier = Modifier.size(22.dp))
            }
        }

        // Search input (always accessible for both Local & YouTube search)
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = {
                Text(
                    "Search songs, artists, albums or YouTube…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = atm.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = atm.textSecondary) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchChange("") },
                        modifier = Modifier.testTag("library_search_clear")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = atm.textSecondary)
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onYouTubeSearchSubmit() }),
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = atm.surfaceCard,
                unfocusedContainerColor = atm.surfaceCard,
                focusedBorderColor = atm.primary.copy(alpha = 0.65f),
                unfocusedBorderColor = atm.hairline,
                focusedTextColor = atm.textPrimary,
                unfocusedTextColor = atm.textPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp)
                .testTag("library_search_input")
        )

        // Search Scope Filter Pills: ALL | MY SONGS | YOUTUBE
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(LibrarySearchFilter.entries) { filter ->
                val selected = searchFilter == filter
                FilterChip(
                    selected = selected,
                    onClick = { onSearchFilterChange(filter) },
                    label = {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    leadingIcon = if (filter == LibrarySearchFilter.YOUTUBE) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.SmartDisplay,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (selected) atm.primary else atm.textSecondary
                            )
                        }
                    } else null,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = atm.primary.copy(alpha = 0.22f),
                        selectedLabelColor = atm.primary,
                        containerColor = atm.surfaceCard,
                        labelColor = atm.textSecondary
                    ),
                    border = if (atm.isBorderless) null else FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = atm.hairline,
                        selectedBorderColor = atm.activeOutline(atm.primary.copy(alpha = 0.55f))
                    ),
                    modifier = Modifier.testTag("library_filter_${filter.name.lowercase()}")
                )
            }
        }

        // Dedicated YouTube search view when YOUTUBE filter is selected
        if (searchFilter == LibrarySearchFilter.YOUTUBE) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    top = 6.dp,
                    bottom = contentPadding.calculateBottomPadding() + 24.dp
                )
            ) {
                youTubeResultsSection(
                    searchQuery = searchQuery,
                    youtubeSearchState = youtubeSearchState,
                    currentYouTubeVideoId = currentYouTubeVideoId,
                    isYouTubePlaying = isYouTubePlaying,
                    showHeader = false,
                    onRetry = onYouTubeSearchSubmit,
                    onLoadMore = onYouTubeLoadMore,
                    onPlayNow = onPlayYouTubeTrack,
                    onPlayNext = onPlayYouTubeNext,
                    onAddToQueue = onAddYouTubeToQueue,
                    onConfigureApiKey = {
                        youtubeKeyInput = ""
                        showKeyText = false
                        showYouTubeKeyDialog = true
                    }
                )
            }
            return@Column
        }

        if (allTracks.isEmpty() && searchQuery.isBlank()) {
            VinylPullToRefreshContainer(
                isRefreshing = isScanning,
                onRefresh = onScanDevice,
                modifier = Modifier.weight(1f)
            ) {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    item {
                        EmptyLibraryHero(
                            isScanning = isScanning,
                            onImportFiles = onImportFiles
                        )
                    }
                }
            }
            return@Column
        }

        // Category Tabs (Songs | BPM | Albums | Artists | Folders)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(LibraryTab.entries) { tab ->
                val selected = activeTab == tab
                FilterChip(
                    selected = selected,
                    onClick = { activeTab = tab },
                    label = { Text(tab.label, style = MaterialTheme.typography.labelLarge) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = atm.primary.copy(alpha = 0.22f),
                        selectedLabelColor = atm.primary,
                        containerColor = atm.surfaceCard,
                        labelColor = atm.textSecondary
                    ),
                    border = if (atm.isBorderless) null else FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = atm.hairline,
                        selectedBorderColor = atm.activeOutline(atm.primary.copy(alpha = 0.55f))
                    )
                )
            }
        }

        // Active BPM Range pill / DSP analysis strip
        AnimatedVisibility(visible = analysisProgress.isRunning || pendingCount > 0 || bpmFilterRange != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
                    .animateContentSize(animationSpec = GalaMotion.intSizeSpring()),
                shape = RoundedCornerShape(16.dp),
                color = atm.surfaceCard,
                border = BorderStroke(0.6.dp, atm.hairline)
            ) {
                if (analysisProgress.isRunning) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = atm.primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Analyzing BPM & Energy (${analysisProgress.completed}/${analysisProgress.total})",
                                style = MaterialTheme.typography.labelLarge,
                                color = atm.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onPauseAnalysis) {
                                Text("Pause", color = atm.secondary)
                            }
                        }
                        LinearProgressIndicator(
                            progress = {
                                if (analysisProgress.total > 0) analysisProgress.completed.toFloat() / analysisProgress.total else 0f
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = atm.primary,
                            trackColor = atm.trackBackground
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = atm.secondary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (bpmFilterRange != null) {
                                "Filtered: ${bpmFilterRange.first}–${bpmFilterRange.last} BPM · ${filteredTracks.size} tracks"
                            } else {
                                "$pendingCount tracks waiting for BPM & energy analysis"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = atm.textSecondary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (bpmFilterRange != null) {
                            TextButton(onClick = { onBpmFilterChange(null) }) {
                                Text("Clear", color = atm.primary)
                            }
                        } else {
                            TextButton(
                                onClick = { onStartAnalysis(false) },
                                modifier = Modifier.testTag("analyze_bpm_button")
                            ) {
                                Text("Analyze", color = atm.primary)
                            }
                        }
                    }
                }
            }
        }

        // Content List wrapped with 33 RPM Vinyl Pull-to-Refresh Sync & Directional Tab Transitions
        VinylPullToRefreshContainer(
            isRefreshing = isScanning,
            onRefresh = onScanDevice,
            modifier = Modifier.fillMaxSize()
        ) {
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    GalaMotion.directionalTabTransition(
                        forward = targetState.ordinal >= initialState.ordinal
                    )
                },
                label = "libraryTabContent",
                modifier = Modifier.fillMaxSize()
            ) { tab ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = 6.dp,
                        bottom = contentPadding.calculateBottomPadding() + 18.dp
                    )
                ) {
                    when (tab) {
                        LibraryTab.SONGS -> {
                            item {
                                Text(
                                    text = "Sorted by ${sortOption.displayName} · ${filteredTracks.size} tracks",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = atm.textTertiary,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                                )
                            }
                            items(filteredTracks, key = { it.fingerprint }) { track ->
                                TrackRowItem(
                                    track = track,
                                    isCurrent = currentTrack?.fingerprint == track.fingerprint,
                                    isPlaying = isPlaying,
                                    onClick = { onPlayTrack(track, filteredTracks) },
                                    onMoreClick = { onTrackMore(track) },
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                            }
                        }
                        LibraryTab.BPM -> {
                            bpmGroups.forEach { (header, groupTracks) ->
                                item(key = "hdr_$header") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onPlayTrack(groupTracks.first(), groupTracks) }
                                            .padding(horizontal = 20.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            header,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = atm.primary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            "${groupTracks.size}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = atm.textTertiary
                                        )
                                    }
                                }
                                items(groupTracks, key = { "${header}_${it.fingerprint}" }) { track ->
                                    TrackRowItem(
                                        track = track,
                                        isCurrent = currentTrack?.fingerprint == track.fingerprint,
                                        isPlaying = isPlaying,
                                        onClick = { onPlayTrack(track, groupTracks) },
                                        onMoreClick = { onTrackMore(track) },
                                        modifier = Modifier.padding(horizontal = 8.dp)
                                    )
                                }
                            }
                        }
                        LibraryTab.ALBUMS -> {
                            items(groupedAlbums, key = { it.key }) { (album, list) ->
                                GroupSummaryRow(
                                    title = album,
                                    subtitle = "${list.first().artist} · ${list.size} tracks",
                                    albumId = list.first().albumId,
                                    onClick = { onPlayTrack(list.first(), list) }
                                )
                            }
                        }
                        LibraryTab.ARTISTS -> {
                            items(groupedArtists, key = { it.key }) { (artist, list) ->
                                GroupSummaryRow(
                                    title = artist,
                                    subtitle = "${list.map { it.album }.distinct().size} albums · ${list.size} tracks",
                                    albumId = list.first().albumId,
                                    iconFallback = true,
                                    onClick = { onPlayTrack(list.first(), list) }
                                )
                            }
                        }
                        LibraryTab.FOLDERS -> {
                            items(groupedFolders, key = { it.key }) { (folder, list) ->
                                GroupSummaryRow(
                                    title = folder,
                                    subtitle = "${list.size} audio files",
                                    albumId = -1L,
                                    isFolder = true,
                                    onClick = { onPlayTrack(list.first(), list) }
                                )
                            }
                        }
                    }

                    // In ALL mode with active search query, show YouTube Music results right below local matches
                    if (searchFilter == LibrarySearchFilter.ALL && searchQuery.isNotBlank()) {
                        youTubeResultsSection(
                            searchQuery = searchQuery,
                            youtubeSearchState = youtubeSearchState,
                            currentYouTubeVideoId = currentYouTubeVideoId,
                            isYouTubePlaying = isYouTubePlaying,
                            showHeader = true,
                            onRetry = onYouTubeSearchSubmit,
                            onLoadMore = onYouTubeLoadMore,
                            onPlayNow = onPlayYouTubeTrack,
                            onPlayNext = onPlayYouTubeNext,
                            onAddToQueue = onAddYouTubeToQueue,
                            onConfigureApiKey = {
                                youtubeKeyInput = ""
                                showKeyText = false
                                showYouTubeKeyDialog = true
                            }
                        )
                    }
                }
            }
        }
    }

    if (showYouTubeKeyDialog) {
        AlertDialog(
            onDismissRequest = { showYouTubeKeyDialog = false },
            containerColor = atm.surfaceElevated,
            title = {
                Text(
                    "Set YouTube API Key",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = atm.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Enter a YouTube Data API v3 key to enable live song search on this device. For build-time setup, add YOUTUBE_API_KEY in the Secrets panel in AI Studio.",
                        style = MaterialTheme.typography.bodySmall,
                        color = atm.textSecondary
                    )
                    OutlinedTextField(
                        value = youtubeKeyInput,
                        onValueChange = { youtubeKeyInput = it },
                        singleLine = true,
                        label = { Text("API Key") },
                        visualTransformation = if (showKeyText) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showKeyText = !showKeyText }) {
                                Icon(
                                    imageVector = if (showKeyText) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showKeyText) "Hide API key" else "Show API key",
                                    tint = atm.textSecondary
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("yt_api_key_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveYouTubeApiKey(youtubeKeyInput.trim())
                        showYouTubeKeyDialog = false
                    },
                    enabled = youtubeKeyInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = atm.primary,
                        contentColor = atm.onPrimary
                    ),
                    modifier = Modifier.testTag("yt_api_key_save_button")
                ) {
                    Text("Save & Search")
                }
            },
            dismissButton = {
                TextButton(onClick = { showYouTubeKeyDialog = false }) {
                    Text("Cancel", color = atm.textSecondary)
                }
            }
        )
    }

    if (showSortSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSortSheet = false },
            containerColor = atm.surfaceElevated,
            contentColor = atm.textPrimary
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
                Text("Sort Library", style = MaterialTheme.typography.headlineMedium, color = atm.textPrimary)
                Spacer(modifier = Modifier.height(10.dp))
                SortOption.entries.forEach { option ->
                    val selected = option == sortOption
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onSortChange(option)
                                showSortSheet = false
                            }
                            .padding(horizontal = 12.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            option.displayName,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (selected) atm.primary else atm.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = atm.primary)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun GroupSummaryRow(
    title: String,
    subtitle: String,
    albumId: Long,
    iconFallback: Boolean = false,
    isFolder: Boolean = false,
    onClick: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isFolder || (iconFallback && albumId <= 0L)) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(atm.surfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isFolder) Icons.Rounded.FolderOpen else Icons.Rounded.Person,
                    contentDescription = null,
                    tint = atm.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
        } else {
            TrackArtwork(
                albumId = albumId,
                title = title,
                cornerRadius = 14.dp,
                modifier = Modifier.size(54.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = atm.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = atm.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.PlayArrow, contentDescription = "Play $title", tint = atm.primary, modifier = Modifier.size(22.dp))
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.youTubeResultsSection(
    searchQuery: String,
    youtubeSearchState: YouTubeSearchState,
    currentYouTubeVideoId: String?,
    isYouTubePlaying: Boolean,
    showHeader: Boolean,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onPlayNow: (YouTubeTrack, List<YouTubeTrack>) -> Unit,
    onPlayNext: (YouTubeTrack) -> Unit,
    onAddToQueue: (YouTubeTrack) -> Unit,
    onConfigureApiKey: () -> Unit = {}
) {
    if (showHeader) {
        item(key = "yt_section_header") {
            val atm = LocalGalaAtmosphere.current
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.SmartDisplay, contentDescription = null, tint = atm.primary, modifier = Modifier.size(18.dp))
                Text(
                    text = "YouTube Results",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = atm.primary,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (searchQuery.isBlank() && youtubeSearchState is YouTubeSearchState.Idle) {
        item(key = "yt_empty_prompt") {
            val atm = LocalGalaAtmosphere.current
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.SmartDisplay, contentDescription = null, tint = atm.primary.copy(alpha = 0.72f), modifier = Modifier.size(44.dp))
                Text(
                    text = "Search YouTube Music",
                    style = MaterialTheme.typography.titleMedium,
                    color = atm.textPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Type a song title, artist, album, cover or remix above to stream official YouTube results with queue & related tracks.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = atm.textSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
        return
    }

    when (youtubeSearchState) {
        YouTubeSearchState.Idle -> Unit
        YouTubeSearchState.Loading -> {
            item(key = "yt_loading") {
                val atm = LocalGalaAtmosphere.current
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(color = atm.primary, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Searching YouTube…", style = MaterialTheme.typography.bodyMedium, color = atm.textSecondary)
                }
            }
        }
        YouTubeSearchState.MissingKey -> {
            item(key = "yt_missing_key") {
                val atm = LocalGalaAtmosphere.current
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = atm.surfaceCard,
                    border = if (atm.isBorderless) null else BorderStroke(0.8.dp, atm.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Key, contentDescription = null, tint = atm.primary, modifier = Modifier.size(20.dp))
                            Text("YouTube API Key Needed", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = atm.textPrimary)
                        }
                        Text(
                            "Add YOUTUBE_API_KEY in the Secrets panel in AI Studio, or enter your YouTube Data API v3 key below to enable live song search, metadata, and related songs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = atm.textSecondary
                        )
                        Button(
                            onClick = onConfigureApiKey,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = atm.primary,
                                contentColor = atm.onPrimary
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("yt_set_api_key_button")
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Set API Key")
                        }
                    }
                }
            }
        }
        is YouTubeSearchState.Error -> {
            item(key = "yt_error") {
                val atm = LocalGalaAtmosphere.current
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = atm.surfaceCard,
                    border = if (atm.isBorderless) null else BorderStroke(0.8.dp, atm.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = atm.secondary, modifier = Modifier.size(20.dp))
                            Text("YouTube Search Unavailable", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = atm.textPrimary)
                        }
                        Text(youtubeSearchState.message, style = MaterialTheme.typography.bodySmall, color = atm.textSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onRetry,
                                colors = ButtonDefaults.buttonColors(containerColor = atm.primary, contentColor = atm.onPrimary),
                                modifier = Modifier.height(48.dp).testTag("yt_search_retry_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Retry")
                            }
                            if (youtubeSearchState.message.contains("API key", ignoreCase = true)) {
                                OutlinedButton(
                                    onClick = onConfigureApiKey,
                                    modifier = Modifier.height(48.dp).testTag("yt_update_api_key_button")
                                ) {
                                    Text("Update Key", color = atm.textPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
        is YouTubeSearchState.Success -> {
            if (youtubeSearchState.items.isEmpty()) {
                item(key = "yt_no_results") {
                    val atm = LocalGalaAtmosphere.current
                    Text(
                        "No YouTube music results found for \"${youtubeSearchState.query}\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = atm.textSecondary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)
                    )
                }
            } else {
                items(youtubeSearchState.items, key = { "yt_${it.videoId}" }) { ytTrack ->
                    YouTubeResultRow(
                        track = ytTrack,
                        isCurrent = ytTrack.videoId == currentYouTubeVideoId,
                        isPlaying = isYouTubePlaying && ytTrack.videoId == currentYouTubeVideoId,
                        onPlayNow = { onPlayNow(ytTrack, youtubeSearchState.items) },
                        onPlayNext = { onPlayNext(ytTrack) },
                        onAddToQueue = { onAddToQueue(ytTrack) },
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
                if (youtubeSearchState.nextPageToken != null) {
                    item(key = "yt_load_more") {
                        val atm = LocalGalaAtmosphere.current
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (youtubeSearchState.isLoadingMore) {
                                CircularProgressIndicator(color = atm.primary, strokeWidth = 2.5.dp, modifier = Modifier.size(24.dp))
                            } else {
                                OutlinedButton(
                                    onClick = onLoadMore,
                                    border = if (atm.isBorderless) null else BorderStroke(0.8.dp, atm.hairline),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (atm.isBorderless) atm.surfaceCard else Color.Transparent,
                                        contentColor = atm.primary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("yt_load_more_button")
                                ) {
                                    Text("Load More Results")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
