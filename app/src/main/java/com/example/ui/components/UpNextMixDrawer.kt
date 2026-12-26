package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import com.example.model.RepeatModeState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.model.TrackUtils
import com.example.online.OnlineTrack
import com.example.online.UpNextFilter
import com.example.online.UpNextQueueState
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.withGlassShadow

/**
 * SoundCloud-powered expandable Up Next Mix drawer matching the user's reference video.
 * Features a smooth adaptive translucent tinted background, docked "<Song> Mix" header with drag/tap toggle,
 * mood/mix filter chips, rounded-thumbnail rows with playing equalizer overlay & reorder handle,
 * inline search-to-queue, and Load More pagination.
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
    modifier: Modifier = Modifier
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val glassTokens = LocalGlassTokens.current
    var showQuickSearch by remember { mutableStateOf(false) }
    var showHeaderMenu by remember { mutableStateOf(false) }

    val smoothTint by animateColorAsState(
        targetValue = tintColor,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "mixDrawerTint"
    )
    val sheetBaseAlpha = glassTokens.sheetFill.alpha.coerceIn(0.28f, 0.90f)
    val drawerTopColor = remember(smoothTint, sheetBaseAlpha) {
        Color(
            red = (smoothTint.red * 0.22f).coerceIn(0f, 1f),
            green = (smoothTint.green * 0.22f).coerceIn(0f, 1f),
            blue = (smoothTint.blue * 0.22f).coerceIn(0f, 1f),
            alpha = (sheetBaseAlpha + 0.14f).coerceIn(0.38f, 0.88f)
        )
    }
    val drawerBottomColor = remember(smoothTint, sheetBaseAlpha) {
        Color(
            red = (smoothTint.red * 0.10f).coerceIn(0f, 1f),
            green = (smoothTint.green * 0.10f).coerceIn(0f, 1f),
            blue = (smoothTint.blue * 0.10f).coerceIn(0f, 1f),
            alpha = (sheetBaseAlpha + 0.26f).coerceIn(0.50f, 0.94f)
        )
    }

    val targetHeight by animateDpAsState(
        targetValue = if (isExpanded) expandedBodyHeight else 0.dp,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
        label = "mixDrawerHeight"
    )

    var cumulativeDrag by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        if (isExpanded) drawerTopColor else Color.Transparent,
                        if (isExpanded) drawerBottomColor else drawerBottomColor.copy(alpha = 0.56f)
                    )
                )
            )
            .border(
                width = 0.8.dp,
                color = glassTokens.rimTopColor.copy(alpha = (glassTokens.rimTopColor.alpha * 0.65f).coerceIn(0f, 0.20f)),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
            )
    ) {
        // Subtle top drag bar + Mix header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(isExpanded) {
                    detectVerticalDragGestures(
                        onDragStart = { cumulativeDrag = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            cumulativeDrag += dragAmount
                            if (!isExpanded && cumulativeDrag < -55f) {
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
                .testTag("up_next_mix_header"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.28f))
            )
            if (!isExpanded) {
                // Collapsed bottom queue bar: flat, minimal, clean empty middle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(start = 18.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.mixTitle,
                        style = MaterialTheme.typography.titleMedium.withGlassShadow(glassTokens).copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        ),
                        color = glassTokens.textPrimary,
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
                            tint = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            } else {
                // Compact Queue header row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { onSetExpanded(false) },
                        modifier = Modifier.testTag("up_next_drawer_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Collapse queue",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Queue",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            ),
                            color = Color.White,
                            maxLines = 1
                        )
                        Text(
                            text = "Playing from ${state.mixTitle} • ${state.tracks.size} tracks",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.68f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onToggleShuffle,
                        modifier = Modifier.testTag("queue_shuffle_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Toggle shuffle",
                            tint = if (isShuffleEnabled) smoothTint else Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onCycleRepeat,
                        modifier = Modifier.testTag("queue_repeat_btn")
                    ) {
                        Icon(
                            imageVector = if (repeatMode == RepeatModeState.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = "Cycle repeat",
                            tint = if (repeatMode != RepeatModeState.OFF) smoothTint else Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showHeaderMenu = true },
                            modifier = Modifier.testTag("queue_overflow_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Queue options",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showHeaderMenu,
                            onDismissRequest = { showHeaderMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (showQuickSearch) "Hide search" else "Add from YouTube Music") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                onClick = {
                                    showHeaderMenu = false
                                    showQuickSearch = !showQuickSearch
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Refresh queue") },
                                leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                                onClick = {
                                    showHeaderMenu = false
                                    onRetry()
                                }
                            )
                        }
                    }
                }
            }
        }

        // Expandable drawer body
        if (targetHeight > 2.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(targetHeight)
            ) {
                // Mood / Mix filter chips strip (matching video)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(UpNextFilter.entries) { filter ->
                        val selected = state.activeFilter == filter
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) Color.White else Color.White.copy(alpha = 0.09f),
                            border = if (selected) null else BorderStroke(0.6.dp, Color.White.copy(alpha = 0.14f)),
                            modifier = Modifier
                                .height(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSelectFilter(filter) }
                                .testTag("up_next_chip_${filter.name.lowercase()}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            ) {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        fontSize = 13.sp
                                    ),
                                    color = if (selected) Color(0xFF0A0A0A) else Color.White
                                )
                            }
                        }
                    }
                }

                // Inline Search-to-Queue bar
                AnimatedVisibility(
                    visible = showQuickSearch,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.10f),
                            border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.18f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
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
                                    onValueChange = onQuickSearchQueryChange,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                                    cursorBrush = SolidColor(Color.White),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = {
                                        keyboard?.hide()
                                        onQuickSearchSubmit()
                                    }),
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
                                    IconButton(onClick = { onQuickSearchQueryChange("") }) {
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
                                shape = RoundedCornerShape(12.dp),
                                color = Color.Black.copy(alpha = 0.55f),
                                border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.14f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    state.quickSearchResults.take(4).forEach { track ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onAddFromQuickSearch(track) }
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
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

                // Fallback / error banners
                if (!state.fallbackMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.10f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = state.fallbackMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                if (!state.errorMessage.isNullOrBlank() && !isOfflineMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF4A1B24).copy(alpha = 0.72f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = Color(0xFFFF8A9B),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onRetry) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = "Retry",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Main Scrollable Up Next Track List
                when {
                    isOfflineMode -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.CloudOff,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.6f),
                                    modifier = Modifier.size(30.dp)
                                )
                                Text(
                                    text = "Offline Mode active — turn it off for YouTube Music queue",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }
                        }
                    }

                    state.isLoadingInitial && state.tracks.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.2.dp,
                                    modifier = Modifier.size(26.dp)
                                )
                                Text(
                                    text = "Building YouTube Music queue…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                            }
                        }
                    }

                    state.tracks.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "No suggestions yet",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.75f)
                                )
                                Button(
                                    onClick = onRetry,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White.copy(alpha = 0.16f),
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.height(44.dp)
                                ) {
                                    Text("Fetch YT Music Mix", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentPadding = PaddingValues(bottom = 12.dp)
                        ) {
                            if (currentTitle.isNotBlank()) {
                                item(key = "queue_now_playing_hdr") {
                                    Text(
                                        text = "NOW PLAYING",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.9.sp
                                        ),
                                        color = Color.White.copy(alpha = 0.56f),
                                        modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 4.dp)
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
                                            if (currentArtUrl.isNotBlank()) {
                                                SubcomposeAsyncImage(
                                                    model = currentArtUrl,
                                                    contentDescription = currentTitle,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Icon(
                                                    Icons.Rounded.MusicNote,
                                                    contentDescription = null,
                                                    tint = Color.White.copy(alpha = 0.65f),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = currentTitle,
                                                style = MaterialTheme.typography.bodyLarge.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.5.sp
                                                ),
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = listOfNotNull(
                                                    currentArtist.takeIf { it.isNotBlank() },
                                                    "YT Music"
                                                ).joinToString(" • "),
                                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                                color = Color.White.copy(alpha = 0.64f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Icon(
                                            Icons.Rounded.GraphicEq,
                                            contentDescription = "Playing",
                                            tint = smoothTint,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        if (currentDurationMs > 0L) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = TrackUtils.formatDuration(currentDurationMs),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White.copy(alpha = 0.65f)
                                            )
                                        }
                                    }
                                }
                            }

                            item(key = "queue_up_next_hdr") {
                                Text(
                                    text = "UP NEXT • ${state.tracks.size} SONGS",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.9.sp
                                    ),
                                    color = Color.White.copy(alpha = 0.56f),
                                    modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 4.dp)
                                )
                            }

                            itemsIndexed(
                                items = state.tracks,
                                key = { _, track -> track.pageUrl }
                            ) { index, track ->
                                val isActive = state.activePageUrl == track.pageUrl
                                val isResolving = state.resolvingPageUrl == track.pageUrl
                                UpNextTrackRow(
                                    track = track,
                                    index = index,
                                    totalCount = state.tracks.size,
                                    isActive = isActive,
                                    isPlaying = isActive && isPlaybackPlaying,
                                    isResolving = isResolving,
                                    onPlay = { onPlayTrack(track) },
                                    onMoveUp = { onMoveTrack(index, index - 1) },
                                    onMoveDown = { onMoveTrack(index, index + 1) },
                                    onRemove = { onRemoveTrack(track.pageUrl) }
                                )
                            }

                            if (state.hasMore) {
                                item(key = "load_more_button") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = Color.White.copy(alpha = 0.12f),
                                            border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.22f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .clip(RoundedCornerShape(50))
                                                .clickable(enabled = !state.isLoadingMore) { onLoadMore() }
                                                .testTag("up_next_load_more_button")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                if (state.isLoadingMore) {
                                                    CircularProgressIndicator(
                                                        color = Color.White,
                                                        strokeWidth = 2.dp,
                                                        modifier = Modifier.size(20.dp)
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

                        // Sticky flat mini-player footer
                        if (currentTitle.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(Color.White.copy(alpha = 0.10f))
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .padding(start = 18.dp, end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = listOfNotNull(
                                        currentTitle,
                                        currentArtist.takeIf { it.isNotBlank() }
                                    ).joinToString(" • "),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.Medium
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
                }
            }
        }
    }
}

@Composable
private fun UpNextTrackRow(
    track: OnlineTrack,
    index: Int,
    totalCount: Int,
    isActive: Boolean,
    isPlaying: Boolean,
    isResolving: Boolean,
    onPlay: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isActive) Color.White.copy(alpha = 0.12f) else Color.Transparent)
            .clickable(enabled = !isResolving, onClick = onPlay)
            .padding(start = 8.dp, end = 2.dp, top = 7.dp, bottom = 7.dp)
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
                SubcomposeAsyncImage(
                    model = track.thumbnailUrl,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    error = {
                        Icon(
                            Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.6f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                )
            } else {
                Icon(
                    Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.size(20.dp)
                )
            }

            if (isResolving) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.56f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else if (isActive) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.52f)),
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
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = track.artist.ifBlank { "YT Music" },
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                color = Color.White.copy(alpha = 0.62f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (track.durationSeconds > 0L) {
            Text(
                text = TrackUtils.formatDuration(track.durationSeconds * 1000L),
                style = MaterialTheme.typography.labelSmall,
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
                    tint = Color.White.copy(alpha = 0.52f),
                    modifier = Modifier.size(22.dp)
                )
            }
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill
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
    val h1 = if (isPlaying) bar1 else 0.32f
    val h2 = if (isPlaying) bar2 else 0.55f
    val h3 = if (isPlaying) bar3 else 0.38f
    Row(
        modifier = Modifier
            .width(18.dp)
            .height(16.dp),
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height((15f * h1).dp)
                .clip(RoundedCornerShape(1.5.dp))
                .background(Color.White)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height((15f * h2).dp)
                .clip(RoundedCornerShape(1.5.dp))
                .background(Color.White)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height((15f * h3).dp)
                .clip(RoundedCornerShape(1.5.dp))
                .background(Color.White)
        )
    }
}
