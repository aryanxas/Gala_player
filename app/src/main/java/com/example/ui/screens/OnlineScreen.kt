package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import com.example.diagnostics.PerformanceTracker
import com.example.engine.taste.RecommendationEngine
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.GalaApplication
import com.example.feedback.LocalUiFeedback
import com.example.online.DiscoveryDrawerMode
import com.example.online.OnlineMixShelf
import com.example.online.OnlinePlaylist
import com.example.online.OnlineSearchFilter
import com.example.online.OnlineTrack
import com.example.online.OnlineViewModel
import com.example.online.ResolvedAudioStream
import com.example.online.SavedSongEntry
import com.example.online.SavedSongIdPolicy
import com.example.online.SoundCloudChartKind
import com.example.online.SoundCloudGenre
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import com.example.ui.components.GalaMotion
import com.example.ui.components.NoMediaLoopVideo
import com.example.ui.components.QUICK_PLAY_LOAD_STEP
import com.example.ui.components.QUICK_PLAY_SIDE_COUNT
import com.example.ui.components.QuickPlayFlowCarousel
import com.example.ui.components.QuickPlayItem
import com.example.ui.components.computeQuickPlayWindow
import com.example.ui.components.SleekFlatChip
import com.example.ui.components.SleekPlusChipButton
import com.example.ui.components.rememberRestrainedAmbientTint
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.withGlassShadow
import kotlin.math.absoluteValue

private enum class OnlineHomeRoute(val depth: Int) {
    FEED(0),
    SEARCH(1),
    PLAYLIST(2)
}

internal fun isActiveOnlineTrack(
    track: OnlineTrack,
    activePageUrl: String?,
    activeTitle: String?
): Boolean {
    return if (!activePageUrl.isNullOrBlank()) {
        track.pageUrl.isNotBlank() && track.pageUrl == activePageUrl
    } else {
        activeTitle != null && activeTitle == track.title
    }
}

@Composable
fun OnlineHomeContent(
    onlineViewModel: OnlineViewModel,
    activeStreamTitle: String?,
    isStreamPlaying: Boolean,
    activeStreamPageUrl: String? = null,
    isSearchOpen: Boolean = false,
    onPlayResolvedStream: (ResolvedAudioStream) -> Unit,
    onAddToUpNext: (OnlineTrack) -> Unit = {},
    onOpenNowPlaying: () -> Unit = {},
    onOpenManageTaste: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    topBarContentPadding: Dp = 0.dp,
    bottomContentPadding: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    val uiState by onlineViewModel.uiState.collectAsStateWithLifecycle()
    val atm = LocalGalaAtmosphere.current
    val feedback = LocalUiFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(uiState.onlineEnabled) {
        if (uiState.onlineEnabled) {
            onlineViewModel.loadHomeIfNeeded()
        }
    }

    // Back button closes an open SoundCloud playlist drill-in view
    BackHandler(enabled = uiState.selectedPlaylist != null) {
        onlineViewModel.closePlaylist()
    }

    if (!uiState.onlineEnabled) {
        OnlineStateCard(
            icon = Icons.Rounded.CloudOff,
            title = "Online features disabled",
            body = "Online search and streaming are currently turned off. Switch to Offline for local playback.",
            modifier = modifier.padding(horizontal = 20.dp, vertical = 24.dp)
        )
        return
    }

    var lastActivePlaylist by remember { mutableStateOf<OnlinePlaylist?>(null) }
    LaunchedEffect(uiState.selectedPlaylist) {
        uiState.selectedPlaylist?.let { lastActivePlaylist = it }
    }
    val currentOnlineRoute = when {
        uiState.selectedPlaylist != null -> OnlineHomeRoute.PLAYLIST
        isSearchOpen || uiState.query.isNotBlank() -> OnlineHomeRoute.SEARCH
        else -> OnlineHomeRoute.FEED
    }

    AnimatedContent(
        targetState = currentOnlineRoute,
        transitionSpec = {
            GalaMotion.subviewSlideTransition(forward = targetState.depth >= initialState.depth)
        },
        label = "onlineHomeRouteTransition",
        modifier = Modifier.fillMaxSize()
    ) { route ->
        when (route) {
            OnlineHomeRoute.PLAYLIST -> {
                val activePlaylist = uiState.selectedPlaylist ?: lastActivePlaylist
                if (activePlaylist != null) {
                    OnlinePlaylistDetailView(
                        playlist = activePlaylist,
                        tracks = uiState.playlistTracks,
                        isLoading = uiState.isLoadingPlaylist,
                        activeStreamTitle = activeStreamTitle,
                        activeStreamPageUrl = activeStreamPageUrl,
                        isStreamPlaying = isStreamPlaying,
                        resolvingPageUrl = uiState.resolvingPageUrl,
                        likedUrls = uiState.likedUrls,
                        onBack = {
                            feedback?.buttonTap()
                            onlineViewModel.closePlaylist()
                        },
                        onPlayAll = {
                            feedback?.buttonTap()
                            uiState.playlistTracks.firstOrNull()?.let { first ->
                                onlineViewModel.setQueueAndPlay(uiState.playlistTracks, first, onPlayResolvedStream)
                            }
                        },
                        onPlayTrack = { track ->
                            feedback?.buttonTap()
                            if (isActiveOnlineTrack(track, activeStreamPageUrl, activeStreamTitle)) {
                                onOpenNowPlaying()
                            } else {
                                onlineViewModel.setQueueAndPlay(uiState.playlistTracks, track, onPlayResolvedStream)
                            }
                        },
                        onToggleLike = { track ->
                            feedback?.buttonTap()
                            onlineViewModel.toggleLike(track)
                        },
                        onAddToUpNext = { track ->
                            feedback?.buttonTap()
                            onAddToUpNext(track)
                        },
                        topBarContentPadding = topBarContentPadding,
                        bottomContentPadding = bottomContentPadding,
                        modifier = modifier
                    )
                }
            }

            OnlineHomeRoute.SEARCH -> {
                OnlineSearchContent(
                    onlineViewModel = onlineViewModel,
                    activeStreamTitle = activeStreamTitle,
                    activeStreamPageUrl = activeStreamPageUrl,
                    isStreamPlaying = isStreamPlaying,
                    onPlayResolvedStream = onPlayResolvedStream,
                    onAddToUpNext = onAddToUpNext,
                    onOpenNowPlaying = onOpenNowPlaying,
                    topBarContentPadding = topBarContentPadding,
                    bottomContentPadding = bottomContentPadding,
                    modifier = modifier
                )
            }

            OnlineHomeRoute.FEED -> {
    // ===== REDESIGNED STUDIO FLOW SOUNDCLOUD HOME FEED =====
    val quickPlayPool = remember(
        uiState.quickPlayTracks,
        uiState.trendingTracks,
        uiState.recentTracks,
        uiState.quickPicks,
        uiState.madeForYouTracks,
        uiState.forYouTracks,
        uiState.drawerShelves
    ) {
        val rawPool = uiState.quickPlayTracks +
            uiState.trendingTracks +
            uiState.recentTracks.take(6) +
            uiState.quickPicks +
            uiState.madeForYouTracks +
            uiState.forYouTracks +
            uiState.drawerShelves.flatMap { it.tracks }
        val seenUrls = HashSet<String>()
        val seenKeys = HashSet<String>()
        val nonAlnumRegex = Regex("[^a-z0-9]+")
        val deduped = ArrayList<OnlineTrack>(200)
        for (track in rawPool) {
            if (track.pageUrl.isBlank() || !seenUrls.add(track.pageUrl)) continue
            val normKey = "${track.title.lowercase().replace(nonAlnumRegex, " ").trim()}|" +
                track.artist.lowercase().replace(nonAlnumRegex, " ").trim()
            if (!seenKeys.add(normKey)) continue
            deduped.add(track)
            if (deduped.size >= 200) break
        }
        deduped
    }
    var quickPlayAnchorUrl by remember { mutableStateOf<String?>(null) }
    var quickPlayLeftCount by remember { mutableStateOf(QUICK_PLAY_SIDE_COUNT) }
    var quickPlayRightCount by remember { mutableStateOf(QUICK_PLAY_SIDE_COUNT) }
    val quickPlayAnchorIdx = remember(quickPlayPool, quickPlayAnchorUrl) {
        val saved = quickPlayAnchorUrl?.let { id -> quickPlayPool.indexOfFirst { it.pageUrl == id } } ?: -1
        if (saved >= 0) saved else minOf(QUICK_PLAY_SIDE_COUNT, (quickPlayPool.size / 2).coerceAtLeast(0))
    }
    LaunchedEffect(quickPlayPool) {
        if (quickPlayPool.isEmpty()) {
            quickPlayAnchorUrl = null
        } else if (quickPlayAnchorUrl == null || quickPlayPool.none { it.pageUrl == quickPlayAnchorUrl }) {
            quickPlayAnchorUrl = quickPlayPool.getOrNull(
                minOf(QUICK_PLAY_SIDE_COUNT, quickPlayPool.size / 2)
            )?.pageUrl
            quickPlayLeftCount = QUICK_PLAY_SIDE_COUNT
            quickPlayRightCount = QUICK_PLAY_SIDE_COUNT
        }
    }
    val quickPlayWindow = remember(quickPlayPool.size, quickPlayAnchorIdx, quickPlayLeftCount, quickPlayRightCount) {
        computeQuickPlayWindow(
            totalSize = quickPlayPool.size,
            anchorIndex = quickPlayAnchorIdx,
            leftCount = quickPlayLeftCount,
            rightCount = quickPlayRightCount
        )
    }
    val visibleQuickPlayPool = remember(quickPlayPool, quickPlayWindow) {
        if (quickPlayWindow.endExclusive > quickPlayWindow.start) {
            quickPlayPool.subList(quickPlayWindow.start, quickPlayWindow.endExclusive)
        } else {
            emptyList()
        }
    }
    val quickPlayItems = remember(visibleQuickPlayPool, activeStreamPageUrl, activeStreamTitle, isStreamPlaying, uiState.resolvingPageUrl) {
        visibleQuickPlayPool.map { track ->
            QuickPlayItem(
                id = track.pageUrl,
                title = track.title,
                artist = track.artist,
                artworkUrl = track.thumbnailUrl,
                isCurrent = isActiveOnlineTrack(track, activeStreamPageUrl, activeStreamTitle),
                isPlaying = isStreamPlaying,
                isResolving = uiState.resolvingPageUrl == track.pageUrl
            )
        }
    }
    var activeFlowTrack by remember {
        mutableStateOf<OnlineTrack?>(
            visibleQuickPlayPool.getOrNull(quickPlayWindow.centerOffset)
                ?: visibleQuickPlayPool.firstOrNull()
        )
    }
    LaunchedEffect(visibleQuickPlayPool) {
        val current = activeFlowTrack
        if (current == null || visibleQuickPlayPool.none { it.pageUrl == current.pageUrl }) {
            activeFlowTrack = visibleQuickPlayPool.getOrNull(quickPlayWindow.centerOffset)
                ?: visibleQuickPlayPool.firstOrNull()
        }
    }
    val ambientTint = rememberRestrainedAmbientTint(
        cacheKey = activeFlowTrack?.thumbnailUrl?.takeIf { it.isNotBlank() } ?: activeFlowTrack?.pageUrl,
        model = activeFlowTrack?.thumbnailUrl?.takeIf { it.isNotBlank() },
        fallback = Color(0xFF172636)
    )
    var showExtraGenres by remember { mutableStateOf(false) }
    var allMusicChipActive by remember { mutableStateOf(true) }

    val featuredTrack = remember(uiState.madeForYouTracks, uiState.forYouTracks, uiState.trendingTracks) {
        uiState.madeForYouTracks.firstOrNull()
            ?: uiState.forYouTracks.firstOrNull()
            ?: uiState.trendingTracks.lastOrNull()
    }
    val forYouSource = remember(uiState.forYouTracks, uiState.recentTracks, uiState.trendingTracks) {
        when {
            uiState.forYouTracks.isNotEmpty() -> uiState.forYouTracks
            uiState.recentTracks.isNotEmpty() -> (uiState.recentTracks + uiState.trendingTracks).distinctBy { it.pageUrl }
            else -> uiState.trendingTracks
        }
    }
    val forYouColumns = remember(forYouSource) {
        forYouSource.chunked(5).take(14)
    }
    val listState = rememberLazyListState()
    val feedPagination = uiState.feedPagination
    val forYouVerticalTracks = remember(feedPagination.items, uiState.forYouTracks) {
        if (feedPagination.items.isNotEmpty()) feedPagination.items else uiState.forYouTracks
    }
    val historyTracks = remember(uiState.recentlyPlayedFromDb, uiState.recentTracks) {
        if (uiState.recentlyPlayedFromDb.isNotEmpty()) uiState.recentlyPlayedFromDb else uiState.recentTracks
    }
    val historyColumns = remember(historyTracks) {
        historyTracks.chunked(5)
    }
    val quickPickColumns = remember(uiState.quickPicks) {
        uiState.quickPicks.chunked(4).take(16)
    }
    val topGenreChips = remember(uiState.selectedPreferenceGenres, showExtraGenres) {
        val selected = uiState.selectedPreferenceGenres.filter { it.isNotBlank() }.distinct()
        val defaults = listOf("Phonk", "Brazilian Phonk", "Hip-Hop", "Electronic", "Pop", "Lo-fi")
        val base = if (selected.isNotEmpty()) {
            selected + if (showExtraGenres) defaults.filterNot { d -> selected.any { it.equals(d, ignoreCase = true) } } else emptyList()
        } else {
            if (showExtraGenres) defaults + listOf("Bollywood", "Punjabi", "Rock", "Classical") else defaults.take(4)
        }
        base.distinct()
    }
    var isDiscoveryDrawerExpanded by remember { mutableStateOf(true) }
    var selectedDrawerShelfIndex by remember(uiState.drawerMode, uiState.drawerShelves.size) {
        mutableStateOf(0)
    }
    val isRefreshingFeed = uiState.isLoadingHome || uiState.isLoadingCharts

    // Mark real cold startup timing once Home composes
    LaunchedEffect(Unit) {
        PerformanceTracker.markFirstHomeRendered()
    }

    // Infinite scroll prefetch: fetch next page before user hits the bottom without flashing
    LaunchedEffect(listState, feedPagination.isEndReached, feedPagination.isLoadingMore, feedPagination.isLoadingInitial) {
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = info.totalItemsCount
            total > 4 && lastVisible >= (total - 5)
        }
            .distinctUntilChanged()
            .filter { it }
            .collect {
                if (!feedPagination.isLoadingMore && !feedPagination.isLoadingInitial && !feedPagination.isEndReached) {
                    onlineViewModel.loadMoreForYou()
                }
            }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val radius = maxOf(size.width, size.height) * 0.72f
                val brush = Brush.radialGradient(
                    colors = listOf(ambientTint.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset(size.width * 0.50f, size.height * 0.26f),
                    radius = radius
                )
                onDrawBehind {
                    drawRect(brush = brush)
                }
            }
    ) {
        val isCompactWidth = maxWidth < 380.dp
        val waveformW = if (isCompactWidth) 42.dp else 58.dp

        com.example.ui.components.VinylPullToRefreshContainer(
            isRefreshing = isRefreshingFeed,
            onRefresh = { onlineViewModel.loadHomeFeed(forceRefresh = true) },
            topInset = topBarContentPadding,
            refreshingLabel = "Refreshing flow…",
            modifier = Modifier.fillMaxSize()
        ) {
        val hasSeed = uiState.homeSeedTitle.isNotBlank() || uiState.homeSeedQuery.isNotBlank()
        val familiarList = remember(uiState.familiarHomeTracks, uiState.forYouTracks) {
            uiState.familiarHomeTracks.ifEmpty { uiState.forYouTracks }
        }
        val allList = remember(uiState.allHomeTracks, uiState.familiarHomeTracks, uiState.trendingTracks) {
            uiState.allHomeTracks.ifEmpty {
                (uiState.familiarHomeTracks + uiState.trendingTracks).distinctBy { it.pageUrl }
            }
        }
        val activeSeedLabel = remember(uiState.homeSeedTitle, uiState.homeSeedQuery) {
            uiState.homeSeedTitle.ifBlank { uiState.homeSeedQuery }.trim()
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = topBarContentPadding + 6.dp,
                bottom = bottomContentPadding + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            if (!hasSeed && familiarList.isEmpty() && allList.isEmpty() && !uiState.isLoadingHome) {
                item(key = "search_first_hero") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 88.dp)
                            .testTag("home_search_first_hero"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            Color(0xFF00E5FF).copy(alpha = 0.22f),
                                            Color(0xFF53D6C0).copy(alpha = 0.14f)
                                        )
                                    )
                                )
                                .border(1.dp, Color(0xFF00E5FF).copy(alpha = 0.35f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search songs",
                                tint = Color(0xFF00E5FF),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Text(
                            text = "Start with a song",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color(0xFFF5F8FC)
                        )
                        Text(
                            text = "Search any song and Gala builds your homepage from tracks familiar to it.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF9EA6B8),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Button(
                            onClick = {
                                feedback?.buttonTap()
                                onOpenSearch()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF00E5FF),
                                contentColor = Color(0xFF061117)
                            ),
                            shape = CircleShape,
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("home_search_first_cta")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Search songs",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                }
                return@LazyColumn
            }

            // Top Familiar/All chips removed from Home screen (available inside the player).

            if (!uiState.errorMessage.isNullOrBlank()) {
                item(key = "online_error") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.24f))
                            .padding(12.dp)
                            .testTag("online_error_card"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = "Error",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = uiState.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFF3F6FA),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onlineViewModel.loadHomeFeed(forceRefresh = true) }) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Retry",
                                tint = Color(0xFFF3F6FA),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (uiState.isLoadingHome && familiarList.isEmpty() && allList.isEmpty()) {
                item(key = "home_loading") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 72.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = Color(0xFF53D6C0),
                            strokeWidth = 2.2.dp
                        )
                        Text(
                            text = if (activeSeedLabel.isNotBlank()) "Finding songs familiar to $activeSeedLabel…" else "Finding similar songs…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFA0A9BB)
                        )
                    }
                }
                return@LazyColumn
            }

            // 2. YouTube Music-style multi-section Home layout (All mode, same-genre tracks)
            val primarySeededTracks = allList
            val secondarySeededTracks = (uiState.trendingTracks + uiState.forYouTracks + familiarList).distinctBy { it.pageUrl }
            if (primarySeededTracks.isNotEmpty() || secondarySeededTracks.isNotEmpty()) {
                ytMusicStyleHomeSections(
                    primaryTracks = primarySeededTracks,
                    secondaryTracks = secondarySeededTracks,
                    historyTracks = uiState.recentTracks,
                    historyRemixTracks = uiState.historyGenreRemixTracks,
                    playlists = uiState.recommendedPlaylists,
                    seedLabel = activeSeedLabel,
                    activeStreamPageUrl = activeStreamPageUrl,
                    activeStreamTitle = activeStreamTitle,
                    resolvingPageUrl = uiState.resolvingPageUrl,
                    likedUrls = uiState.likedUrls,
                    isStreamPlaying = isStreamPlaying,
                    onPlayTrack = { track, queue ->
                        feedback?.buttonTap()
                        onlineViewModel.setQueueAndPlayWithYtRefresh(
                            queue,
                            track,
                            onReady = onPlayResolvedStream
                        )
                    },
                    onOpenNowPlaying = {
                        feedback?.buttonTap()
                        onOpenNowPlaying()
                    },
                    onToggleLike = { track ->
                        feedback?.buttonTap()
                        onlineViewModel.toggleLike(track)
                    },
                    onAddToQueue = { track ->
                        feedback?.buttonTap()
                        onAddToUpNext(track)
                    },
                    onOpenPlaylist = { playlist ->
                        feedback?.buttonTap()
                        onlineViewModel.openPlaylist(playlist)
                    }
                )
                return@LazyColumn
            }
            if (false && forYouColumns.isNotEmpty()) {
                item(key = "for_you_songs_section") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.testTag("for_you_section")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "FAMILIAR",
                                    style = MaterialTheme.typography.displaySmall.copy(
                                        fontWeight = FontWeight.Black,
                                        fontSize = if (isCompactWidth) 30.sp else 36.sp,
                                        letterSpacing = 3.2.sp,
                                        lineHeight = 40.sp
                                    ),
                                    color = Color(0xFFF8FAFC),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("for_you_wide_heading")
                                )
                                SleekFlatChip(
                                    label = "Play all",
                                    selected = false,
                                    onClick = {
                                        feedback?.buttonTap()
                                        forYouSource.firstOrNull()?.let { first ->
                                            onlineViewModel.setQueueAndPlay(
                                                forYouSource,
                                                first,
                                                onPlayResolvedStream
                                            )
                                        }
                                    },
                                    testTag = "for_you_play_all",
                                    height = 30.dp
                                )
                            }
                        }

                        if (uiState.isLoadingCharts) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = Color(0xFF53D6C0), strokeWidth = 2.2.dp)
                            }
                        } else {
                            val pagerState = rememberPagerState(pageCount = { forYouColumns.size })
                            HorizontalPager(
                                state = pagerState,
                                contentPadding = PaddingValues(start = 16.dp, end = 34.dp),
                                pageSpacing = 12.dp,
                                flingBehavior = PagerDefaults.flingBehavior(
                                    state = pagerState,
                                    snapAnimationSpec = androidx.compose.animation.core.spring(
                                        dampingRatio = 0.86f,
                                        stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
                                    )
                                )
                            ) { page ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                                                .absoluteValue.coerceIn(0f, 1f)
                                            alpha = lerp(1f, 0.72f, pageOffset)
                                        },
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    forYouColumns[page].forEach { track ->
                                        val isCurrent = isActiveOnlineTrack(track, activeStreamPageUrl, activeStreamTitle)
                                        OnlineTrendingCleanRow(
                                            track = track,
                                            isResolving = uiState.resolvingPageUrl == track.pageUrl,
                                            isCurrent = isCurrent,
                                            isPlaying = isStreamPlaying,
                                            isLiked = track.pageUrl in uiState.likedUrls,
                                            showWaveform = true,
                                            waveformWidthDp = waveformW,
                                            onToggleLike = {
                                                feedback?.buttonTap()
                                                onlineViewModel.toggleLike(track)
                                            },
                                            onAddToQueue = {
                                                feedback?.buttonTap()
                                                onAddToUpNext(track)
                                            },
                                            onClick = {
                                                feedback?.buttonTap()
                                                if (isCurrent) {
                                                    onOpenNowPlaying()
                                                } else {
                                                    onlineViewModel.setQueueAndPlay(
                                                        forYouSource,
                                                        track,
                                                        onPlayResolvedStream
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3b. Smart Discovery Drawer:
            //  - Selected preferences -> trending songs in each picked song's genre
            //  - Skipped & no history -> World Trending until user listens to any song
            //  - Has history -> dynamically formed from user's listening history
            // Legacy discovery drawer & unseeded sections are intentionally disabled
            return@LazyColumn
            item(key = "smart_discovery_drawer") {
                val drawerTitle = when (uiState.drawerMode) {
                    DiscoveryDrawerMode.PREFERENCE_GENRES -> "GENRE TASTE DRAWER"
                    DiscoveryDrawerMode.WORLD_TRENDING -> "WORLD TRENDING DRAWER"
                    DiscoveryDrawerMode.HISTORY -> "LISTENING HISTORY DRAWER"
                }
                val drawerSubtitle = when (uiState.drawerMode) {
                    DiscoveryDrawerMode.PREFERENCE_GENRES -> "Trending in the genres of your selected songs"
                    DiscoveryDrawerMode.WORLD_TRENDING -> "World trending until you listen to any song"
                    DiscoveryDrawerMode.HISTORY -> "Formed from the songs & genres you play"
                }
                val safeShelfIndex = selectedDrawerShelfIndex.coerceIn(0, (uiState.drawerShelves.size - 1).coerceAtLeast(0))
                val activeShelf: OnlineMixShelf? = uiState.drawerShelves.getOrNull(safeShelfIndex)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF101926).copy(alpha = 0.88f),
                                    Color(0xFF0A0F18).copy(alpha = 0.94f)
                                )
                            )
                        )
                        .border(
                            width = 1.dp,
                            color = Color(0xFF00E5FF).copy(alpha = 0.22f),
                            shape = RoundedCornerShape(22.dp)
                        )
                        .testTag("discovery_drawer_card")
                ) {
                    // Drawer header handle row
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                feedback?.buttonTap()
                                isDiscoveryDrawerExpanded = !isDiscoveryDrawerExpanded
                            }
                            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)
                            .testTag("discovery_drawer_toggle")
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(bottom = 8.dp)
                                .width(36.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.26f))
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = drawerTitle,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Black,
                                        fontSize = 13.5.sp,
                                        letterSpacing = 1.6.sp
                                    ),
                                    color = Color(0xFF00E5FF),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = drawerSubtitle,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                    color = Color(0xFF9FB0C7),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    feedback?.buttonTap()
                                    onlineViewModel.refreshDiscoveryDrawer(forceRefresh = true)
                                },
                                modifier = Modifier.testTag("discovery_drawer_refresh")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh drawer",
                                    tint = Color(0xFFCBD5E1),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    feedback?.buttonTap()
                                    isDiscoveryDrawerExpanded = !isDiscoveryDrawerExpanded
                                },
                                modifier = Modifier.testTag("discovery_drawer_expand_icon")
                            ) {
                                Icon(
                                    imageVector = if (isDiscoveryDrawerExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (isDiscoveryDrawerExpanded) "Collapse drawer" else "Expand drawer",
                                    tint = Color(0xFFF3F6FA),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = isDiscoveryDrawerExpanded,
                        enter = GalaMotion.sectionExpandEnter(),
                        exit = GalaMotion.sectionShrinkExit()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            when {
                                uiState.isLoadingDrawer && uiState.drawerShelves.isEmpty() -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 18.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CircularProgressIndicator(
                                            color = Color(0xFF00E5FF),
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = "Building your drawer…",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFF9FB0C7)
                                        )
                                    }
                                }
                                uiState.drawerShelves.isEmpty() -> {
                                    Text(
                                        text = "Pull to refresh or play a song to fill your drawer.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF9FB0C7),
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                    )
                                }
                                else -> {
                                    // Genre / World / History chips inside the drawer
                                    LazyRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentPadding = PaddingValues(horizontal = 14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(
                                            count = uiState.drawerShelves.size,
                                            key = { index -> "drawer_${uiState.drawerShelves[index].id}_$index" }
                                        ) { index ->
                                            val shelf = uiState.drawerShelves[index]
                                            SleekFlatChip(
                                                label = shelf.title,
                                                selected = index == safeShelfIndex,
                                                onClick = {
                                                    feedback?.tabSwitch()
                                                    selectedDrawerShelfIndex = index
                                                },
                                                testTag = "drawer_shelf_chip_$index"
                                            )
                                        }
                                    }

                                    if (activeShelf != null) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = activeShelf.subtitle,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = Color(0xFFE2E8F0),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            SleekFlatChip(
                                                label = "Play all",
                                                selected = false,
                                                height = 28.dp,
                                                onClick = {
                                                    feedback?.buttonTap()
                                                    activeShelf.tracks.firstOrNull()?.let { first ->
                                                        onlineViewModel.setQueueAndPlay(
                                                            activeShelf.tracks,
                                                            first,
                                                            onPlayResolvedStream
                                                        )
                                                    }
                                                },
                                                testTag = "drawer_play_all"
                                            )
                                        }

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            activeShelf.tracks.take(8).forEach { track ->
                                                val isCurrent = isActiveOnlineTrack(track, activeStreamPageUrl, activeStreamTitle)
                                                OnlineTrendingCleanRow(
                                                    track = track,
                                                    isResolving = uiState.resolvingPageUrl == track.pageUrl,
                                                    isCurrent = isCurrent,
                                                    isPlaying = isStreamPlaying,
                                                    isLiked = track.pageUrl in uiState.likedUrls,
                                                    showWaveform = false,
                                                    waveformWidthDp = waveformW,
                                                    onToggleLike = {
                                                        feedback?.buttonTap()
                                                        onlineViewModel.toggleLike(track)
                                                    },
                                                    onAddToQueue = {
                                                        feedback?.buttonTap()
                                                        onAddToUpNext(track)
                                                    },
                                                    onClick = {
                                                        feedback?.buttonTap()
                                                        if (isCurrent) {
                                                            onOpenNowPlaying()
                                                        } else {
                                                            onlineViewModel.setQueueAndPlay(
                                                                activeShelf.tracks,
                                                                track,
                                                                onPlayResolvedStream
                                                            )
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. "New from <Artist>" peeking cleanly below Trending
            if (featuredTrack != null) {
                item(key = "featured_release_banner") {
                    val isCurrent = isActiveOnlineTrack(featuredTrack, activeStreamPageUrl, activeStreamTitle)
                    val headerLabel = if (featuredTrack.artist.isNotBlank() && !featuredTrack.artist.equals("Unknown", ignoreCase = true)) {
                        "New from ${featuredTrack.artist}"
                    } else {
                        "Featured pick"
                    }
                    Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                        OnlineFeaturedReleaseCard(
                            track = featuredTrack,
                            headerLabel = headerLabel,
                            isResolving = uiState.resolvingPageUrl == featuredTrack.pageUrl,
                            isCurrent = isCurrent,
                            isPlaying = isStreamPlaying,
                            onClick = {
                                feedback?.buttonTap()
                                if (isCurrent) {
                                    onOpenNowPlaying()
                                } else {
                                    onlineViewModel.resolveForPlayback(featuredTrack, onReady = onPlayResolvedStream)
                                }
                            }
                        )
                    }
                }
            }

            // 4b. "History" shifted comfortably below Featured Pick with extra breathing room
            if (historyColumns.isNotEmpty()) {
                item(key = "history_songs_section") {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .testTag("home_history_section")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "History",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 20.sp
                                    ),
                                    color = Color(0xFFF3F6FA),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${uiState.recentTracks.size} played",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF9EA6B8),
                                    maxLines = 1
                                )
                            }
                            SleekFlatChip(
                                label = "Play all",
                                selected = false,
                                onClick = {
                                    feedback?.buttonTap()
                                    uiState.recentTracks.firstOrNull()?.let { first ->
                                        onlineViewModel.setQueueAndPlay(
                                            uiState.recentTracks,
                                            first,
                                            onPlayResolvedStream
                                        )
                                    }
                                },
                                testTag = "online_history_play_all",
                                height = 30.dp
                            )
                        }

                        val historyPagerState = rememberPagerState(pageCount = { historyColumns.size })
                        HorizontalPager(
                            state = historyPagerState,
                            contentPadding = PaddingValues(start = 16.dp, end = if (historyColumns.size > 1) 34.dp else 16.dp),
                            pageSpacing = 12.dp,
                            flingBehavior = PagerDefaults.flingBehavior(
                                state = historyPagerState,
                                snapAnimationSpec = androidx.compose.animation.core.spring(
                                    dampingRatio = 0.86f,
                                    stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
                                )
                            )
                        ) { page ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        val pageOffset = ((historyPagerState.currentPage - page) + historyPagerState.currentPageOffsetFraction)
                                            .absoluteValue.coerceIn(0f, 1f)
                                        alpha = lerp(1f, 0.72f, pageOffset)
                                    },
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                historyColumns[page].forEach { track ->
                                    val isCurrent = isActiveOnlineTrack(track, activeStreamPageUrl, activeStreamTitle)
                                    OnlineTrendingCleanRow(
                                        track = track,
                                        isResolving = uiState.resolvingPageUrl == track.pageUrl,
                                        isCurrent = isCurrent,
                                        isPlaying = isStreamPlaying,
                                        isLiked = track.pageUrl in uiState.likedUrls,
                                        showWaveform = true,
                                        waveformWidthDp = waveformW,
                                        onToggleLike = {
                                            feedback?.buttonTap()
                                            onlineViewModel.toggleLike(track)
                                        },
                                        onAddToQueue = {
                                            feedback?.buttonTap()
                                            onAddToUpNext(track)
                                        },
                                        onClick = {
                                            feedback?.buttonTap()
                                            if (isCurrent) {
                                                onOpenNowPlaying()
                                            } else {
                                                onlineViewModel.setQueueAndPlay(
                                                    uiState.recentTracks,
                                                    track,
                                                    onPlayResolvedStream
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Quick picks clean horizontal pager (below fold)
            if (quickPickColumns.isNotEmpty()) {
                item(key = "quick_picks_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Quick picks",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp
                                ),
                                color = Color(0xFFF3F6FA),
                                modifier = Modifier.weight(1f)
                            )
                            SleekFlatChip(
                                label = "Play all",
                                selected = false,
                                onClick = {
                                    feedback?.buttonTap()
                                    uiState.quickPicks.firstOrNull()?.let { first ->
                                        onlineViewModel.setQueueAndPlay(
                                            uiState.quickPicks,
                                            first,
                                            onPlayResolvedStream
                                        )
                                    }
                                },
                                testTag = "online_quick_picks_play_all",
                                height = 30.dp
                            )
                        }

                        val pagerState = rememberPagerState(pageCount = { quickPickColumns.size })
                        HorizontalPager(
                            state = pagerState,
                            contentPadding = PaddingValues(start = 16.dp, end = 34.dp),
                            pageSpacing = 12.dp,
                            flingBehavior = PagerDefaults.flingBehavior(state = pagerState)
                        ) { page ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                                            .absoluteValue.coerceIn(0f, 1f)
                                        alpha = lerp(1f, 0.72f, pageOffset)
                                    },
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                quickPickColumns[page].forEach { track ->
                                    val isCurrent = isActiveOnlineTrack(track, activeStreamPageUrl, activeStreamTitle)
                                    OnlineTrendingCleanRow(
                                        track = track,
                                        isResolving = uiState.resolvingPageUrl == track.pageUrl,
                                        isCurrent = isCurrent,
                                        isPlaying = isStreamPlaying,
                                        isLiked = track.pageUrl in uiState.likedUrls,
                                        showWaveform = true,
                                        waveformWidthDp = waveformW,
                                        onToggleLike = {
                                            feedback?.buttonTap()
                                            onlineViewModel.toggleLike(track)
                                        },
                                        onAddToQueue = {
                                            feedback?.buttonTap()
                                            onAddToUpNext(track)
                                        },
                                        onClick = {
                                            feedback?.buttonTap()
                                            if (isCurrent) {
                                                onOpenNowPlaying()
                                            } else {
                                                onlineViewModel.setQueueAndPlay(
                                                    uiState.quickPicks,
                                                    track,
                                                    onPlayResolvedStream
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5b. "Mixed for you" — 5–6 auto-generated 2×2 mosaic cards (20–30 tracks inside each)
            if (uiState.mixedForYouShelves.isNotEmpty()) {
                item(key = "mixed_for_you_mosaic_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Mixed for you",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp
                            ),
                            color = Color(0xFFF3F6FA),
                            modifier = Modifier.padding(horizontal = 18.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(
                                items = uiState.mixedForYouShelves,
                                key = { it.id }
                            ) { shelf ->
                                OnlineMixMosaicCard(
                                    shelf = shelf,
                                    onClick = {
                                        feedback?.buttonTap()
                                        onlineViewModel.openMixShelf(shelf)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 5c. "Because you like [Genre/Artist]" — 12–20 matching tracks
            if (uiState.becauseYouLikeTracks.isNotEmpty()) {
                item(key = "because_you_like_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = uiState.becauseYouLikeTitle.ifBlank { "Because you like Discovery" },
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp
                                ),
                                color = Color(0xFFF3F6FA),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            SleekFlatChip(
                                label = "Play all",
                                selected = false,
                                onClick = {
                                    feedback?.buttonTap()
                                    uiState.becauseYouLikeTracks.firstOrNull()?.let { first ->
                                        onlineViewModel.setQueueAndPlay(
                                            uiState.becauseYouLikeTracks,
                                            first,
                                            onPlayResolvedStream
                                        )
                                    }
                                },
                                testTag = "online_because_play_all",
                                height = 30.dp
                            )
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(
                                items = uiState.becauseYouLikeTracks,
                                key = { "byl_${it.pageUrl}" }
                            ) { track ->
                                val isCurrent = isActiveOnlineTrack(track, activeStreamPageUrl, activeStreamTitle)
                                OnlineSquareTrackCard(
                                    track = track,
                                    isCurrent = isCurrent,
                                    isPlaying = isStreamPlaying,
                                    isResolving = uiState.resolvingPageUrl == track.pageUrl,
                                    isLiked = track.pageUrl in uiState.likedUrls,
                                    onToggleLike = {
                                        feedback?.buttonTap()
                                        onlineViewModel.toggleLike(track)
                                    },
                                    onClick = {
                                        feedback?.buttonTap()
                                        if (isCurrent) {
                                            onOpenNowPlaying()
                                        } else {
                                            onlineViewModel.setQueueAndPlay(
                                                uiState.becauseYouLikeTracks,
                                                track,
                                                onPlayResolvedStream
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 6. Playlists & mixes
            if (uiState.recommendedPlaylists.isNotEmpty()) {
                item(key = "recommended_playlists_section") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Playlists & mixes",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp
                            ),
                            color = Color(0xFFF3F6FA),
                            modifier = Modifier.padding(horizontal = 18.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(
                                items = uiState.recommendedPlaylists,
                                key = { "pl_${it.pageUrl}" }
                            ) { playlist ->
                                OnlinePlaylistCard(
                                    playlist = playlist,
                                    onClick = {
                                        feedback?.buttonTap()
                                        onlineViewModel.openPlaylist(playlist)
                                    }
                                )
                            }
                        }
                    }
                }
            }

        // 6. Your liked tracks
        if (uiState.likedTracks.isNotEmpty()) {
            item(key = "liked_online_section") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Your liked tracks",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 21.sp
                        ),
                        color = atm.textPrimary,
                        modifier = Modifier.padding(horizontal = 18.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = uiState.likedTracks,
                            key = { "liked_${it.pageUrl}" }
                        ) { track ->
                            val isCurrent = isActiveOnlineTrack(track, activeStreamPageUrl, activeStreamTitle)
                            OnlineSquareTrackCard(
                                track = track,
                                isCurrent = isCurrent,
                                isPlaying = isStreamPlaying,
                                isResolving = uiState.resolvingPageUrl == track.pageUrl,
                                isLiked = true,
                                onToggleLike = {
                                    feedback?.buttonTap()
                                    onlineViewModel.toggleLike(track)
                                },
                                onClick = {
                                    feedback?.buttonTap()
                                    if (isCurrent) {
                                        onOpenNowPlaying()
                                    } else {
                                        onlineViewModel.setQueueAndPlay(
                                            uiState.likedTracks,
                                            track,
                                            onPlayResolvedStream
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        // 7. Separate Discovery Mix (outside user's usual genres)
        if (uiState.discoveryMixTracks.isNotEmpty()) {
            item(key = "discovery_mix_section") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Discover Something New",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        ),
                        color = Color(0xFFF3F6FA),
                        modifier = Modifier.padding(horizontal = 18.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = uiState.discoveryMixTracks,
                            key = { "disc_${RecommendationEngine.stableTrackKey(it)}" }
                        ) { track ->
                            val isCurrent = isActiveOnlineTrack(track, activeStreamPageUrl, activeStreamTitle)
                            OnlineSquareTrackCard(
                                track = track,
                                isCurrent = isCurrent,
                                isPlaying = isStreamPlaying,
                                isResolving = uiState.resolvingPageUrl == track.pageUrl,
                                isLiked = track.pageUrl in uiState.likedUrls,
                                onToggleLike = {
                                    feedback?.buttonTap()
                                    onlineViewModel.toggleLike(track)
                                },
                                onClick = {
                                    feedback?.buttonTap()
                                    if (isCurrent) {
                                        onOpenNowPlaying()
                                    } else {
                                        onlineViewModel.setQueueAndPlay(
                                            uiState.discoveryMixTracks,
                                            track,
                                            onPlayResolvedStream
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        // 8. Continuous Infinite-Scrolling Personalized Feed (appends without rebuilding or resetting scroll)
        if (forYouVerticalTracks.isNotEmpty()) {
            item(key = "infinite_for_you_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (uiState.activeGenreChip.equals("All Music", ignoreCase = true)) {
                            "More For You"
                        } else {
                            "More ${uiState.activeGenreChip}"
                        },
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        ),
                        color = Color(0xFFF3F6FA)
                    )
                    Text(
                        text = uiState.madeForYouSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF9EA6B8)
                    )
                }
            }

            itemsIndexed(
                items = forYouVerticalTracks,
                key = { idx, track -> "fy_inf_${RecommendationEngine.stableTrackKey(track)}_$idx" }
            ) { _, track ->
                val isCurrent = isActiveOnlineTrack(track, activeStreamPageUrl, activeStreamTitle)
                Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                    OnlineTrendingCleanRow(
                        track = track,
                        isResolving = uiState.resolvingPageUrl == track.pageUrl,
                        isCurrent = isCurrent,
                        isPlaying = isStreamPlaying,
                        isLiked = track.pageUrl in uiState.likedUrls,
                        showWaveform = true,
                        waveformWidthDp = waveformW,
                        onToggleLike = {
                            feedback?.buttonTap()
                            onlineViewModel.toggleLike(track)
                        },
                        onAddToQueue = {
                            feedback?.buttonTap()
                            onAddToUpNext(track)
                        },
                        onRemoveFromHistory = {
                            feedback?.buttonTap()
                            onlineViewModel.removeTrackFromRecommendationHistory(track)
                        },
                        onClick = {
                            feedback?.buttonTap()
                            if (isCurrent) {
                                onOpenNowPlaying()
                            } else {
                                onlineViewModel.setQueueAndPlay(
                                    forYouVerticalTracks,
                                    track,
                                    onPlayResolvedStream
                                )
                            }
                        }
                    )
                }
            }

            item(key = "infinite_for_you_footer") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                        .testTag("home_feed_pagination_footer"),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        feedPagination.isLoadingMore -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = Color(0xFF53D6C0),
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Loading more ${uiState.activeGenreChip}…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF9EA6B8)
                                )
                            }
                        }
                        feedPagination.errorMessage != null -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = feedPagination.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFFFB4AB),
                                    modifier = Modifier.weight(1f)
                                )
                                SleekFlatChip(
                                    label = "Retry",
                                    selected = true,
                                    onClick = {
                                        feedback?.buttonTap()
                                        onlineViewModel.loadMoreForYou(retry = true)
                                    },
                                    testTag = "home_feed_retry_button"
                                )
                            }
                        }
                        feedPagination.isEndReached -> {
                            Text(
                                text = "You've reached the end of your ${uiState.activeGenreChip} recommendations.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF7D869B)
                            )
                        }
                    }
                }
            }
        }
    }
        } // end VinylPullToRefreshContainer
    }
            }
        }
    }
}

/**
 * Sleek Search UI matching reference Screenshots 3 & 4:
 * - Blank query: horizontal recent song thumbnails + vertical search history rows
 * - Active query: pill filter chips (Songs | Playlists), Top Result hero card with Play/Save pills,
 *   and flat borderless result rows.
 */
@Composable
private fun OnlineSearchContent(
    onlineViewModel: OnlineViewModel,
    activeStreamTitle: String?,
    isStreamPlaying: Boolean,
    activeStreamPageUrl: String? = null,
    onPlayResolvedStream: (ResolvedAudioStream) -> Unit,
    onAddToUpNext: (OnlineTrack) -> Unit,
    onOpenNowPlaying: () -> Unit,
    topBarContentPadding: Dp = 0.dp,
    bottomContentPadding: Dp,
    modifier: Modifier = Modifier
) {
    val uiState by onlineViewModel.uiState.collectAsStateWithLifecycle()
    val atm = LocalGalaAtmosphere.current
    val feedback = LocalUiFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val savedSongsStore = remember(context) {
        (context.applicationContext as? GalaApplication)?.savedSongsStore
    }
    val savedEntries = savedSongsStore?.savedEntries?.collectAsStateWithLifecycle()?.value.orEmpty()
    val savedIds = remember(savedEntries) { savedEntries.map { it.trackId }.toSet() }
    val downloadingIds = savedSongsStore?.downloadingIds?.collectAsStateWithLifecycle()?.value.orEmpty()
    val downloadProgress = savedSongsStore?.downloadProgress?.collectAsStateWithLifecycle()?.value.orEmpty()
    var songToRemove by remember { mutableStateOf<SavedSongEntry?>(null) }

    songToRemove?.let { entry ->
        RemoveSavedSongDialog(
            entry = entry,
            onDismiss = { songToRemove = null },
            onConfirmRemove = {
                savedSongsStore?.removeSavedSong(entry.trackId)
                Toast.makeText(context, "Removed saved offline copy", Toast.LENGTH_SHORT).show()
                songToRemove = null
            }
        )
    }

    if (uiState.query.isBlank()) {
        val recentThumbs = remember(uiState.recentTracks, uiState.trendingTracks) {
            if (uiState.recentTracks.isNotEmpty()) uiState.recentTracks.take(10)
            else uiState.trendingTracks.take(8)
        }
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = topBarContentPadding + 8.dp,
                bottom = bottomContentPadding + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (recentThumbs.isNotEmpty()) {
                item(key = "recent_header") {
                    Text(
                        text = if (uiState.recentTracks.isNotEmpty()) "Recent searches" else "For you",
                        style = MaterialTheme.typography.titleSmall,
                        color = atm.textSecondary,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)
                    )
                }
                item(key = "recent_thumb_strip") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = recentThumbs,
                            key = { "rt_${it.pageUrl}" }
                        ) { track ->
                            OnlineMiniRecentCard(
                                track = track,
                                onClick = {
                                    feedback?.buttonTap()
                                    keyboard?.hide()
                                    onlineViewModel.resolveForPlayback(
                                        track,
                                        refreshYtQueueFromEngine = true,
                                        onReady = onPlayResolvedStream
                                    )
                                }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }

            if (uiState.recentQueries.isNotEmpty()) {
                items(
                    items = uiState.recentQueries,
                    key = { "rq_$it" }
                ) { q ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                feedback?.buttonTap()
                                keyboard?.hide()
                                onlineViewModel.fillAndSearch(q)
                            }
                            .padding(start = 18.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
                            .testTag("online_recent_query_${q.hashCode()}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = atm.textSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(18.dp))
                        Text(
                            text = q,
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                            color = atm.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                feedback?.buttonTap()
                                onlineViewModel.onQueryChange(q)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NorthWest,
                                contentDescription = "Fill query $q",
                                tint = atm.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            } else if (recentThumbs.isEmpty()) {
                item(key = "empty_search_hint") {
                    OnlineStateCard(
                        icon = Icons.Rounded.Public,
                        title = "Search YouTube Music",
                        body = "Find songs, artists, albums, or paste a YouTube Music link.",
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 20.dp)
                    )
                }
            }
        }
        return
    }

    // Active query / results state (Screenshot 4)
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = topBarContentPadding + 6.dp,
            bottom = bottomContentPadding + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "search_filter_chips") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(OnlineSearchFilter.entries) { filter ->
                    SleekPillChip(
                        label = filter.label,
                        selected = uiState.searchFilter == filter,
                        onClick = {
                            feedback?.tabSwitch()
                            onlineViewModel.onSearchFilterSelect(filter)
                        },
                        testTag = "online_search_filter_${filter.name.lowercase()}"
                    )
                }
            }
        }

        if (!uiState.errorMessage.isNullOrBlank()) {
            item(key = "search_error") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.24f))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    Text(uiState.errorMessage.orEmpty(), style = MaterialTheme.typography.bodySmall, color = atm.textPrimary)
                }
            }
        }

        if (uiState.isSearching && uiState.searchResults.isEmpty() && uiState.searchPlaylists.isEmpty()) {
            item(key = "search_loading") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 56.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = atm.primary, strokeWidth = 2.4.dp)
                    Text(
                        text = "Searching YouTube Music…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = atm.textSecondary
                    )
                }
            }
            return@LazyColumn
        }

        if (uiState.searchFilter == OnlineSearchFilter.PLAYLISTS) {
            if (uiState.searchPlaylists.isEmpty()) {
                item(key = "search_pl_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        NoMediaLoopVideo(height = 185.dp, cornerRadius = 22.dp)
                        OnlineStateCard(
                            icon = Icons.Rounded.QueueMusic,
                            title = "No playlists found",
                            body = "Try another keyword or switch to Songs."
                        )
                    }
                }
            } else {
                items(
                    items = uiState.searchPlaylists,
                    key = { "spl_${it.pageUrl}" }
                ) { playlist ->
                    Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                        OnlinePlaylistRow(
                            playlist = playlist,
                            onClick = {
                                feedback?.buttonTap()
                                keyboard?.hide()
                                onlineViewModel.openPlaylist(playlist)
                            }
                        )
                    }
                }
            }
        } else {
            if (uiState.searchResults.isEmpty()) {
                item(key = "search_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        NoMediaLoopVideo(height = 185.dp, cornerRadius = 22.dp)
                        OnlineStateCard(
                            icon = Icons.Rounded.Public,
                            title = "No matching songs",
                            body = "Type a song or artist to search YouTube Music in real time."
                        )
                    }
                }
            } else {
                val topTrack = uiState.searchResults.first()
                val restTracks = uiState.searchResults.drop(1)
                item(key = "search_top_result") {
                    val isTopCurrent = isActiveOnlineTrack(topTrack, activeStreamPageUrl, activeStreamTitle)
                    Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
                        OnlineTopResultCard(
                            track = topTrack,
                            isResolving = uiState.resolvingPageUrl == topTrack.pageUrl,
                            isCurrent = isTopCurrent,
                            isPlaying = isStreamPlaying,
                            isLiked = topTrack.pageUrl in uiState.likedUrls,
                            onPlay = {
                                feedback?.buttonTap()
                                keyboard?.hide()
                                if (isTopCurrent) {
                                    onOpenNowPlaying()
                                } else {
                                    onlineViewModel.resolveForPlayback(
                                        topTrack,
                                        refreshYtQueueFromEngine = true,
                                        onReady = onPlayResolvedStream
                                    )
                                }
                            },
                            onToggleLike = {
                                feedback?.buttonTap()
                                onlineViewModel.toggleLike(topTrack)
                            },
                            onAddToQueue = {
                                feedback?.buttonTap()
                                onAddToUpNext(topTrack)
                            }
                        )
                    }
                }

                items(
                    items = restTracks,
                    key = { "sr_${it.pageUrl}" }
                ) { track ->
                    val isCurrent = isActiveOnlineTrack(track, activeStreamPageUrl, activeStreamTitle)
                    val stableId = SavedSongIdPolicy.stableTrackId(track.pageUrl)
                    val isSaved = stableId in savedIds
                    val isDownloading = stableId in downloadingIds
                    Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                        OnlineTrackRow(
                            track = track,
                            isResolving = uiState.resolvingPageUrl == track.pageUrl,
                            isCurrent = isCurrent,
                            isPlaying = isStreamPlaying,
                            isLiked = track.pageUrl in uiState.likedUrls,
                            showSongPrefix = true,
                            isSavedOffline = isSaved,
                            isDownloading = isDownloading,
                            downloadProgress = downloadProgress[stableId] ?: 0f,
                            onDownloadClick = {
                                feedback?.buttonTap()
                                if (isSaved) {
                                    songToRemove = savedEntries.firstOrNull { it.trackId == stableId }
                                } else {
                                    savedSongsStore?.downloadTrack(track) { res ->
                                        val msg = res.fold(
                                            onSuccess = { "Saved \"${it.title}\" to internal memory" },
                                            onFailure = { it.message ?: "Failed to save song" }
                                        )
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onToggleLike = {
                                feedback?.buttonTap()
                                onlineViewModel.toggleLike(track)
                            },
                            onAddToQueue = {
                                feedback?.buttonTap()
                                onAddToUpNext(track)
                            },
                            onClick = {
                                feedback?.buttonTap()
                                keyboard?.hide()
                                if (isCurrent) {
                                    onOpenNowPlaying()
                                } else {
                                    onlineViewModel.resolveForPlayback(
                                        track,
                                        refreshYtQueueFromEngine = true,
                                        onReady = onPlayResolvedStream
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SleekPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    SleekFlatChip(
        label = label,
        selected = selected,
        onClick = onClick,
        testTag = testTag
    )
}

@Composable
private fun OnlinePlaylistDetailView(
    playlist: OnlinePlaylist,
    tracks: List<OnlineTrack>,
    isLoading: Boolean,
    activeStreamTitle: String?,
    isStreamPlaying: Boolean,
    activeStreamPageUrl: String? = null,
    resolvingPageUrl: String?,
    likedUrls: Set<String>,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onPlayTrack: (OnlineTrack) -> Unit,
    onToggleLike: (OnlineTrack) -> Unit,
    onAddToUpNext: (OnlineTrack) -> Unit,
    topBarContentPadding: Dp = 0.dp,
    bottomContentPadding: Dp,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val feedback = LocalUiFeedback.current
    val context = LocalContext.current
    val savedSongsStore = remember(context) {
        (context.applicationContext as? GalaApplication)?.savedSongsStore
    }
    val savedEntries = savedSongsStore?.savedEntries?.collectAsStateWithLifecycle()?.value.orEmpty()
    val savedIds = remember(savedEntries) { savedEntries.map { it.trackId }.toSet() }
    val downloadingIds = savedSongsStore?.downloadingIds?.collectAsStateWithLifecycle()?.value.orEmpty()
    val downloadProgress = savedSongsStore?.downloadProgress?.collectAsStateWithLifecycle()?.value.orEmpty()
    var songToRemove by remember { mutableStateOf<SavedSongEntry?>(null) }

    songToRemove?.let { entry ->
        RemoveSavedSongDialog(
            entry = entry,
            onDismiss = { songToRemove = null },
            onConfirmRemove = {
                savedSongsStore?.removeSavedSong(entry.trackId)
                Toast.makeText(context, "Removed saved offline copy", Toast.LENGTH_SHORT).show()
                songToRemove = null
            }
        )
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = topBarContentPadding)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("online_playlist_back")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = atm.textPrimary
                )
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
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
                        tint = atm.textSecondary
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = atm.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${playlist.creator}${if (tracks.isNotEmpty()) " · ${tracks.size} tracks" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = atm.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val glassTokens = LocalGlassTokens.current
            Button(
                onClick = onPlayAll,
                enabled = tracks.isNotEmpty(),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = glassTokens.pillActiveFill,
                    contentColor = glassTokens.textPrimary
                ),
                border = BorderStroke(1.dp, glassTokens.activeRimTopColor),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(48.dp)
                    .padding(end = 6.dp)
                    .testTag("online_playlist_play_all")
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Play", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
        }

        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.4.dp)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(
                    start = 18.dp,
                    end = 18.dp,
                    top = 6.dp,
                    bottom = bottomContentPadding + 20.dp
                ),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(
                    items = tracks,
                    key = { "plitem_${it.pageUrl}" }
                ) { track ->
                    val stableId = SavedSongIdPolicy.stableTrackId(track.pageUrl)
                    val isSaved = stableId in savedIds
                    val isDownloading = stableId in downloadingIds
                    OnlineTrackRow(
                        track = track,
                        isResolving = resolvingPageUrl == track.pageUrl,
                        isCurrent = isActiveOnlineTrack(track, activeStreamPageUrl, activeStreamTitle),
                        isPlaying = isStreamPlaying,
                        isLiked = track.pageUrl in likedUrls,
                        isSavedOffline = isSaved,
                        isDownloading = isDownloading,
                        downloadProgress = downloadProgress[stableId] ?: 0f,
                        onDownloadClick = {
                            feedback?.buttonTap()
                            if (isSaved) {
                                songToRemove = savedEntries.firstOrNull { it.trackId == stableId }
                            } else {
                                savedSongsStore?.downloadTrack(track) { res ->
                                    val msg = res.fold(
                                        onSuccess = { "Saved \"${it.title}\" to internal memory" },
                                        onFailure = { it.message ?: "Failed to save song" }
                                    )
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onToggleLike = { onToggleLike(track) },
                        onAddToQueue = { onAddToUpNext(track) },
                        onClick = { onPlayTrack(track) }
                    )
                }
            }
        }
    }
}

@Composable
fun OnlineScreen(
    onlineViewModel: OnlineViewModel,
    isOfflineMode: Boolean,
    activeStreamTitle: String?,
    isStreamPlaying: Boolean,
    activeStreamPageUrl: String? = null,
    onGoOnline: () -> Unit,
    onOpenStudio: () -> Unit,
    onPlayResolvedStream: (ResolvedAudioStream) -> Unit,
    onAddToUpNext: (OnlineTrack) -> Unit = {},
    onOpenNowPlaying: () -> Unit = {},
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val feedback = LocalUiFeedback.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding() + 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Explore",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = atm.textPrimary
                )
                Text(
                    text = "YouTube Music charts & mixes",
                    style = MaterialTheme.typography.labelSmall,
                    color = atm.textTertiary
                )
            }
            IconButton(
                onClick = {
                    feedback?.buttonTap()
                    onOpenStudio()
                },
                modifier = Modifier.testTag("online_studio_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = "Open Studio & Sync",
                    tint = atm.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        if (isOfflineMode) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OnlineStateCard(
                    icon = Icons.Rounded.CloudOff,
                    title = "Offline Mode is active",
                    body = "Switch to Online to explore YouTube Music For You mixes and personalized songs."
                )
                val glassTokens = LocalGlassTokens.current
                Button(
                    onClick = {
                        feedback?.buttonTap()
                        onGoOnline()
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = glassTokens.pillActiveFill,
                        contentColor = glassTokens.textPrimary
                    ),
                    border = BorderStroke(1.dp, glassTokens.activeRimTopColor),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("online_go_online_button")
                ) {
                    Text("Go Online", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            }
            return@Column
        }

        OnlineHomeContent(
            onlineViewModel = onlineViewModel,
            activeStreamTitle = activeStreamTitle,
            activeStreamPageUrl = activeStreamPageUrl,
            isStreamPlaying = isStreamPlaying,
            onPlayResolvedStream = onPlayResolvedStream,
            onAddToUpNext = onAddToUpNext,
            onOpenNowPlaying = onOpenNowPlaying,
            bottomContentPadding = contentPadding.calculateBottomPadding(),
            modifier = Modifier.weight(1f)
        )
    }
}
