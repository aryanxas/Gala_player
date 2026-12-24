package com.example.ui.components

import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import com.example.data.youtube.YouTubeMusicRepository
import com.example.data.youtube.YouTubePlaylistItem
import com.example.data.youtube.YouTubeRepeatMode
import com.example.data.youtube.YouTubeTrack
import com.example.model.VisualizerFrame
import com.example.model.VisualizerStyle
import com.example.playback.rememberStudioVisualizerFrame
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.isBorderless
import com.example.ui.theme.trackBackground
import com.example.ui.viewmodel.WebPlayerCommand
import com.example.ui.viewmodel.YouTubeRelatedState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

private enum class YouTubeOverlayTab(val label: String) {
    RELATED("Related"),
    QUEUE("Queue")
}

private val ONLINE_VISUALIZER_STYLES = listOf(
    VisualizerStyle.HALO,
    VisualizerStyle.BARS,
    VisualizerStyle.WAVE,
    VisualizerStyle.HORIZON
)

/**
 * Native Media3 / ExoPlayer YouTube player overlay styled to match Gala's matte obsidian
 * NowPlayingSheet — circular glowing artwork with Radial Halo visualizer, crisp metadata pills,
 * thin GalaSlider seek bar, 68dp cyan play/pause control, floating visualizer picker, and a
 * clean Related/Queue bottom sheet.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun YouTubePlayerHost(
    currentTrack: YouTubeTrack?,
    queue: List<YouTubeTrack>,
    currentIndex: Int,
    relatedState: YouTubeRelatedState,
    isExpanded: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    positionSec: Float,
    durationSec: Float,
    volume: Int,
    shuffleEnabled: Boolean,
    repeatMode: YouTubeRepeatMode,
    embedError: String?,
    isLoginRequiredError: Boolean = false,
    isYouTubeSignedIn: Boolean = false,
    nativePlayer: ExoPlayer?,
    visualizerFrame: VisualizerFrame,
    audioSessionId: Int,
    isVideoMode: Boolean,
    hasVideoStream: Boolean,
    activeQualityLabel: String,
    bottomBarClearance: Dp,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    onCloseAndClear: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Float) -> Unit,
    onVolumeChange: (Int) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleVideoMode: () -> Unit,
    onPlayTrackNow: (YouTubeTrack, List<YouTubeTrack>) -> Unit,
    onPlayNext: (YouTubeTrack) -> Unit,
    onAddToQueue: (YouTubeTrack) -> Unit,
    onJumpToQueueIndex: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onRetryPlayback: () -> Unit,
    onSignInToYouTube: () -> Unit = {},
    useWebFallback: Boolean = false,
    webPlayerCommands: SharedFlow<WebPlayerCommand> = remember { MutableSharedFlow() },
    onWebPlayerReady: () -> Unit = {},
    onWebPlayerStateChanged: (isPlaying: Boolean, isBuffering: Boolean, isEnded: Boolean) -> Unit = { _, _, _ -> },
    onWebPlayerProgress: (posSec: Float, durSec: Float) -> Unit = { _, _ -> },
    onWebPlayerFatalError: (String) -> Unit = {},
    onWebRendererExhausted: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (currentTrack == null) return

    val atm = LocalGalaAtmosphere.current
    val uriHandler = LocalUriHandler.current

    var showVisualizerList by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(YouTubeOverlayTab.RELATED) }
    var isSeeking by remember { mutableStateOf(false) }
    var seekDraft by remember { mutableFloatStateOf(0f) }
    var activeVizStyle by remember { mutableStateOf(VisualizerStyle.HALO) }

    BackHandler(enabled = isExpanded) {
        when {
            showQueueSheet -> showQueueSheet = false
            showVisualizerList -> showVisualizerList = false
            else -> onCollapse()
        }
    }

    val syncedVizFrame by rememberStudioVisualizerFrame(
        liveFrame = visualizerFrame,
        isPlaying = isPlaying,
        audioSessionId = audioSessionId
    )

    val safeDuration = durationSec.coerceAtLeast(1f)
    val displayPos = if (isSeeking) seekDraft else positionSec.coerceIn(0f, safeDuration)
    val progressFraction = (displayPos / safeDuration).coerceIn(0f, 1f)
    val viewsText = remember(currentTrack.viewCount) { YouTubeMusicRepository.formatViews(currentTrack.viewCount) }

    val ambientAlpha = (0.14f + syncedVizFrame.beatPulse * 0.14f).coerceIn(0.10f, 0.30f)
    val density = LocalDensity.current
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    var webSlotOrigin by remember { mutableStateOf(Offset.Zero) }
    var webSlotSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords -> rootOrigin = coords.positionInRoot() }
    ) {
        // Fullscreen / Expanded Native Player Sheet matching NowPlayingSheet
        AnimatedVisibility(
            visible = isExpanded,
            enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(atm.backgroundBase)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                atm.primary.copy(alpha = ambientAlpha),
                                Color.Transparent
                            ),
                            radius = 900f
                        )
                    )
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Header matching NowPlayingSheet: [Collapse] [Audio | Video pill] [Open] [Close]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onCollapse,
                            modifier = Modifier.testTag("yt_player_collapse_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Minimize player",
                                tint = atm.textPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            if (useWebFallback) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = atm.surfaceCard,
                                    border = if (atm.isBorderless) null else BorderStroke(0.8.dp, atm.hairline)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        HeaderModeSegment(
                                            label = "Web",
                                            selected = true,
                                            onClick = {},
                                            testTag = "yt_mode_web_pill"
                                        )
                                        HeaderModeSegment(
                                            label = "Native",
                                            selected = false,
                                            onClick = onRetryPlayback,
                                            testTag = "yt_retry_native_pill"
                                        )
                                        if (!isYouTubeSignedIn) {
                                            HeaderModeSegment(
                                                label = "Sign in",
                                                selected = false,
                                                onClick = onSignInToYouTube,
                                                testTag = "yt_header_signin_pill"
                                            )
                                        }
                                    }
                                }
                            } else if (hasVideoStream) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = atm.surfaceCard,
                                    border = if (atm.isBorderless) null else BorderStroke(0.8.dp, atm.hairline)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        HeaderModeSegment(
                                            label = "Audio",
                                            selected = !isVideoMode,
                                            onClick = { if (isVideoMode) onToggleVideoMode() },
                                            testTag = "yt_mode_audio_pill"
                                        )
                                        HeaderModeSegment(
                                            label = "Video",
                                            selected = isVideoMode,
                                            onClick = { if (!isVideoMode) onToggleVideoMode() },
                                            testTag = "yt_video_mode_toggle"
                                        )
                                    }
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = atm.surfaceCard,
                                    border = if (atm.isBorderless) null else BorderStroke(0.8.dp, atm.hairline)
                                ) {
                                    Text(
                                        text = "Online Stream",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = atm.primary,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = { runCatching { uriHandler.openUri(currentTrack.watchUrl) } },
                            modifier = Modifier.testTag("yt_open_external_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "Open on YouTube",
                                tint = atm.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onCloseAndClear,
                            modifier = Modifier.testTag("yt_player_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close player",
                                tint = atm.textSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // Centerpiece: Error card / Native Video TextureView / Circular Halo Artwork + Visualizer
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceEvenly
                    ) {
                        when {
                            embedError != null -> {
                                Surface(
                                    shape = RoundedCornerShape(22.dp),
                                    color = atm.surfaceCard,
                                    border = if (atm.isBorderless) null else BorderStroke(0.8.dp, atm.hairline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(18.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(96.dp)
                                                .clip(CircleShape)
                                                .background(atm.surfaceElevated),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (currentTrack.thumbnailUrl.isNotBlank()) {
                                                AsyncImage(
                                                    model = currentTrack.thumbnailUrl,
                                                    contentDescription = currentTrack.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Rounded.MusicNote,
                                                    contentDescription = null,
                                                    tint = atm.primary,
                                                    modifier = Modifier.size(34.dp)
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(Color.Black.copy(alpha = 0.48f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ErrorOutline,
                                                    contentDescription = null,
                                                    tint = atm.secondary,
                                                    modifier = Modifier.size(30.dp)
                                                )
                                            }
                                        }

                                        Text(
                                            text = if (isLoginRequiredError) {
                                                "Stream unavailable / Sign in required"
                                            } else {
                                                "Stream unavailable"
                                            },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = atm.textPrimary,
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            text = embedError,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = atm.textSecondary,
                                            textAlign = TextAlign.Center
                                        )
                                        if (isLoginRequiredError || !isYouTubeSignedIn) {
                                            Button(
                                                onClick = onSignInToYouTube,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = atm.primary,
                                                    contentColor = atm.onPrimary
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .testTag("yt_sign_in_button")
                                            ) {
                                                Text("Sign in to YouTube")
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Button(
                                                onClick = onRetryPlayback,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = if (isLoginRequiredError || !isYouTubeSignedIn) atm.surfaceElevated else atm.primary,
                                                    contentColor = if (isLoginRequiredError || !isYouTubeSignedIn) atm.textPrimary else atm.onPrimary
                                                ),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("yt_retry_playback_button")
                                            ) {
                                                Text("Retry")
                                            }
                                            OutlinedButton(
                                                onClick = { runCatching { uriHandler.openUri(currentTrack.watchUrl) } },
                                                border = if (atm.isBorderless) null else BorderStroke(0.8.dp, atm.hairline),
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    containerColor = if (atm.isBorderless) atm.surfaceElevated else Color.Transparent,
                                                    contentColor = atm.textPrimary
                                                ),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("yt_error_open_youtube_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text("Open YouTube")
                                            }
                                        }
                                    }
                                }
                            }

                            useWebFallback -> {
                                // Empty placeholder whose exact bounds host the persistent HybridYouTubeWebPlayer
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(Color.Black)
                                        .border(1.dp, atm.primary.copy(alpha = 0.4f), RoundedCornerShape(22.dp))
                                        .onGloballyPositioned { coords ->
                                            webSlotOrigin = coords.positionInRoot() - rootOrigin
                                            webSlotSize = coords.size
                                        }
                                )
                            }

                            isVideoMode && nativePlayer != null -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(Color.Black)
                                        .border(1.dp, atm.primary.copy(alpha = 0.35f), RoundedCornerShape(22.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    NativeVideoSurface(
                                        player = nativePlayer,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (isBuffering) {
                                        CircularProgressIndicator(
                                            color = atm.primary,
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                }
                            }

                            else -> {
                                val discScale by animateFloatAsState(
                                    targetValue = if (isPlaying) 1f + syncedVizFrame.beatPulse * 0.032f else 1f,
                                    animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
                                    label = "ytDiscScale"
                                )
                                val cycleViz: () -> Unit = {
                                    val idx = ONLINE_VISUALIZER_STYLES.indexOf(activeVizStyle)
                                    activeVizStyle = ONLINE_VISUALIZER_STYLES[(idx + 1) % ONLINE_VISUALIZER_STYLES.size]
                                }

                                Box(
                                    modifier = Modifier
                                        .size(292.dp)
                                        .clip(CircleShape)
                                        .clickable(onClick = cycleViz)
                                        .testTag("yt_live_visualizer"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (activeVizStyle == VisualizerStyle.HALO) {
                                        BeatVisualizer(
                                            frame = syncedVizFrame,
                                            style = VisualizerStyle.HALO,
                                            isPlaying = isPlaying,
                                            bounce = 1.25f,
                                            glowIntensity = 1.15f,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(214.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    Brush.radialGradient(
                                                        listOf(
                                                            atm.primary.copy(alpha = 0.24f),
                                                            Color.Transparent
                                                        )
                                                    )
                                                )
                                        )
                                    }

                                    // Circular Artwork Disc matching NowPlayingSheet
                                    Box(
                                        modifier = Modifier
                                            .size(196.dp)
                                            .graphicsLayer {
                                                scaleX = discScale
                                                scaleY = discScale
                                            }
                                            .clip(CircleShape)
                                            .background(atm.surfaceElevated)
                                            .border(1.5.dp, atm.primary.copy(alpha = 0.55f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (currentTrack.thumbnailUrl.isNotBlank()) {
                                            AsyncImage(
                                                model = currentTrack.thumbnailUrl,
                                                contentDescription = currentTrack.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.MusicNote,
                                                contentDescription = null,
                                                tint = atm.primary,
                                                modifier = Modifier.size(52.dp)
                                            )
                                        }
                                    }

                                    if (isBuffering) {
                                        CircularProgressIndicator(
                                            color = atm.primary,
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(212.dp)
                                        )
                                    }
                                }

                                AnimatedVisibility(
                                    visible = activeVizStyle != VisualizerStyle.HALO,
                                    enter = expandVertically() + fadeIn(),
                                    exit = shrinkVertically() + fadeOut()
                                ) {
                                    BeatVisualizer(
                                        frame = syncedVizFrame,
                                        style = activeVizStyle,
                                        isPlaying = isPlaying,
                                        bounce = 1.25f,
                                        glowIntensity = 1.1f,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(64.dp)
                                            .clickable(onClick = cycleViz)
                                    )
                                }
                            }
                        }

                        // Metadata Block (left-aligned, matching NowPlayingSheet)
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = currentTrack.title,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = atm.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = currentTrack.channelTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = atm.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                StreamInfoPill(
                                    text = activeQualityLabel.ifBlank { "Native Audio" },
                                    highlight = true
                                )
                                if (audioSessionId > 0) {
                                    StreamInfoPill(text = "EQ Synced", highlight = true)
                                }
                                if (viewsText.isNotBlank()) {
                                    StreamInfoPill(text = viewsText, highlight = false)
                                }
                                if (queue.size > 1) {
                                    StreamInfoPill(
                                        text = "${currentIndex.coerceAtLeast(0) + 1} of ${queue.size}",
                                        highlight = false
                                    )
                                }
                            }
                        }
                    }

                    // Bottom Playback Footer matching NowPlayingSheet
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.dp, vertical = 10.dp)
                        ) {
                            GalaSlider(
                                value = progressFraction,
                                onValueChange = { frac ->
                                    isSeeking = true
                                    seekDraft = frac * safeDuration
                                },
                                onValueChangeFinished = {
                                    isSeeking = false
                                    onSeek(seekDraft)
                                },
                                activeColor = atm.primary,
                                inactiveColor = atm.surfaceElevated,
                                modifier = Modifier.testTag("yt_seek_slider")
                            )
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = YouTubeMusicRepository.formatDuration((displayPos * 1000f).toLong()).ifBlank { "0:00" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = atm.textSecondary
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                Text(
                                    text = YouTubeMusicRepository.formatDuration((safeDuration * 1000f).toLong()).ifBlank { "0:00" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = atm.textSecondary
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // Transport Controls matching NowPlayingSheet
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = onToggleShuffle,
                                    modifier = Modifier.testTag("yt_shuffle_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shuffle,
                                        contentDescription = "Shuffle queue",
                                        tint = if (shuffleEnabled) atm.primary else atm.textSecondary,
                                        modifier = Modifier.size(23.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onPrevious,
                                    modifier = Modifier.testTag("yt_prev_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SkipPrevious,
                                        contentDescription = "Previous song",
                                        tint = atm.textPrimary,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                                val playScale by animateFloatAsState(
                                    targetValue = if (isPlaying) 1f + syncedVizFrame.beatPulse * 0.04f else 1f,
                                    animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
                                    label = "ytPlayBtnScale"
                                )
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .graphicsLayer {
                                            scaleX = playScale
                                            scaleY = playScale
                                        }
                                        .clip(CircleShape)
                                        .background(atm.primary)
                                        .clickable(onClick = onPlayPause)
                                        .testTag("yt_play_pause_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isBuffering && embedError == null) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(28.dp),
                                            strokeWidth = 2.6.dp,
                                            color = Color(0xFF04080C)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (isPlaying) "Pause" else "Play",
                                            tint = Color(0xFF04080C),
                                            modifier = Modifier.size(36.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onNext,
                                    modifier = Modifier.testTag("yt_next_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SkipNext,
                                        contentDescription = "Next song",
                                        tint = atm.textPrimary,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onCycleRepeat,
                                    modifier = Modifier.testTag("yt_repeat_button")
                                ) {
                                    Icon(
                                        imageVector = if (repeatMode == YouTubeRepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                        contentDescription = "Repeat mode",
                                        tint = if (repeatMode != YouTubeRepeatMode.OFF) atm.primary else atm.textSecondary,
                                        modifier = Modifier.size(23.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Bottom Dock matching NowPlayingSheet: [Visualizer Pill] | [Queue & Related Pill]
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (showVisualizerList) atm.primary.copy(alpha = 0.20f) else atm.surfaceCard,
                                    border = BorderStroke(
                                        0.8.dp,
                                        if (showVisualizerList) atm.primary else atm.hairline
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(50))
                                        .clickable { showVisualizerList = !showVisualizerList }
                                        .testTag("yt_visualizer_picker_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.GraphicEq,
                                            contentDescription = null,
                                            tint = atm.primary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = activeVizStyle.displayName.substringBefore(' '),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = atm.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.width(2.dp))
                                        Icon(
                                            imageVector = if (showVisualizerList) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp,
                                            contentDescription = "Toggle visualizer list",
                                            tint = atm.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (showQueueSheet) atm.primary else atm.surfaceCard,
                                    border = BorderStroke(
                                        0.8.dp,
                                        if (showQueueSheet) atm.primary else atm.hairline
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(50))
                                        .clickable {
                                            showVisualizerList = false
                                            showQueueSheet = true
                                        }
                                        .testTag("yt_queue_bottom_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.QueueMusic,
                                            contentDescription = "Open Related and Queue",
                                            tint = if (showQueueSheet) Color(0xFF04080C) else atm.textPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (queue.isNotEmpty()) "Queue · ${queue.size}" else "Related",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (showQueueSheet) Color(0xFF04080C) else atm.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        // Floating Visualizer List Popover anchored directly above the bottom dock
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showVisualizerList,
                            enter = fadeIn(tween(150)) + scaleIn(
                                initialScale = 0.90f,
                                transformOrigin = TransformOrigin(0.30f, 1f),
                                animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium)
                            ) + slideInVertically(initialOffsetY = { it / 3 }),
                            exit = fadeOut(tween(120)) + scaleOut(
                                targetScale = 0.92f,
                                transformOrigin = TransformOrigin(0.30f, 1f)
                            ) + slideOutVertically(targetOffsetY = { it / 3 }),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 22.dp, bottom = 64.dp)
                                .zIndex(20f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = atm.surfaceElevated,
                                border = BorderStroke(1.dp, atm.primary.copy(alpha = 0.48f)),
                                shadowElevation = 16.dp,
                                modifier = Modifier.widthIn(min = 200.dp, max = 240.dp)
                            ) {
                                Column(modifier = Modifier.padding(vertical = 6.dp, horizontal = 6.dp)) {
                                    Text(
                                        text = "VISUALIZER",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            letterSpacing = 1.2.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = atm.primary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                    ONLINE_VISUALIZER_STYLES.forEach { style ->
                                        val selected = style == activeVizStyle
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    if (selected) atm.primary.copy(alpha = 0.16f) else Color.Transparent
                                                )
                                                .clickable {
                                                    activeVizStyle = style
                                                    showVisualizerList = false
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                                .testTag("yt_visualizer_option_${style.name.lowercase()}"),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.GraphicEq,
                                                contentDescription = null,
                                                tint = if (selected) atm.primary else atm.textSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = style.displayName,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                ),
                                                color = if (selected) atm.primary else atm.textPrimary,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = "Selected",
                                                    tint = atm.primary,
                                                    modifier = Modifier.size(16.dp)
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
        }

        // Clean ModalBottomSheet for Related Songs & Queue (keeps the main player uncluttered)
        if (isExpanded && showQueueSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showQueueSheet = false },
                sheetState = sheetState,
                containerColor = atm.surfaceElevated,
                contentColor = atm.textPrimary
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.76f)
                        .navigationBarBottomPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        YouTubeOverlayTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (selected) atm.primary.copy(alpha = 0.20f) else atm.surfaceCard,
                                border = if (atm.isBorderless) null else BorderStroke(
                                    0.7.dp,
                                    if (selected) atm.primary.copy(alpha = 0.6f) else atm.hairline
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(50))
                                    .clickable { activeTab = tab }
                                    .testTag("yt_tab_${tab.name.lowercase()}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 18.dp)
                                ) {
                                    Text(
                                        text = if (tab == YouTubeOverlayTab.QUEUE) "Queue (${queue.size})" else tab.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) atm.primary else atm.textSecondary,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        if (activeTab == YouTubeOverlayTab.QUEUE && queue.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    showQueueSheet = false
                                    onClearQueue()
                                },
                                modifier = Modifier.testTag("yt_clear_queue_button")
                            ) {
                                Icon(Icons.Rounded.DeleteSweep, null, tint = atm.secondary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Clear", color = atm.secondary)
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = activeTab,
                        label = "ytSheetTabContent",
                        modifier = Modifier.weight(1f)
                    ) { tab ->
                        when (tab) {
                            YouTubeOverlayTab.RELATED -> {
                                RelatedSongsList(
                                    relatedState = relatedState,
                                    currentVideoId = currentTrack.videoId,
                                    isPlaying = isPlaying,
                                    onPlayNow = { track, list ->
                                        showQueueSheet = false
                                        onPlayTrackNow(track, list)
                                    },
                                    onPlayNext = onPlayNext,
                                    onAddToQueue = onAddToQueue,
                                    onOpenPlaylist = { playlist ->
                                        runCatching { uriHandler.openUri(playlist.playlistUrl) }
                                    }
                                )
                            }
                            YouTubeOverlayTab.QUEUE -> {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    itemsIndexed(queue, key = { idx, t -> "${t.videoId}_$idx" }) { idx, item ->
                                        YouTubeResultRow(
                                            track = item,
                                            isCurrent = idx == currentIndex,
                                            isPlaying = isPlaying && idx == currentIndex,
                                            onPlayNow = {
                                                showQueueSheet = false
                                                onJumpToQueueIndex(idx)
                                            },
                                            onPlayNext = { onPlayNext(item) },
                                            onAddToQueue = { onAddToQueue(item) },
                                            trailingRemove = { onRemoveFromQueue(idx) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Docked Mini-Player Bar (artwork + live visualizer indicator + spinner when buffering)
        AnimatedVisibility(
            visible = !isExpanded,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 12.dp, end = 12.dp, bottom = bottomBarClearance + 8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = atm.surfaceElevated,
                border = if (atm.isBorderless) null else BorderStroke(0.8.dp, atm.hairline),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onExpand)
                    .testTag("yt_mini_player")
            ) {
                Column {
                    LinearProgressIndicator(
                        progress = { progressFraction },
                        color = atm.primary,
                        trackColor = atm.trackBackground,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(atm.surfaceCard),
                            contentAlignment = Alignment.Center
                        ) {
                            if (currentTrack.thumbnailUrl.isNotBlank()) {
                                AsyncImage(
                                    model = currentTrack.thumbnailUrl,
                                    contentDescription = currentTrack.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = atm.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (isPlaying) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.28f))
                                        .padding(4.dp),
                                    contentAlignment = Alignment.BottomCenter
                                ) {
                                    BeatVisualizer(
                                        frame = syncedVizFrame,
                                        style = VisualizerStyle.BARS,
                                        isPlaying = true,
                                        bounce = 1.15f,
                                        glowIntensity = 0.85f,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(14.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentTrack.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = atm.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(currentTrack.channelTitle)
                                    val quality = activeQualityLabel.takeIf { it.isNotBlank() }
                                    if (quality != null) {
                                        append(" · ")
                                        append(quality)
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (embedError != null) atm.secondary else atm.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = if (embedError != null) onRetryPlayback else onPlayPause,
                            modifier = Modifier.testTag("yt_mini_play_pause")
                        ) {
                            if (isBuffering && embedError == null) {
                                CircularProgressIndicator(
                                    color = atm.primary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = atm.textPrimary
                                )
                            }
                        }
                        IconButton(
                            onClick = onNext,
                            modifier = Modifier.testTag("yt_mini_next")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Next song",
                                tint = atm.textPrimary
                            )
                        }
                        IconButton(
                            onClick = onCloseAndClear,
                            modifier = Modifier.testTag("yt_mini_close")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close player",
                                tint = atm.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Persistent Hybrid WebView Player (overlays exact 16:9 slot when expanded; stays alive offscreen when minimized)
        if (useWebFallback) {
            val showInSlot = isExpanded && !showQueueSheet && !showVisualizerList && webSlotSize.width > 0 && webSlotSize.height > 0
            val slotModifier = if (showInSlot) {
                val wDp = with(density) { webSlotSize.width.toDp() }
                val hDp = with(density) { webSlotSize.height.toDp() }
                Modifier
                    .graphicsLayer {
                        translationX = webSlotOrigin.x
                        translationY = webSlotOrigin.y
                    }
                    .size(wDp, hDp)
                    .clip(RoundedCornerShape(22.dp))
                    .zIndex(10f)
            } else {
                Modifier
                    .size(1.dp)
                    .alpha(0f)
            }
            HybridYouTubeWebPlayer(
                videoId = currentTrack.videoId,
                initialVolume = volume,
                commands = webPlayerCommands,
                onReady = onWebPlayerReady,
                onStateChanged = onWebPlayerStateChanged,
                onProgress = onWebPlayerProgress,
                onFatalError = onWebPlayerFatalError,
                onRendererExhausted = onWebRendererExhausted,
                modifier = slotModifier
            )
        }
    }
}

@Composable
private fun Modifier.navigationBarBottomPadding(): Modifier =
    this.windowInsetsPadding(WindowInsets.navigationBars)

@Composable
private fun HeaderModeSegment(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val atm = LocalGalaAtmosphere.current
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) atm.primary else Color.Transparent,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) Color(0xFF04080C) else atm.textSecondary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun StreamInfoPill(
    text: String,
    highlight: Boolean
) {
    val atm = LocalGalaAtmosphere.current
    Surface(
        shape = RoundedCornerShape(50),
        color = if (highlight) atm.primary.copy(alpha = 0.14f) else atm.surfaceCard,
        border = BorderStroke(
            0.7.dp,
            if (highlight) atm.primary.copy(alpha = 0.42f) else atm.hairline
        )
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (highlight) atm.primary else atm.textSecondary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun NativeVideoSurface(
    player: ExoPlayer,
    modifier: Modifier = Modifier
) {
    var boundView by remember { mutableStateOf<TextureView?>(null) }

    DisposableEffect(player, boundView) {
        val view = boundView
        if (view != null) {
            player.setVideoTextureView(view)
        }
        onDispose {
            if (view != null) {
                player.clearVideoTextureView(view)
            }
        }
    }

    AndroidView(
        factory = { ctx ->
            TextureView(ctx).also { view ->
                boundView = view
                player.setVideoTextureView(view)
            }
        },
        update = { view ->
            if (boundView !== view) {
                boundView = view
            }
        },
        modifier = modifier
    )
}

@Composable
private fun RelatedSongsList(
    relatedState: YouTubeRelatedState,
    currentVideoId: String,
    isPlaying: Boolean,
    onPlayNow: (YouTubeTrack, List<YouTubeTrack>) -> Unit,
    onPlayNext: (YouTubeTrack) -> Unit,
    onAddToQueue: (YouTubeTrack) -> Unit,
    onOpenPlaylist: (YouTubePlaylistItem) -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    when (relatedState) {
        YouTubeRelatedState.Idle -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Related songs will load once a track starts playing.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = atm.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(24.dp)
                )
            }
        }
        YouTubeRelatedState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = atm.primary, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                    Text("Finding related music…", style = MaterialTheme.typography.bodySmall, color = atm.textSecondary)
                }
            }
        }
        is YouTubeRelatedState.Error -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    relatedState.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = atm.secondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(24.dp)
                )
            }
        }
        is YouTubeRelatedState.Loaded -> {
            val content = relatedState.content
            if (content.isEmpty) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No related tracks found.", style = MaterialTheme.typography.bodyMedium, color = atm.textSecondary)
                }
                return
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (content.officialAudio.isNotEmpty()) {
                    item(key = "hdr_official") { SectionLabel("Official Audio") }
                    items(content.officialAudio, key = { "off_${it.videoId}" }) { t ->
                        YouTubeResultRow(
                            track = t,
                            isCurrent = t.videoId == currentVideoId,
                            isPlaying = isPlaying && t.videoId == currentVideoId,
                            onPlayNow = { onPlayNow(t, content.officialAudio) },
                            onPlayNext = { onPlayNext(t) },
                            onAddToQueue = { onAddToQueue(t) }
                        )
                    }
                }
                if (content.sameArtist.isNotEmpty()) {
                    item(key = "hdr_artist") { SectionLabel("More from Artist") }
                    items(content.sameArtist, key = { "art_${it.videoId}" }) { t ->
                        YouTubeResultRow(
                            track = t,
                            isCurrent = t.videoId == currentVideoId,
                            isPlaying = isPlaying && t.videoId == currentVideoId,
                            onPlayNow = { onPlayNow(t, content.sameArtist) },
                            onPlayNext = { onPlayNext(t) },
                            onAddToQueue = { onAddToQueue(t) }
                        )
                    }
                }
                if (content.similarSongs.isNotEmpty()) {
                    item(key = "hdr_similar") { SectionLabel("Similar Songs") }
                    items(content.similarSongs, key = { "sim_${it.videoId}" }) { t ->
                        YouTubeResultRow(
                            track = t,
                            isCurrent = t.videoId == currentVideoId,
                            isPlaying = isPlaying && t.videoId == currentVideoId,
                            onPlayNow = { onPlayNow(t, content.similarSongs) },
                            onPlayNext = { onPlayNext(t) },
                            onAddToQueue = { onAddToQueue(t) }
                        )
                    }
                }
                if (content.remixesAndCovers.isNotEmpty()) {
                    item(key = "hdr_remix") { SectionLabel("Remixes & Covers") }
                    items(content.remixesAndCovers, key = { "rem_${it.videoId}" }) { t ->
                        YouTubeResultRow(
                            track = t,
                            isCurrent = t.videoId == currentVideoId,
                            isPlaying = isPlaying && t.videoId == currentVideoId,
                            onPlayNow = { onPlayNow(t, content.remixesAndCovers) },
                            onPlayNext = { onPlayNext(t) },
                            onAddToQueue = { onAddToQueue(t) }
                        )
                    }
                }
                if (content.playlists.isNotEmpty()) {
                    item(key = "hdr_playlists") { SectionLabel("Related Playlists") }
                    items(content.playlists, key = { "pl_${it.playlistId}" }) { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onOpenPlaylist(pl) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(64.dp)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(atm.surfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                if (pl.thumbnailUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = pl.thumbnailUrl,
                                        contentDescription = pl.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = atm.primary)
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pl.title, style = MaterialTheme.typography.titleSmall, color = atm.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${pl.channelTitle} · Playlist", style = MaterialTheme.typography.bodySmall, color = atm.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = atm.textTertiary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    val atm = LocalGalaAtmosphere.current
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = atm.primary,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
    )
}
