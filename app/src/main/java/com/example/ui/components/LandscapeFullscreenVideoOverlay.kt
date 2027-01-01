package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Matrix
import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.VideoSize
import com.example.data.local.TrackEntity
import com.example.model.PlaybackSnapshot
import com.example.model.RepeatModeState
import com.example.model.TrackUtils
import com.example.online.ResolvedAudioStream
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.OutfitFontFamily
import kotlinx.coroutines.delay

private const val FULLSCREEN_CONTROLS_TIMEOUT_MS = 3_500L

private fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

private fun applyTextureViewFitCenter(
    textureView: TextureView,
    videoSize: VideoSize
) {
    val viewW = textureView.width.toFloat()
    val viewH = textureView.height.toFloat()
    if (viewW <= 0f || viewH <= 0f) return
    val rawW = videoSize.width.toFloat()
    val rawH = videoSize.height.toFloat()
    if (rawW <= 0f || rawH <= 0f) {
        textureView.setTransform(Matrix())
        return
    }
    val par = if (videoSize.pixelWidthHeightRatio > 0f) videoSize.pixelWidthHeightRatio else 1f
    val videoAspect = (rawW * par) / rawH
    val viewAspect = viewW / viewH
    val scaleX: Float
    val scaleY: Float
    if (videoAspect > viewAspect) {
        scaleX = 1f
        scaleY = viewAspect / videoAspect
    } else {
        scaleX = videoAspect / viewAspect
        scaleY = 1f
    }
    val matrix = Matrix()
    matrix.setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
    textureView.setTransform(matrix)
}

/**
 * Immersive edge-to-edge landscape fullscreen video player.
 * - Hides system bars via [WindowInsetsControllerCompat] while active (restored cleanly on exit).
 * - Keeps both direct ExoPlayer dual-stream video and persistent YT Music IFrame video alive
 *   with zero reloads/pauses when rotating into or out of landscape.
 * - Tap anywhere to reveal minimal top info and important bottom transport controls that
 *   automatically hide after [FULLSCREEN_CONTROLS_TIMEOUT_MS].
 */
@Composable
fun LandscapeFullscreenVideoOverlay(
    track: TrackEntity,
    stream: ResolvedAudioStream,
    snapshot: PlaybackSnapshot,
    videoSize: VideoSize,
    hasRenderedFirstFrame: Boolean = true,
    isResolvingNext: Boolean,
    qualityBadge: String,
    shouldAllowYtOverlay: Boolean,
    isBuffering: Boolean = false,
    onAttachVideoTextureView: (TextureView) -> Unit,
    onClearVideoTextureView: (TextureView) -> Unit,
    onYtVideoSlotChanged: (rectInRoot: Rect?, isVisible: Boolean, isFullscreen: Boolean) -> Unit,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSwitchToAudioMode: () -> Unit,
    onExitFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val context = LocalContext.current
    val view = LocalView.current

    // Enter true immersive mode while fullscreen landscape video is visible
    DisposableEffect(context, view) {
        val window = context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevBehavior = controller?.systemBarsBehavior
        controller?.apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller?.apply {
                show(WindowInsetsCompat.Type.systemBars())
                if (prevBehavior != null) systemBarsBehavior = prevBehavior
            }
        }
    }

    val duration = snapshot.durationMs.coerceAtLeast(track.durationMs).coerceAtLeast(1L)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("np_fullscreen_video_root")
    ) {
        // 1. Fullscreen video surface
        val isYtIframe = stream.isYouTubeIframe && stream.youtubeVideoId.isNotBlank()
        if (isYtIframe) {
            var slotRect by remember { mutableStateOf<Rect?>(null) }
            LaunchedEffect(shouldAllowYtOverlay, slotRect, stream.youtubeVideoId) {
                onYtVideoSlotChanged(slotRect, shouldAllowYtOverlay && slotRect != null, true)
            }
            DisposableEffect(Unit) {
                onDispose {
                    onYtVideoSlotChanged(null, false, false)
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .onGloballyPositioned { coords ->
                        slotRect = coords.boundsInRoot()
                    }
                    .testTag("np_fullscreen_yt_slot")
            )
        } else {
            var textureRef by remember { mutableStateOf<TextureView?>(null) }
            var textureHasFrame by remember(stream.streamUrl) { mutableStateOf(false) }
            val latestVideoSize by rememberUpdatedState(videoSize)
            LaunchedEffect(stream.streamUrl, textureRef) {
                textureRef?.let { tv ->
                    if (tv.isAvailable) {
                        onAttachVideoTextureView(tv)
                    }
                }
            }
            DisposableEffect(Unit) {
                onDispose {
                    textureRef?.let { onClearVideoTextureView(it) }
                }
            }
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).also { tv ->
                        tv.keepScreenOn = true
                        textureRef = tv
                        tv.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(
                                surface: android.graphics.SurfaceTexture,
                                width: Int,
                                height: Int
                            ) {
                                onAttachVideoTextureView(tv)
                                applyTextureViewFitCenter(tv, latestVideoSize)
                            }

                            override fun onSurfaceTextureSizeChanged(
                                surface: android.graphics.SurfaceTexture,
                                width: Int,
                                height: Int
                            ) {
                                applyTextureViewFitCenter(tv, latestVideoSize)
                            }

                            override fun onSurfaceTextureDestroyed(
                                surface: android.graphics.SurfaceTexture
                            ): Boolean {
                                textureHasFrame = false
                                onClearVideoTextureView(tv)
                                return true
                            }

                            override fun onSurfaceTextureUpdated(
                                surface: android.graphics.SurfaceTexture
                            ) {
                                if (!textureHasFrame) {
                                    textureHasFrame = true
                                }
                            }
                        }
                        tv.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                            applyTextureViewFitCenter(v as TextureView, latestVideoSize)
                        }
                        onAttachVideoTextureView(tv)
                    }
                },
                update = { tv ->
                    if (textureRef !== tv) {
                        textureRef = tv
                        onAttachVideoTextureView(tv)
                    }
                    applyTextureViewFitCenter(tv, videoSize)
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("np_fullscreen_mp4_surface")
            )

            val frameReady = hasRenderedFirstFrame || textureHasFrame
            val sizeMissing = (videoSize.width <= 0 || videoSize.height <= 0) && !textureHasFrame
            val showFsBufferingOverlay = isBuffering ||
                sizeMissing ||
                !frameReady
            if (showFsBufferingOverlay) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = if (!frameReady || sizeMissing) 0.85f else 0.42f)),
                    contentAlignment = Alignment.Center
                ) {
                    if ((!frameReady || sizeMissing) && stream.thumbnailUrl.isNotBlank()) {
                        coil.compose.AsyncImage(
                            model = stream.thumbnailUrl,
                            contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.45f))
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.8.dp,
                            modifier = Modifier.size(38.dp)
                        )
                        Text(
                            text = "Buffering video…",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.92f)
                        )
                    }
                }
            }

            // For direct ExoPlayer video, render controls directly above the TextureView.
            // (For YT IFrame streams, GalaApp renders this chrome above the persistent zIndex=2f WebView.)
            LandscapeFullscreenVideoControlsChrome(
                track = track,
                snapshot = snapshot,
                durationMs = duration,
                isResolvingNext = isResolvingNext,
                qualityBadge = qualityBadge,
                onPlayPause = onPlayPause,
                onSeek = onSeek,
                onSkipNext = onSkipNext,
                onSkipPrevious = onSkipPrevious,
                onToggleFavorite = onToggleFavorite,
                onCycleRepeat = onCycleRepeat,
                onSwitchToAudioMode = onSwitchToAudioMode,
                onExitFullscreen = onExitFullscreen,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Tap shield + auto-hiding top metadata bar and bottom transport controls for landscape fullscreen video.
 * Exposed publicly so [GalaApp] can render it above the persistent YouTube IFrame WebView (`zIndex(2f)`).
 */
@Composable
fun LandscapeFullscreenVideoControlsChrome(
    track: TrackEntity,
    snapshot: PlaybackSnapshot,
    durationMs: Long,
    isResolvingNext: Boolean,
    qualityBadge: String,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSwitchToAudioMode: () -> Unit,
    onExitFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    var showControls by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var isDraggingSeek by remember { mutableStateOf(false) }
    var dragSeekFraction by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(showControls, interactionTick, isDraggingSeek, snapshot.isPlaying) {
        if (showControls && !isDraggingSeek) {
            delay(FULLSCREEN_CONTROLS_TIMEOUT_MS)
            showControls = false
        }
    }

    val duration = durationMs.coerceAtLeast(1L)
    val displayPos = if (isDraggingSeek) (dragSeekFraction * duration).toLong() else snapshot.positionMs
    val seekFraction = if (isDraggingSeek) {
        dragSeekFraction
    } else {
        (snapshot.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    }

    val revealControls: () -> Unit = {
        showControls = true
        interactionTick++
    }

    Box(modifier = modifier) {
        // Transparent tap-shield & controls toggle layer covering the video
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (showControls) {
                        showControls = false
                    } else {
                        revealControls()
                    }
                }
                .testTag("np_fullscreen_video_tap_layer")
        )

        // Auto-hiding top metadata & exit bar
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.78f),
                                Color.Black.copy(alpha = 0.35f),
                                Color.Transparent
                            )
                        )
                    )
                    .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            fontFamily = OutfitFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = listOfNotNull(
                                    track.artist.takeIf { it.isNotBlank() },
                                    "YT Music"
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (qualityBadge.isNotBlank() && qualityBadge != "—") {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = atm.primary.copy(alpha = 0.22f),
                                    border = BorderStroke(0.8.dp, atm.primary.copy(alpha = 0.55f))
                                ) {
                                    Text(
                                        text = qualityBadge,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = atm.primary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Compact switch to Audio mode (48dp touch height)
                    Surface(
                        onClick = {
                            interactionTick++
                            onSwitchToAudioMode()
                        },
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("np_fullscreen_audio_mode_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = "Switch to audio mode",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Audio",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White
                            )
                        }
                    }

                    IconButton(
                        onClick = onExitFullscreen,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .testTag("np_exit_fullscreen_video_button")
                    ) {
                        MinimalCutFrameIcon(
                            color = Color.White,
                            isExit = true,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // Auto-hiding bottom controls bar with seekbar + important transport buttons
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.55f),
                                Color.Black.copy(alpha = 0.88f)
                            )
                        )
                    )
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout))
                    .padding(horizontal = 24.dp, vertical = 10.dp)
                    .testTag("np_fullscreen_video_controls")
            ) {
                GalaSlider(
                    value = seekFraction,
                    onValueChange = {
                        isDraggingSeek = true
                        dragSeekFraction = it
                        interactionTick++
                    },
                    onValueChangeFinished = {
                        onSeek((dragSeekFraction * duration).toLong())
                        isDraggingSeek = false
                        interactionTick++
                    },
                    activeColor = atm.primary,
                    inactiveColor = Color.White.copy(alpha = 0.28f),
                    modifier = Modifier.testTag("np_fullscreen_seek_slider")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = TrackUtils.formatDuration(displayPos),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = TrackUtils.formatDuration(duration),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            interactionTick++
                            onToggleFavorite()
                        },
                        modifier = Modifier.testTag("np_fullscreen_favorite_button")
                    ) {
                        Icon(
                            imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Toggle favorite",
                            tint = if (track.isFavorite) atm.primary else Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            interactionTick++
                            onSkipPrevious()
                        },
                        modifier = Modifier.testTag("np_fullscreen_prev_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous track",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    Surface(
                        onClick = {
                            interactionTick++
                            onPlayPause()
                        },
                        shape = CircleShape,
                        color = atm.primary,
                        modifier = Modifier
                            .size(56.dp)
                            .testTag("np_fullscreen_play_pause_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (snapshot.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (snapshot.isPlaying) "Pause" else "Play",
                                tint = Color(0xFF04080C),
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            interactionTick++
                            onSkipNext()
                        },
                        enabled = !isResolvingNext,
                        modifier = Modifier.testTag("np_fullscreen_next_button")
                    ) {
                        if (isResolvingNext) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.2.dp,
                                color = atm.primary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Next track",
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            interactionTick++
                            onCycleRepeat()
                        },
                        modifier = Modifier.testTag("np_fullscreen_repeat_button")
                    ) {
                        Icon(
                            imageVector = if (snapshot.repeatMode == RepeatModeState.ONE) {
                                Icons.Rounded.RepeatOne
                            } else {
                                Icons.Rounded.Repeat
                            },
                            contentDescription = "Repeat mode",
                            tint = if (snapshot.repeatMode != RepeatModeState.OFF) atm.primary else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}
