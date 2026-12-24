package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.youtube.LibrarySearchFilter
import com.example.data.youtube.YouTubeTrack
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.activeOutline
import com.example.ui.theme.isBorderless
import com.example.ui.viewmodel.YouTubePreviewState
import com.example.ui.viewmodel.YouTubeSearchState

/**
 * Shared search input field for both Home and Library screens.
 */
@Composable
fun GalaMusicSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    placeholder: String,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyMedium,
                color = atm.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = atm.textSecondary
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.testTag("${tagPrefix}_search_clear")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        tint = atm.textSecondary
                    )
                }
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() }),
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
        modifier = modifier
            .fillMaxWidth()
            .testTag("${tagPrefix}_search_input")
    )
}

/**
 * Shared search scope filter pills: ALL | MY SONGS | YOUTUBE.
 */
@Composable
fun SearchScopeFilterRow(
    selectedFilter: LibrarySearchFilter,
    onSelectFilter: (LibrarySearchFilter) -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(LibrarySearchFilter.entries) { filter ->
            val selected = selectedFilter == filter
            FilterChip(
                selected = selected,
                onClick = { onSelectFilter(filter) },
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
                modifier = Modifier.testTag("${tagPrefix}_filter_${filter.name.lowercase()}")
            )
        }
    }
}

/**
 * Reusable YouTube search results section for LazyColumn on both Home and Library screens.
 */
fun LazyListScope.youTubeResultsSection(
    searchQuery: String,
    youtubeSearchState: YouTubeSearchState,
    currentYouTubeVideoId: String?,
    isYouTubePlaying: Boolean,
    showHeader: Boolean,
    isOfflineMode: Boolean = false,
    onDisableOffline: (() -> Unit)? = null,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onPlayNow: (YouTubeTrack, List<YouTubeTrack>) -> Unit,
    onPlayNext: (YouTubeTrack) -> Unit,
    onAddToQueue: (YouTubeTrack) -> Unit,
    previewState: YouTubePreviewState = YouTubePreviewState.Idle,
    onTogglePreview: ((YouTubeTrack) -> Unit)? = null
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
                Icon(
                    imageVector = Icons.Rounded.SmartDisplay,
                    contentDescription = null,
                    tint = atm.primary,
                    modifier = Modifier.size(18.dp)
                )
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

    if (isOfflineMode) {
        item(key = "yt_offline_card") {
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudOff,
                            contentDescription = null,
                            tint = atm.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Offline Mode Active",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = atm.textPrimary
                        )
                    }
                    Text(
                        text = "Online YouTube search is paused while Offline Mode is enabled.",
                        style = MaterialTheme.typography.bodySmall,
                        color = atm.textSecondary
                    )
                    if (onDisableOffline != null) {
                        Button(
                            onClick = onDisableOffline,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = atm.primary,
                                contentColor = atm.onPrimary
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("yt_go_online_button")
                        ) {
                            Text("Go Online")
                        }
                    }
                }
            }
        }
        return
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
                Icon(
                    imageVector = Icons.Rounded.SmartDisplay,
                    contentDescription = null,
                    tint = atm.primary.copy(alpha = 0.72f),
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = "Search YouTube Music",
                    style = MaterialTheme.typography.titleMedium,
                    color = atm.textPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Type a song title, artist, album, cover or remix above to search and stream YouTube results — no API key needed.",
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
                    CircularProgressIndicator(
                        color = atm.primary,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Searching YouTube…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = atm.textSecondary
                    )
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = atm.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "YouTube Search Unavailable",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = atm.textPrimary
                            )
                        }
                        Text(
                            text = youtubeSearchState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = atm.textSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onRetry,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = atm.primary,
                                    contentColor = atm.onPrimary
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("yt_search_retry_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Retry")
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
                        text = "No YouTube music results found for \"${youtubeSearchState.query}\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = atm.textSecondary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)
                    )
                }
            } else {
                items(youtubeSearchState.items, key = { "yt_${it.videoId}" }) { ytTrack ->
                    val isPreviewLoading = previewState is YouTubePreviewState.Loading &&
                        previewState.videoId == ytTrack.videoId
                    val isPreviewPlaying = previewState is YouTubePreviewState.Playing &&
                        previewState.videoId == ytTrack.videoId
                    val previewProgress = if (previewState is YouTubePreviewState.Playing &&
                        previewState.videoId == ytTrack.videoId
                    ) previewState.progress else 0f

                    YouTubeResultRow(
                        track = ytTrack,
                        isCurrent = ytTrack.videoId == currentYouTubeVideoId,
                        isPlaying = isYouTubePlaying && ytTrack.videoId == currentYouTubeVideoId,
                        onPlayNow = { onPlayNow(ytTrack, youtubeSearchState.items) },
                        onPlayNext = { onPlayNext(ytTrack) },
                        onAddToQueue = { onAddToQueue(ytTrack) },
                        isPreviewLoading = isPreviewLoading,
                        isPreviewPlaying = isPreviewPlaying,
                        previewProgress = previewProgress,
                        onTogglePreview = onTogglePreview?.let { cb -> { cb(ytTrack) } },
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
                                CircularProgressIndicator(
                                    color = atm.primary,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(24.dp)
                                )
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
