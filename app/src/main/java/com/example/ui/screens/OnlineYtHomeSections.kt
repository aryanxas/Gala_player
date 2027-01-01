package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.online.OnlineArtworkUtils
import com.example.online.OnlinePlaylist
import com.example.online.OnlineTrack
import com.example.ui.components.SleekFlatChip

private val YtHomeTitleWhite = Color(0xFFF8FAFC)
private val YtHomeMuted = Color(0xFF9EA6B8)
private val YtHomeCardBg = Color(0xFF14171D)
private val YtHomeCardBorder = Color.White.copy(alpha = 0.08f)

/**
 * Renders the YouTube Music-style multi-section Home layout using live tracks from
 * Familiar / All / history / charts / playlists.
 */
internal fun LazyListScope.ytMusicStyleHomeSections(
    primaryTracks: List<OnlineTrack>,
    secondaryTracks: List<OnlineTrack>,
    historyTracks: List<OnlineTrack>,
    historyRemixTracks: List<OnlineTrack> = emptyList(),
    playlists: List<OnlinePlaylist>,
    seedLabel: String,
    activeStreamPageUrl: String?,
    activeStreamTitle: String?,
    resolvingPageUrl: String?,
    likedUrls: Set<String>,
    isStreamPlaying: Boolean,
    onPlayTrack: (track: OnlineTrack, queue: List<OnlineTrack>) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onToggleLike: (OnlineTrack) -> Unit,
    onAddToQueue: (OnlineTrack) -> Unit,
    onOpenPlaylist: (OnlinePlaylist) -> Unit
) {
    val combined = (primaryTracks + secondaryTracks + historyTracks)
        .distinctBy { it.pageUrl.ifBlank { "${it.title}|${it.artist}" } }
    if (combined.isEmpty()) return

    val seedBaseTitle = seedLabel.substringBefore("(").substringBefore("[").substringBefore("|")
        .trim().lowercase()
    val playingBaseTitle = activeStreamTitle.orEmpty()
        .substringBefore("(").substringBefore("[").substringBefore("|")
        .trim().lowercase()

    fun isExactCurrentOrSeed(t: OnlineTrack): Boolean {
        val norm = t.title.substringBefore("(").substringBefore("[").substringBefore("|")
            .trim().lowercase()
        val matchesUrl = !activeStreamPageUrl.isNullOrBlank() && t.pageUrl == activeStreamPageUrl
        val matchesSeed = seedBaseTitle.length >= 3 && (norm == seedBaseTitle || norm.startsWith("$seedBaseTitle "))
        val matchesPlaying = playingBaseTitle.length >= 3 && (norm == playingBaseTitle || norm.startsWith("$playingBaseTitle "))
        return matchesUrl || matchesSeed || matchesPlaying
    }

    fun diversifyByArtist(tracks: List<OnlineTrack>, maxPerArtist: Int = 1): List<OnlineTrack> {
        val picked = mutableListOf<OnlineTrack>()
        val rest = mutableListOf<OnlineTrack>()
        val counts = mutableMapOf<String, Int>()
        for (t in tracks) {
            val key = t.artist
                .replace(Regex("\\s*[•-]\\s*YT Music", RegexOption.IGNORE_CASE), "")
                .substringBefore(",")
                .substringBefore("&")
                .trim()
                .lowercase()
                .ifBlank { "__unknown__" }
            val c = counts[key] ?: 0
            if (c < maxPerArtist) {
                counts[key] = c + 1
                picked.add(t)
            } else {
                rest.add(t)
            }
        }
        return picked + rest
    }

    val sameGenreCore = diversifyByArtist(
        combined.filterNot { isExactCurrentOrSeed(it) }.ifEmpty { combined },
        maxPerArtist = 1
    )

    val songMixes = sameGenreCore.take(16)
    val usedKeys = songMixes.take(4).map { it.pageUrl }.toHashSet()

    val coversPool = run {
        val multiGenreRemixes = historyRemixTracks
            .filterNot { !activeStreamPageUrl.isNullOrBlank() && it.pageUrl == activeStreamPageUrl }
            .distinctBy { it.pageUrl.ifBlank { "${it.title}|${it.artist}" } }
        if (multiGenreRemixes.size >= 4) {
            diversifyByArtist(multiGenreRemixes, maxPerArtist = 2).take(24)
        } else {
            val fallbackSource = (historyRemixTracks + historyTracks + combined)
                .distinctBy { it.pageUrl.ifBlank { "${it.title}|${it.artist}" } }
            diversifyByArtist(
                fallbackSource.filter { t ->
                    val low = t.title.lowercase()
                    low.contains("slowed") || low.contains("reverb") || low.contains("remix") ||
                        low.contains("cover") || low.contains("re-imagined") || low.contains("edit") ||
                        low.contains("mashup") || low.contains("lofi") || low.contains("acoustic")
                }.filterNot { it.pageUrl in usedKeys }
                    .ifEmpty { sameGenreCore.filterNot { it.pageUrl in usedKeys } }
                    .ifEmpty { sameGenreCore },
                maxPerArtist = 2
            ).take(24)
        }
    }

    val speedDialPool = diversifyByArtist(
        (sameGenreCore + historyTracks).distinctBy { it.pageUrl.ifBlank { "${it.title}|${it.artist}" } },
        maxPerArtist = 2
    ).take(27)

    val trendingPool = diversifyByArtist(
        sameGenreCore.drop(4).ifEmpty { sameGenreCore },
        maxPerArtist = 1
    ).take(16)

    val videoPool = sameGenreCore.drop(8).ifEmpty { sameGenreCore }.take(10)
    val forgottenPool = historyTracks.filterNot { isExactCurrentOrSeed(it) }
        .ifEmpty { sameGenreCore.reversed() }
        .take(10)
    val libraryCardTracks = (historyTracks.filterNot { isExactCurrentOrSeed(it) }.ifEmpty { sameGenreCore }).take(6)
    val energizePool = sameGenreCore
        .filter { t ->
            val low = "${t.title} ${t.artist} ${t.genre}".lowercase()
            low.contains("phonk") || low.contains("gym") || low.contains("bass") ||
                low.contains("remix") || low.contains("rock") || low.contains("party") ||
                low.contains("fast") || low.contains("boost") || low.contains("beat")
        }
        .ifEmpty { sameGenreCore.takeLast(6) }
        .take(6)
    val communityPool = sameGenreCore.drop(6).ifEmpty { sameGenreCore }.take(10)
    val mixedPool = playlists.take(8)
    val newReleasePool = sameGenreCore.reversed().take(10)

    // 1. Song mixes (4-row horizontally paged shelf)
    item(key = "yt_home_song_mixes") {
        YtFourRowPagerShelf(
            title = "Song mixes",
            tracks = songMixes,
            activeStreamPageUrl = activeStreamPageUrl,
            activeStreamTitle = activeStreamTitle,
            resolvingPageUrl = resolvingPageUrl,
            likedUrls = likedUrls,
            isStreamPlaying = isStreamPlaying,
            onPlayTrack = { t -> onPlayTrack(t, songMixes) },
            onPlayAll = { songMixes.firstOrNull()?.let { onPlayTrack(it, songMixes) } },
            onOpenNowPlaying = onOpenNowPlaying,
            onToggleLike = onToggleLike,
            onAddToQueue = onAddToQueue,
            testTag = "yt_shelf_song_mixes"
        )
    }

    // 2. Covers and remixes (4-row horizontally paged shelf)
    if (coversPool.size >= 4) {
        item(key = "yt_home_covers_remixes") {
            YtFourRowPagerShelf(
                title = "Covers and remixes",
                tracks = coversPool,
                activeStreamPageUrl = activeStreamPageUrl,
                activeStreamTitle = activeStreamTitle,
                resolvingPageUrl = resolvingPageUrl,
                likedUrls = likedUrls,
                isStreamPlaying = isStreamPlaying,
                onPlayTrack = { t -> onPlayTrack(t, coversPool) },
                onPlayAll = { coversPool.firstOrNull()?.let { onPlayTrack(it, coversPool) } },
                onOpenNowPlaying = onOpenNowPlaying,
                onToggleLike = onToggleLike,
                onAddToQueue = onAddToQueue,
                testTag = "yt_shelf_covers_remixes"
            )
        }
    }

    // 3. Highlight Banner Card (matches "Year in music: Hits of 2026")
    val highlightTrack = songMixes.firstOrNull()
    if (highlightTrack != null) {
        item(key = "yt_home_highlight_banner") {
            YtHighlightBannerCard(
                title = if (seedLabel.isNotBlank()) "Same Genre: $seedLabel" else "Same Genre Mix",
                subtitle = "Curated artists matching the genre playing now",
                artworkUrl = OnlineArtworkUtils.upgradeArtworkUrl(highlightTrack.thumbnailUrl, 480),
                onClick = { onPlayTrack(highlightTrack, songMixes) }
            )
        }
    }

    // 4. Speed dial (3x3 horizontally paged square artwork grid + dots)
    if (speedDialPool.isNotEmpty()) {
        item(key = "yt_home_speed_dial") {
            YtSpeedDialGridSection(
                tracks = speedDialPool,
                onPlayTrack = { t -> onPlayTrack(t, speedDialPool) }
            )
        }
    }

    // 5. Trending songs for you (4-row horizontally paged shelf)
    if (trendingPool.isNotEmpty()) {
        item(key = "yt_home_trending") {
            YtFourRowPagerShelf(
                title = "Trending songs for you",
                tracks = trendingPool,
                activeStreamPageUrl = activeStreamPageUrl,
                activeStreamTitle = activeStreamTitle,
                resolvingPageUrl = resolvingPageUrl,
                likedUrls = likedUrls,
                isStreamPlaying = isStreamPlaying,
                onPlayTrack = { t -> onPlayTrack(t, trendingPool) },
                onPlayAll = { trendingPool.firstOrNull()?.let { onPlayTrack(it, trendingPool) } },
                onOpenNowPlaying = onOpenNowPlaying,
                onToggleLike = onToggleLike,
                onAddToQueue = onAddToQueue,
                testTag = "yt_shelf_trending"
            )
        }
    }

    // 6. Music videos for you (16:9 wide horizontal cards)
    if (videoPool.isNotEmpty()) {
        item(key = "yt_home_music_videos") {
            YtWideCardsSection(
                title = "Music videos for you",
                tracks = videoPool,
                showPlayAll = true,
                onPlayTrack = { t -> onPlayTrack(t, videoPool) },
                onPlayAll = { videoPool.firstOrNull()?.let { onPlayTrack(it, videoPool) } }
            )
        }
    }

    // 7. Forgotten favorites (16:9 wide horizontal cards)
    if (forgottenPool.isNotEmpty()) {
        item(key = "yt_home_forgotten") {
            YtWideCardsSection(
                title = "Forgotten favorites",
                tracks = forgottenPool,
                showPlayAll = false,
                onPlayTrack = { t -> onPlayTrack(t, forgottenPool) },
                onPlayAll = {}
            )
        }
    }

    // 8. From your library (centered artwork showcase card with numbered top 3)
    if (libraryCardTracks.size >= 3) {
        item(key = "yt_home_from_library") {
            YtShowcaseAlbumCardSection(
                sectionTitle = "From your library",
                cardTitle = libraryCardTracks.first().title,
                cardSubtitle = "${libraryCardTracks.first().artist.ifBlank { "YT Music" }} • ${libraryCardTracks.size} songs",
                coverUrl = OnlineArtworkUtils.upgradeArtworkUrl(libraryCardTracks.first().thumbnailUrl, 600),
                previewTracks = libraryCardTracks.take(3),
                allTracks = libraryCardTracks,
                likedUrls = likedUrls,
                onPlayTrack = { t -> onPlayTrack(t, libraryCardTracks) },
                onPlayCard = { onPlayTrack(libraryCardTracks.first(), libraryCardTracks) },
                onToggleLike = onToggleLike,
                onAddToQueue = onAddToQueue,
                showNumbers = true
            )
        }
    }

    // 9. From the community (square artwork carousel)
    if (communityPool.isNotEmpty()) {
        item(key = "yt_home_community") {
            YtSquareTrackCardsSection(
                title = "From the community",
                tracks = communityPool,
                onPlayTrack = { t -> onPlayTrack(t, communityPool) }
            )
        }
    }

    // 10. Mixed for you (playlist cards or synthesized square mix cards)
    if (mixedPool.isNotEmpty()) {
        item(key = "yt_home_mixed_for_you") {
            YtPlaylistCardsSection(
                title = "Mixed for you",
                playlists = mixedPool,
                onOpenPlaylist = onOpenPlaylist
            )
        }
    }

    // 11. New releases (square artwork carousel)
    if (newReleasePool.isNotEmpty()) {
        item(key = "yt_home_new_releases") {
            YtSquareTrackCardsSection(
                title = "New releases",
                tracks = newReleasePool,
                onPlayTrack = { t -> onPlayTrack(t, newReleasePool) }
            )
        }
    }

    // 12. Energize (bottom showcase card)
    if (energizePool.size >= 3) {
        item(key = "yt_home_energize") {
            YtShowcaseAlbumCardSection(
                sectionTitle = "Energize",
                cardTitle = if (seedLabel.isNotBlank()) "$seedLabel Radio" else "High Energy Mix",
                cardSubtitle = "YouTube Music • ${energizePool.size} songs",
                coverUrl = OnlineArtworkUtils.upgradeArtworkUrl(energizePool.first().thumbnailUrl, 600),
                previewTracks = energizePool.take(3),
                allTracks = energizePool,
                likedUrls = likedUrls,
                onPlayTrack = { t -> onPlayTrack(t, energizePool) },
                onPlayCard = { onPlayTrack(energizePool.first(), energizePool) },
                onToggleLike = onToggleLike,
                onAddToQueue = onAddToQueue,
                showNumbers = false
            )
        }
    }
}

@Composable
private fun YtSectionHeader(
    title: String,
    showPlayAll: Boolean = false,
    onPlayAll: (() -> Unit)? = null,
    showArrow: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp
            ),
            color = YtHomeTitleWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        when {
            showPlayAll && onPlayAll != null -> {
                SleekFlatChip(
                    label = "Play all",
                    selected = false,
                    onClick = onPlayAll,
                    testTag = "yt_play_all_${title.lowercase().replace(' ', '_')}",
                    height = 30.dp
                )
            }
            showArrow -> {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = YtHomeMuted,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun YtFourRowPagerShelf(
    title: String,
    tracks: List<OnlineTrack>,
    activeStreamPageUrl: String?,
    activeStreamTitle: String?,
    resolvingPageUrl: String?,
    likedUrls: Set<String>,
    isStreamPlaying: Boolean,
    onPlayTrack: (OnlineTrack) -> Unit,
    onPlayAll: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onToggleLike: (OnlineTrack) -> Unit,
    onAddToQueue: (OnlineTrack) -> Unit,
    testTag: String
) {
    val columns = remember(tracks) { tracks.chunked(4) }
    if (columns.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { columns.size })

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        YtSectionHeader(
            title = title,
            showPlayAll = true,
            onPlayAll = onPlayAll
        )
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(start = 16.dp, end = 34.dp),
            pageSpacing = 12.dp,
            flingBehavior = PagerDefaults.flingBehavior(state = pagerState)
        ) { page ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                columns[page].forEach { track ->
                    val isCurrent = isActiveOnlineTrack(track, activeStreamPageUrl, activeStreamTitle)
                    YtCompactTrackRow(
                        track = track,
                        isCurrent = isCurrent,
                        isPlaying = isStreamPlaying,
                        isResolving = resolvingPageUrl == track.pageUrl,
                        isLiked = track.pageUrl in likedUrls,
                        indexNumber = null,
                        onClick = {
                            if (isCurrent) onOpenNowPlaying() else onPlayTrack(track)
                        },
                        onToggleLike = { onToggleLike(track) },
                        onAddToQueue = { onAddToQueue(track) }
                    )
                }
            }
        }
    }
}

@Composable
private fun YtCompactTrackRow(
    track: OnlineTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isResolving: Boolean,
    isLiked: Boolean,
    indexNumber: Int?,
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
    onAddToQueue: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val thumbUrl = remember(track.thumbnailUrl) {
        OnlineArtworkUtils.upgradeArtworkUrl(track.thumbnailUrl, 240)
    }
    val metaText = remember(track.artist, track.viewCount) {
        val artistClean = track.artist
            .replace(Regex("\\s*[•-]\\s*YT Music", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { "YT Music" }
        val views = formatCompactViews(track.viewCount)
        if (views.isNotBlank()) "$artistClean • $views plays" else artistClean
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (indexNumber != null) {
            Text(
                text = indexNumber.toString(),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = YtHomeMuted,
                modifier = Modifier.width(26.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1D222B)),
                contentAlignment = Alignment.Center
            ) {
                if (thumbUrl.isNotBlank()) {
                    AsyncImage(
                        model = thumbUrl,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = YtHomeMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (isResolving) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.5.sp
                ),
                color = if (isCurrent) Color(0xFF53D6C0) else YtHomeTitleWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (isCurrent && isPlaying) "Playing • $metaText" else metaText,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                color = if (isCurrent) Color(0xFF53D6C0).copy(alpha = 0.85f) else YtHomeMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Track options",
                    tint = YtHomeMuted,
                    modifier = Modifier.size(19.dp)
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text(if (isLiked) "Remove from likes" else "Like song") },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = null
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onToggleLike()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Add to Up Next") },
                    leadingIcon = {
                        Icon(imageVector = Icons.Rounded.QueueMusic, contentDescription = null)
                    },
                    onClick = {
                        menuExpanded = false
                        onAddToQueue()
                    }
                )
            }
        }
    }
}

@Composable
private fun YtHighlightBannerCard(
    title: String,
    subtitle: String,
    artworkUrl: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF2054F2),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("yt_highlight_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF1F4CE6), Color(0xFF2E6AF8))
                    )
                )
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = "Open mix",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .size(86.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center
            ) {
                if (artworkUrl.isNotBlank()) {
                    AsyncImage(
                        model = artworkUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun YtSpeedDialGridSection(
    tracks: List<OnlineTrack>,
    onPlayTrack: (OnlineTrack) -> Unit
) {
    val pages = remember(tracks) { tracks.chunked(9) }
    if (pages.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { pages.size })

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("yt_speed_dial_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        YtSectionHeader(title = "Speed dial")
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = 12.dp
        ) { page ->
            val items = pages[page]
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { track ->
                            val artUrl = remember(track.thumbnailUrl) {
                                OnlineArtworkUtils.upgradeArtworkUrl(track.thumbnailUrl, 360)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF1A1E26))
                                    .clickable { onPlayTrack(track) }
                            ) {
                                if (artUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = artUrl,
                                        contentDescription = track.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                0.45f to Color.Transparent,
                                                1f to Color.Black.copy(alpha = 0.80f)
                                            )
                                        )
                                )
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp
                                    ),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(horizontal = 7.dp, vertical = 6.dp)
                                )
                            }
                        }
                        repeat((3 - rowItems.size).coerceAtLeast(0)) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        if (pages.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(pages.size) { index ->
                    val selected = pagerState.currentPage == index
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .size(if (selected) 7.dp else 5.dp)
                            .clip(CircleShape)
                            .background(if (selected) Color.White else Color.White.copy(alpha = 0.3f))
                    )
                }
            }
        }
    }
}

@Composable
private fun YtWideCardsSection(
    title: String,
    tracks: List<OnlineTrack>,
    showPlayAll: Boolean,
    onPlayTrack: (OnlineTrack) -> Unit,
    onPlayAll: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        YtSectionHeader(
            title = title,
            showPlayAll = showPlayAll,
            onPlayAll = onPlayAll
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(
                items = tracks,
                key = { idx, t -> "${title}_${t.pageUrl}_$idx" }
            ) { _, track ->
                val artUrl = remember(track.thumbnailUrl) {
                    OnlineArtworkUtils.upgradeArtworkUrl(track.thumbnailUrl, 640)
                }
                val meta = remember(track.artist, track.viewCount) {
                    val artistClean = track.artist
                        .replace(Regex("\\s*[•-]\\s*YT Music", RegexOption.IGNORE_CASE), "")
                        .trim()
                        .ifBlank { "YT Music" }
                    val views = formatCompactViews(track.viewCount)
                    if (views.isNotBlank()) "$artistClean • $views views" else artistClean
                }
                Column(
                    modifier = Modifier
                        .width(268.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onPlayTrack(track) },
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1A1E26)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (artUrl.isNotBlank()) {
                            AsyncImage(
                                model = artUrl,
                                contentDescription = track.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = YtHomeMuted)
                        }
                    }
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = YtHomeTitleWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = YtHomeMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun YtSquareTrackCardsSection(
    title: String,
    tracks: List<OnlineTrack>,
    onPlayTrack: (OnlineTrack) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        YtSectionHeader(title = title, showArrow = true)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(
                items = tracks,
                key = { idx, t -> "${title}_${t.pageUrl}_$idx" }
            ) { _, track ->
                val artUrl = remember(track.thumbnailUrl) {
                    OnlineArtworkUtils.upgradeArtworkUrl(track.thumbnailUrl, 480)
                }
                Column(
                    modifier = Modifier
                        .width(156.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onPlayTrack(track) },
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(156.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1A1E26)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (artUrl.isNotBlank()) {
                            AsyncImage(
                                model = artUrl,
                                contentDescription = track.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = YtHomeMuted)
                        }
                    }
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = YtHomeTitleWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist
                            .replace(Regex("\\s*[•-]\\s*YT Music", RegexOption.IGNORE_CASE), "")
                            .trim()
                            .ifBlank { "YT Music" },
                        style = MaterialTheme.typography.bodySmall,
                        color = YtHomeMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun YtPlaylistCardsSection(
    title: String,
    playlists: List<OnlinePlaylist>,
    onOpenPlaylist: (OnlinePlaylist) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        YtSectionHeader(title = title, showArrow = true)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(
                items = playlists,
                key = { idx, p -> "yt_pl_${p.pageUrl}_$idx" }
            ) { _, playlist ->
                val artUrl = remember(playlist.thumbnailUrl) {
                    OnlineArtworkUtils.upgradeArtworkUrl(playlist.thumbnailUrl, 480)
                }
                Column(
                    modifier = Modifier
                        .width(156.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenPlaylist(playlist) },
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(156.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1A1E26)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (artUrl.isNotBlank()) {
                            AsyncImage(
                                model = artUrl,
                                contentDescription = playlist.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = YtHomeMuted)
                        }
                    }
                    Text(
                        text = playlist.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = YtHomeTitleWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = playlist.creator.ifBlank { "YT Music Mix" },
                        style = MaterialTheme.typography.bodySmall,
                        color = YtHomeMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun YtShowcaseAlbumCardSection(
    sectionTitle: String,
    cardTitle: String,
    cardSubtitle: String,
    coverUrl: String,
    previewTracks: List<OnlineTrack>,
    allTracks: List<OnlineTrack>,
    likedUrls: Set<String>,
    onPlayTrack: (OnlineTrack) -> Unit,
    onPlayCard: () -> Unit,
    onToggleLike: (OnlineTrack) -> Unit,
    onAddToQueue: (OnlineTrack) -> Unit,
    showNumbers: Boolean
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        YtSectionHeader(title = sectionTitle, showArrow = true)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = YtHomeCardBg,
            border = BorderStroke(0.7.dp, YtHomeCardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF1F242E), YtHomeCardBg)
                        )
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(132.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF262B35))
                        .clickable(onClick = onPlayCard),
                    contentAlignment = Alignment.Center
                ) {
                    if (coverUrl.isNotBlank()) {
                        AsyncImage(
                            model = coverUrl,
                            contentDescription = cardTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = YtHomeMuted,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = cardTitle,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 21.sp
                            ),
                            color = YtHomeTitleWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = cardSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = YtHomeMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.White,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onPlayCard)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play $cardTitle",
                                tint = Color.Black,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    previewTracks.forEachIndexed { idx, track ->
                        YtCompactTrackRow(
                            track = track,
                            isCurrent = false,
                            isPlaying = false,
                            isResolving = false,
                            isLiked = track.pageUrl in likedUrls,
                            indexNumber = if (showNumbers) idx + 1 else null,
                            onClick = { onPlayTrack(track) },
                            onToggleLike = { onToggleLike(track) },
                            onAddToQueue = { onAddToQueue(track) }
                        )
                    }
                }
            }
        }
    }
}

private fun formatCompactViews(count: Long): String {
    if (count <= 0L) return ""
    return when {
        count >= 1_000_000_000L -> String.format("%.1fB", count / 1_000_000_000.0).removeSuffix(".0")
        count >= 1_000_000L -> String.format("%.1fM", count / 1_000_000.0).removeSuffix(".0")
        count >= 1_000L -> String.format("%.0fK", count / 1_000.0)
        else -> count.toString()
    }
}
