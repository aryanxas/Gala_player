package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import coil.compose.AsyncImage
import com.example.online.GALA_STARTER_SONGS
import com.example.online.NewPipeConfig
import com.example.online.NewPipeService
import com.example.online.OnlineResult
import com.example.online.OnlineTrack
import com.example.online.SnapWcMp4Extractor
import com.example.online.StarterSongOption
import com.example.online.genresForStarterSongs
import com.example.ui.components.YouTubeIframeController
import com.example.ui.components.YouTubeIframePlayerView
import com.example.ui.theme.LocalGlassTokens
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private val CyanAccent = Color(0xFF00E5FF)

/**
 * Full-screen dark Crystal Glass onboarding shown ONLY on very first launch when no valid
 * hidden `.galaprefer` file exists on disk.
 * Displays all 20 starter songs in compact, selectable, playable preview boxes with the
 * song name and artist directly beneath each box.
 * Uses YouTubeIframePlayerView for instant, reliable preview playback with ExoPlayer
 * direct-audio fallback if a video restricts embedding.
 */
@OptIn(UnstableApi::class)
@Composable
fun OnboardingScreen(
    onComplete: (selectedGenres: List<String>, selectedSongs: List<String>) -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val glassTokens = LocalGlassTokens.current
    val scope = rememberCoroutineScope()

    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var activePreviewId by remember { mutableStateOf<String?>(null) }
    var activeVideoId by remember { mutableStateOf<String?>(null) }
    var activeCandidateIndex by remember { mutableStateOf(0) }
    var loadingPreviewId by remember { mutableStateOf<String?>(null) }
    var isPreviewPlaying by remember { mutableStateOf(false) }
    var usingAudioFallback by remember { mutableStateOf(false) }
    var previewProgress by remember { mutableFloatStateOf(0f) }
    var previewDurationMs by remember { mutableLongStateOf(30_000L) }
    var previewErrorId by remember { mutableStateOf<String?>(null) }
    var ytController by remember { mutableStateOf<YouTubeIframeController?>(null) }

    val cachedCandidates = remember { mutableStateMapOf<String, List<OnlineTrack>>() }
    val artworkUrls = remember { mutableStateMapOf<String, String>() }
    var previewJob by remember { mutableStateOf<Job?>(null) }
    var isFinishing by remember { mutableStateOf(false) }

    // Pre-fetch real cover art thumbnails + ranked playable YouTube Music videoIds (supports /browse/ & search URLs)
    LaunchedEffect(Unit) {
        if (!NewPipeConfig.ONLINE_ENABLED) return@LaunchedEffect
        val semaphore = Semaphore(4)
        GALA_STARTER_SONGS.map { song ->
            async {
                semaphore.withPermit {
                    runCatching {
                        val res = NewPipeService.resolveStarterSongCandidates(song, maxCandidates = 5)
                        val list = (res as? OnlineResult.Success)?.data.orEmpty()
                        if (list.isNotEmpty()) {
                            cachedCandidates[song.id] = list
                            val thumb = list.firstOrNull { it.thumbnailUrl.isNotBlank() }?.thumbnailUrl
                            if (!thumb.isNullOrBlank()) {
                                artworkUrls[song.id] = thumb
                            }
                        }
                    }
                }
            }
        }.awaitAll()
    }

    // Direct-audio fallback ExoPlayer allocated lazily ONLY if YouTube IFrame candidates restrict embedding
    var fallbackPlayer by remember { mutableStateOf<ExoPlayer?>(null) }

    val fallbackListener = remember {
        object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                if (usingAudioFallback) isPreviewPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (usingAudioFallback && playbackState == Player.STATE_READY) {
                    loadingPreviewId = null
                }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                if (usingAudioFallback) {
                    previewErrorId = activePreviewId
                    loadingPreviewId = null
                    isPreviewPlaying = false
                    usingAudioFallback = false
                    activePreviewId = null
                }
            }
        }
    }

    fun getOrCreateFallbackPlayer(): ExoPlayer {
        fallbackPlayer?.let { return it }
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(NewPipeConfig.DEFAULT_USER_AGENT)
            .setDefaultRequestProperties(
                mapOf(
                    "Referer" to "https://www.youtube.com/",
                    "Origin" to "https://www.youtube.com",
                    "Accept-Language" to NewPipeConfig.DEFAULT_ACCEPT_LANGUAGE
                )
            )
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(12_000)
            .setAllowCrossProtocolRedirects(true)
        return ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
                volume = 0.92f
                addListener(fallbackListener)
            }.also { fallbackPlayer = it }
    }

    fun stopFallbackAudio() {
        fallbackPlayer?.let { player ->
            runCatching {
                player.stop()
                player.clearMediaItems()
            }
        }
        usingAudioFallback = false
    }

    fun stopPreview() {
        previewJob?.cancel()
        previewJob = null
        runCatching { ytController?.pause() }
        stopFallbackAudio()
        activePreviewId = null
        activeVideoId = null
        loadingPreviewId = null
        isPreviewPlaying = false
        previewProgress = 0f
    }

    BackHandler {
        if (activePreviewId != null) {
            stopPreview()
        } else if (!isFinishing) {
            isFinishing = true
            onSkip()
        }
    }

    fun tryDirectAudioFallback(song: StarterSongOption, candidates: List<OnlineTrack>) {
        val songId = song.id
        activeVideoId = null
        usingAudioFallback = true
        loadingPreviewId = songId
        isPreviewPlaying = false
        previewJob?.cancel()
        previewJob = scope.launch {
            for (ytTrack in candidates) {
                if (activePreviewId != songId) return@launch
                val ytResolved = NewPipeService.resolveWithSoundCloudFallback(
                    track = ytTrack.copy(genre = song.genre),
                    context = context,
                    forceAudioFallback = true
                )
                if (activePreviewId != songId) return@launch
                if (ytResolved is OnlineResult.Success &&
                    !ytResolved.data.isYouTubeIframe &&
                    ytResolved.data.streamUrl.startsWith("http")
                ) {
                    val started = runCatching {
                        val player = getOrCreateFallbackPlayer()
                        player.setMediaItem(MediaItem.Builder().setUri(ytResolved.data.streamUrl).build())
                        player.prepare()
                        if (song.bestPartStartSec > 0) {
                            player.seekTo(song.bestPartStartSec * 1000L)
                        }
                        player.playWhenReady = true
                    }.isSuccess
                    if (started) return@launch
                }
            }
            loadingPreviewId = null
            activePreviewId = null
            usingAudioFallback = false
            previewErrorId = songId
        }
    }

    fun advanceCandidateOrFallback(song: StarterSongOption) {
        val songId = song.id
        val list = cachedCandidates[songId].orEmpty()
        val nextIdx = activeCandidateIndex + 1
        if (nextIdx < list.size) {
            val nextTrack = list[nextIdx]
            val nextVidId = nextTrack.resolvedVideoId.ifBlank {
                SnapWcMp4Extractor.extractYouTubeVideoId(nextTrack.pageUrl).orEmpty()
            }
            if (nextVidId.isNotBlank()) {
                activeCandidateIndex = nextIdx
                activeVideoId = nextVidId
                loadingPreviewId = songId
                isPreviewPlaying = false
                ytController?.loadVideo(nextVidId, song.bestPartStartSec.toFloat())
                return
            }
        }
        if (list.isNotEmpty()) {
            tryDirectAudioFallback(song, list)
        } else {
            loadingPreviewId = null
            activePreviewId = null
            activeVideoId = null
            previewErrorId = songId
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            previewJob?.cancel()
            runCatching { ytController?.pause() }
            fallbackPlayer?.let { player ->
                player.removeListener(fallbackListener)
                runCatching { player.release() }
            }
            fallbackPlayer = null
        }
    }

    // Track progress relative to the song's best-part timestamp when using ExoPlayer fallback
    LaunchedEffect(activePreviewId, isPreviewPlaying, usingAudioFallback) {
        if (!usingAudioFallback || activePreviewId == null || !isPreviewPlaying) return@LaunchedEffect
        val startMs = (GALA_STARTER_SONGS.firstOrNull { it.id == activePreviewId }?.bestPartStartSec ?: 0) * 1000L
        val windowMs = 30_000L
        while (isActive) {
            val player = fallbackPlayer ?: break
            val pos = player.currentPosition.coerceAtLeast(0L)
            val elapsed = (pos - startMs).coerceAtLeast(0L)
            if (elapsed >= windowMs) {
                player.seekTo(startMs)
                previewProgress = 0f
            } else {
                previewProgress = (elapsed.toFloat() / windowMs.toFloat()).coerceIn(0f, 1f)
            }
            delay(80L)
        }
    }

    // Auto-advance if a YouTube candidate stalls while loading
    LaunchedEffect(activePreviewId, activeVideoId, loadingPreviewId, usingAudioFallback) {
        val loadingId = loadingPreviewId ?: return@LaunchedEffect
        if (usingAudioFallback || activeVideoId == null || activePreviewId != loadingId) return@LaunchedEffect
        delay(10_000L)
        if (loadingPreviewId == loadingId && !isPreviewPlaying && !usingAudioFallback) {
            val song = GALA_STARTER_SONGS.firstOrNull { it.id == loadingId } ?: return@LaunchedEffect
            advanceCandidateOrFallback(song)
        }
    }

    fun togglePreview(song: StarterSongOption) {
        previewErrorId = null

        // Toggle pause/resume on the currently active preview
        if (activePreviewId == song.id) {
            if (isPreviewPlaying) {
                if (usingAudioFallback) fallbackPlayer?.pause() else ytController?.pause()
                isPreviewPlaying = false
            } else if (loadingPreviewId == null) {
                val player = fallbackPlayer
                if (usingAudioFallback && player != null && player.mediaItemCount > 0) {
                    player.play()
                    isPreviewPlaying = true
                } else if (activeVideoId != null && ytController != null) {
                    ytController?.play()
                    isPreviewPlaying = true
                }
            }
            return
        }

        // Switch cleanly to a new song
        previewJob?.cancel()
        stopFallbackAudio()
        activePreviewId = song.id
        activeCandidateIndex = 0
        loadingPreviewId = song.id
        previewProgress = 0f
        previewDurationMs = 30_000L
        isPreviewPlaying = false

        val existing = cachedCandidates[song.id].orEmpty()
        val firstVidId = existing.firstOrNull()?.let { tr ->
            tr.resolvedVideoId.ifBlank { SnapWcMp4Extractor.extractYouTubeVideoId(tr.pageUrl).orEmpty() }
        }
        if (!firstVidId.isNullOrBlank()) {
            activeVideoId = firstVidId
            ytController?.loadVideo(firstVidId, song.bestPartStartSec.toFloat())
            return
        }

        // Look up the song via its provided YouTube Music URL if not pre-fetched yet
        activeVideoId = null
        previewJob = scope.launch {
            val res = NewPipeService.resolveStarterSongCandidates(song, maxCandidates = 5)
            val list = (res as? OnlineResult.Success)?.data.orEmpty()
            if (activePreviewId != song.id) return@launch
            if (list.isNotEmpty()) {
                cachedCandidates[song.id] = list
                val thumb = list.firstOrNull { it.thumbnailUrl.isNotBlank() }?.thumbnailUrl
                if (!thumb.isNullOrBlank()) artworkUrls[song.id] = thumb
                val vidId = list.first().resolvedVideoId.ifBlank {
                    SnapWcMp4Extractor.extractYouTubeVideoId(list.first().pageUrl).orEmpty()
                }
                if (vidId.isNotBlank()) {
                    activeCandidateIndex = 0
                    activeVideoId = vidId
                    ytController?.loadVideo(vidId, song.bestPartStartSec.toFloat())
                } else {
                    tryDirectAudioFallback(song, list)
                }
            } else {
                loadingPreviewId = null
                activePreviewId = null
                previewErrorId = song.id
            }
        }
    }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF06131C),
                        Color(0xFF05070D),
                        Color(0xFF030408)
                    )
                )
            )
            .testTag("onboarding_screen")
    ) {
        val columns = when {
            maxWidth >= 600.dp -> 4
            maxWidth < 360.dp -> 2
            else -> 3
        }

        // Hidden 1dp audio host for reliable YouTube Music IFrame playback
        val hostVideoId = activeVideoId
        if (!hostVideoId.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .size(1.dp)
                    .alpha(0.01f)
            ) {
                val activeStartSec = GALA_STARTER_SONGS.firstOrNull { it.id == activePreviewId }?.bestPartStartSec ?: 0
                val activeStartMs = activeStartSec * 1000L
                YouTubeIframePlayerView(
                    videoId = hostVideoId,
                    startSeconds = activeStartSec.toFloat(),
                    isVisibleInStage = false,
                    backgroundPlayback = true,
                    onControllerReady = { controller ->
                        ytController = controller
                    },
                    onControllerDisposed = {
                        ytController = null
                    },
                    onStateChanged = { playing, buffering ->
                        if (!usingAudioFallback && activeVideoId == hostVideoId) {
                            isPreviewPlaying = playing
                            if (playing) {
                                loadingPreviewId = null
                            } else if (buffering && activePreviewId != null) {
                                loadingPreviewId = activePreviewId
                            }
                        }
                    },
                    onProgressChanged = { posMs ->
                        if (!usingAudioFallback && activeVideoId == hostVideoId) {
                            val windowMs = previewDurationMs.coerceIn(10_000L, 30_000L)
                            val elapsedMs = (posMs - activeStartMs).coerceAtLeast(0L)
                            if (posMs > 0L) loadingPreviewId = null
                            if (elapsedMs >= windowMs) {
                                ytController?.seekTo(activeStartSec.toFloat())
                                previewProgress = 0f
                            } else {
                                previewProgress = (elapsedMs.toFloat() / windowMs.toFloat()).coerceIn(0f, 1f)
                            }
                        }
                    },
                    onDurationChanged = { durMs ->
                        if (durMs > 0L) {
                            val remaining = (durMs - activeStartMs).coerceAtLeast(10_000L)
                            previewDurationMs = remaining.coerceAtMost(30_000L)
                        }
                    },
                    onEnded = {
                        if (!usingAudioFallback && activeVideoId == hostVideoId) {
                            ytController?.seekTo(activeStartSec.toFloat())
                            ytController?.play()
                        }
                    },
                    onError = { _ ->
                        val songId = activePreviewId ?: return@YouTubeIframePlayerView
                        val song = GALA_STARTER_SONGS.firstOrNull { it.id == songId }
                        if (song != null) {
                            advanceCandidateOrFallback(song)
                        } else {
                            loadingPreviewId = null
                            activePreviewId = null
                            activeVideoId = null
                            previewErrorId = songId
                        }
                    }
                )
            }
        }

        // Subtle ambient cyan + indigo glow orbs
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(CyanAccent.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(180f, 220f),
                        radius = 680f
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF6366F1).copy(alpha = 0.12f), Color.Transparent),
                        center = Offset(860f, 1400f),
                        radius = 740f
                    )
                )
        )

        Column(modifier = Modifier.fillMaxSize()) {
            // Bold, wide header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 20.dp,
                        end = 20.dp,
                        top = statusTop + 18.dp,
                        bottom = 10.dp
                    )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(CyanAccent)
                    )
                    Text(
                        text = "FIRST-TIME SETUP",
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 1.8.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = CyanAccent.copy(alpha = 0.90f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Pick your sound",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Black,
                        fontSize = 29.sp,
                        letterSpacing = 0.8.sp
                    ),
                    color = Color(0xFFF8FAFC)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Tap to select tracks you love, or press play to preview",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.5.sp),
                    color = Color(0xFFB4C0D4)
                )
            }

            // Small preview boxes grid with song name below
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("onboarding_song_grid"),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 6.dp,
                    bottom = 136.dp + navBottom
                ),
                horizontalArrangement = Arrangement.spacedBy(11.dp),
                verticalArrangement = Arrangement.spacedBy(15.dp)
            ) {
                items(GALA_STARTER_SONGS, key = { it.id }) { song ->
                    val isSelected = song.id in selectedIds
                    val isActive = activePreviewId == song.id
                    val isLoading = loadingPreviewId == song.id
                    val hasError = previewErrorId == song.id

                    StarterSongPreviewBox(
                        song = song,
                        artworkUrl = artworkUrls[song.id],
                        isSelected = isSelected,
                        isPreviewActive = isActive,
                        isPreviewPlaying = isActive && isPreviewPlaying,
                        isPreviewLoading = isLoading,
                        hasPreviewError = hasError,
                        progress = if (isActive) previewProgress else 0f,
                        onToggleSelect = {
                            selectedIds = if (isSelected) selectedIds - song.id else selectedIds + song.id
                        },
                        onTogglePreview = { togglePreview(song) }
                    )
                }
            }
        }

        // Bottom floating frosted Continue + Skip bar
        val continueEnabled = selectedIds.isNotEmpty() && !isFinishing
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            Color(0xFF04060B).copy(alpha = 0.88f),
                            Color(0xFF04060B).copy(alpha = 0.98f)
                        )
                    )
                )
                .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = navBottom + 12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Button(
                    onClick = {
                        if (isFinishing) return@Button
                        isFinishing = true
                        stopPreview()
                        val chosenSongs = GALA_STARTER_SONGS
                            .filter { it.id in selectedIds }
                            .map { it.displayKey }
                        val chosenGenres = genresForStarterSongs(chosenSongs)
                        onComplete(chosenGenres, chosenSongs)
                    },
                    enabled = continueEnabled,
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanAccent,
                        contentColor = Color(0xFF031016),
                        disabledContainerColor = Color.White.copy(alpha = 0.12f),
                        disabledContentColor = Color.White.copy(alpha = 0.42f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .border(
                            width = 1.dp,
                            color = if (continueEnabled) Color.White.copy(alpha = 0.45f)
                            else glassTokens.rimTopColor.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(28.dp)
                        )
                        .testTag("onboarding_continue_button")
                ) {
                    Text(
                        text = if (selectedIds.isEmpty()) "Select at least 1 song"
                        else "Continue (${selectedIds.size} selected)",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    )
                }
                TextButton(
                    onClick = {
                        if (isFinishing) return@TextButton
                        isFinishing = true
                        stopPreview()
                        onSkip()
                    },
                    modifier = Modifier.testTag("onboarding_skip_button")
                ) {
                    Text(
                        text = "Skip for now",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                        color = Color(0xFF9EAAB8)
                    )
                }
            }
        }
    }
}

@Composable
private fun StarterSongPreviewBox(
    song: StarterSongOption,
    artworkUrl: String?,
    isSelected: Boolean,
    isPreviewActive: Boolean,
    isPreviewPlaying: Boolean,
    isPreviewLoading: Boolean,
    hasPreviewError: Boolean,
    progress: Float,
    onToggleSelect: () -> Unit,
    onTogglePreview: () -> Unit
) {
    val boxShape = RoundedCornerShape(14.dp)
    val borderColor by animateColorAsState(
        targetValue = when {
            isSelected -> CyanAccent
            isPreviewActive -> song.accentColor.copy(alpha = 0.85f)
            else -> Color.White.copy(alpha = 0.14f)
        },
        animationSpec = tween(200),
        label = "songBorder_${song.id}"
    )
    val animatedScale by animateFloatAsState(
        targetValue = if (isSelected) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 460f),
        label = "songScale_${song.id}"
    )
    val smoothProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(110, easing = LinearEasing),
        label = "songProg_${song.id}"
    )
    val pulseTransition = rememberInfiniteTransition(label = "songPulse_${song.id}")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.30f,
        targetValue = 0.90f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pulseAlpha"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = animatedScale
                scaleY = animatedScale
            }
            .clickable(onClick = onToggleSelect)
            .testTag("onboarding_song_card_${song.id}"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Small rounded square preview box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .then(
                    if (isSelected) {
                        Modifier.shadow(
                            elevation = 10.dp,
                            shape = boxShape,
                            ambientColor = CyanAccent.copy(alpha = 0.45f),
                            spotColor = CyanAccent.copy(alpha = 0.45f)
                        )
                    } else Modifier
                )
                .clip(boxShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            song.accentColor.copy(alpha = 0.45f),
                            Color(0xFF0E1320)
                        )
                    )
                )
                .border(
                    width = if (isSelected) 2.dp else 0.9.dp,
                    color = borderColor,
                    shape = boxShape
                )
        ) {
            // Cover art fallback glyph
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.42f),
                modifier = Modifier
                    .size(34.dp)
                    .align(Alignment.Center)
            )

            // Real cover art loaded asynchronously from YouTube Music
            if (!artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = artworkUrl,
                    contentDescription = "${song.title} cover art",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Subtle dark scrim so controls stay crisp over any cover art
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = if (isSelected) 0.25f else 0.10f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.62f)
                            )
                        )
                    )
            )

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(CyanAccent.copy(alpha = 0.16f))
                )
            }

            // Top-left genre badge attached to every starter song
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 6.dp, top = 6.dp, end = 34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.62f))
                    .border(
                        width = 0.7.dp,
                        color = song.accentColor.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = song.genre,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 10.sp
                    ),
                    color = song.accentColor.copy(alpha = 0.96f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Top-right selection checkmark badge
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) CyanAccent else Color.Black.copy(alpha = 0.48f))
                    .border(
                        width = 1.dp,
                        color = if (isSelected) CyanAccent else Color.White.copy(alpha = 0.42f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = Color(0xFF031016),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            // Bottom-left Play/Pause preview button (48.dp touch target)
            IconButton(
                onClick = onTogglePreview,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .minimumInteractiveComponentSize()
                    .testTag("onboarding_play_${song.id}")
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(
                            if (isPreviewActive) CyanAccent else Color.Black.copy(alpha = 0.66f)
                        )
                        .border(
                            width = 0.8.dp,
                            color = if (isPreviewActive) Color.White.copy(alpha = 0.6f)
                            else Color.White.copy(alpha = 0.28f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isPreviewLoading -> CircularProgressIndicator(
                            color = Color(0xFF031016),
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp)
                        )
                        isPreviewPlaying -> Icon(
                            imageVector = Icons.Rounded.Pause,
                            contentDescription = "Pause ${song.title}",
                            tint = Color(0xFF031016),
                            modifier = Modifier.size(17.dp)
                        )
                        else -> Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Preview ${song.title}",
                            tint = if (isPreviewActive) Color(0xFF031016) else Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            // Bottom-right best-part timestamp pill (e.g. 0:52)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 6.dp, bottom = 9.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(
                        if (isPreviewActive) CyanAccent.copy(alpha = 0.90f)
                        else Color.Black.copy(alpha = 0.66f)
                    )
                    .border(
                        width = 0.7.dp,
                        color = if (isPreviewActive) Color.White.copy(alpha = 0.55f)
                        else Color.White.copy(alpha = 0.24f),
                        shape = RoundedCornerShape(7.dp)
                    )
                    .padding(horizontal = 5.dp, vertical = 2.dp)
                    .testTag("onboarding_timestamp_${song.id}")
            ) {
                Text(
                    text = song.bestPartLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 10.sp
                    ),
                    color = if (isPreviewActive) Color(0xFF031016) else Color(0xFFF1F5F9),
                    maxLines = 1
                )
            }

            // Thin glowing preview progress bar at bottom edge
            if (isPreviewActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.Black.copy(alpha = 0.45f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(
                                fraction = if (isPreviewLoading) 1f else smoothProgress.coerceAtLeast(0.04f)
                            )
                            .height(3.dp)
                            .background(
                                if (isPreviewLoading) CyanAccent.copy(alpha = pulseAlpha) else CyanAccent
                            )
                    )
                }
            }
        }

        // Song name & artist directly below preview box
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp,
                    lineHeight = 15.sp
                ),
                color = if (isSelected) CyanAccent else Color(0xFFF5F8FC),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (hasPreviewError) "Tap play to retry" else song.artist,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp
                ),
                color = if (hasPreviewError) Color(0xFFFFB74D) else Color(0xFF96A3B8),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
