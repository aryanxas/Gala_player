package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.data.local.TrackEntity
import com.example.model.RepeatModeState
import com.example.model.TrackUtils
import com.example.online.AsQueueState
import com.example.online.OnlineTrack
import com.example.online.QueueSource
import com.example.online.UpNextFilter
import com.example.online.UpNextQueueState
import com.example.online.YtMusicRadioChip
import com.example.ui.theme.FrostedGlassBackdropLayer
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.withGlassShadow

/**
 * Flatter, minimal collapsed bottom queue bar anchored at the bottom of Now Playing.
 * Top-center drag handle pill, mix title on the left, queue icon on the right, clean empty center.
 */
@Composable
fun UpNextMixDrawer(
    state: UpNextQueueState,
    isExpanded: Boolean,
    isOfflineMode: Boolean,
    isPlaybackPlaying: Boolean,
    tintColor: Color,
    expandedBodyHeight: Dp,
    onToggleExpanded: () -> Unit,
    onSetExpanded: (Boolean) -> Unit,
    onSelectFilter: (UpNextFilter) -> Unit,
    onPlayTrack: (OnlineTrack) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onMoveTrack: (Int, Int) -> Unit,
    onRemoveTrack: (String) -> Unit,
    onQuickSearchQueryChange: (String) -> Unit,
    onQuickSearchSubmit: () -> Unit,
    onAddFromQuickSearch: (OnlineTrack) -> Unit,
    currentTitle: String = "",
    currentArtist: String = "",
    currentArtUrl: String = "",
    currentDurationMs: Long = 0L,
    isShuffleEnabled: Boolean = false,
    repeatMode: RepeatModeState = RepeatModeState.OFF,
    onToggleShuffle: () -> Unit = {},
    onCycleRepeat: () -> Unit = {},
    onPlayPause: () -> Unit = {},
    onSkipNext: () -> Unit = {},
    queueSource: QueueSource = QueueSource.YT,
    asState: AsQueueState = AsQueueState(),
    modifier: Modifier = Modifier
) {
    val glassTokens = LocalGlassTokens.current
    var cumulativeDrag by remember { mutableFloatStateOf(0f) }
    val barShape = remember { RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp) }

    val peekTitle = when (queueSource) {
        QueueSource.YT -> state.mixTitle
        QueueSource.AS -> when {
            asState.isGenerating -> "AS Mix · Generating…"
            asState.tracks.isNotEmpty() -> "AS Mix"
            else -> "AS Mix"
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(barShape)
            .pointerInput(isExpanded) {
                detectVerticalDragGestures(
                    onDragStart = { cumulativeDrag = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        cumulativeDrag += dragAmount
                        if (!isExpanded && cumulativeDrag < -50f) {
                            cumulativeDrag = 0f
                            onSetExpanded(true)
                        } else if (isExpanded && cumulativeDrag > 65f) {
                            cumulativeDrag = 0f
                            onSetExpanded(false)
                        }
                    }
                )
            }
            .clickable { onToggleExpanded() }
            .testTag("up_next_mix_header")
    ) {
        FrostedGlassBackdropLayer(
            tokens = glassTokens,
            shape = barShape,
            tintFill = Color(0xFF0A0A0F).copy(alpha = if (glassTokens.effectiveBlurEnabled) 0.42f else 0.78f),
            useSheen = false,
            blurMultiplier = 1.0f,
            modifier = Modifier.matchParentSize()
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.8.dp)
                .background(Color.White.copy(alpha = 0.14f))
                .align(Alignment.TopCenter)
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.30f))
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(start = 18.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = peekTitle,
                    style = MaterialTheme.typography.titleMedium.withGlassShadow(glassTokens).copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onToggleExpanded,
                    modifier = Modifier.testTag("up_next_drawer_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QueueMusic,
                        contentDescription = "Expand queue",
                        tint = Color.White.copy(alpha = 0.90f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

/**
 * Full-height flatter dark frosted-glass Queue screen over blurred album artwork.
 * Features Header row (chevron, Queue + dynamic subtitle, Shuffle, Repeat, Overflow),
 * centered frosted-glass "YT | AS" capsule toggle, flat borderless NOW PLAYING row,
 * scrollable UP NEXT • [N] SONGS list, and sticky flat mini-player footer.
 */
@Composable
fun FullQueueOverlay(
    currentTrack: TrackEntity,
    activeOnlineThumbnailUrl: String?,
    activeStreamVideoId: String?,
    currentDurationMs: Long,
    isPlaybackPlaying: Boolean,
    isOfflineMode: Boolean,
    isShuffleEnabled: Boolean,
    repeatMode: RepeatModeState,
    queueSource: QueueSource,
    ytState: UpNextQueueState,
    asState: AsQueueState,
    onSelectQueueSource: (QueueSource) -> Unit,
    onCollapse: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    // YT actions
    onSelectFilter: (UpNextFilter) -> Unit,
    onSelectRadioChip: (YtMusicRadioChip) -> Unit = {},
    onPlayYtTrack: (OnlineTrack) -> Unit,
    onLoadMoreYt: () -> Unit,
    onRetryYt: () -> Unit,
    onMoveYtTrack: (Int, Int) -> Unit,
    onRemoveYtTrack: (String) -> Unit,
    onQuickSearchQueryChange: (String) -> Unit,
    onQuickSearchSubmit: () -> Unit,
    onAddFromQuickSearch: (OnlineTrack) -> Unit,
    // AS (Chosic) actions
    onPlayAsTrack: (OnlineTrack) -> Unit,
    onRetryAs: () -> Unit,
    onOpenAsInteractiveFallback: () -> Unit,
    onMoveAsTrack: (Int, Int) -> Unit,
    onRemoveAsTrack: (String) -> Unit,
    preloadCount: Int = 0,
    onSetPreloadCount: (Int) -> Unit = {},
    preloadedProgressByUrl: Map<String, Float> = emptyMap(),
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val glassTokens = LocalGlassTokens.current
    val keyboard = LocalSoftwareKeyboardController.current
    var showQuickSearch by remember { mutableStateOf(false) }
    var cumulativeDrag by remember { mutableFloatStateOf(0f) }
    var asViewFilter by remember { mutableStateOf(AsQueueViewFilter.ALL) }

    val asResolvedCount = remember(asState.tracks) {
        asState.tracks.count { it.resolvedVideoId.isNotBlank() }
    }
    val asPendingCount = (asState.tracks.size - asResolvedCount).coerceAtLeast(0)
    val displayedAsTracks = remember(asState.tracks, asViewFilter) {
        when (asViewFilter) {
            AsQueueViewFilter.ALL -> asState.tracks
            AsQueueViewFilter.READY -> asState.tracks.filter { it.resolvedVideoId.isNotBlank() }
            AsQueueViewFilter.PENDING -> asState.tracks.filter { it.resolvedVideoId.isBlank() }
        }
    }
    val asFullIndexByUrl = remember(asState.tracks) {
        HashMap<String, Int>(asState.tracks.size * 2).apply {
            asState.tracks.forEachIndexed { idx, t -> put(t.pageUrl, idx) }
        }
    }

    val activeSubtitle = when (queueSource) {
        QueueSource.YT -> "Playing from ${ytState.mixTitle} • ${ytState.tracks.size} tracks"
        QueueSource.AS -> "AS (Chosic Suggestions) • ${asState.tracks.size} tracks"
    }

    val activeCount = if (queueSource == QueueSource.YT) ytState.tracks.size else displayedAsTracks.size
    val displayDurationMs = currentDurationMs.coerceAtLeast(currentTrack.durationMs)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0A0A10).copy(alpha = 0.90f),
                        Color(0xFF07070C).copy(alpha = 0.94f),
                        Color(0xFF050508).copy(alpha = 0.97f)
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .testTag("full_queue_screen")
    ) {
        // Centered top drag pill + Header Row
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { cumulativeDrag = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            cumulativeDrag += dragAmount
                            if (cumulativeDrag > 95f) {
                                cumulativeDrag = -9999f
                                onCollapse()
                            }
                        }
                    )
                }
                .padding(top = 8.dp, bottom = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .width(38.dp)
                    .height(3.5.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.30f))
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onCollapse,
                    modifier = Modifier.testTag("full_queue_collapse_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Collapse Queue",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Queue",
                        style = MaterialTheme.typography.titleLarge.withGlassShadow(glassTokens).copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp
                        ),
                        color = Color.White,
                        maxLines = 1
                    )
                    Text(
                        text = activeSubtitle,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                        color = Color.White.copy(alpha = 0.68f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("queue_header_subtitle")
                    )
                }
            }
        }

        // Centered Frosted-Glass Segmented Capsule Toggle ("YT | AS") matching Player | Lyrics
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            QueueSourceToggleCapsule(
                selectedSource = queueSource,
                onSelectSource = onSelectQueueSource
            )
        }

        // Curved frosted-glass primary actions placed outside (replaces hidden overflow menu)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp)
                .testTag("queue_primary_actions_row"),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (queueSource == QueueSource.YT) {
                QueuePremiumActionPill(
                    label = if (showQuickSearch) "Hide search" else "Add from YT Music",
                    icon = if (showQuickSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                    isPrimary = true,
                    isActive = showQuickSearch,
                    isLoading = false,
                    onClick = { showQuickSearch = !showQuickSearch },
                    testTag = "yt_option_add",
                    modifier = Modifier.weight(1.25f)
                )
                QueuePremiumActionPill(
                    label = "Refresh",
                    icon = Icons.Rounded.Refresh,
                    isPrimary = false,
                    isActive = false,
                    isLoading = ytState.isLoadingInitial,
                    onClick = onRetryYt,
                    testTag = "yt_option_refresh",
                    modifier = Modifier.weight(0.75f)
                )
            } else {
                QueuePremiumActionPill(
                    label = if (asState.isGenerating) "Generating…" else "Regenerate AS",
                    icon = Icons.Rounded.Refresh,
                    isPrimary = true,
                    isActive = false,
                    isLoading = asState.isGenerating,
                    onClick = onRetryAs,
                    testTag = "as_option_regenerate",
                    modifier = Modifier.weight(1.1f)
                )
                QueuePremiumActionPill(
                    label = "Chosic Web",
                    icon = Icons.Rounded.OpenInBrowser,
                    isPrimary = false,
                    isActive = false,
                    isLoading = false,
                    onClick = onOpenAsInteractiveFallback,
                    testTag = "as_option_chosic_web",
                    modifier = Modifier.weight(0.9f)
                )
            }
        }

        // Optional inline Quick Search-to-Queue bar (opened from the "Add from YT Music" pill)
        AnimatedVisibility(
            visible = showQuickSearch && queueSource == QueueSource.YT,
            enter = GalaMotion.sectionExpandEnter(),
            exit = GalaMotion.sectionShrinkExit()
        ) {
            QuickSearchToQueueBar(
                state = ytState,
                onQueryChange = onQuickSearchQueryChange,
                onSubmit = {
                    keyboard?.hide()
                    onQuickSearchSubmit()
                },
                onAddTrack = onAddFromQuickSearch
            )
        }

        // Separate per-source filter chips inside the Queue for YT vs AS
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 6.dp)
                .testTag(if (queueSource == QueueSource.YT) "yt_queue_options_row" else "as_queue_options_row"),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (queueSource == QueueSource.YT) {
                if (ytState.radioChips.isNotEmpty()) {
                    items(ytState.radioChips, key = { "yt_chip_${it.label}" }) { chip ->
                        val safeTag = chip.label.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
                        QueueSourceOptionChip(
                            label = chip.label,
                            selected = ytState.selectedRadioChipLabel == chip.label,
                            onClick = { onSelectRadioChip(chip) },
                            testTag = "yt_radio_chip_$safeTag"
                        )
                    }
                } else {
                    items(UpNextFilter.entries) { filter ->
                        QueueSourceOptionChip(
                            label = filter.label,
                            selected = ytState.activeFilter == filter,
                            onClick = { onSelectFilter(filter) },
                            testTag = "yt_filter_${filter.name.lowercase()}"
                        )
                    }
                }
            } else {
                item(key = "as_opt_all") {
                    QueueSourceOptionChip(
                        label = "All (${asState.tracks.size})",
                        selected = asViewFilter == AsQueueViewFilter.ALL,
                        onClick = { asViewFilter = AsQueueViewFilter.ALL },
                        testTag = "as_filter_all"
                    )
                }
                item(key = "as_opt_ready") {
                    QueueSourceOptionChip(
                        label = "Ready ($asResolvedCount)",
                        selected = asViewFilter == AsQueueViewFilter.READY,
                        onClick = { asViewFilter = AsQueueViewFilter.READY },
                        testTag = "as_filter_ready"
                    )
                }
                item(key = "as_opt_pending") {
                    QueueSourceOptionChip(
                        label = "Pending ($asPendingCount)",
                        selected = asViewFilter == AsQueueViewFilter.PENDING,
                        onClick = { asViewFilter = AsQueueViewFilter.PENDING },
                        testTag = "as_filter_pending"
                    )
                }
            }
        }


        // Main Scrollable Flat Body: NOW PLAYING + UP NEXT • [N] SONGS
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(bottom = 14.dp)
        ) {
            // Flat borderless NOW PLAYING section (never interrupted when toggling YT <-> AS)
            item(key = "queue_now_playing_hdr") {
                Text(
                    text = "NOW PLAYING",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.0.sp,
                        fontSize = 11.5.sp
                    ),
                    color = Color.White.copy(alpha = 0.56f),
                    modifier = Modifier
                        .padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 6.dp)
                        .testTag("queue_now_playing_section")
                )
            }
            item(key = "queue_now_playing_row") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!activeOnlineThumbnailUrl.isNullOrBlank()) {
                            SubcomposeAsyncImage(
                                model = activeOnlineThumbnailUrl,
                                contentDescription = currentTrack.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                                error = {
                                    Icon(
                                        Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.65f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            )
                        } else {
                            TrackArtwork(
                                albumId = currentTrack.albumId,
                                title = currentTrack.title,
                                cornerRadius = 8.dp,
                                fingerprint = currentTrack.fingerprint,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentTrack.title,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        val nowMeta = listOfNotNull(
                            currentTrack.artist.takeIf { it.isNotBlank() },
                            "YT Music"
                        ).joinToString(" • ")
                        Text(
                            text = nowMeta,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = Color.White.copy(alpha = 0.64f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Playing",
                        tint = atm.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    if (displayDurationMs > 0L) {
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = TrackUtils.formatDuration(displayDurationMs),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                            color = Color.White.copy(alpha = 0.64f)
                        )
                    }
                }
            }

            // Section header: UP NEXT • [N] SONGS
            item(key = "queue_up_next_hdr") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 6.dp)
                        .testTag("queue_up_next_section"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "UP NEXT • $activeCount SONGS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.0.sp,
                            fontSize = 11.5.sp
                        ),
                        color = Color.White.copy(alpha = 0.56f),
                        modifier = Modifier.weight(1f)
                    )
                    if (queueSource == QueueSource.AS) {
                        when {
                            asState.isGenerating -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = atm.primary,
                                        strokeWidth = 1.8.dp,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = asState.progressStage.ifBlank { "Generating…" },
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                        color = atm.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            asState.isRadioFallback && asState.tracks.isNotEmpty() -> {
                                Text(
                                    text = "YT Radio fallback",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    color = atm.primary.copy(alpha = 0.88f)
                                )
                            }
                            asState.isFromCache && asState.tracks.isNotEmpty() -> {
                                Text(
                                    text = "Cached",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    color = atm.primary.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            }

            // Compact 50% audio preload slider (Off, 1..15) for upcoming songs below NOW PLAYING
            if (!isOfflineMode) {
                item(key = "queue_preload_slider_panel") {
                    val activeList = if (queueSource == QueueSource.YT) ytState.tracks else asState.tracks
                    val curIdx = if (queueSource == QueueSource.YT) {
                        activeList.indexOfFirst { it.pageUrl == ytState.activePageUrl }
                    } else {
                        activeList.indexOfFirst { it.pageUrl == asState.activeTrackKey }
                    }
                    val startIdx = (curIdx + 1).coerceAtLeast(0)
                    val targetTracks = if (preloadCount > 0 && startIdx < activeList.size) {
                        activeList.subList(startIdx, minOf(startIdx + preloadCount, activeList.size))
                    } else emptyList()
                    val readyCount = targetTracks.count { (preloadedProgressByUrl[it.pageUrl] ?: 0f) >= 1f }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White.copy(alpha = 0.055f),
                        border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.10f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .testTag("queue_preload_slider_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (preloadCount > 0) {
                                        "Preload next $preloadCount · 50% audio"
                                    } else {
                                        "Preload upcoming songs: Off"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp
                                    ),
                                    color = if (preloadCount > 0) atm.primary else Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.weight(1f)
                                )
                                if (preloadCount > 0 && targetTracks.isNotEmpty()) {
                                    Text(
                                        text = "$readyCount/${targetTracks.size} ready",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 10.5.sp
                                        ),
                                        color = if (readyCount == targetTracks.size) {
                                            Color(0xFF4ADE80)
                                        } else {
                                            Color.White.copy(alpha = 0.62f)
                                        }
                                    )
                                }
                            }
                            PreloadStopSlider(
                                preloadCount = preloadCount,
                                onSelectPreloadCount = onSetPreloadCount,
                                accentColor = atm.primary,
                                testTag = "queue_preload_15stop_slider"
                            )
                        }
                    }
                }
            }

            // Banners & body for selected queue source
            when (queueSource) {
                QueueSource.YT -> {
                    if (!ytState.errorMessage.isNullOrBlank() && !isOfflineMode) {
                        item(key = "yt_err_banner") {
                            QueueErrorBanner(
                                message = ytState.errorMessage,
                                onRetry = onRetryYt,
                                onOpenInteractiveFallback = null
                            )
                        }
                    }
                    when {
                        isOfflineMode -> item(key = "yt_offline") {
                            OfflineQueuePlaceholder("Offline Mode active — turn it off for YouTube Music suggestions")
                        }
                        ytState.isLoadingInitial && ytState.tracks.isEmpty() -> item(key = "yt_loading") {
                            LoadingQueuePlaceholder("Building YouTube Music queue…")
                        }
                        ytState.tracks.isEmpty() -> item(key = "yt_empty") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "No suggestions yet",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White.copy(alpha = 0.72f)
                                    )
                                    Button(
                                        onClick = onRetryYt,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = atm.primary,
                                            contentColor = Color(0xFF060609)
                                        ),
                                        shape = CircleShape
                                    ) {
                                        Text("Fetch YT Music Mix", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        else -> {
                            itemsIndexed(
                                items = ytState.tracks,
                                key = { _, track -> track.pageUrl }
                            ) { index, track ->
                                val isActive = ytState.activePageUrl == track.pageUrl
                                val isResolving = ytState.resolvingPageUrl == track.pageUrl
                                UpNextTrackRow(
                                    track = track,
                                    index = index,
                                    totalCount = ytState.tracks.size,
                                    isActive = isActive,
                                    isPlaying = isActive && isPlaybackPlaying,
                                    isResolving = isResolving,
                                    isPreResolving = false,
                                    isYtResolved = false,
                                    preloadProgress = preloadedProgressByUrl[track.pageUrl] ?: 0f,
                                    resolveErrorText = null,
                                    onPlay = { onPlayYtTrack(track) },
                                    onMoveUp = { onMoveYtTrack(index, index - 1) },
                                    onMoveDown = { onMoveYtTrack(index, index + 1) },
                                    onRemove = { onRemoveYtTrack(track.pageUrl) }
                                )
                            }
                            if (ytState.hasMore) {
                                item(key = "load_more_button") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 18.dp, vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.White.copy(alpha = 0.10f),
                                            border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.18f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(44.dp)
                                                .clip(CircleShape)
                                                .clickable(enabled = !ytState.isLoadingMore) { onLoadMoreYt() }
                                                .testTag("up_next_load_more_button")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                if (ytState.isLoadingMore) {
                                                    CircularProgressIndicator(
                                                        color = Color.White,
                                                        strokeWidth = 2.dp,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                } else {
                                                    Text(
                                                        text = "Load More",
                                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                        color = Color.White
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

                QueueSource.AS -> {
                    if (!asState.errorMessage.isNullOrBlank() && !isOfflineMode) {
                        item(key = "as_err_banner") {
                            QueueErrorBanner(
                                message = asState.errorMessage,
                                debugInfo = asState.errorDebugInfo,
                                isCaptcha = asState.isCaptchaError,
                                onRetry = onRetryAs,
                                onOpenInteractiveFallback = onOpenAsInteractiveFallback
                            )
                        }
                    }
                    when {
                        isOfflineMode -> item(key = "as_offline") {
                            OfflineQueuePlaceholder("Offline Mode active — turn it off for Chosic AS suggestions")
                        }
                        asState.isGenerating && asState.tracks.isEmpty() -> item(key = "as_loading") {
                            LoadingQueuePlaceholder(
                                label = asState.progressStage.ifBlank { "Generating ~100 similar songs via Chosic…" },
                                sublabel = if (asState.seedQuery.isNotBlank()) "Seed: \"${asState.seedQuery}\"" else null
                            )
                        }
                        asState.tracks.isEmpty() -> item(key = "as_empty") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "No Chosic playlist yet",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color.White.copy(alpha = 0.80f)
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(
                                            onClick = onRetryAs,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = atm.primary,
                                                contentColor = Color(0xFF060609)
                                            ),
                                            shape = CircleShape,
                                            modifier = Modifier
                                                .height(40.dp)
                                                .testTag("as_retry_button")
                                        ) {
                                            Text("Generate AS", fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = onOpenAsInteractiveFallback,
                                            border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.25f)),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                            shape = CircleShape,
                                            modifier = Modifier
                                                .height(40.dp)
                                                .testTag("as_open_chosic_button")
                                        ) {
                                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Open Chosic")
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            if (displayedAsTracks.isEmpty()) {
                                item(key = "as_filter_empty") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 24.dp, vertical = 36.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = when (asViewFilter) {
                                                AsQueueViewFilter.READY -> "No tracks resolved to YT Music yet. Tap any song to play or wait for the next 3 to pre-resolve."
                                                AsQueueViewFilter.PENDING -> "All tracks are already resolved to YT Music."
                                                AsQueueViewFilter.ALL -> "No tracks yet."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.68f)
                                        )
                                    }
                                }
                            } else {
                                itemsIndexed(
                                    items = displayedAsTracks,
                                    key = { _, track -> track.pageUrl }
                                ) { index, track ->
                                    val fullIndex = asFullIndexByUrl[track.pageUrl] ?: -1
                                    val isActive = asState.activeTrackKey == track.pageUrl ||
                                        (!activeStreamVideoId.isNullOrBlank() && track.resolvedVideoId == activeStreamVideoId)
                                    val isResolving = asState.resolvingTrackKey == track.pageUrl
                                    val isPreResolving = track.pageUrl in asState.preResolvingKeys
                                    val isYtReady = track.resolvedVideoId.isNotBlank()
                                    val rowErr = asState.failedTrackErrors[track.pageUrl]
                                    UpNextTrackRow(
                                        track = track,
                                        index = if (asViewFilter == AsQueueViewFilter.ALL && fullIndex >= 0) fullIndex else index,
                                        totalCount = if (asViewFilter == AsQueueViewFilter.ALL) asState.tracks.size else displayedAsTracks.size,
                                        isActive = isActive,
                                        isPlaying = isActive && isPlaybackPlaying,
                                        isResolving = isResolving,
                                        isPreResolving = isPreResolving,
                                        isYtResolved = isYtReady,
                                        preloadProgress = preloadedProgressByUrl[track.pageUrl] ?: 0f,
                                        resolveErrorText = rowErr,
                                        onPlay = { onPlayAsTrack(track) },
                                        onMoveUp = {
                                            if (asViewFilter == AsQueueViewFilter.ALL && fullIndex > 0) {
                                                onMoveAsTrack(fullIndex, fullIndex - 1)
                                            }
                                        },
                                        onMoveDown = {
                                            if (asViewFilter == AsQueueViewFilter.ALL && fullIndex in 0 until asState.tracks.lastIndex) {
                                                onMoveAsTrack(fullIndex, fullIndex + 1)
                                            }
                                        },
                                        onRemove = { onRemoveAsTrack(track.pageUrl) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sticky Flat Mini-Player Footer matching mockup
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.12f))
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .background(Color(0xFF06060A).copy(alpha = 0.72f))
                .padding(start = 18.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = listOfNotNull(
                    currentTrack.title,
                    currentTrack.artist.takeIf { it.isNotBlank() }
                ).joinToString(" • "),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onPlayPause,
                modifier = Modifier.testTag("queue_footer_play_pause")
            ) {
                Icon(
                    imageVector = if (isPlaybackPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaybackPlaying) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
            IconButton(
                onClick = onSkipNext,
                modifier = Modifier.testTag("queue_footer_next")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next track",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

/**
 * Centered segmented frosted-glass capsule toggle ("YT | AS") matching exact height,
 * pill geometry, frosted-glass blur, low opacity, 1dp subtle border, bold typography,
 * and flush edge-to-edge active accent fill of "Player | Lyrics" and "Video | Audio".
 */
@Composable
private fun QueueSourceToggleCapsule(
    selectedSource: QueueSource,
    onSelectSource: (QueueSource) -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val glassTokens = LocalGlassTokens.current
    val options = remember { listOf(QueueSource.YT, QueueSource.AS) }
    val selectedIdx = options.indexOf(selectedSource).coerceAtLeast(0)

    Box(
        modifier = modifier
            .width(196.dp)
            .height(40.dp)
            .clip(CircleShape)
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .testTag("queue_source_toggle")
    ) {
        FrostedGlassBackdropLayer(
            tokens = glassTokens,
            shape = CircleShape,
            tintFill = Color(0xFF0A0E14).copy(alpha = if (glassTokens.effectiveBlurEnabled) 0.22f else 0.56f),
            useSheen = true,
            blurMultiplier = 1.0f,
            modifier = Modifier.matchParentSize()
        )
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val segWidth = maxWidth / options.size
            val indicatorOffset by animateDpAsState(
                targetValue = segWidth * selectedIdx,
                animationSpec = GalaMotion.dpSpring(),
                label = "queueSourcePillOffset"
            )
            Box(
                modifier = Modifier
                    .width(segWidth)
                    .fillMaxHeight()
                    .graphicsLayer { translationX = indicatorOffset.toPx() }
                    .clip(CircleShape)
                    .background(atm.primary)
            )
            Row(modifier = Modifier.fillMaxSize()) {
                options.forEach { source ->
                    val selected = source == selectedSource
                    val textColor by animateColorAsState(
                        targetValue = if (selected) Color(0xFF060609) else Color.White,
                        animationSpec = tween(180),
                        label = "queueSourceText_${source.name}"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .clickable { onSelectSource(source) }
                            .testTag("queue_source_${source.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = source.shortLabel,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                letterSpacing = 0.7.sp
                            ),
                            color = textColor,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

private enum class AsQueueViewFilter {
    ALL,
    READY,
    PENDING
}

@Composable
private fun QueueSourceOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val bg = if (selected) atm.primary else Color.White.copy(alpha = 0.08f)
    val fg = if (selected) Color(0xFF060609) else Color.White.copy(alpha = 0.88f)
    val border = if (selected) atm.primary else Color.White.copy(alpha = 0.16f)
    Box(
        modifier = modifier
            .height(32.dp)
            .clip(CircleShape)
            .background(bg)
            .border(0.8.dp, border, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                fontSize = 12.sp
            ),
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
private fun QueuePremiumActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isPrimary: Boolean,
    isActive: Boolean,
    isLoading: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val glassTokens = LocalGlassTokens.current
    val pillShape = CircleShape

    val borderBrush = when {
        isActive -> Brush.verticalGradient(
            listOf(
                atm.primary.copy(alpha = 0.85f),
                atm.primary.copy(alpha = 0.42f)
            )
        )
        isPrimary -> Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.34f),
                atm.primary.copy(alpha = 0.28f)
            )
        )
        else -> Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.28f),
                Color.White.copy(alpha = 0.08f)
            )
        )
    }

    val surfaceBrush = when {
        isActive -> Brush.linearGradient(
            listOf(
                atm.primary.copy(alpha = 0.30f),
                atm.primary.copy(alpha = 0.14f)
            )
        )
        isPrimary -> Brush.linearGradient(
            listOf(
                atm.primary.copy(alpha = 0.20f),
                Color.White.copy(alpha = 0.08f)
            )
        )
        else -> Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.12f),
                Color.White.copy(alpha = 0.04f)
            )
        )
    }

    val badgeBg by animateColorAsState(
        targetValue = when {
            isActive -> atm.primary
            isPrimary -> atm.primary.copy(alpha = 0.24f)
            else -> Color.White.copy(alpha = 0.12f)
        },
        animationSpec = tween(180),
        label = "queueActionBadgeBg"
    )

    val iconTint by animateColorAsState(
        targetValue = when {
            isActive -> Color(0xFF060609)
            isPrimary -> atm.primary
            else -> Color.White
        },
        animationSpec = tween(180),
        label = "queueActionIconTint"
    )

    Box(
        modifier = modifier
            .height(48.dp)
            .clip(pillShape)
            .background(surfaceBrush)
            .border(1.dp, borderBrush, pillShape)
            .clickable(enabled = !isLoading, onClick = onClick)
            .testTag(testTag)
    ) {
        FrostedGlassBackdropLayer(
            tokens = glassTokens,
            shape = pillShape,
            tintFill = Color(0xFF0B0E16).copy(alpha = if (glassTokens.effectiveBlurEnabled) 0.18f else 0.42f),
            useSheen = true,
            blurMultiplier = 0.9f,
            modifier = Modifier.matchParentSize()
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 8.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = iconTint,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp)
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp,
                    letterSpacing = 0.15.sp
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickSearchToQueueBar(
    state: UpNextQueueState,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onAddTrack: (OnlineTrack) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = Color.White.copy(alpha = 0.10f),
            border = BorderStroke(0.9.dp, Color.White.copy(alpha = 0.22f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                BasicTextField(
                    value = state.quickSearchQuery,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (state.quickSearchQuery.isEmpty()) {
                                Text(
                                    text = "Search YouTube Music to add to queue…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.55f),
                                    maxLines = 1
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                if (state.isQuickSearching) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                } else if (state.quickSearchQuery.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Clear",
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
        if (state.quickSearchResults.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF0A0D16).copy(alpha = 0.88f),
                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.18f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    state.quickSearchResults.take(4).forEach { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onAddTrack(track) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${track.title} · ${track.artist}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add to queue",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueErrorBanner(
    message: String,
    debugInfo: String? = null,
    isCaptcha: Boolean = false,
    onRetry: () -> Unit,
    onOpenInteractiveFallback: (() -> Unit)?
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF4A1B24).copy(alpha = 0.76f))
            .border(0.7.dp, Color(0xFFFF8A9B).copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("as_status_banner"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = Color(0xFFFF8A9B), modifier = Modifier.size(18.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                if (!debugInfo.isNullOrBlank()) {
                    Text(
                        text = debugInfo,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color.White.copy(alpha = 0.62f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.16f),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onRetry)
                    .testTag("as_retry_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Retry", tint = Color.White, modifier = Modifier.size(14.dp))
                    Text("Retry", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                }
            }
            if (onOpenInteractiveFallback != null) {
                Surface(
                    shape = CircleShape,
                    color = if (isCaptcha) Color.White else Color.White.copy(alpha = 0.10f),
                    border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onOpenInteractiveFallback)
                        .testTag("as_open_chosic_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Rounded.OpenInBrowser,
                            contentDescription = "Open Chosic",
                            tint = if (isCaptcha) Color(0xFF141414) else Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isCaptcha) "Verify in Chosic" else "Open Chosic",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (isCaptcha) Color(0xFF141414) else Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineQueuePlaceholder(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 56.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(30.dp))
            Text(text = message, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.72f))
        }
    }
}

@Composable
private fun LoadingQueuePlaceholder(label: String, sublabel: String? = null) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 56.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.2.dp, modifier = Modifier.size(28.dp))
            Text(text = label, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), color = Color.White.copy(alpha = 0.85f))
            if (!sublabel.isNullOrBlank()) {
                Text(text = sublabel, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.56f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * Flat, borderless UP NEXT track row matching the clean queue mockup:
 * rounded-square thumbnail (46.dp), semi-bold white title, muted artist,
 * right-aligned duration, and minimal drag-reorder icon (≡) on the far right.
 */
@Composable
private fun UpNextTrackRow(
    track: OnlineTrack,
    index: Int,
    totalCount: Int,
    isActive: Boolean,
    isPlaying: Boolean,
    isResolving: Boolean,
    isPreResolving: Boolean,
    isYtResolved: Boolean,
    preloadProgress: Float = 0f,
    resolveErrorText: String?,
    onPlay: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    var showMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isActive) Color.White.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(enabled = !isResolving, onClick = onPlay)
            .padding(start = 18.dp, end = 6.dp, top = 7.dp, bottom = 7.dp)
            .testTag("up_next_row_${index}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            if (track.thumbnailUrl.isNotBlank()) {
                coil.compose.AsyncImage(
                    model = track.thumbnailUrl,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(20.dp))
            }

            if (isResolving) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.56f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                }
            } else if (isActive) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center
                ) {
                    PlayingMiniEqBars(isPlaying = isPlaying)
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
                color = if (isActive) atm.primary else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(1.dp))
            val subtitle = when {
                isResolving -> "Matching YT Music…"
                !resolveErrorText.isNullOrBlank() -> "${track.artist} • Tap to retry"
                else -> track.artist.ifBlank { "YT Music" }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                color = when {
                    isResolving -> atm.primary
                    !resolveErrorText.isNullOrBlank() -> Color(0xFFFF9FAA)
                    else -> Color.White.copy(alpha = 0.62f)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        when {
            preloadProgress in 0.01f..0.99f -> {
                CircularProgressIndicator(
                    progress = { preloadProgress.coerceIn(0.08f, 0.99f) },
                    color = atm.primary,
                    trackColor = Color.White.copy(alpha = 0.14f),
                    strokeWidth = 1.8.dp,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(13.dp)
                )
            }
            preloadProgress >= 1f -> {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF4ADE80).copy(alpha = 0.16f),
                    border = BorderStroke(0.5.dp, Color(0xFF4ADE80).copy(alpha = 0.45f)),
                    modifier = Modifier.padding(end = 6.dp)
                ) {
                    Text(
                        text = "50%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color(0xFF4ADE80),
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                    )
                }
            }
            isPreResolving -> {
                CircularProgressIndicator(
                    color = atm.primary.copy(alpha = 0.72f),
                    strokeWidth = 1.6.dp,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(12.dp)
                )
            }
            isYtResolved -> {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "YT Music ID cached",
                    tint = atm.primary.copy(alpha = 0.72f),
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(13.dp)
                )
            }
        }

        if (track.durationSeconds > 0L) {
            Text(
                text = TrackUtils.formatDuration(track.durationSeconds * 1000L),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                color = Color.White.copy(alpha = 0.60f),
                modifier = Modifier.padding(end = 2.dp)
            )
        }

        Box {
            IconButton(
                onClick = { showMenu = true },
                modifier = Modifier.testTag("up_next_handle_${index}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DragHandle,
                    contentDescription = "Reorder or remove ${track.title}",
                    tint = Color.White.copy(alpha = 0.56f),
                    modifier = Modifier.size(22.dp)
                )
            }
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                containerColor = LocalGlassTokens.current.modalFill
            ) {
                if (index > 0) {
                    DropdownMenuItem(
                        text = { Text("Move up", color = Color.White) },
                        leadingIcon = { Icon(Icons.Rounded.ArrowUpward, contentDescription = null, tint = Color.White) },
                        onClick = { showMenu = false; onMoveUp() }
                    )
                }
                if (index < totalCount - 1) {
                    DropdownMenuItem(
                        text = { Text("Move down", color = Color.White) },
                        leadingIcon = { Icon(Icons.Rounded.ArrowDownward, contentDescription = null, tint = Color.White) },
                        onClick = { showMenu = false; onMoveDown() }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Remove from queue", color = Color(0xFFFF8A9B)) },
                    leadingIcon = { Icon(Icons.Rounded.Close, contentDescription = null, tint = Color(0xFFFF8A9B)) },
                    onClick = { showMenu = false; onRemove() }
                )
            }
        }
    }
}

@Composable
private fun PlayingMiniEqBars(isPlaying: Boolean) {
    val bottomOrigin = remember { androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f) }
    if (!isPlaying) {
        Row(
            modifier = Modifier
                .width(18.dp)
                .height(16.dp),
            horizontalArrangement = Arrangement.spacedBy(2.5.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Box(modifier = Modifier.weight(1f).height(15.dp).graphicsLayer { scaleY = 0.32f; transformOrigin = bottomOrigin }.clip(RoundedCornerShape(1.5.dp)).background(Color.White))
            Box(modifier = Modifier.weight(1f).height(15.dp).graphicsLayer { scaleY = 0.55f; transformOrigin = bottomOrigin }.clip(RoundedCornerShape(1.5.dp)).background(Color.White))
            Box(modifier = Modifier.weight(1f).height(15.dp).graphicsLayer { scaleY = 0.38f; transformOrigin = bottomOrigin }.clip(RoundedCornerShape(1.5.dp)).background(Color.White))
        }
        return
    }
    val transition = rememberInfiniteTransition(label = "eqBars")
    val bar1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "bar1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.90f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(tween(360, easing = LinearEasing), RepeatMode.Reverse),
        label = "bar2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse),
        label = "bar3"
    )
    Row(
        modifier = Modifier
            .width(18.dp)
            .height(16.dp),
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Box(modifier = Modifier.weight(1f).height(15.dp).graphicsLayer { scaleY = bar1; transformOrigin = bottomOrigin }.clip(RoundedCornerShape(1.5.dp)).background(Color.White))
        Box(modifier = Modifier.weight(1f).height(15.dp).graphicsLayer { scaleY = bar2; transformOrigin = bottomOrigin }.clip(RoundedCornerShape(1.5.dp)).background(Color.White))
        Box(modifier = Modifier.weight(1f).height(15.dp).graphicsLayer { scaleY = bar3; transformOrigin = bottomOrigin }.clip(RoundedCornerShape(1.5.dp)).background(Color.White))
    }
}
