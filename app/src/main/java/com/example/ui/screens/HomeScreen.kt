package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.TrackEntity
import com.example.data.preferences.GalaPreferences
import com.example.data.repository.AnalysisProgress
import com.example.data.repository.SmartMixDescriptor
import com.example.feedback.LocalUiFeedback
import com.example.model.MoodTag
import com.example.model.TrackUtils
import com.example.online.OnlineTrack
import com.example.online.OnlineUiState
import com.example.online.OnlineViewModel
import com.example.online.ResolvedAudioStream
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import com.example.ui.components.EmptyLibraryHero
import com.example.ui.components.LocalCustomAppLogo
import com.example.ui.components.LocalThemeRippleController
import com.example.ui.components.MinimalWaveformGlyph
import com.example.ui.components.NoMediaLoopVideo
import com.example.ui.components.QUICK_PLAY_LOAD_STEP
import com.example.ui.components.QUICK_PLAY_SIDE_COUNT
import com.example.ui.components.QuickPlayFlowCarousel
import com.example.ui.components.QuickPlayItem
import com.example.ui.components.computeQuickPlayWindow
import com.example.ui.components.SleekFlatChip
import com.example.ui.components.SleekOnlineSwitch
import com.example.ui.components.TrackArtwork
import com.example.ui.components.VinylPullToRefreshContainer
import com.example.ui.components.rememberRestrainedAmbientTint
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.glassBackdropSource
import com.example.ui.theme.crystalGlassChrome
import com.example.ui.theme.crystalGlassRow
import com.example.ui.theme.withGlassShadow
import java.io.File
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
    onSearchChange: (String) -> Unit = {},
    onlineViewModel: OnlineViewModel? = null,
    activeOnlineStreamTitle: String? = null,
    activeOnlineStreamPageUrl: String? = null,
    isOnlineStreamPlaying: Boolean = false,
    onPlayResolvedOnlineStream: (ResolvedAudioStream) -> Unit = {},
    onAddOnlineToUpNext: (OnlineTrack) -> Unit = {},
    onOpenManageTaste: () -> Unit = {},
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val feedback = LocalUiFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current
    val isOnlineHome = !preferences.offlineMode && onlineViewModel != null
    val onlineUiState = onlineViewModel?.uiState?.collectAsStateWithLifecycle()?.value ?: OnlineUiState()

    var isSearchOpen by rememberSaveable { mutableStateOf(false) }
    val activeQuery = if (isOnlineHome) onlineUiState.query else searchQuery
    val searchActive = isSearchOpen || activeQuery.isNotBlank()

    BackHandler(enabled = searchActive) {
        keyboard?.hide()
        if (isOnlineHome) onlineViewModel?.onQueryChange("") else onSearchChange("")
        isSearchOpen = false
    }

    val filteredTracks = remember(tracks, selectedMood) {
        if (selectedMood == null) tracks
        else tracks.filter { it.moodTag == selectedMood }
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
    val songMixColumns = remember(filteredTracks) {
        val ordered = filteredTracks.sortedWith(
            compareByDescending<TrackEntity> { it.playCount }.thenByDescending { it.dateAddedMs }
        )
        ordered.chunked(4).take(17)
    }
    val speedDialTracks = remember(filteredTracks) {
        filteredTracks.sortedWith(
            compareByDescending<TrackEntity> { it.isFavorite }
                .thenByDescending { it.playCount }
                .thenByDescending { it.dateAddedMs }
        ).take(59)
    }
    val analyzedCount = remember(tracks) { tracks.count { it.bpm != null } }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // Compact viewport detection (< 380dp width or < 740dp height)
        val isCompactViewport = maxWidth < 380.dp || maxHeight < 740.dp
        val sectionGap = if (isCompactViewport) 12.dp else 18.dp
        val rowThumbSize = if (isCompactViewport) 44.dp else 50.dp
        val rowVerticalGap = if (isCompactViewport) 2.dp else 4.dp
        val moodChipHeight = if (isCompactViewport) 30.dp else 34.dp
        val titleSize = if (isCompactViewport) 19.sp else 21.sp

        val isPlaylistDetailOpen = isOnlineHome && onlineUiState.selectedPlaylist != null
        val lockTopBar = searchActive || isPlaylistDetailOpen
        val glassTokens = com.example.ui.theme.LocalGlassTokens.current
        val density = androidx.compose.ui.platform.LocalDensity.current
        var headerHeightPx by remember { mutableStateOf(with(density) { 74.dp.toPx() }) }
        var headerOffsetPx by remember { mutableStateOf(0f) }
        val quickReturnConnection = remember(headerHeightPx, lockTopBar) {
            object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                override fun onPreScroll(
                    available: androidx.compose.ui.geometry.Offset,
                    source: androidx.compose.ui.input.nestedscroll.NestedScrollSource
                ): androidx.compose.ui.geometry.Offset {
                    if (lockTopBar) {
                        headerOffsetPx = 0f
                        return androidx.compose.ui.geometry.Offset.Zero
                    }
                    val delta = available.y
                    if (delta != 0f) {
                        headerOffsetPx = (headerOffsetPx + delta).coerceIn(-headerHeightPx, 0f)
                    }
                    return androidx.compose.ui.geometry.Offset.Zero
                }
            }
        }
        LaunchedEffect(lockTopBar) {
            if (lockTopBar) headerOffsetPx = 0f
        }
        val floatingHeaderInset = with(density) { headerHeightPx.toDp() }

        val homeBackdrop = com.example.ui.theme.rememberGlassBackdropState()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(quickReturnConnection)
        ) {
            val themeRipple = LocalThemeRippleController.current

        // Z2 Scrolling content (reuses outer backdrop capture or captures cleanly when needed)
        Box(
            modifier = Modifier
                .fillMaxSize()
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                com.example.ui.theme.LocalGlassBackdropState provides null
            ) {
            AnimatedContent(
                targetState = isOnlineHome,
                transitionSpec = {
                    com.example.ui.components.GalaMotion.modeSwitchTransition(toOnline = targetState)
                },
                label = "homeOnlineOfflineContent",
                modifier = Modifier.fillMaxSize()
            ) { showOnline ->
                if (showOnline && onlineViewModel != null) {
                    OnlineHomeContent(
                        onlineViewModel = onlineViewModel,
                        activeStreamTitle = activeOnlineStreamTitle,
                        activeStreamPageUrl = activeOnlineStreamPageUrl,
                        isStreamPlaying = isOnlineStreamPlaying,
                        isSearchOpen = searchActive,
                        onPlayResolvedStream = onPlayResolvedOnlineStream,
                        onAddToUpNext = onAddOnlineToUpNext,
                        onOpenNowPlaying = onOpenNowPlaying,
                        onOpenManageTaste = onOpenManageTaste,
                        onOpenSearch = { isSearchOpen = true },
                        topBarContentPadding = floatingHeaderInset,
                        bottomContentPadding = contentPadding.calculateBottomPadding(),
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    if (searchActive) {
                        OfflineSearchContent(
                            query = searchQuery,
                            allTracks = tracks,
                            matches = localSearchMatches,
                            currentTrack = currentTrack,
                            isPlaying = isPlaying,
                            rowThumbSize = rowThumbSize,
                            onPlayTrack = { t, list ->
                                keyboard?.hide()
                                onPlayTrack(t, list)
                            },
                            onTrackMore = onTrackMore,
                            topBarContentPadding = floatingHeaderInset,
                            bottomContentPadding = contentPadding.calculateBottomPadding()
                        )
                    } else {
                        VinylPullToRefreshContainer(
                            isRefreshing = isScanning,
                            onRefresh = onScanDevice,
                            topInset = floatingHeaderInset,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    top = floatingHeaderInset + if (isCompactViewport) 4.dp else 6.dp,
                                    bottom = contentPadding.calculateBottomPadding() + 18.dp
                                )
                            ) {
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

                                // Sleek flat Mood pills row
                                item(key = "home_mood_chips") {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        item {
                                            SleekFlatChip(
                                                label = "All",
                                                selected = selectedMood == null,
                                                height = moodChipHeight,
                                                onClick = {
                                                    feedback?.tabSwitch()
                                                    onSelectMood(null)
                                                },
                                                testTag = "home_mood_all"
                                            )
                                        }
                                        items(MoodTag.entries.filter { it != MoodTag.UNANALYZED }) { mood ->
                                            SleekFlatChip(
                                                label = mood.displayName,
                                                selected = selectedMood == mood,
                                                height = moodChipHeight,
                                                onClick = {
                                                    feedback?.tabSwitch()
                                                    onSelectMood(if (selectedMood == mood) null else mood)
                                                },
                                                testTag = "home_mood_${mood.name.lowercase()}"
                                            )
                                        }
                                    }
                                }

                                if (analysisProgress.isRunning) {
                                    item {
                                        Text(
                                            text = "Analyzing BPM (${analysisProgress.completed}/${analysisProgress.total}) · ${analysisProgress.currentTitle}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF8BE5D6),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                // "Quick Play" / "Studio Flow" overlapping Cover Flow carousel
                                if (speedDialTracks.isNotEmpty()) {
                                    item(key = "offline_quick_play_flow") {
                                        var localLeftCount by remember { mutableStateOf(QUICK_PLAY_SIDE_COUNT) }
                                        var localRightCount by remember { mutableStateOf(QUICK_PLAY_SIDE_COUNT) }
                                        val localAnchorIdx = remember(speedDialTracks.size) {
                                            minOf(QUICK_PLAY_SIDE_COUNT, (speedDialTracks.size / 2).coerceAtLeast(0))
                                        }
                                        val localWindow = remember(speedDialTracks.size, localAnchorIdx, localLeftCount, localRightCount) {
                                            computeQuickPlayWindow(
                                                totalSize = speedDialTracks.size,
                                                anchorIndex = localAnchorIdx,
                                                leftCount = localLeftCount,
                                                rightCount = localRightCount
                                            )
                                        }
                                        val visibleLocalTracks = remember(speedDialTracks, localWindow) {
                                            if (localWindow.endExclusive > localWindow.start) {
                                                speedDialTracks.subList(localWindow.start, localWindow.endExclusive)
                                            } else {
                                                emptyList()
                                            }
                                        }
                                        val localFlowItems = remember(visibleLocalTracks, currentTrack, isPlaying) {
                                            visibleLocalTracks.map { t ->
                                                QuickPlayItem(
                                                    id = t.fingerprint,
                                                    title = t.title,
                                                    artist = t.artist,
                                                    albumId = t.albumId,
                                                    fingerprint = t.fingerprint,
                                                    isCurrent = currentTrack?.fingerprint == t.fingerprint,
                                                    isPlaying = isPlaying
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(sectionGap))
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 18.dp)
                                            ) {
                                                Text(
                                                    text = "Quick Play",
                                                    style = MaterialTheme.typography.headlineMedium.copy(
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = if (isCompactViewport) 22.sp else 25.sp
                                                    ),
                                                    color = Color(0xFFF5F8FC)
                                                )
                                                Text(
                                                    text = "Studio Flow",
                                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                                    color = Color(0xFF9EA6B8)
                                                )
                                            }
                                            QuickPlayFlowCarousel(
                                                items = localFlowItems,
                                                initialIndex = localWindow.centerOffset,
                                                onActiveItemChanged = {},
                                                onNearStart = {
                                                    if (localWindow.start > 0) {
                                                        localLeftCount += QUICK_PLAY_LOAD_STEP
                                                    }
                                                },
                                                onNearEnd = {
                                                    if (localWindow.endExclusive < speedDialTracks.size) {
                                                        localRightCount += QUICK_PLAY_LOAD_STEP
                                                    }
                                                },
                                                onPlayItem = { item ->
                                                    feedback?.buttonTap()
                                                    val track = speedDialTracks.firstOrNull { it.fingerprint == item.id }
                                                        ?: return@QuickPlayFlowCarousel
                                                    if (currentTrack?.fingerprint == track.fingerprint) {
                                                        onOpenNowPlaying()
                                                    } else {
                                                        onPlayTrack(track, speedDialTracks)
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }

                                // "Trending songs for you" / local top songs clean list with minimal waveforms
                                item {
                                    Spacer(modifier = Modifier.height(sectionGap))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 18.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Top songs for you",
                                            style = MaterialTheme.typography.titleLarge.copy(
                                                fontSize = titleSize,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = Color(0xFFF3F6FA),
                                            modifier = Modifier.weight(1f)
                                        )
                                        SleekFlatChip(
                                            label = "Play all",
                                            selected = false,
                                            height = 30.dp,
                                            onClick = {
                                                if (filteredTracks.isNotEmpty()) {
                                                    onPlayTrack(filteredTracks.first(), filteredTracks)
                                                    onOpenNowPlaying()
                                                }
                                            },
                                            testTag = "home_play_all_button"
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(if (isCompactViewport) 6.dp else 8.dp))
                                }

                                if (songMixColumns.isEmpty()) {
                                    item {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 18.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            NoMediaLoopVideo(
                                                height = 175.dp,
                                                cornerRadius = 22.dp
                                            )
                                            Text(
                                                text = "No tracks match \"${selectedMood?.displayName}\" yet. Tap All to view everything.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = atm.textSecondary,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                } else {
                                    item {
                                        val mixesPagerState = rememberPagerState(pageCount = { songMixColumns.size })
                                        HorizontalPager(
                                            state = mixesPagerState,
                                            contentPadding = PaddingValues(start = 16.dp, end = 34.dp),
                                            pageSpacing = 12.dp,
                                            flingBehavior = PagerDefaults.flingBehavior(
                                                state = mixesPagerState,
                                                snapAnimationSpec = spring(
                                                    dampingRatio = 0.86f,
                                                    stiffness = Spring.StiffnessMediumLow
                                                )
                                            )
                                        ) { page ->
                                            val columnTracks = songMixColumns[page]
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .graphicsLayer {
                                                        val pageOffset = ((mixesPagerState.currentPage - page) + mixesPagerState.currentPageOffsetFraction)
                                                            .absoluteValue.coerceIn(0f, 1f)
                                                        alpha = lerp(1f, 0.72f, pageOffset)
                                                    },
                                                verticalArrangement = Arrangement.spacedBy(rowVerticalGap)
                                            ) {
                                                columnTracks.forEach { track ->
                                                    CompactMixRow(
                                                        track = track,
                                                        isCurrent = currentTrack?.fingerprint == track.fingerprint,
                                                        isPlaying = isPlaying,
                                                        thumbSize = rowThumbSize,
                                                        compact = isCompactViewport,
                                                        onClick = { onPlayTrack(track, filteredTracks) },
                                                        onMoreClick = { onTrackMore(track) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Jump by Tempo (BPM Buckets)
                                item {
                                    Spacer(modifier = Modifier.height(sectionGap + 6.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = atm.secondary, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Jump by Tempo", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = atm.textPrimary)
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    val bpmBuckets = remember(tracks) {
                                        listOf(
                                            Triple("Calm · <95", 1..94, tracks.count { (it.bpm ?: -1) in 1..94 }),
                                            Triple("Groove · 95–120", 95..120, tracks.count { (it.bpm ?: -1) in 95..120 }),
                                            Triple("Energy · 121–145", 121..145, tracks.count { (it.bpm ?: -1) in 121..145 }),
                                            Triple("Peak · 145+", 146..240, tracks.count { (it.bpm ?: -1) in 146..240 })
                                        )
                                    }
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(bpmBuckets, key = { it.first }) { (label, range, count) ->
                                            Box(
                                                modifier = Modifier
                                                    .crystalGlassRow(LocalGlassTokens.current, RoundedCornerShape(12.dp))
                                                    .clickable { onQuickBpmFilter(range) }
                                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                            ) {
                                                Column {
                                                    Text(label, style = MaterialTheme.typography.labelMedium, color = atm.textPrimary)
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
                                    Spacer(modifier = Modifier.height(sectionGap + 4.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = atm.primary, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Smart Mood Mixes", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = atm.textPrimary)
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    val visibleMixes = remember(smartMixes, mixCounts) {
                                        smartMixes.filter { (mixCounts[it.id] ?: 0) > 0 }.take(6)
                                    }
                                    if (visibleMixes.isEmpty()) {
                                        Text(
                                            text = "Pull down to sync and analyze music to unlock smart mixes.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = atm.textSecondary,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                        )
                                    } else {
                                        val smartPagerState = rememberPagerState(pageCount = { visibleMixes.size })
                                        HorizontalPager(
                                            state = smartPagerState,
                                            pageSize = PageSize.Fixed(172.dp),
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            pageSpacing = 10.dp,
                                            flingBehavior = PagerDefaults.flingBehavior(state = smartPagerState)
                                        ) { page ->
                                            val mix = visibleMixes[page]
                                            val count = mixCounts[mix.id] ?: 0
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .crystalGlassRow(LocalGlassTokens.current, RoundedCornerShape(14.dp))
                                                    .clickable { onPlaySmartMix(mix) }
                                                    .padding(14.dp)
                                                    .testTag("smart_mix_card_${mix.id}")
                                            ) {
                                                Column {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(34.dp)
                                                            .clip(CircleShape)
                                                            .background(atm.primary.copy(alpha = 0.2f)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Play ${mix.title}", tint = atm.primary, modifier = Modifier.size(20.dp))
                                                    }
                                                    Spacer(modifier = Modifier.height(10.dp))
                                                    Text(mix.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = atm.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(mix.subtitle, style = MaterialTheme.typography.bodySmall, color = atm.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Text("$count tracks", style = MaterialTheme.typography.labelSmall, color = atm.primary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            } // end CompositionLocalProvider(LocalGlassBackdropState provides null)
            } // end homeBackdrop source Box

            // Borderless floating top bar matching the bottom bar's exact vertical gradient scrim & frosted pill blur
            // (zero rectangular box boundary, zero bottom divider line; scrolls smoothly with content).
            val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val topBarMatchedTint = lerpColor(
                glassTokens.bottomNavFill.copy(alpha = 1f),
                atm.primary,
                if (atm.mode == com.example.model.AtmosphereMode.OLED_NEON) 0.10f else 0.14f
            ).copy(
                alpha = if (glassTokens.effectiveBlurEnabled) {
                    glassTokens.bottomNavFill.alpha.coerceIn(0.24f, 0.56f)
                } else {
                    glassTokens.bottomNavFill.alpha.coerceIn(0.54f, 0.78f)
                }
            )
            val topBarRimBrush = Brush.verticalGradient(
                listOf(
                    lerpColor(Color.White, atm.primary, 0.35f)
                        .copy(alpha = glassTokens.rimTopColor.alpha.coerceIn(0.18f, 0.36f)),
                    lerpColor(Color.White, atm.primary, 0.25f)
                        .copy(alpha = glassTokens.rimBottomColor.alpha.coerceIn(0.08f, 0.18f))
                )
            )
            androidx.compose.runtime.CompositionLocalProvider(
                com.example.ui.theme.LocalGlassBackdropState provides homeBackdrop
            ) {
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
                        if (h > 1f && kotlin.math.abs(h - headerHeightPx) > 1f) {
                            headerHeightPx = h
                        }
                    }
                    .graphicsLayer {
                        translationY = headerOffsetPx
                        alpha = (1f - (-headerOffsetPx / headerHeightPx.coerceAtLeast(1f)) * 0.45f).coerceIn(0f, 1f)
                    }
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (searchActive) {
                        SleekSearchTopBar(
                            query = activeQuery,
                            placeholder = if (isOnlineHome) "Type to search YT Music" else "Type to search songs",
                            onQueryChange = { q ->
                                if (isOnlineHome) onlineViewModel?.onQueryChange(q) else onSearchChange(q)
                            },
                            onSubmit = {
                                keyboard?.hide()
                                if (isOnlineHome) onlineViewModel?.search()
                            },
                            onBack = {
                                keyboard?.hide()
                                if (isOnlineHome) onlineViewModel?.onQueryChange("") else onSearchChange("")
                                isSearchOpen = false
                            },
                            tagPrefix = if (isOnlineHome) "online" else "home",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = 10.dp,
                                    end = 10.dp,
                                    top = statusBarTop + contentPadding.calculateTopPadding() + 4.dp,
                                    bottom = 14.dp
                                )
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    top = statusBarTop + contentPadding.calculateTopPadding() + if (isCompactViewport) 4.dp else 6.dp,
                                    bottom = if (isCompactViewport) 12.dp else 14.dp,
                                    start = 14.dp,
                                    end = 4.dp
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val customLogoPath = LocalCustomAppLogo.current
                            val customLogoFile = remember(customLogoPath) {
                                customLogoPath?.takeIf { it.isNotBlank() }?.let { File(it) }
                            }
                            val capsuleSurge = if (themeRipple?.activeOriginMode == com.example.ui.components.EnergyOriginMode.HOME_CAPSULE) {
                                themeRipple.originEnergySurge.value
                            } else 0f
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
                                    .testTag("home_brand_capsule")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .border(width = 0.9.dp, brush = topBarRimBrush, shape = CircleShape)
                                ) {
                                    com.example.ui.theme.FrostedGlassBackdropLayer(
                                        tokens = glassTokens,
                                        shape = CircleShape,
                                        tintFill = topBarMatchedTint,
                                        useSheen = true,
                                        blurMultiplier = 1.0f,
                                        modifier = Modifier.matchParentSize()
                                    )
                                    Row(
                                        modifier = Modifier
                                            .padding(
                                                start = 4.dp,
                                                end = 13.dp,
                                                top = 4.dp,
                                                bottom = 4.dp
                                            ),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(if (isCompactViewport) 28.dp else 30.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (customLogoFile != null) {
                                                AsyncImage(
                                                    model = customLogoFile,
                                                    contentDescription = "Gala Player logo",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Image(
                                                    painter = painterResource(R.drawable.ic_gala_browser_g),
                                                    contentDescription = "Gala Player logo",
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(5.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = "Gala Player",
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontSize = if (isCompactViewport) 14.sp else 16.sp,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = atm.textPrimary,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (!isCompactViewport && !isOnlineHome && tracks.isNotEmpty()) {
                                                Text(
                                                    text = "${tracks.size} tracks · $analyzedCount BPM",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = atm.textTertiary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                                com.example.ui.components.EnergyCapsuleBorderOverlay(
                                    primary = atm.primary,
                                    secondary = atm.secondary,
                                    surge = capsuleSurge,
                                    modifier = Modifier.matchParentSize()
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))

                            SleekOnlineSwitch(
                                isOffline = preferences.offlineMode,
                                compact = isCompactViewport,
                                onToggle = {
                                    feedback?.toggleChanged(!preferences.offlineMode)
                                    onToggleOffline()
                                }
                            )

                            IconButton(
                                onClick = {
                                    feedback?.buttonTap()
                                    isSearchOpen = true
                                },
                                modifier = Modifier.testTag("home_open_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search music",
                                    tint = atm.textPrimary,
                                    modifier = Modifier.size(28.dp)
                                )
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
                    }
                }
            }
            } // end CompositionLocalProvider(LocalGlassBackdropState provides homeBackdrop)
        }
    }
}

@Composable
private fun SleekSearchTopBar(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val glassTokens = com.example.ui.theme.LocalGlassTokens.current
    val pillTint = lerpColor(
        glassTokens.bottomNavFill.copy(alpha = 1f),
        atm.primary,
        if (atm.mode == com.example.model.AtmosphereMode.OLED_NEON) 0.10f else 0.14f
    ).copy(
        alpha = if (glassTokens.effectiveBlurEnabled) {
            glassTokens.bottomNavFill.alpha.coerceIn(0.24f, 0.56f)
        } else {
            glassTokens.bottomNavFill.alpha.coerceIn(0.54f, 0.78f)
        }
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(46.dp)
                .clip(RoundedCornerShape(50))
                .border(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            lerpColor(Color.White, atm.primary, 0.35f)
                                .copy(alpha = glassTokens.rimTopColor.alpha.coerceIn(0.18f, 0.36f)),
                            lerpColor(Color.White, atm.primary, 0.25f)
                                .copy(alpha = glassTokens.rimBottomColor.alpha.coerceIn(0.08f, 0.18f))
                        )
                    ),
                    shape = RoundedCornerShape(50)
                ),
            contentAlignment = Alignment.CenterStart
        ) {
            com.example.ui.theme.FrostedGlassBackdropLayer(
                tokens = glassTokens,
                shape = RoundedCornerShape(50),
                tintFill = pillTint,
                useSheen = true,
                blurMultiplier = 1.0f,
                modifier = Modifier.matchParentSize()
            )
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("${tagPrefix}_search_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = atm.textPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = atm.textPrimary,
                        fontSize = 15.5.sp
                    ),
                    cursorBrush = SolidColor(atm.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(
                                    text = placeholder,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                                    color = atm.textTertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${tagPrefix}_search_input")
                )
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.testTag("${tagPrefix}_search_clear")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = atm.textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = onSubmit,
                        modifier = Modifier.testTag("${tagPrefix}_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search",
                            tint = atm.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineSearchContent(
    query: String,
    allTracks: List<TrackEntity>,
    matches: List<TrackEntity>,
    currentTrack: TrackEntity?,
    isPlaying: Boolean,
    rowThumbSize: Dp,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onTrackMore: (TrackEntity) -> Unit,
    topBarContentPadding: Dp = 0.dp,
    bottomContentPadding: Dp
) {
    val atm = LocalGalaAtmosphere.current
    if (query.isBlank()) {
        val recents = remember(allTracks) {
            allTracks.sortedWith(compareByDescending<TrackEntity> { it.playCount }.thenByDescending { it.dateAddedMs })
                .take(60)
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = topBarContentPadding + 8.dp, bottom = bottomContentPadding + 20.dp)
        ) {
            if (recents.isNotEmpty()) {
                item {
                    Text(
                        text = "Recent songs",
                        style = MaterialTheme.typography.titleSmall,
                        color = atm.textSecondary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(recents, key = { "loc_rec_${it.fingerprint}" }) { track ->
                            Column(
                                modifier = Modifier
                                    .width(76.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onPlayTrack(track, recents) }
                            ) {
                                TrackArtwork(
                                    albumId = track.albumId,
                                    title = track.title,
                                    cornerRadius = 6.dp,
                                    fingerprint = track.fingerprint,
                                    modifier = Modifier.size(76.dp)
                                )
                                Spacer(modifier = Modifier.height(5.dp))
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    color = atm.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topBarContentPadding + 6.dp, bottom = bottomContentPadding + 20.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (matches.isEmpty()) {
            item {
                Text(
                    text = "No local songs match \"$query\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = atm.textSecondary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp)
                )
            }
        } else {
            val top = matches.first()
            item(key = "loc_top_result") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable { onPlayTrack(top, matches) }
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CompactMixRow(
                        track = top,
                        isCurrent = currentTrack?.fingerprint == top.fingerprint,
                        isPlaying = isPlaying,
                        thumbSize = 54.dp,
                        compact = false,
                        onClick = { onPlayTrack(top, matches) },
                        onMoreClick = { onTrackMore(top) }
                    )
                    Button(
                        onClick = { onPlayTrack(top, matches) },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color(0xFF0A0A0A)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Play", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }
            items(matches.drop(1), key = { "loc_sr_${it.fingerprint}" }) { track ->
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    CompactMixRow(
                        track = track,
                        isCurrent = currentTrack?.fingerprint == track.fingerprint,
                        isPlaying = isPlaying,
                        thumbSize = rowThumbSize,
                        compact = false,
                        onClick = { onPlayTrack(track, matches) },
                        onMoreClick = { onTrackMore(track) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeMoodPill(
    label: String,
    selected: Boolean,
    height: Dp,
    onClick: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(height)
            .crystalGlassChrome(
                tokens = tokens,
                shape = RoundedCornerShape(50),
                fill = if (selected) tokens.pillActiveFill else tokens.pillUnselectedFill,
                isActive = selected,
                elevation = if (selected) 4.dp else 0.dp
            )
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 12.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.withGlassShadow(tokens).copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) tokens.accentCyan else tokens.textPrimary,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Borderless flat song row with flex-shrinking metadata so BPM and Duration NEVER get truncated!
 */
@Composable
private fun CompactMixRow(
    track: TrackEntity,
    isCurrent: Boolean,
    isPlaying: Boolean,
    thumbSize: Dp,
    compact: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    val tokens = LocalGlassTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .crystalGlassRow(tokens, RoundedCornerShape(10.dp), isActive = isCurrent)
            .clickable(onClick = onClick)
            .padding(vertical = if (compact) 2.dp else 3.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(thumbSize), contentAlignment = Alignment.Center) {
            TrackArtwork(
                albumId = track.albumId,
                title = track.title,
                cornerRadius = 6.dp,
                fingerprint = track.fingerprint,
                modifier = Modifier.fillMaxSize()
            )
            if (isCurrent && isPlaying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.GraphicEq,
                        contentDescription = "Playing",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(if (compact) 10.dp else 12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = if (compact) 14.sp else 15.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = if (isCurrent) atm.primary else atm.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(1.dp))
            // Flex-shrink Artist so BPM & Duration always stay fully readable!
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = if (compact) 12.sp else 12.5.sp
                    ),
                    color = atm.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                val suffix = buildString {
                    track.bpm?.let { append(" · $it BPM") } ?: append(" · ${track.formatBadge}")
                    append(" · ${TrackUtils.formatDuration(track.durationMs)}")
                }
                Text(
                    text = suffix,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = if (compact) 12.sp else 12.5.sp
                    ),
                    color = atm.textSecondary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        if (!compact) {
            Spacer(modifier = Modifier.width(6.dp))
            MinimalWaveformGlyph(
                isPlaying = isPlaying,
                isActive = isCurrent,
                modifier = Modifier.width(50.dp)
            )
        }
        IconButton(onClick = onMoreClick) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Track options for ${track.title}",
                tint = Color(0xFFA7B0C2),
                modifier = Modifier.size(19.dp)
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
    val tokens = LocalGlassTokens.current
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .crystalGlassRow(tokens, RoundedCornerShape(10.dp), isActive = isCurrent)
            .clickable(onClick = onClick)
            .testTag("speed_dial_${track.fingerprint.take(6)}")
    ) {
        TrackArtwork(
            albumId = track.albumId,
            title = track.title,
            cornerRadius = 8.dp,
            fingerprint = track.fingerprint,
            modifier = Modifier.fillMaxSize()
        )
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
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = "Playing",
                tint = atm.primary,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(16.dp)
            )
        }
        Text(
            text = track.title,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 7.dp, vertical = 6.dp)
        )
    }
}

/**
 * Sleek minimal flat Online / Offline pill toggle (no bulky neon outline box).
 */
@Composable
private fun OnlineOfflineMinimalToggle(
    isOffline: Boolean,
    compact: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val density = LocalDensity.current
    val capsuleWidth = if (compact) 94.dp else 100.dp
    val capsuleHeight = if (compact) 28.dp else 30.dp
    val thumbPadding = 2.dp
    val thumbWidth = (capsuleWidth - thumbPadding * 2) / 2f
    val thumbHeight = capsuleHeight - thumbPadding * 2

    val slideProgress by animateFloatAsState(
        targetValue = if (isOffline) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "onlineOfflineSlide"
    )
    val clampedProgress = slideProgress.coerceIn(0f, 1f)

    val stretch = remember { Animatable(1f) }
    var seenFirst by remember { mutableStateOf(false) }
    LaunchedEffect(isOffline) {
        if (!seenFirst) {
            seenFirst = true
        } else {
            stretch.snapTo(1.10f)
            stretch.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.56f, stiffness = 420f)
            )
        }
    }

    val onlineLabelColor = lerpColor(Color(0xFF0A0A0A), atm.textSecondary, clampedProgress)
    val offlineLabelColor = lerpColor(atm.textSecondary, Color(0xFF0A0A0A), clampedProgress)
    val thumbColor by animateColorAsState(
        targetValue = if (isOffline) Color.White.copy(alpha = 0.90f) else Color.White,
        animationSpec = tween(220),
        label = "onlineOfflineThumb"
    )

    val travelPx = with(density) { thumbWidth.toPx() }
    val interactionSource = remember { MutableInteractionSource() }

    val glassTokens = com.example.ui.theme.LocalGlassTokens.current
    val switchTint = lerpColor(
        glassTokens.bottomNavFill.copy(alpha = 1f),
        atm.primary,
        if (atm.mode == com.example.model.AtmosphereMode.OLED_NEON) 0.10f else 0.14f
    ).copy(
        alpha = if (glassTokens.effectiveBlurEnabled) {
            glassTokens.bottomNavFill.alpha.coerceIn(0.24f, 0.56f)
        } else {
            glassTokens.bottomNavFill.alpha.coerceIn(0.54f, 0.78f)
        }
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onToggle
            )
            .testTag("home_offline_toggle"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(capsuleWidth)
                .height(capsuleHeight)
                .clip(CircleShape)
                .border(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            lerpColor(Color.White, atm.primary, 0.35f)
                                .copy(alpha = glassTokens.rimTopColor.alpha.coerceIn(0.18f, 0.36f)),
                            lerpColor(Color.White, atm.primary, 0.25f)
                                .copy(alpha = glassTokens.rimBottomColor.alpha.coerceIn(0.08f, 0.18f))
                        )
                    ),
                    shape = CircleShape
                )
        ) {
            com.example.ui.theme.FrostedGlassBackdropLayer(
                tokens = glassTokens,
                shape = CircleShape,
                tintFill = switchTint,
                useSheen = true,
                blurMultiplier = 1.0f,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(thumbPadding)
            ) {
                Box(
                    modifier = Modifier
                        .width(thumbWidth)
                        .height(thumbHeight)
                        .graphicsLayer {
                            translationX = travelPx * slideProgress
                            scaleX = stretch.value
                            scaleY = 1f - (stretch.value - 1f) * 0.25f
                        }
                        .clip(CircleShape)
                        .background(thumbColor)
                )
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Online",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = if (compact) 10.sp else 10.5.sp,
                                fontWeight = if (!isOffline) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = onlineLabelColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Offline",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = if (compact) 10.sp else 10.5.sp,
                                fontWeight = if (isOffline) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = offlineLabelColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}
