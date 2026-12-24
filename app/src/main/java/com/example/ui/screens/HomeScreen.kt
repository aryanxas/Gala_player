package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.example.data.local.TrackEntity
import com.example.data.preferences.GalaPreferences
import com.example.data.repository.AnalysisProgress
import com.example.data.repository.SmartMixDescriptor
import com.example.data.youtube.LibrarySearchFilter
import com.example.data.youtube.YouTubeTrack
import com.example.model.MoodTag
import com.example.model.TrackUtils
import com.example.ui.components.EmptyLibraryHero
import com.example.ui.components.EnergyCapsuleBorderOverlay
import com.example.ui.components.EnergyOriginMode
import com.example.ui.components.GalaMusicSearchField
import com.example.ui.components.LocalThemeRippleController
import com.example.ui.components.SearchScopeFilterRow
import com.example.ui.components.TrackArtwork
import com.example.ui.components.VinylPullToRefreshContainer
import com.example.ui.components.youTubeResultsSection
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.activeOutline
import com.example.ui.viewmodel.YouTubePreviewState
import com.example.ui.viewmodel.YouTubeSearchState
import kotlin.math.absoluteValue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    tracks: List<TrackEntity>,
    currentTrack: TrackEntity?,
    isPlaying: Boolean,
    isScanning: Boolean,
    selectedMood: MoodTag?,
    preferences: GalaPreferences,
    analysisProgress: AnalysisProgress,
    smartMixes: List<SmartMixDescriptor>,
    mixCounts: Map<String, Int>,
    onSelectMood: (MoodTag?) -> Unit,
    onScanDevice: () -> Unit,
    onImportFiles: () -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onTrackMore: (TrackEntity) -> Unit,
    onPlaySmartMix: (SmartMixDescriptor) -> Unit,
    onQuickBpmFilter: (IntRange) -> Unit,
    onCycleAtmosphere: () -> Unit,
    onToggleOffline: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenStudio: () -> Unit = {},
    searchQuery: String = "",
    searchFilter: LibrarySearchFilter = LibrarySearchFilter.ALL,
    youtubeSearchState: YouTubeSearchState = YouTubeSearchState.Idle,
    currentYouTubeVideoId: String? = null,
    isYouTubePlaying: Boolean = false,
    onSearchChange: (String) -> Unit = {},
    onSearchFilterChange: (LibrarySearchFilter) -> Unit = {},
    onYouTubeSearchSubmit: () -> Unit = {},
    onYouTubeLoadMore: () -> Unit = {},
    onPlayYouTubeTrack: (YouTubeTrack, List<YouTubeTrack>) -> Unit = { _, _ -> },
    onPlayYouTubeNext: (YouTubeTrack) -> Unit = {},
    onAddYouTubeToQueue: (YouTubeTrack) -> Unit = {},
    previewState: YouTubePreviewState = YouTubePreviewState.Idle,
    onTogglePreview: (YouTubeTrack) -> Unit = {},
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val feedback = com.example.feedback.LocalUiFeedback.current
    val isSearching = searchQuery.isNotBlank()
    BackHandler(enabled = isSearching) {
        onSearchChange("")
    }
    val localSearchMatches = remember(tracks, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else tracks.filter {
            it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.album.lowercase().contains(q) ||
                it.folderName.lowercase().contains(q)
        }
    }
    val filteredTracks = remember(tracks, selectedMood) {
        if (selectedMood == null) tracks
        else tracks.filter { it.moodTag == selectedMood }
    }
    val songMixColumns = remember(filteredTracks) {
        val ordered = filteredTracks.sortedWith(
            compareByDescending<TrackEntity> { it.playCount }.thenByDescending { it.dateAddedMs }
        )
        ordered.chunked(4).take(4)
    }
    val speedDialTracks = remember(filteredTracks) {
        filteredTracks.sortedWith(
            compareByDescending<TrackEntity> { it.isFavorite }
                .thenByDescending { it.playCount }
                .thenByDescending { it.dateAddedMs }
        ).take(9)
    }
    val analyzedCount = remember(tracks) { tracks.count { it.bpm != null } }

    Column(modifier = modifier.fillMaxSize()) {
        val themeRipple = LocalThemeRippleController.current
        // Pinned Brand Header (transparent wash so energy theme wave emerges directly from the black capsule!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(atm.backgroundTop.copy(alpha = 0.22f))
                .padding(
                    top = contentPadding.calculateTopPadding() + 6.dp,
                    bottom = 6.dp,
                    start = 20.dp,
                    end = 20.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val customLogoPath = com.example.ui.components.LocalCustomAppLogo.current
            val customLogoFile = remember(customLogoPath) {
                customLogoPath?.let { java.io.File(it) }?.takeIf { it.exists() }
            }
            val capsuleSurge = if (themeRipple?.activeOriginMode == EnergyOriginMode.HOME_CAPSULE) {
                themeRipple.originEnergySurge.value
            } else 0f
            Column(modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .onGloballyPositioned { coords ->
                            val pos = coords.positionInRoot()
                            val sz = coords.size
                            themeRipple?.homeCapsuleCenter = androidx.compose.ui.geometry.Offset(
                                x = pos.x + sz.width / 2f,
                                y = pos.y + sz.height / 2f
                            )
                        }
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black,
                        border = BorderStroke(0.6.dp, atm.activeOutline(Color.White.copy(alpha = 0.08f))),
                        modifier = Modifier.testTag("home_brand_capsule")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 5.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black),
                                contentAlignment = Alignment.Center
                            ) {
                                if (customLogoFile != null) {
                                    coil.compose.AsyncImage(
                                        model = customLogoFile,
                                        contentDescription = "Gala Player logo",
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    androidx.compose.foundation.Image(
                                        painter = androidx.compose.ui.res.painterResource(com.example.R.drawable.gala_app_logo),
                                        contentDescription = "Gala Player logo",
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Gala Player",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                    // Flowing luminous energy outline hugging the capsule rim
                    EnergyCapsuleBorderOverlay(
                        primary = atm.primary,
                        secondary = atm.secondary,
                        surge = capsuleSurge,
                        modifier = Modifier.matchParentSize()
                    )
                }
                if (tracks.isNotEmpty()) {
                    Text(
                        text = "${tracks.size} tracks · $analyzedCount BPM-ready",
                        style = MaterialTheme.typography.labelSmall,
                        color = atm.textTertiary,
                        modifier = Modifier.padding(start = 10.dp, top = 3.dp)
                    )
                }
            }

            if (preferences.offlineMode) {
                IconButton(
                    onClick = onToggleOffline,
                    modifier = Modifier.testTag("home_offline_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudOff,
                        contentDescription = "Offline Mode active",
                        tint = atm.secondary,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
            IconButton(
                onClick = onOpenStudio,
                modifier = Modifier.testTag("home_studio_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = "Open Studio & Sync",
                    tint = atm.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Unified Search Bar on Home (Local Library + Keyless YouTube Search)
        GalaMusicSearchField(
            query = searchQuery,
            onQueryChange = onSearchChange,
            onSearchSubmit = onYouTubeSearchSubmit,
            placeholder = "Search songs, artists or YouTube…",
            tagPrefix = "home",
            modifier = Modifier
                .background(atm.backgroundTop.copy(alpha = 0.22f))
                .padding(horizontal = 20.dp, vertical = 4.dp)
        )

        AnimatedVisibility(visible = isSearching) {
            SearchScopeFilterRow(
                selectedFilter = searchFilter,
                onSelectFilter = onSearchFilterChange,
                tagPrefix = "home"
            )
        }

        VinylPullToRefreshContainer(
            isRefreshing = isScanning,
            onRefresh = onScanDevice,
            modifier = Modifier.weight(1f)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = 4.dp,
                    bottom = contentPadding.calculateBottomPadding() + 20.dp
                )
            ) {
            if (isSearching) {
                if (searchFilter != LibrarySearchFilter.YOUTUBE) {
                    item(key = "home_local_search_header") {
                        Text(
                            text = if (localSearchMatches.isEmpty()) "No local songs match \"$searchQuery\""
                            else "My Songs (${localSearchMatches.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = atm.textPrimary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                        )
                    }
                    items(localSearchMatches, key = { "home_sr_${it.fingerprint}" }) { track ->
                        Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                            CompactMixRow(
                                track = track,
                                isCurrent = currentTrack?.fingerprint == track.fingerprint,
                                isPlaying = isPlaying,
                                onClick = { onPlayTrack(track, localSearchMatches) },
                                onMoreClick = { onTrackMore(track) }
                            )
                        }
                    }
                }
                if (searchFilter != LibrarySearchFilter.MY_SONGS) {
                    youTubeResultsSection(
                        searchQuery = searchQuery,
                        youtubeSearchState = youtubeSearchState,
                        currentYouTubeVideoId = currentYouTubeVideoId,
                        isYouTubePlaying = isYouTubePlaying,
                        showHeader = searchFilter == LibrarySearchFilter.ALL,
                        isOfflineMode = preferences.offlineMode,
                        onDisableOffline = if (preferences.offlineMode) onToggleOffline else null,
                        onRetry = onYouTubeSearchSubmit,
                        onLoadMore = onYouTubeLoadMore,
                        onPlayNow = onPlayYouTubeTrack,
                        onPlayNext = onPlayYouTubeNext,
                        onAddToQueue = onAddYouTubeToQueue,
                        previewState = previewState,
                        onTogglePreview = onTogglePreview
                    )
                }
                return@LazyColumn
            }

            // Top Mood & Energy Filter Pills (inspired by YouTube Music Home pills)
            item {
                Spacer(modifier = Modifier.height(6.dp))
                val moodOptions = remember {
                    listOf<MoodTag?>(
                        null,
                        MoodTag.CALM,
                        MoodTag.CHILL,
                        MoodTag.FOCUSED,
                        MoodTag.WARM,
                        MoodTag.ENERGETIC,
                        MoodTag.INTENSE
                    )
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(moodOptions) { mood ->
                        val active = mood == selectedMood
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    feedback?.buttonTap()
                                    onSelectMood(mood)
                                }
                                .testTag("home_mood_pill_${mood?.name?.lowercase() ?: "all"}"),
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) atm.primary.copy(alpha = 0.24f) else atm.surfaceCard,
                            border = BorderStroke(
                                0.8.dp,
                                if (active) atm.activeOutline(atm.primary.copy(alpha = 0.65f)) else atm.hairline
                            )
                        ) {
                            Text(
                                text = mood?.displayName ?: "All",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) atm.primary else atm.textPrimary,
                                modifier = Modifier.padding(horizontal = 15.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            if (tracks.isEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(10.dp))
                    EmptyLibraryHero(
                        isScanning = isScanning,
                        onImportFiles = onImportFiles
                    )
                }
                return@LazyColumn
            }

            // Subtle Analysis Progress Pill
            if (analysisProgress.isRunning) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = atm.surfaceCard,
                        border = BorderStroke(0.6.dp, atm.activeOutline(atm.primary.copy(alpha = 0.4f)))
                    ) {
                        Text(
                            text = "Analyzing BPM & mood (${analysisProgress.completed}/${analysisProgress.total}) · ${analysisProgress.currentTitle}",
                            style = MaterialTheme.typography.labelSmall,
                            color = atm.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            // "Song mixes" Horizontal Column List (4 rows per column with peek + Play all pill)
            item {
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedMood == null) "Song mixes" else "${selectedMood.displayName} mixes",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = MaterialTheme.typography.headlineMedium.fontSize * 1.12f
                        ),
                        fontWeight = FontWeight.Bold,
                        color = atm.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                if (filteredTracks.isNotEmpty()) {
                                    onPlayTrack(filteredTracks.first(), filteredTracks)
                                    onOpenNowPlaying()
                                }
                            }
                            .testTag("home_play_all_button"),
                        shape = RoundedCornerShape(50),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, atm.hairline)
                    ) {
                        Text(
                            text = "Play all",
                            style = MaterialTheme.typography.labelLarge,
                            color = atm.textPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (songMixColumns.isEmpty()) {
                item {
                    Text(
                        text = "No analyzed tracks match \"${selectedMood?.displayName}\" yet. Pull down to sync or tap All.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = atm.textSecondary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                    )
                }
            } else {
                item {
                    val mixesPagerState = rememberPagerState(pageCount = { songMixColumns.size })
                    HorizontalPager(
                        state = mixesPagerState,
                        contentPadding = PaddingValues(start = 20.dp, end = 42.dp),
                        pageSpacing = 14.dp,
                        flingBehavior = PagerDefaults.flingBehavior(state = mixesPagerState)
                    ) { page ->
                        val columnTracks = songMixColumns[page]
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    val pageOffset = ((mixesPagerState.currentPage - page) + mixesPagerState.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                                    val scale = lerp(1f, 0.94f, pageOffset)
                                    scaleX = scale
                                    scaleY = scale
                                    alpha = lerp(1f, 0.72f, pageOffset)
                                    translationX = lerp(0f, 16f, (mixesPagerState.currentPage - page) + mixesPagerState.currentPageOffsetFraction)
                                },
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            columnTracks.forEach { track ->
                                CompactMixRow(
                                    track = track,
                                    isCurrent = currentTrack?.fingerprint == track.fingerprint,
                                    isPlaying = isPlaying,
                                    onClick = { onPlayTrack(track, filteredTracks) },
                                    onMoreClick = { onTrackMore(track) }
                                )
                            }
                        }
                    }
                }
            }

            // "Speed dial" 3×3 Square Album-Art Grid with Gradient Scrim & Overlaid Track Title
            if (speedDialTracks.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(26.dp))
                    Text(
                        text = "Speed dial",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = MaterialTheme.typography.headlineMedium.fontSize * 1.12f
                        ),
                        fontWeight = FontWeight.Bold,
                        color = atm.textPrimary,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        speedDialTracks.chunked(3).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { track ->
                                    SpeedDialTile(
                                        track = track,
                                        isCurrent = currentTrack?.fingerprint == track.fingerprint,
                                        onClick = { onPlayTrack(track, speedDialTracks) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(3 - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // Jump by Tempo (BPM Buckets)
            item {
                Spacer(modifier = Modifier.height(28.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Speed, contentDescription = null, tint = atm.secondary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Jump by Tempo", style = MaterialTheme.typography.titleLarge, color = atm.textPrimary)
                }
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val buckets = listOf(
                        "Calm · <95" to (1..94),
                        "Groove · 95–120" to (95..120),
                        "Energy · 121–145" to (121..145),
                        "Peak · 145+" to (146..240)
                    )
                    items(buckets) { (label, range) ->
                        val count = tracks.count { (it.bpm ?: -1) in range }
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onQuickBpmFilter(range) },
                            shape = RoundedCornerShape(16.dp),
                            color = atm.surfaceCard,
                            border = BorderStroke(0.8.dp, atm.hairline)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Text(label, style = MaterialTheme.typography.labelLarge, color = atm.textPrimary)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "$count tracks",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (count > 0) atm.primary else atm.textTertiary
                                )
                            }
                        }
                    }
                }
            }

            // Smart Mood Mixes Carousel
            item {
                Spacer(modifier = Modifier.height(26.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = atm.primary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Smart Mood Mixes", style = MaterialTheme.typography.titleLarge, color = atm.textPrimary)
                }
                Spacer(modifier = Modifier.height(10.dp))
                val visibleMixes = remember(smartMixes, mixCounts) {
                    smartMixes.filter { (mixCounts[it.id] ?: 0) > 0 }.take(6)
                }
                if (visibleMixes.isEmpty()) {
                    Text(
                        text = "Pull down to sync and analyze music to unlock smart mixes.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = atm.textSecondary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                    )
                } else {
                    val smartPagerState = rememberPagerState(pageCount = { visibleMixes.size })
                    HorizontalPager(
                        state = smartPagerState,
                        pageSize = PageSize.Fixed(186.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        pageSpacing = 12.dp,
                        flingBehavior = PagerDefaults.flingBehavior(state = smartPagerState)
                    ) { page ->
                        val mix = visibleMixes[page]
                        val count = mixCounts[mix.id] ?: 0
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    val pageOffset = ((smartPagerState.currentPage - page) + smartPagerState.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1.5f)
                                    val scale = lerp(1f, 0.93f, pageOffset.coerceIn(0f, 1f))
                                    scaleX = scale
                                    scaleY = scale
                                    alpha = lerp(1f, 0.74f, pageOffset.coerceIn(0f, 1f))
                                }
                                .clip(RoundedCornerShape(22.dp))
                                .clickable { onPlaySmartMix(mix) }
                                .testTag("smart_mix_card_${mix.id}"),
                            shape = RoundedCornerShape(22.dp),
                            color = atm.surfaceCard,
                            border = BorderStroke(0.8.dp, atm.hairline)
                        ) {
                            Column(
                                modifier = Modifier
                                    .background(Brush.verticalGradient(listOf(atm.glowPrimary.copy(alpha = 0.25f), Color.Transparent)))
                                    .padding(16.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(atm.primary.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Play ${mix.title}", tint = atm.primary, modifier = Modifier.size(22.dp))
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(mix.title, style = MaterialTheme.typography.titleMedium, color = atm.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(mix.subtitle, style = MaterialTheme.typography.bodyMedium, color = atm.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("$count tracks", style = MaterialTheme.typography.labelSmall, color = atm.secondary)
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
private fun CompactMixRow(
    track: TrackEntity,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isCurrent) atm.primary.copy(alpha = 0.12f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(56.dp), contentAlignment = Alignment.Center) {
            TrackArtwork(
                albumId = track.albumId,
                title = track.title,
                cornerRadius = 10.dp,
                fingerprint = track.fingerprint,
                modifier = Modifier.fillMaxSize()
            )
            if (isCurrent && isPlaying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = "Playing", tint = atm.primary, modifier = Modifier.size(20.dp))
                }
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isCurrent) atm.primary else atm.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            val meta = buildList {
                add(track.artist)
                track.bpm?.let { add("$it BPM") } ?: add(track.formatBadge)
                add(TrackUtils.formatDuration(track.durationMs))
            }.joinToString(" · ")
            Text(
                text = meta,
                style = MaterialTheme.typography.bodyMedium,
                color = atm.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onMoreClick) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Track options for ${track.title}",
                tint = atm.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun SpeedDialTile(
    track: TrackEntity,
    isCurrent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    Surface(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("speed_dial_${track.fingerprint.take(6)}"),
        shape = RoundedCornerShape(14.dp),
        color = atm.surfaceCard,
        border = if (isCurrent) BorderStroke(1.8.dp, atm.primary) else null
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            TrackArtwork(
                albumId = track.albumId,
                title = track.title,
                cornerRadius = 14.dp,
                fingerprint = track.fingerprint,
                modifier = Modifier.fillMaxSize()
            )
            // Bottom gradient scrim for crisp legibility
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.78f))
                        )
                    )
            )
            if (isCurrent) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = "Playing",
                    tint = atm.primary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(18.dp)
                )
            }
            Text(
                text = track.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 8.dp, vertical = 7.dp)
            )
        }
    }
}
