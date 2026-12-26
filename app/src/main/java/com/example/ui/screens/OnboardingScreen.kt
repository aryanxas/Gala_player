package com.example.ui.screens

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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.online.NewPipeService
import com.example.online.OnlineResult
import com.example.online.OnlineTrack
import com.example.ui.theme.LocalGlassTokens
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class StarterGenreOption(
    val id: String,
    val title: String,
    val subtitle: String,
    val sampleTrackLabel: String,
    val previewQuery: String,
    val accentColor: Color,
    val icon: ImageVector
)

val GALA_STARTER_GENRES: List<StarterGenreOption> = listOf(
    StarterGenreOption(
        id = "English Songs",
        title = "English Songs",
        subtitle = "Global pop, indie & chart anthems",
        sampleTrackLabel = "Midnight Pop · Global Hits",
        previewQuery = "english pop songs hits",
        accentColor = Color(0xFF00E5FF),
        icon = Icons.Rounded.Public
    ),
    StarterGenreOption(
        id = "Phonks",
        title = "Phonks",
        subtitle = "Drift bass, Brazilian funk & night drive",
        sampleTrackLabel = "Neon Drift Phonk Mix",
        previewQuery = "brazilian drift phonk",
        accentColor = Color(0xFFFF4D6D),
        icon = Icons.Rounded.Speed
    ),
    StarterGenreOption(
        id = "Japanese Songs",
        title = "Japanese Songs",
        subtitle = "J-Pop, city pop & anime soundtracks",
        sampleTrackLabel = "Tokyo Night City Pop",
        previewQuery = "japanese city pop jpop",
        accentColor = Color(0xFFB388FF),
        icon = Icons.Rounded.AutoAwesome
    ),
    StarterGenreOption(
        id = "K-Pop Songs",
        title = "K-Pop Songs",
        subtitle = "High-energy Seoul dance & hooks",
        sampleTrackLabel = "Seoul Lights Dance Mix",
        previewQuery = "kpop dance hits",
        accentColor = Color(0xFFFF80AB),
        icon = Icons.Rounded.Star
    ),
    StarterGenreOption(
        id = "Hindi Songs",
        title = "Hindi Songs",
        subtitle = "Bollywood melodies, lo-fi & classics",
        sampleTrackLabel = "Bollywood Late Night Lo-Fi",
        previewQuery = "hindi bollywood songs",
        accentColor = Color(0xFFFFB74D),
        icon = Icons.Rounded.MusicNote
    ),
    StarterGenreOption(
        id = "Classical",
        title = "Classical",
        subtitle = "Piano nocturnes, strings & calm focus",
        sampleTrackLabel = "Nocturne Piano & Strings",
        previewQuery = "classical piano violin",
        accentColor = Color(0xFF80CBC4),
        icon = Icons.Rounded.GraphicEq
    ),
    StarterGenreOption(
        id = "Famous Tamil Songs",
        title = "Famous Tamil Songs",
        subtitle = "Kollywood melodies, mass beats & vibe",
        sampleTrackLabel = "Chennai Melodies & Beats",
        previewQuery = "famous tamil songs",
        accentColor = Color(0xFFFF7043),
        icon = Icons.Rounded.QueueMusic
    ),
    StarterGenreOption(
        id = "Feel Good Songs",
        title = "Feel Good Songs",
        subtitle = "Uplifting grooves & sunny mood boosters",
        sampleTrackLabel = "Sunny Uplift Indie Vibes",
        previewQuery = "feel good happy songs",
        accentColor = Color(0xFF69F0AE),
        icon = Icons.Rounded.SentimentSatisfiedAlt
    )
)

private val CyanAccent = Color(0xFF00E5FF)

/**
 * Full-screen dark Crystal Glass onboarding shown ONLY on very first launch when no valid
 * hidden `.galaprefer` file exists on the device. Never reachable from Settings/Studio.
 */
@OptIn(UnstableApi::class)
@Composable
fun OnboardingScreen(
    onComplete: (List<String>) -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val glassTokens = LocalGlassTokens.current
    val scope = rememberCoroutineScope()

    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var activePreviewId by remember { mutableStateOf<String?>(null) }
    var loadingPreviewId by remember { mutableStateOf<String?>(null) }
    var isPreviewPlaying by remember { mutableStateOf(false) }
    var previewProgress by remember { mutableFloatStateOf(0f) }
    var previewErrorId by remember { mutableStateOf<String?>(null) }
    val resolvedTitles = remember { mutableStateMapOf<String, String>() }
    val cachedTracks = remember { mutableStateMapOf<String, OnlineTrack>() }
    var previewJob by remember { mutableStateOf<Job?>(null) }
    var isFinishing by remember { mutableStateOf(false) }

    val previewPlayer = remember(context) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) GalaPlayer/1.0")
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(12_000)
            .setAllowCrossProtocolRedirects(true)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
                volume = 0.85f
            }
    }

    fun stopPreview() {
        previewJob?.cancel()
        previewJob = null
        runCatching {
            previewPlayer.stop()
            previewPlayer.clearMediaItems()
        }
        activePreviewId = null
        loadingPreviewId = null
        isPreviewPlaying = false
        previewProgress = 0f
    }

    DisposableEffect(previewPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPreviewPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && loadingPreviewId != null) {
                    loadingPreviewId = null
                }
            }
        }
        previewPlayer.addListener(listener)
        onDispose {
            previewJob?.cancel()
            previewPlayer.removeListener(listener)
            runCatching { previewPlayer.release() }
        }
    }

    // Track smooth preview progress (loops every 30s preview slice)
    LaunchedEffect(activePreviewId, isPreviewPlaying) {
        if (activePreviewId == null || !isPreviewPlaying) return@LaunchedEffect
        while (isActive) {
            val pos = previewPlayer.currentPosition.coerceAtLeast(0L)
            val previewWindowMs = 30_000L
            val dur = previewPlayer.duration.takeIf { it > 0L }?.coerceAtMost(previewWindowMs) ?: previewWindowMs
            previewProgress = ((pos % dur).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            delay(80L)
        }
    }

    fun togglePreview(genre: StarterGenreOption) {
        previewErrorId = null
        if (activePreviewId == genre.id && isPreviewPlaying) {
            previewPlayer.pause()
            isPreviewPlaying = false
            return
        }
        if (activePreviewId == genre.id && loadingPreviewId == null && previewPlayer.mediaItemCount > 0) {
            previewPlayer.play()
            isPreviewPlaying = true
            return
        }

        // Stop any other active preview immediately
        previewJob?.cancel()
        runCatching {
            previewPlayer.stop()
            previewPlayer.clearMediaItems()
        }
        activePreviewId = genre.id
        loadingPreviewId = genre.id
        previewProgress = 0f
        isPreviewPlaying = false

        previewJob = scope.launch {
            val candidateTrack = cachedTracks[genre.id] ?: run {
                val res = NewPipeService.search(genre.previewQuery)
                val first = (res as? OnlineResult.Success)?.data?.firstOrNull()
                if (first != null) {
                    cachedTracks[genre.id] = first
                    resolvedTitles[genre.id] = "${first.title} · ${first.artist}"
                }
                first
            }

            if (candidateTrack == null) {
                if (activePreviewId == genre.id) {
                    loadingPreviewId = null
                    activePreviewId = null
                    previewErrorId = genre.id
                }
                return@launch
            }

            val resolved = NewPipeService.resolveWithSoundCloudFallback(candidateTrack)
            if (activePreviewId != genre.id) return@launch

            if (resolved is OnlineResult.Success) {
                val stream = resolved.data
                resolvedTitles[genre.id] = "${stream.title} · ${stream.artist}"
                runCatching {
                    val mediaItem = MediaItem.Builder()
                        .setUri(stream.streamUrl)
                        .build()
                    previewPlayer.setMediaItem(mediaItem)
                    previewPlayer.prepare()
                    previewPlayer.playWhenReady = true
                }.onFailure {
                    loadingPreviewId = null
                    activePreviewId = null
                    previewErrorId = genre.id
                }
            } else {
                loadingPreviewId = null
                activePreviewId = null
                previewErrorId = genre.id
            }
        }
    }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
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
        // Subtle ambient cyan glow orbs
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
                        colors = listOf(Color(0xFF6366F1).copy(alpha = 0.11f), Color.Transparent),
                        center = Offset(860f, 1400f),
                        radius = 720f
                    )
                )
        )

        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 22.dp,
                        end = 22.dp,
                        top = statusTop + 20.dp,
                        bottom = 12.dp
                    )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(CyanAccent)
                    )
                    Text(
                        text = "FIRST-TIME SETUP",
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 1.6.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = CyanAccent.copy(alpha = 0.90f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Welcome to Gala Player",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 27.sp
                    ),
                    color = Color(0xFFF8FAFC)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Pick your favorite vibes to build your feed",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFB4C0D4)
                )
            }

            // Scrollable 8-genre cards with inline mini preview bar beneath each card
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = 18.dp,
                    end = 18.dp,
                    top = 6.dp,
                    bottom = 132.dp + navBottom
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(GALA_STARTER_GENRES, key = { it.id }) { genre ->
                    val isSelected = genre.id in selectedIds
                    val isActive = activePreviewId == genre.id
                    val isLoading = loadingPreviewId == genre.id
                    val hasError = previewErrorId == genre.id
                    val sampleLabel = resolvedTitles[genre.id] ?: genre.sampleTrackLabel

                    StarterGenreCardWithPreview(
                        genre = genre,
                        isSelected = isSelected,
                        isPreviewActive = isActive,
                        isPreviewPlaying = isActive && isPreviewPlaying,
                        isPreviewLoading = isLoading,
                        hasPreviewError = hasError,
                        sampleTrackLabel = sampleLabel,
                        progress = if (isActive) previewProgress else 0f,
                        onToggleSelect = {
                            selectedIds = if (isSelected) selectedIds - genre.id else selectedIds + genre.id
                        },
                        onTogglePreview = { togglePreview(genre) }
                    )
                }
            }
        }

        // Bottom floating frosted Continue bar
        val continueEnabled = selectedIds.isNotEmpty() && !isFinishing
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            Color(0xFF04060B).copy(alpha = 0.86f),
                            Color(0xFF04060B).copy(alpha = 0.96f)
                        )
                    )
                )
                .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = navBottom + 14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = {
                        if (isFinishing) return@Button
                        isFinishing = true
                        stopPreview()
                        onComplete(selectedIds.toList())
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
                        .height(54.dp)
                        .border(
                            width = 1.dp,
                            color = if (continueEnabled) Color.White.copy(alpha = 0.45f) else glassTokens.rimTopColor.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(28.dp)
                        )
                        .testTag("onboarding_continue_button")
                ) {
                    Text(
                        text = if (selectedIds.isEmpty()) "Select at least 1 vibe" else "Continue to Gala (${selectedIds.size})",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.5.sp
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
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFF9EAAB8)
                    )
                }
            }
        }
    }
}

@Composable
private fun StarterGenreCardWithPreview(
    genre: StarterGenreOption,
    isSelected: Boolean,
    isPreviewActive: Boolean,
    isPreviewPlaying: Boolean,
    isPreviewLoading: Boolean,
    hasPreviewError: Boolean,
    sampleTrackLabel: String,
    progress: Float,
    onToggleSelect: () -> Unit,
    onTogglePreview: () -> Unit
) {
    val cardShape = RoundedCornerShape(18.dp)
    val previewShape = RoundedCornerShape(12.dp)
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) CyanAccent else Color.White.copy(alpha = 0.16f),
        animationSpec = tween(220),
        label = "genreBorder_${genre.id}"
    )
    val cardBg by animateColorAsState(
        targetValue = if (isSelected) {
            CyanAccent.copy(alpha = 0.13f)
        } else {
            Color(0xFF101521).copy(alpha = 0.62f)
        },
        animationSpec = tween(220),
        label = "genreBg_${genre.id}"
    )
    val animatedScale by animateFloatAsState(
        targetValue = if (isSelected) 1.008f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "genreScale_${genre.id}"
    )
    val smoothProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(120, easing = LinearEasing),
        label = "previewProg_${genre.id}"
    )
    val pulseTransition = rememberInfiniteTransition(label = "loadingPulse_${genre.id}")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pulseAlpha"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = animatedScale
                scaleY = animatedScale
            },
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Main selectable Crystal Glass Genre Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isSelected) {
                        Modifier.shadow(
                            elevation = 10.dp,
                            shape = cardShape,
                            ambientColor = CyanAccent.copy(alpha = 0.35f),
                            spotColor = CyanAccent.copy(alpha = 0.35f)
                        )
                    } else Modifier
                )
                .clip(cardShape)
                .background(cardBg)
                .background(
                    Brush.horizontalGradient(
                        listOf(genre.accentColor.copy(alpha = if (isSelected) 0.16f else 0.08f), Color.Transparent)
                    )
                )
                .border(
                    width = if (isSelected) 1.4.dp else 0.9.dp,
                    color = borderColor,
                    shape = cardShape
                )
                .clickable(onClick = onToggleSelect)
                .padding(horizontal = 14.dp, vertical = 13.dp)
                .testTag("onboarding_genre_card_${genre.id.lowercase().replace(" ", "_")}")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(genre.accentColor.copy(alpha = 0.18f))
                        .border(0.8.dp, genre.accentColor.copy(alpha = 0.45f), RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = genre.icon,
                        contentDescription = null,
                        tint = genre.accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = genre.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        ),
                        color = Color(0xFFF8FAFC),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = genre.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF9FB0C7),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Checkmark selection badge
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) CyanAccent else Color.White.copy(alpha = 0.08f))
                        .border(
                            width = 1.dp,
                            color = if (isSelected) CyanAccent else Color.White.copy(alpha = 0.24f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = Color(0xFF031016),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Inline Mini Preview Bar directly below each genre card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp)
                .clip(previewShape)
                .background(Color(0xFF0B0F18).copy(alpha = 0.72f))
                .border(
                    width = 0.75.dp,
                    color = if (isPreviewActive) CyanAccent.copy(alpha = 0.48f) else Color.White.copy(alpha = 0.10f),
                    shape = previewShape
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onTogglePreview,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("onboarding_preview_btn_${genre.id.lowercase().replace(" ", "_")}")
                ) {
                    when {
                        isPreviewLoading -> CircularProgressIndicator(
                            color = CyanAccent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        isPreviewPlaying -> Icon(
                            imageVector = Icons.Rounded.Pause,
                            contentDescription = "Pause ${genre.title} preview",
                            tint = CyanAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        else -> Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Preview ${genre.title}",
                            tint = if (isPreviewActive) CyanAccent else Color.White.copy(alpha = 0.84f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            hasPreviewError -> "Preview unavailable offline · Tap to retry"
                            isPreviewLoading -> "Loading preview…"
                            else -> sampleTrackLabel
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = if (isPreviewActive) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = when {
                            hasPreviewError -> Color(0xFFFFB74D)
                            isPreviewActive -> CyanAccent
                            else -> Color(0xFFCAD5E4)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isPreviewPlaying) "PLAYING" else "PREVIEW",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        letterSpacing = 0.8.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (isPreviewPlaying) CyanAccent else Color(0xFF7D8DA4)
                )
            }

            // Thin animated cyan progress bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(Color.White.copy(alpha = 0.08f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(
                            fraction = when {
                                isPreviewLoading -> 1f
                                isPreviewActive -> smoothProgress.coerceAtLeast(0.03f)
                                else -> 0f
                            }
                        )
                        .height(2.5.dp)
                        .background(
                            if (isPreviewLoading) CyanAccent.copy(alpha = pulseAlpha) else CyanAccent
                        )
                )
            }
        }
    }
}
