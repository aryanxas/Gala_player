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
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.TrackEntity
import com.example.data.repository.AnalysisProgress
import com.example.data.youtube.LibrarySearchFilter
import com.example.data.youtube.YouTubeTrack
import com.example.model.SortOption
import com.example.ui.components.EmptyLibraryHero
import com.example.ui.components.GalaMotion
import com.example.ui.components.GalaMusicSearchField
import com.example.ui.components.SearchScopeFilterRow
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackRowItem
import com.example.ui.components.VinylPullToRefreshContainer
import com.example.ui.components.youTubeResultsSection
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.activeOutline
import com.example.ui.theme.isBorderless
import com.example.ui.theme.trackBackground
import com.example.ui.viewmodel.YouTubePreviewState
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
    previewState: YouTubePreviewState = YouTubePreviewState.Idle,
    onTogglePreview: (YouTubeTrack) -> Unit = {},
    isOfflineMode: Boolean = false,
    onDisableOffline: (() -> Unit)? = null,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    var activeTab by remember { mutableStateOf(LibraryTab.SONGS) }
    var showSortSheet by remember { mutableStateOf(false) }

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
        GalaMusicSearchField(
            query = searchQuery,
            onQueryChange = onSearchChange,
            onSearchSubmit = onYouTubeSearchSubmit,
            placeholder = "Search songs, artists, albums or YouTube…",
            tagPrefix = "library",
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
        )

        // Search Scope Filter Pills: ALL | MY SONGS | YOUTUBE
        SearchScopeFilterRow(
            selectedFilter = searchFilter,
            onSelectFilter = onSearchFilterChange,
            tagPrefix = "library"
        )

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
                    isOfflineMode = isOfflineMode,
                    onDisableOffline = onDisableOffline,
                    onRetry = onYouTubeSearchSubmit,
                    onLoadMore = onYouTubeLoadMore,
                    onPlayNow = onPlayYouTubeTrack,
                    onPlayNext = onPlayYouTubeNext,
                    onAddToQueue = onAddYouTubeToQueue,
                    previewState = previewState,
                    onTogglePreview = onTogglePreview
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
                            isOfflineMode = isOfflineMode,
                            onDisableOffline = onDisableOffline,
                            onRetry = onYouTubeSearchSubmit,
                            onLoadMore = onYouTubeLoadMore,
                            onPlayNow = onPlayYouTubeTrack,
                            onPlayNext = onPlayYouTubeNext,
                            onAddToQueue = onAddYouTubeToQueue,
                            previewState = previewState,
                            onTogglePreview = onTogglePreview
                        )
                    }
                }
            }
        }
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
