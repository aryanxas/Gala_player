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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.TrackEntity
import com.example.data.repository.AnalysisProgress
import com.example.model.SortOption
import com.example.ui.components.EmptyLibraryHero
import com.example.ui.components.GalaMotion
import com.example.ui.components.GalaMusicSearchField
import com.example.ui.components.NoMediaLoopVideo
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackRowItem
import com.example.ui.components.VinylPullToRefreshContainer
import com.example.ui.theme.FrostedGlassBackdropLayer
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.LocalGlassBackdropState
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.activeOutline
import com.example.ui.theme.crystalGlassSheet
import com.example.ui.theme.glassBackdropSource
import com.example.ui.theme.isBorderless
import com.example.ui.theme.rememberGlassBackdropState
import com.example.ui.theme.trackBackground
import com.example.ui.theme.withGlassShadow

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
    onlineHistoryTracks: List<com.example.online.OnlineTrack> = emptyList(),
    onlineGenreRelatedTracks: List<com.example.online.OnlineTrack> = emptyList(),
    onlineRelatedGenreLabel: String = "",
    isLoadingRelated: Boolean = false,
    isOfflineMode: Boolean = false,
    activeOnlineStreamTitle: String? = null,
    activeOnlineStreamPageUrl: String? = null,
    isOnlineStreamPlaying: Boolean = false,
    resolvingOnlinePageUrl: String? = null,
    onlineLikedUrls: Set<String> = emptySet(),
    onPlayOnlineTrack: (List<com.example.online.OnlineTrack>, com.example.online.OnlineTrack) -> Unit = { _, _ -> },
    onToggleOnlineLike: (com.example.online.OnlineTrack) -> Unit = {},
    onAddOnlineToUpNext: (com.example.online.OnlineTrack) -> Unit = {},
    onRefreshRelated: () -> Unit = {},
    onlineSearchResults: List<com.example.online.OnlineTrack> = emptyList(),
    isSearchingOnline: Boolean = false,
    onOnlineSearchQuery: (String) -> Unit = {},
    onOnlineSearchSubmit: (String) -> Unit = {},
    onOpenNowPlaying: () -> Unit = {},
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val glassTokens = LocalGlassTokens.current
    var activeTab by remember { mutableStateOf(LibraryTab.SONGS) }
    var showSortSheet by remember { mutableStateOf(false) }

    LaunchedEffect(searchQuery, isOfflineMode) {
        if (isOfflineMode) return@LaunchedEffect
        val q = searchQuery.trim()
        if (q.length < 2) {
            onOnlineSearchQuery("")
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(350L)
        onOnlineSearchQuery(q)
    }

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

    val density = LocalDensity.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val libraryBackdrop = rememberGlassBackdropState()
    var pinnedHeaderHeightPx by remember { mutableFloatStateOf(with(density) { 126.dp.toPx() }) }
    val pinnedHeaderInset = with(density) { pinnedHeaderHeightPx.toDp() }
    val libraryBarTint = lerpColor(
        glassTokens.bottomNavFill.copy(alpha = 1f),
        atm.primary,
        if (atm.mode == com.example.model.AtmosphereMode.OLED_NEON) 0.10f else 0.14f
    ).copy(alpha = glassTokens.bottomNavFill.alpha)

    val localPlayedHistory = remember(allTracks) {
        allTracks
            .filter { it.lastPlayedMs > 0L || it.playCount > 0 }
            .sortedWith(compareByDescending<TrackEntity> { it.lastPlayedMs }.thenByDescending { it.playCount })
    }
    val showOnlineLibrarySections = !isOfflineMode && (onlineHistoryTracks.isNotEmpty() || onlineGenreRelatedTracks.isNotEmpty())
    val showLocalEmptyOnly = allTracks.isEmpty() && searchQuery.isBlank() && !showOnlineLibrarySections && localPlayedHistory.isEmpty()

    Box(modifier = modifier.fillMaxSize()) {
        // Z2 scrolling content captured into libraryBackdrop (LocalGlassBackdropState nulled inside -> zero recursion)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassBackdropSource(
                    state = libraryBackdrop,
                    enabled = glassTokens.effectiveBlurEnabled
                )
        ) {
            CompositionLocalProvider(LocalGlassBackdropState provides null) {
                Column(modifier = Modifier.fillMaxSize()) {
        if (showLocalEmptyOnly) {
            VinylPullToRefreshContainer(
                isRefreshing = isScanning,
                onRefresh = onScanDevice,
                topInset = pinnedHeaderInset,
                modifier = Modifier.weight(1f)
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = pinnedHeaderInset + 8.dp,
                        bottom = contentPadding.calculateBottomPadding() + 24.dp
                    )
                ) {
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

        if (allTracks.isEmpty() && searchQuery.isBlank() && (showOnlineLibrarySections || localPlayedHistory.isNotEmpty())) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(
                    top = pinnedHeaderInset + 8.dp,
                    bottom = contentPadding.calculateBottomPadding() + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (onlineHistoryTracks.isNotEmpty()) {
                    item(key = "lib_only_history_hdr") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, tint = atm.primary, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "History",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = atm.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${onlineHistoryTracks.size} songs",
                                style = MaterialTheme.typography.labelMedium,
                                color = atm.textTertiary
                            )
                        }
                    }
                    items(onlineHistoryTracks, key = { "lib_hist_only_${it.pageUrl}" }) { track ->
                        val isCurrent = isActiveOnlineTrack(track, activeOnlineStreamPageUrl, activeOnlineStreamTitle)
                        Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                            OnlineTrendingCleanRow(
                                track = track,
                                isResolving = resolvingOnlinePageUrl == track.pageUrl,
                                isCurrent = isCurrent,
                                isPlaying = isOnlineStreamPlaying,
                                isLiked = track.pageUrl in onlineLikedUrls,
                                showWaveform = true,
                                waveformWidthDp = 48.dp,
                                onToggleLike = { onToggleOnlineLike(track) },
                                onAddToQueue = { onAddOnlineToUpNext(track) },
                                onClick = {
                                    if (isCurrent) onOpenNowPlaying()
                                    else onPlayOnlineTrack(onlineHistoryTracks, track)
                                }
                            )
                        }
                    }
                }

                if (onlineGenreRelatedTracks.isNotEmpty() || isLoadingRelated) {
                    item(key = "lib_only_related_hdr") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "More from your genre",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = atm.textPrimary
                                )
                                Text(
                                    text = if (onlineRelatedGenreLabel.isNotBlank()) {
                                        "Random picks · $onlineRelatedGenreLabel"
                                    } else {
                                        "Random picks based on your history"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = atm.textSecondary
                                )
                            }
                            if (isLoadingRelated) {
                                CircularProgressIndicator(
                                    color = atm.primary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.padding(end = 12.dp).size(18.dp)
                                )
                            } else {
                                IconButton(
                                    onClick = onRefreshRelated,
                                    modifier = Modifier.testTag("library_shuffle_related_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shuffle,
                                        contentDescription = "Shuffle genre picks",
                                        tint = atm.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                    items(onlineGenreRelatedTracks, key = { "lib_rel_only_${it.pageUrl}" }) { track ->
                        val isCurrent = isActiveOnlineTrack(track, activeOnlineStreamPageUrl, activeOnlineStreamTitle)
                        Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                            OnlineTrendingCleanRow(
                                track = track,
                                isResolving = resolvingOnlinePageUrl == track.pageUrl,
                                isCurrent = isCurrent,
                                isPlaying = isOnlineStreamPlaying,
                                isLiked = track.pageUrl in onlineLikedUrls,
                                showWaveform = true,
                                waveformWidthDp = 48.dp,
                                onToggleLike = { onToggleOnlineLike(track) },
                                onAddToQueue = { onAddOnlineToUpNext(track) },
                                onClick = {
                                    if (isCurrent) onOpenNowPlaying()
                                    else onPlayOnlineTrack(onlineGenreRelatedTracks, track)
                                }
                            )
                        }
                    }
                }
            }
            return@Column
        }

        // Category Tabs (Songs | BPM | Albums | Artists | Folders)
        LazyRow(
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = pinnedHeaderInset + 6.dp,
                bottom = 6.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(LibraryTab.entries) { tab ->
                val selected = activeTab == tab
                FilterChip(
                    selected = selected,
                    onClick = { activeTab = tab },
                    label = { Text(tab.label, style = MaterialTheme.typography.labelLarge) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = glassTokens.pillActiveFill,
                        selectedLabelColor = glassTokens.accentCyan,
                        containerColor = glassTokens.pillUnselectedFill,
                        labelColor = glassTokens.textSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = glassTokens.rimTopColor.copy(alpha = 0.45f),
                        selectedBorderColor = glassTokens.activeRimTopColor
                    )
                )
            }
        }

        // Active BPM Range pill / DSP analysis strip
        AnimatedVisibility(visible = analysisProgress.isRunning || pendingCount > 0 || bpmFilterRange != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
                    .animateContentSize(animationSpec = GalaMotion.intSizeSpring())
                    .crystalGlassSheet(glassTokens, RoundedCornerShape(16.dp))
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
            topInset = pinnedHeaderInset,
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
                            val showHistoryBlock = searchQuery.isBlank() && (
                                (!isOfflineMode && onlineHistoryTracks.isNotEmpty()) || localPlayedHistory.isNotEmpty()
                            )
                            if (showHistoryBlock) {
                                item(key = "lib_history_hdr") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.History, contentDescription = null, tint = atm.primary, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "History",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = atm.textPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "${(if (!isOfflineMode) onlineHistoryTracks.size else 0) + localPlayedHistory.size} played",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = atm.textTertiary
                                        )
                                    }
                                }
                                if (!isOfflineMode && onlineHistoryTracks.isNotEmpty()) {
                                    items(onlineHistoryTracks, key = { "lib_hist_sc_${it.pageUrl}" }) { track ->
                                        val isCurrent = isActiveOnlineTrack(track, activeOnlineStreamPageUrl, activeOnlineStreamTitle)
                                        Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                                            OnlineTrendingCleanRow(
                                                track = track,
                                                isResolving = resolvingOnlinePageUrl == track.pageUrl,
                                                isCurrent = isCurrent,
                                                isPlaying = isOnlineStreamPlaying,
                                                isLiked = track.pageUrl in onlineLikedUrls,
                                                showWaveform = true,
                                                waveformWidthDp = 48.dp,
                                                onToggleLike = { onToggleOnlineLike(track) },
                                                onAddToQueue = { onAddOnlineToUpNext(track) },
                                                onClick = {
                                                    if (isCurrent) onOpenNowPlaying()
                                                    else onPlayOnlineTrack(onlineHistoryTracks, track)
                                                }
                                            )
                                        }
                                    }
                                }
                                if (localPlayedHistory.isNotEmpty()) {
                                    items(localPlayedHistory, key = { "lib_hist_loc_${it.fingerprint}" }) { track ->
                                        TrackRowItem(
                                            track = track,
                                            isCurrent = currentTrack?.fingerprint == track.fingerprint,
                                            isPlaying = isPlaying,
                                            onClick = { onPlayTrack(track, localPlayedHistory) },
                                            onMoreClick = { onTrackMore(track) },
                                            modifier = Modifier.padding(horizontal = 8.dp)
                                        )
                                    }
                                }
                            }

                            if (searchQuery.isBlank() && !isOfflineMode && (onlineGenreRelatedTracks.isNotEmpty() || isLoadingRelated)) {
                                item(key = "lib_related_hdr") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "More from your genre",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = atm.textPrimary
                                            )
                                            Text(
                                                text = if (onlineRelatedGenreLabel.isNotBlank()) {
                                                    "Random picks · $onlineRelatedGenreLabel"
                                                } else {
                                                    "Random picks based on your history"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = atm.textSecondary
                                            )
                                        }
                                        IconButton(
                                            onClick = onRefreshRelated,
                                            modifier = Modifier.testTag("library_shuffle_related_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Shuffle,
                                                contentDescription = "Shuffle genre picks",
                                                tint = atm.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                                items(onlineGenreRelatedTracks, key = { "lib_rel_sc_${it.pageUrl}" }) { track ->
                                    val isCurrent = isActiveOnlineTrack(track, activeOnlineStreamPageUrl, activeOnlineStreamTitle)
                                    Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                                        OnlineTrendingCleanRow(
                                            track = track,
                                            isResolving = resolvingOnlinePageUrl == track.pageUrl,
                                            isCurrent = isCurrent,
                                            isPlaying = isOnlineStreamPlaying,
                                            isLiked = track.pageUrl in onlineLikedUrls,
                                            showWaveform = true,
                                            waveformWidthDp = 48.dp,
                                            onToggleLike = { onToggleOnlineLike(track) },
                                            onAddToQueue = { onAddOnlineToUpNext(track) },
                                            onClick = {
                                                if (isCurrent) onOpenNowPlaying()
                                                else onPlayOnlineTrack(onlineGenreRelatedTracks, track)
                                            }
                                        )
                                    }
                                }
                            }

                            item {
                                Text(
                                    text = "All songs · Sorted by ${sortOption.displayName} · ${filteredTracks.size} tracks",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = atm.textTertiary,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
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

                    // Live SoundCloud search results across ALL Library tabs when searching
                    if (searchQuery.isNotBlank()) {
                        val localCountForTab = when (tab) {
                            LibraryTab.SONGS -> filteredTracks.size
                            LibraryTab.BPM -> bpmGroups.sumOf { it.second.size }
                            LibraryTab.ALBUMS -> groupedAlbums.size
                            LibraryTab.ARTISTS -> groupedArtists.size
                            LibraryTab.FOLDERS -> groupedFolders.size
                        }
                        if (!isOfflineMode) {
                            if (isSearchingOnline) {
                                item(key = "lib_online_search_loading") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            color = atm.primary,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Searching YouTube Music for \"${searchQuery.trim()}\"…",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = atm.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            } else if (onlineSearchResults.isNotEmpty()) {
                                item(key = "lib_online_search_hdr") {
                                    Text(
                                        text = "YouTube Music results · ${onlineSearchResults.size}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = atm.primary,
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                                    )
                                }
                                items(onlineSearchResults, key = { "lib_search_sc_${it.pageUrl}" }) { track ->
                                    val isCurrent = isActiveOnlineTrack(track, activeOnlineStreamPageUrl, activeOnlineStreamTitle)
                                    Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                                        OnlineTrendingCleanRow(
                                            track = track,
                                            isResolving = resolvingOnlinePageUrl == track.pageUrl,
                                            isCurrent = isCurrent,
                                            isPlaying = isOnlineStreamPlaying,
                                            isLiked = track.pageUrl in onlineLikedUrls,
                                            showWaveform = true,
                                            waveformWidthDp = 48.dp,
                                            onToggleLike = { onToggleOnlineLike(track) },
                                            onAddToQueue = { onAddOnlineToUpNext(track) },
                                            onClick = {
                                                onOnlineSearchSubmit(searchQuery)
                                                if (isCurrent) onOpenNowPlaying()
                                                else onPlayOnlineTrack(onlineSearchResults, track)
                                            }
                                        )
                                    }
                                }
                            } else if (localCountForTab == 0) {
                                item(key = "lib_search_empty") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp, vertical = 24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        NoMediaLoopVideo(height = 175.dp, cornerRadius = 22.dp)
                                        Text(
                                            text = "No matches found for \"${searchQuery.trim()}\"",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = atm.textSecondary,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        } else if (localCountForTab == 0) {
                            item(key = "lib_search_empty_offline") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    NoMediaLoopVideo(height = 175.dp, cornerRadius = 22.dp)
                                    Text(
                                        text = "No local matches for \"${searchQuery.trim()}\" in ${tab.label}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = atm.textSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
                } // end inner Column
            } // end CompositionLocalProvider(LocalGlassBackdropState provides null)
        } // end libraryBackdrop source Box

        // Borderless pinned Library Header + Search Bar matching the bottom bar's vertical gradient scrim (no line/box boundary)
        CompositionLocalProvider(LocalGlassBackdropState provides libraryBackdrop) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = if (glassTokens.effectiveBlurEnabled) {
                                listOf(
                                    atm.backgroundBase.copy(alpha = 0.62f),
                                    atm.backgroundBase.copy(alpha = 0.34f),
                                    Color.Transparent
                                )
                            } else {
                                listOf(
                                    atm.backgroundBase,
                                    atm.backgroundBase.copy(alpha = 0.78f),
                                    Color.Transparent
                                )
                            }
                        )
                    )
                    .onGloballyPositioned { coords ->
                        val h = coords.size.height.toFloat()
                        if (h > 1f && kotlin.math.abs(h - pinnedHeaderHeightPx) > 1f) {
                            pinnedHeaderHeightPx = h
                        }
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = statusBarTop + contentPadding.calculateTopPadding() + 4.dp, bottom = 14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Library",
                            style = MaterialTheme.typography.displaySmall.withGlassShadow(glassTokens),
                            fontWeight = FontWeight.Bold,
                            color = glassTokens.textPrimary,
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
                    GalaMusicSearchField(
                        query = searchQuery,
                        onQueryChange = onSearchChange,
                        onSearchSubmit = { onOnlineSearchSubmit(searchQuery) },
                        placeholder = "Search songs, artists or albums…",
                        tagPrefix = "library",
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                    )
                }
            }
        }
    } // end outer Box

    if (showSortSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSortSheet = false },
            containerColor = glassTokens.modalFill,
            contentColor = glassTokens.textPrimary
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
