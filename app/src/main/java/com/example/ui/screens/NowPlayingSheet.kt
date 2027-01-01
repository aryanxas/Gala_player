package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.analysis.LrcParser
import com.example.data.local.LyricsEntity
import com.example.data.local.TrackEntity
import com.example.data.lyrics.LyricsFetchState
import com.example.model.AtmosphereMode
import com.example.model.LyricsSource
import com.example.model.MoodTag
import com.example.model.PlaybackSnapshot
import com.example.model.RepeatModeState
import com.example.model.TrackUtils
import com.example.model.VisualizerFrame
import com.example.model.VisualizerSettings
import com.example.model.VisualizerStyle
import com.example.model.isEyePreset
import com.example.ui.components.BeatVisualizer
import com.example.ui.components.UchihaEyeVisualizer
import com.example.ui.components.EnergyDiscOutlineOverlay
import com.example.ui.components.EnergyOriginMode
import com.example.ui.components.FormatBadgePill
import com.example.ui.components.GalaMotion
import com.example.ui.components.GalaSlider
import com.example.ui.components.LandscapeFullscreenVideoOverlay
import com.example.ui.components.LandscapeFullscreenVisualizerOverlay
import com.example.ui.components.LocalThemeRippleController
import com.example.ui.components.MinimalCutFrameIcon
import com.example.ui.components.ThemeEnergyBackdropCanvas
import com.example.ui.components.ThemeEnergyWaveOverlay
import com.example.ui.components.TrackArtwork
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.material.icons.rounded.Palette
import com.example.playback.rememberStudioVisualizerFrame
import androidx.compose.runtime.CompositionLocalProvider
import com.example.online.AsQueueState
import com.example.online.OnlineTrack
import com.example.online.QueueSource
import com.example.online.ResolvedAudioStream
import com.example.online.SnapWcMp4Extractor
import com.example.online.UpNextFilter
import com.example.online.UpNextQueueState
import com.example.online.YtMusicRadioChip
import com.example.ui.components.ChosicInteractiveFallbackDialog
import com.example.ui.components.FullQueueOverlay
import com.example.ui.components.UpNextMixDrawer
import com.example.ui.components.YouTubeIframeController
import com.example.ui.components.YouTubeIframePlayerView
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import com.example.ui.theme.FrostedGlassBackdropLayer
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.LocalGlassBackdropState
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.glassBackdropSource
import com.example.ui.theme.isBorderless
import com.example.ui.theme.rememberGlassBackdropState
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class NowPlayingTab(val label: String) {
    PLAYER("Player"),
    LYRICS("Lyrics"),
    QUEUE("Queue")
}

private data class QueueRowItem(
    val uid: String,
    val track: TrackEntity
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingOverlay(
    track: TrackEntity,
    snapshot: PlaybackSnapshot,
    lyricsEntity: LyricsEntity?,
    queueTracks: List<TrackEntity>,
    allTracksByBpm: List<TrackEntity>,
    visualizerFrame: VisualizerFrame,
    visualizerStyle: VisualizerStyle,
    visualizerSettings: VisualizerSettings,
    onCollapse: () -> Unit,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSelectVisualizerStyle: (VisualizerStyle) -> Unit,
    onUpdateSensitivity: (Float) -> Unit,
    onUpdateBounce: (Float) -> Unit,
    onUpdateDamping: (Float) -> Unit,
    onUpdateGlow: (Float) -> Unit,
    onApplyVisualizerPreset: (Float, Float, Float, Float) -> Unit,
    onOpenEqualizer: () -> Unit,
    onImportLrc: () -> Unit,
    onSaveLyrics: (String) -> Unit,
    onNudgeLyricsOffset: (Long) -> Unit,
    lyricsFetchState: LyricsFetchState = LyricsFetchState.Idle,
    onFetchOnlineLyrics: (Boolean) -> Unit = {},
    onPlayFromQueueList: (TrackEntity, List<TrackEntity>) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onSetSleepTimer: (Int?) -> Unit,
    onSaveManualAnalysis: (Int, Float, MoodTag) -> Unit,
    swipeToChangeEnabled: Boolean = true,
    dynamicArtEnabled: Boolean = true,
    onToggleDynamicArt: (Boolean) -> Unit = {},
    activeOnlineStream: ResolvedAudioStream? = null,
    isSwitchingVideoMode: Boolean = false,
    activeQualityInfo: com.example.playback.ActivePlaybackQualityInfo = com.example.playback.ActivePlaybackQualityInfo(),
    isOfflineMode: Boolean = false,
    upNextState: UpNextQueueState = UpNextQueueState(),
    onSelectUpNextFilter: (UpNextFilter) -> Unit = {},
    onSelectUpNextRadioChip: (YtMusicRadioChip) -> Unit = {},
    onPlayUpNextTrack: (OnlineTrack) -> Unit = {},
    onLoadMoreUpNext: () -> Unit = {},
    onRetryUpNext: () -> Unit = {},
    onMoveUpNextTrack: (Int, Int) -> Unit = { _, _ -> },
    onRemoveUpNextTrack: (String) -> Unit = {},
    onUpNextQuickSearchChange: (String) -> Unit = {},
    onUpNextQuickSearchSubmit: () -> Unit = {},
    onAddFromUpNextQuickSearch: (OnlineTrack) -> Unit = {},
    queueSource: QueueSource = QueueSource.YT,
    asQueueState: AsQueueState = AsQueueState(),
    onSelectQueueSource: (QueueSource) -> Unit = {},
    onPlayAsTrack: (OnlineTrack) -> Unit = {},
    onRetryAsQueue: () -> Unit = {},
    onOpenAsInteractiveFallback: () -> Unit = {},
    onDismissAsInteractiveFallback: () -> Unit = {},
    onApplyInteractiveAsTracks: (tracksJson: String, seedMatchedLabel: String) -> Boolean = { _, _ -> false },
    onMoveAsTrack: (Int, Int) -> Unit = { _, _ -> },
    onRemoveAsTrack: (String) -> Unit = {},
    eyeLayoutModeName: String = "AUTO",
    eyeSpinIntensityName: String = "SYNC",
    onSelectEyeLayoutMode: (String) -> Unit = {},
    onSelectEyeSpinIntensity: (String) -> Unit = {},
    videoSize: androidx.media3.common.VideoSize = androidx.media3.common.VideoSize.UNKNOWN,
    hasRenderedFirstFrame: Boolean = true,
    onAttachVideoTextureView: (android.view.TextureView) -> Unit = {},
    onClearVideoTextureView: (android.view.TextureView) -> Unit = {},
    onYouTubeControllerReady: (YouTubeIframeController) -> Unit = {},
    onYouTubeControllerDisposed: () -> Unit = {},
    onYouTubeStateChanged: (isPlaying: Boolean, isBuffering: Boolean) -> Unit = { _, _ -> },
    onYouTubeProgressChanged: (positionMs: Long) -> Unit = {},
    onYouTubeDurationChanged: (durationMs: Long) -> Unit = {},
    onYouTubeEnded: () -> Unit = {},
    onYouTubeError: (ResolvedAudioStream, Long) -> Unit = { _, _ -> },
    onSwitchToAudioFallback: (ResolvedAudioStream, Long) -> Unit = { _, _ -> },
    onSwitchToVideoMode: (ResolvedAudioStream, Long) -> Unit = { _, _ -> },
    onYtVideoSlotChanged: (rectInRoot: androidx.compose.ui.geometry.Rect?, isVisible: Boolean) -> Unit = { _, _ -> },
    onYtVideoFullscreenChanged: (Boolean) -> Unit = {},
    exitFullscreenRequestTick: Int = 0,
    portraitQuickActionsCsv: String = com.example.data.preferences.AppPreferencesRepository.DEFAULT_PORTRAIT_QUICK_ACTIONS,
    onUpdatePortraitQuickActionsCsv: (String) -> Unit = {},
    onDislikeTrack: () -> Unit = {},
    isBuffering: Boolean = false,
    queuePreloadCount: Int = 0,
    onSetQueuePreloadCount: (Int) -> Unit = {},
    queuePreloadProgressByUrl: Map<String, Float> = emptyMap(),
    modifier: Modifier = Modifier
) {
    var isLandscapeFullscreen by remember { mutableStateOf(false) }
    var isMixDrawerExpanded by remember { mutableStateOf(false) }
    var isVideoModeEnabled by remember(activeOnlineStream?.streamUrl) {
        mutableStateOf(activeOnlineStream?.hasVideo == true)
    }

    val activeStreamVideoId = remember(activeOnlineStream?.youtubeVideoId, activeOnlineStream?.sourcePageUrl) {
        activeOnlineStream?.youtubeVideoId?.takeIf { it.isNotBlank() }
            ?: activeOnlineStream?.sourcePageUrl?.let { SnapWcMp4Extractor.extractYouTubeVideoId(it) }.orEmpty()
    }
    val hasActiveVideo = activeOnlineStream?.hasVideo == true
    val canSwitchToVideo = activeOnlineStream != null && (hasActiveVideo || activeStreamVideoId.isNotBlank())
    val isOnlineVideoMode = activeOnlineStream != null && hasActiveVideo && isVideoModeEnabled

    BackHandler {
        when {
            isLandscapeFullscreen -> isLandscapeFullscreen = false
            isMixDrawerExpanded -> isMixDrawerExpanded = false
            else -> onCollapse()
        }
    }

    val atm = LocalGalaAtmosphere.current
    var activeTab by remember { mutableStateOf(NowPlayingTab.PLAYER) }
    var showVisualizerList by remember { mutableStateOf(false) }
    var showVisualizerSettings by remember { mutableStateOf(false) }
    LaunchedEffect(isOnlineVideoMode) {
        if (isOnlineVideoMode) {
            showVisualizerList = false
            showVisualizerSettings = false
        }
    }
    LaunchedEffect(exitFullscreenRequestTick) {
        if (exitFullscreenRequestTick > 0) {
            isLandscapeFullscreen = false
        }
    }
    var showAudioInfoDialog by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showQuickActionsDialog by remember { mutableStateOf(false) }
    var showLyricsEditor by remember { mutableStateOf(false) }
    var isDraggingSeek by remember { mutableStateOf(false) }
    var dragSeekFraction by remember { mutableFloatStateOf(0f) }

    val isActivelyPlaying = snapshot.isPlaying && !isBuffering
    // Smooth vinyl rotation preserving pause angle; stays still while buffering/stalled at 0:00
    var discRotation by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isActivelyPlaying, track.fingerprint) {
        if (!isActivelyPlaying) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { ns ->
                if (lastNs != 0L) {
                    val deltaSec = (ns - lastNs) / 1_000_000_000f
                    discRotation = (discRotation + deltaSec * 16f) % 360f
                }
                lastNs = ns
            }
        }
    }

    val duration = snapshot.durationMs.coerceAtLeast(track.durationMs).coerceAtLeast(1L)
    val displayPos = if (isDraggingSeek) (dragSeekFraction * duration).toLong() else snapshot.positionMs
    val seekFraction = if (isDraggingSeek) dragSeekFraction else (snapshot.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)

    // Lifecycle-safe 60fps audio-reactive signal (PCM FFT + optional Visualizer fallback + calm idle motion)
    val studioFrame by rememberStudioVisualizerFrame(
        liveFrame = visualizerFrame,
        isPlaying = isActivelyPlaying,
        audioSessionId = snapshot.audioSessionId,
        sensitivity = visualizerSettings.sensitivity,
        bpm = track.bpm
    )
    // Theme Color Mode: App Cyan Accent (#00E5FF) vs Dynamic Album Art Palette
    val studioAccent = if (dynamicArtEnabled) atm.primary else Color(0xFF00E5FF)
    val studioSecondary = if (dynamicArtEnabled) atm.secondary else Color(0xFF00B8D4)

    val themeRipple = LocalThemeRippleController.current
    val discSurge = if (themeRipple?.activeOriginMode == EnergyOriginMode.NOW_PLAYING_DISC) {
        themeRipple.originEnergySurge.value
    } else 0f

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(atm.backgroundBase)
    ) {
        val isLandscape = maxWidth > maxHeight
        LaunchedEffect(isLandscape) {
            isLandscapeFullscreen = isLandscape
        }

        // Full-bleed theme emergence radiating straight out from the circular thumbnail disc
        if (themeRipple != null) {
            ThemeEnergyBackdropCanvas(
                controller = themeRipple,
                atm = atm,
                originFilter = EnergyOriginMode.NOW_PLAYING_DISC
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(atm.backgroundTop, atm.backgroundBase, atm.backgroundBase)
                        )
                    )
            )
        }

        val allowFullscreenYtOverlay = activeTab == NowPlayingTab.PLAYER &&
            !isMixDrawerExpanded &&
            !showVisualizerList &&
            !showVisualizerSettings &&
            !showSleepTimerDialog &&
            !showAudioInfoDialog &&
            !asQueueState.showInteractiveFallback
        val isYtFullscreenVideoActive = isLandscape &&
            isLandscapeFullscreen &&
            isOnlineVideoMode &&
            activeOnlineStream != null &&
            activeOnlineStream.isYouTubeIframe &&
            activeOnlineStream.youtubeVideoId.isNotBlank() &&
            allowFullscreenYtOverlay
        LaunchedEffect(isYtFullscreenVideoActive) {
            onYtVideoFullscreenChanged(isYtFullscreenVideoActive)
        }
        DisposableEffect(Unit) {
            onDispose {
                onYtVideoFullscreenChanged(false)
            }
        }

        if (isLandscape && isLandscapeFullscreen && isOnlineVideoMode && activeOnlineStream != null) {
            val qualityBadge = activeQualityInfo.videoResolutionLabel
                .takeIf { !activeQualityInfo.isYouTubeIframe && activeQualityInfo.videoWidth > 0 && activeQualityInfo.videoHeight > 0 }
                .orEmpty()
            LandscapeFullscreenVideoOverlay(
                track = track,
                stream = activeOnlineStream,
                snapshot = snapshot,
                videoSize = videoSize,
                hasRenderedFirstFrame = hasRenderedFirstFrame,
                isResolvingNext = upNextState.resolvingPageUrl != null,
                isBuffering = isBuffering,
                qualityBadge = qualityBadge,
                shouldAllowYtOverlay = allowFullscreenYtOverlay,
                onAttachVideoTextureView = onAttachVideoTextureView,
                onClearVideoTextureView = onClearVideoTextureView,
                onYtVideoSlotChanged = { rect, visible, isFs ->
                    onYtVideoSlotChanged(rect, visible)
                    onYtVideoFullscreenChanged(isFs && visible)
                },
                onPlayPause = onPlayPause,
                onSeek = onSeek,
                onSkipNext = onSkipNext,
                onSkipPrevious = onSkipPrevious,
                onToggleFavorite = onToggleFavorite,
                onCycleRepeat = onCycleRepeat,
                onSwitchToAudioMode = {
                    isVideoModeEnabled = false
                    onSwitchToAudioFallback(activeOnlineStream, snapshot.positionMs)
                },
                onExitFullscreen = { isLandscapeFullscreen = false }
            )
        } else if (isLandscape && isLandscapeFullscreen) {
            LandscapeFullscreenVisualizerOverlay(
                track = track,
                isPlaying = snapshot.isPlaying,
                discRotation = discRotation,
                visualizerFrame = studioFrame,
                visualizerStyle = visualizerStyle,
                visualizerSettings = visualizerSettings,
                swipeToChangeEnabled = swipeToChangeEnabled,
                onPlayPause = onPlayPause,
                onSkipNext = onSkipNext,
                onSkipPrevious = onSkipPrevious,
                onExitFullscreen = { isLandscapeFullscreen = false },
                progressFraction = seekFraction,
                studioAccent = studioAccent,
                studioSecondaryAccent = studioSecondary,
                isOnlineStream = activeOnlineStream != null,
                onSelectVisualizerStyle = onSelectVisualizerStyle,
                eyeLayoutModeName = eyeLayoutModeName,
                eyeSpinIntensityName = eyeSpinIntensityName,
                onSelectEyeLayoutMode = onSelectEyeLayoutMode,
                onSelectEyeSpinIntensity = onSelectEyeSpinIntensity,
                onlineThumbnailUrl = activeOnlineStream?.thumbnailUrl
            )
        } else {

        val npGlassTokens = LocalGlassTokens.current
        val npBackdropState = rememberGlassBackdropState()
        val isFullSimpleMode = visualizerStyle == VisualizerStyle.FULL_SIMPLE &&
            !isOnlineVideoMode &&
            activeTab == NowPlayingTab.PLAYER

        // Full-bleed album artwork captured into npBackdropState
        // (strictly separate from any WebView/TextureView stage -> zero crash/recursion)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF09090B))
                .glassBackdropSource(
                    state = npBackdropState,
                    enabled = npGlassTokens.effectiveBlurEnabled
                )
        ) {
            CompositionLocalProvider(LocalGlassBackdropState provides null) {
                val backdropTarget = remember(activeOnlineStream?.thumbnailUrl, track.albumId, track.title, track.fingerprint) {
                    listOf(
                        activeOnlineStream?.thumbnailUrl?.takeIf { it.isNotBlank() }.orEmpty(),
                        track.albumId.toString(),
                        track.title,
                        track.fingerprint
                    )
                }
                if (isFullSimpleMode) {
                    // Clean, crisp, full-bleed unblurred thumbnail with zero visual effects
                    Crossfade(
                        targetState = backdropTarget,
                        animationSpec = tween(durationMillis = 360, easing = GalaMotion.StandardCubic),
                        label = "npFullSimpleBackdrop",
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(if (isLandscape) 1f else 0.68f)
                            .align(Alignment.TopCenter)
                    ) { target ->
                        val onlineThumb = target[0]
                        val albumId = target[1].toLongOrNull() ?: -1L
                        val title = target[2]
                        val fingerprint = target[3]
                        if (onlineThumb.isNotEmpty()) {
                            AsyncImage(
                                model = com.example.online.OnlineArtworkUtils.upgradeArtworkUrl(onlineThumb, targetSizePx = 1080),
                                contentDescription = "Artwork for $title",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            TrackArtwork(
                                albumId = albumId,
                                title = title,
                                cornerRadius = 0.dp,
                                fingerprint = fingerprint,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    // Gentle top legibility scrim & smooth bottom fade into deep dark controls area
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = 0.36f),
                                    0.14f to Color.Transparent,
                                    0.44f to Color.Transparent,
                                    0.58f to Color(0xFF09090B).copy(alpha = 0.72f),
                                    0.67f to Color(0xFF09090B),
                                    1.0f to Color(0xFF09090B)
                                )
                            )
                    )
                } else {
                    Crossfade(
                        targetState = backdropTarget,
                        animationSpec = tween(durationMillis = 420, easing = GalaMotion.StandardCubic),
                        label = "npBlurredBackdrop",
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.04f
                                scaleY = 1.04f
                            }
                            .blur(radius = 3.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                    ) { target ->
                        val onlineThumb = target[0]
                        val albumId = target[1].toLongOrNull() ?: -1L
                        val title = target[2]
                        val fingerprint = target[3]
                        if (onlineThumb.isNotEmpty()) {
                            AsyncImage(
                                model = com.example.online.OnlineArtworkUtils.upgradeArtworkUrl(onlineThumb, targetSizePx = 480),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            TrackArtwork(
                                albumId = albumId,
                                title = title,
                                cornerRadius = 0.dp,
                                fingerprint = fingerprint,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    // Smooth adaptive vertical artwork-to-background scrim
                    val smoothFadeTint by animateColorAsState(
                        targetValue = atm.primary,
                        animationSpec = tween(durationMillis = 480),
                        label = "npAdaptiveFadeTint"
                    )
                    val isOledMode = atm.mode == AtmosphereMode.OLED_NEON
                    val dimBoost = npGlassTokens.config.wallpaperDimAlpha.coerceIn(0f, 0.45f) * 0.42f
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = (if (isOledMode) 0.72f else 0.62f + dimBoost * 0.5f).coerceAtMost(0.86f)),
                                    0.36f to Color(
                                        red = if (isOledMode) 0f else smoothFadeTint.red * 0.14f,
                                        green = if (isOledMode) 0f else smoothFadeTint.green * 0.14f,
                                        blue = if (isOledMode) 0f else smoothFadeTint.blue * 0.14f,
                                        alpha = ((if (isOledMode) 0.68f else 0.50f) + dimBoost).coerceAtMost(0.86f)
                                    ),
                                    0.68f to Color(
                                        red = if (isOledMode) 0f else smoothFadeTint.red * 0.08f,
                                        green = if (isOledMode) 0f else smoothFadeTint.green * 0.08f,
                                        blue = if (isOledMode) 0f else smoothFadeTint.blue * 0.08f,
                                        alpha = ((if (isOledMode) 0.84f else 0.74f) + dimBoost).coerceAtMost(0.92f)
                                    ),
                                    1.0f to Color.Black.copy(alpha = ((if (isOledMode) 0.96f else 0.92f) + dimBoost * 0.5f).coerceAtMost(0.98f))
                                )
                            )
                    )
                    if (!isOledMode) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            atm.glowPrimary.copy(
                                                alpha = ((0.14f + visualizerFrame.beatPulse * 0.12f) * visualizerSettings.glow)
                                                    .coerceIn(0.03f, 0.30f)
                                            ),
                                            atm.glowSecondary.copy(alpha = 0.03f),
                                            Color.Transparent
                                        ),
                                        radius = 900f
                                    )
                                )
                        )
                    }
                }
            }
        }

        CompositionLocalProvider(LocalGlassBackdropState provides npBackdropState) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            // Minimal Drag Header: Collapse | Frosted Player / Lyrics Pill | Sleep | Info
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        var totalDrag = 0f
                        detectVerticalDragGestures(
                            onDragStart = { totalDrag = 0f },
                            onVerticalDrag = { _, dragAmount ->
                                totalDrag += dragAmount
                                if (totalDrag > 120f) {
                                    totalDrag = -9999f
                                    onCollapse()
                                }
                            }
                        )
                    }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onCollapse,
                    modifier = Modifier.testTag("now_playing_collapse_button")
                ) {
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Minimize player",
                        tint = Color(0xFFF5F8FC),
                        modifier = Modifier.size(30.dp)
                    )
                }

                // Soft frosted-glass Player | Lyrics capsule with flush edge-to-edge active accent fill
                val topTabs = remember { listOf(NowPlayingTab.PLAYER, NowPlayingTab.LYRICS) }
                val selectedTopIdx = topTabs.indexOf(activeTab).coerceAtLeast(0)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .padding(horizontal = 6.dp)
                        .clip(CircleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                ) {
                    FrostedGlassBackdropLayer(
                        tokens = npGlassTokens,
                        shape = CircleShape,
                        tintFill = Color(0xFF0A0E14).copy(alpha = if (npGlassTokens.effectiveBlurEnabled) 0.22f else 0.56f),
                        useSheen = true,
                        blurMultiplier = 1.0f,
                        modifier = Modifier.matchParentSize()
                    )
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val segWidth = maxWidth / topTabs.size
                        val indicatorOffset by animateDpAsState(
                            targetValue = segWidth * selectedTopIdx,
                            animationSpec = GalaMotion.cubicDpSpec(
                                durationMs = GalaMotion.INDICATOR_MS,
                                easing = GalaMotion.FluidEase
                            ),
                            label = "npTopTabOffset"
                        )
                        if (activeTab != NowPlayingTab.QUEUE) {
                            Box(
                                modifier = Modifier
                                    .width(segWidth)
                                    .fillMaxHeight()
                                    .graphicsLayer { translationX = indicatorOffset.toPx() }
                                    .clip(CircleShape)
                                    .background(atm.primary)
                            )
                        }
                        Row(modifier = Modifier.fillMaxSize()) {
                            topTabs.forEach { tab ->
                                val selected = activeTab == tab
                                val pillText by animateColorAsState(
                                    if (selected) Color(0xFF060609) else Color.White,
                                    animationSpec = tween(200, easing = GalaMotion.StandardCubic),
                                    label = "topTabText"
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .clickable {
                                            showVisualizerList = false
                                            activeTab = tab
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                                        ),
                                        color = pillText
                                    )
                                }
                            }
                        }
                    }
                }

                IconButton(
                    onClick = {
                        showVisualizerList = false
                        showSleepTimerDialog = true
                    },
                    modifier = Modifier.testTag("np_sleep_button")
                ) {
                    Icon(
                        Icons.Rounded.NightlightRound,
                        contentDescription = "Sleep timer",
                        tint = if (snapshot.sleepTimerEndMs != null) atm.primary else Color(0xFFE2E8F0),
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = { showAudioInfoDialog = true },
                    modifier = Modifier.testTag("now_playing_info_button")
                ) {
                    Icon(
                        Icons.Rounded.Info,
                        contentDescription = "Track audio info",
                        tint = Color(0xFFE2E8F0),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Fluid Tab Body (Player / Lyrics / Queue) with directional slide + fade
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    GalaMotion.directionalTabTransition(
                        forward = targetState.ordinal >= initialState.ordinal
                    )
                },
                modifier = Modifier.weight(1f),
                label = "nowPlayingTab"
            ) { tab ->
                when (tab) {
                    NowPlayingTab.PLAYER -> {
                        val artScale by animateFloatAsState(
                            targetValue = if (snapshot.isPlaying) {
                                1f + visualizerFrame.beatPulse * 0.032f * visualizerSettings.bounce
                            } else 0.93f,
                            animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
                            label = "artScale"
                        )
                        val discSwipeTilt = com.example.ui.components.rememberSwipeToChangeModifier(
                            enabled = swipeToChangeEnabled,
                            onSwipeNext = onSkipNext,
                            onSwipePrevious = onSkipPrevious,
                            travelDistanceDp = 280.dp,
                            thresholdDp = 72.dp,
                            maxTiltDegrees = 16f
                        )
                        val discModifier = if (isLandscape) {
                            Modifier
                                .fillMaxHeight(0.92f)
                                .aspectRatio(1f)
                        } else {
                            Modifier
                                .fillMaxWidth(0.84f)
                                .aspectRatio(1f)
                        }

                        val discBlock: @Composable () -> Unit = {
                            Box(
                                modifier = discModifier
                                    .onGloballyPositioned { coords ->
                                        val pos = coords.positionInRoot()
                                        val sz = coords.size
                                        themeRipple?.nowPlayingDiscCenter = androidx.compose.ui.geometry.Offset(
                                            x = pos.x + sz.width / 2f,
                                            y = pos.y + sz.height / 2f
                                        )
                                    }
                                    .then(discSwipeTilt)
                                    .clickable {
                                        showVisualizerList = false
                                        val styles = VisualizerStyle.entries
                                        val next = styles[(styles.indexOf(visualizerStyle) + 1) % styles.size]
                                        onSelectVisualizerStyle(next)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (visualizerStyle == VisualizerStyle.HALO) {
                                    BeatVisualizer(
                                        frame = visualizerFrame,
                                        style = VisualizerStyle.HALO,
                                        isPlaying = snapshot.isPlaying,
                                        bounce = visualizerSettings.bounce,
                                        glowIntensity = visualizerSettings.glow,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize(0.86f)
                                            .graphicsLayer {
                                                scaleX = artScale
                                                scaleY = artScale
                                            }
                                            .clip(CircleShape)
                                            .background(
                                                Brush.radialGradient(
                                                    listOf(
                                                        atm.primary.copy(alpha = 0.16f + visualizerFrame.beatPulse * 0.22f),
                                                        Color.Transparent
                                                    )
                                                )
                                            )
                                    )
                                }

                                Crossfade(
                                    targetState = track.fingerprint,
                                    animationSpec = tween(300, easing = GalaMotion.StandardCubic),
                                    label = "discArtwork",
                                    modifier = Modifier
                                        .fillMaxSize(if (visualizerStyle == VisualizerStyle.HALO) 0.68f else 0.80f)
                                        .graphicsLayer {
                                            scaleX = artScale
                                            scaleY = artScale
                                            rotationZ = discRotation
                                        }
                                ) { targetFp ->
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                        if (activeOnlineStream != null && activeOnlineStream.thumbnailUrl.isNotBlank()) {
                                            SubcomposeAsyncImage(
                                                model = com.example.online.OnlineArtworkUtils.upgradeArtworkUrl(
                                                    activeOnlineStream.thumbnailUrl,
                                                    targetSizePx = 800
                                                ),
                                                contentDescription = "Artwork for ${track.title}",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(CircleShape)
                                                    .border(
                                                        1.dp,
                                                        atm.primary.copy(
                                                            alpha = (0.28f + visualizerFrame.beatPulse * 0.25f).coerceAtMost(0.58f)
                                                        ),
                                                        CircleShape
                                                    )
                                            )
                                        } else {
                                            TrackArtwork(
                                                albumId = track.albumId,
                                                title = track.title,
                                                isCircle = true,
                                                ringColor = atm.primary.copy(
                                                    alpha = (0.45f + visualizerFrame.beatPulse * 0.45f).coerceAtMost(0.95f)
                                                ),
                                                fingerprint = targetFp,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                }

                                EnergyDiscOutlineOverlay(
                                    primary = atm.primary,
                                    secondary = atm.secondary,
                                    surge = discSurge,
                                    isPlaying = snapshot.isPlaying,
                                    modifier = Modifier
                                        .fillMaxSize(if (visualizerStyle == VisualizerStyle.HALO) 0.70f else 0.82f)
                                        .graphicsLayer {
                                            scaleX = artScale
                                            scaleY = artScale
                                        }
                                )
                            }
                        }

                        val metaBlock: @Composable () -> Unit = {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = track.title,
                                            fontFamily = OutfitFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = if (isLandscape) 20.sp else 24.sp,
                                            color = atm.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = if (activeOnlineStream != null) {
                                                listOfNotNull(
                                                    track.artist.takeIf { it.isNotBlank() },
                                                    "YT Music"
                                                ).joinToString(" · ")
                                            } else {
                                                "${track.artist} · ${track.album}"
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = atm.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    // Morph Heart -> minimalist cut-edge fullscreen box icon when tilted horizontal
                                    AnimatedContent(
                                        targetState = isLandscape,
                                        transitionSpec = {
                                            (fadeIn(tween(240)) + scaleIn(
                                                initialScale = 0.55f,
                                                animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMedium)
                                            )) togetherWith (fadeOut(tween(180)) + scaleOut(targetScale = 0.55f))
                                        },
                                        label = "heartToFullscreenMorph"
                                    ) { tilted ->
                                        if (tilted) {
                                            IconButton(
                                                onClick = { isLandscapeFullscreen = true },
                                                modifier = Modifier.testTag("np_fullscreen_visualizer_button")
                                            ) {
                                                MinimalCutFrameIcon(
                                                    color = atm.primary,
                                                    isExit = false,
                                                    modifier = Modifier.size(23.dp)
                                                )
                                            }
                                        } else {
                                            IconButton(
                                                onClick = onToggleFavorite,
                                                modifier = Modifier.testTag("np_favorite_button")
                                            ) {
                                                Icon(
                                                    imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                    contentDescription = "Toggle favorite",
                                                    tint = if (track.isFavorite) atm.primary else Color.White,
                                                    modifier = Modifier.size(25.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (activeOnlineStream != null) {
                                        // Show ONLY the compact "YT Music" badge (no "YT IFrame" or extra pills)
                                        FormatBadgePill("YT Music", highlight = true)
                                    } else {
                                        FormatBadgePill(track.formatBadge, highlight = true)
                                        if (track.bpm != null) FormatBadgePill("${track.bpm} BPM", highlight = true)
                                        if (track.mood != "UNANALYZED") FormatBadgePill(track.moodTag.displayName)
                                        if (track.energy != null) FormatBadgePill("${(track.energy * 100).roundToInt()}% energy")
                                    }
                                }
                            }
                        }

                        val isStudioPreset = visualizerStyle.isEyePreset()

                        val stageSwipeModifier = Modifier.pointerInput(visualizerStyle) {
                            var dragTotal = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { dragTotal = 0f },
                                onHorizontalDrag = { _, dragAmount -> dragTotal += dragAmount },
                                onDragEnd = {
                                    val styles = VisualizerStyle.entries
                                    val curIdx = styles.indexOf(visualizerStyle)
                                    if (dragTotal < -90f) {
                                        onSelectVisualizerStyle(styles[(curIdx + 1) % styles.size])
                                    } else if (dragTotal > 90f) {
                                        onSelectVisualizerStyle(styles[(curIdx - 1 + styles.size) % styles.size])
                                    }
                                }
                            )
                        }

                        val showVideoStage = hasActiveVideo && isVideoModeEnabled

                        val videoAudioTogglePill: @Composable () -> Unit = {
                            if (canSwitchToVideo) {
                                val selectedBg = atm.primary
                                val selectedFg = Color(0xFF060609)
                                val idleFg = Color.White
                                val selectedVideoIdx = if (isOnlineVideoMode) 1 else 0
                                Box(
                                    modifier = Modifier
                                        .width(244.dp)
                                        .height(40.dp)
                                        .clip(CircleShape)
                                        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                        .testTag("np_video_audio_toggle")
                                ) {
                                    FrostedGlassBackdropLayer(
                                        tokens = npGlassTokens,
                                        shape = CircleShape,
                                        tintFill = Color(0xFF0A0E14).copy(alpha = if (npGlassTokens.effectiveBlurEnabled) 0.22f else 0.56f),
                                        useSheen = true,
                                        blurMultiplier = 1.0f,
                                        modifier = Modifier.matchParentSize()
                                    )
                                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                        val segWidth = maxWidth / 2
                                        val indicatorOffset by animateDpAsState(
                                            targetValue = segWidth * selectedVideoIdx,
                                            animationSpec = GalaMotion.dpSpring(),
                                            label = "npVideoAudioOffset"
                                        )
                                        Box(
                                            modifier = Modifier
                                                .width(segWidth)
                                                .fillMaxHeight()
                                                .graphicsLayer { translationX = indicatorOffset.toPx() }
                                                .clip(CircleShape)
                                                .background(selectedBg)
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxSize(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        val stream = activeOnlineStream
                                                        if (stream != null && stream.hasVideo) {
                                                            isVideoModeEnabled = false
                                                            onSwitchToAudioFallback(stream, snapshot.positionMs)
                                                        } else {
                                                            isVideoModeEnabled = false
                                                        }
                                                    }
                                                    .testTag("np_mode_audio_btn"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.GraphicEq,
                                                        contentDescription = "Audio mode",
                                                        tint = if (!isOnlineVideoMode) selectedFg else idleFg,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Text(
                                                        text = "Audio",
                                                        style = MaterialTheme.typography.labelLarge.copy(
                                                            fontWeight = if (!isOnlineVideoMode) FontWeight.Bold else FontWeight.SemiBold
                                                        ),
                                                        color = if (!isOnlineVideoMode) selectedFg else idleFg
                                                    )
                                                }
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        val stream = activeOnlineStream
                                                        if (hasActiveVideo) {
                                                            isVideoModeEnabled = true
                                                        } else if (stream != null && canSwitchToVideo) {
                                                            isVideoModeEnabled = true
                                                            onSwitchToVideoMode(stream, snapshot.positionMs)
                                                        }
                                                    }
                                                    .testTag("np_mode_video_btn"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    if (isSwitchingVideoMode) {
                                                        CircularProgressIndicator(
                                                            color = if (isOnlineVideoMode) selectedFg else idleFg,
                                                            strokeWidth = 2.dp,
                                                            modifier = Modifier.size(15.dp)
                                                        )
                                                    } else {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Videocam,
                                                            contentDescription = "Video mode",
                                                            tint = if (isOnlineVideoMode) selectedFg else idleFg,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                    Text(
                                                        text = "Video",
                                                        style = MaterialTheme.typography.labelLarge.copy(
                                                            fontWeight = if (isOnlineVideoMode) FontWeight.Bold else FontWeight.SemiBold
                                                        ),
                                                        color = if (isOnlineVideoMode) selectedFg else idleFg
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        val mp4VideoFrame: @Composable (Modifier) -> Unit = { frameMod ->
                            val stream = activeOnlineStream
                            val frameInsetDp = 12.dp
                            Box(
                                modifier = frameMod
                                    .aspectRatio(16f / 9f)
                                    .then(if (isOnlineVideoMode) Modifier else stageSwipeModifier),
                                contentAlignment = Alignment.Center
                            ) {

                                if (stream != null && stream.isYouTubeIframe && stream.youtubeVideoId.isNotBlank()) {
                                    val shouldShowYtVideoOverlay = showVideoStage &&
                                        activeTab == NowPlayingTab.PLAYER &&
                                        !isMixDrawerExpanded &&
                                        !showVisualizerList &&
                                        !showVisualizerSettings &&
                                        !showSleepTimerDialog &&
                                        !showAudioInfoDialog &&
                                        !asQueueState.showInteractiveFallback &&
                                        !(isLandscape && isLandscapeFullscreen)
                                    var slotRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }

                                    LaunchedEffect(shouldShowYtVideoOverlay, slotRect, stream.youtubeVideoId) {
                                        onYtVideoSlotChanged(slotRect, shouldShowYtVideoOverlay && slotRect != null)
                                    }
                                    DisposableEffect(Unit) {
                                        onDispose {
                                            onYtVideoSlotChanged(null, false)
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(frameInsetDp)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(Color.Black)
                                            .onGloballyPositioned { coords ->
                                                slotRect = coords.boundsInRoot()
                                            }
                                            .testTag("np_yt_iframe_stage")
                                    )
                                } else {
                                    var textureRef by remember { mutableStateOf<android.view.TextureView?>(null) }
                                    var textureHasFrame by remember(stream?.streamUrl) { mutableStateOf(false) }
                                    val latestVideoSize by androidx.compose.runtime.rememberUpdatedState(videoSize)
                                    LaunchedEffect(stream?.streamUrl, textureRef) {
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
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(frameInsetDp)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(Color.Black)
                                            .testTag("np_mp4_video_stage"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AndroidView(
                                            factory = { ctx ->
                                                android.view.TextureView(ctx).also { tv ->
                                                    tv.keepScreenOn = true
                                                    textureRef = tv
                                                    tv.surfaceTextureListener = object : android.view.TextureView.SurfaceTextureListener {
                                                        override fun onSurfaceTextureAvailable(
                                                            surface: android.graphics.SurfaceTexture,
                                                            width: Int,
                                                            height: Int
                                                        ) {
                                                            onAttachVideoTextureView(tv)
                                                            applyTextureViewCenterCrop(tv, latestVideoSize)
                                                        }

                                                        override fun onSurfaceTextureSizeChanged(
                                                            surface: android.graphics.SurfaceTexture,
                                                            width: Int,
                                                            height: Int
                                                        ) {
                                                            applyTextureViewCenterCrop(tv, latestVideoSize)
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
                                                        applyTextureViewCenterCrop(
                                                            v as android.view.TextureView,
                                                            latestVideoSize
                                                        )
                                                    }
                                                    onAttachVideoTextureView(tv)
                                                }
                                            },
                                            update = { tv ->
                                                if (textureRef !== tv) {
                                                    textureRef = tv
                                                    onAttachVideoTextureView(tv)
                                                }
                                                applyTextureViewCenterCrop(tv, videoSize)
                                            },
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        val frameReady = hasRenderedFirstFrame || textureHasFrame
                                        val sizeMissing = (videoSize.width <= 0 || videoSize.height <= 0) && !textureHasFrame
                                        val showMp4BufferingOverlay = isBuffering ||
                                            sizeMissing ||
                                            !frameReady
                                        if (showMp4BufferingOverlay) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(Color.Black.copy(alpha = if (!frameReady || sizeMissing) 0.88f else 0.42f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if ((!frameReady || sizeMissing) && !stream?.thumbnailUrl.isNullOrBlank()) {
                                                    AsyncImage(
                                                        model = stream.thumbnailUrl,
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Crop,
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
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    CircularProgressIndicator(
                                                        color = Color.White,
                                                        strokeWidth = 2.6.dp,
                                                        modifier = Modifier.size(32.dp)
                                                    )
                                                    Text(
                                                        text = "Buffering video…",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = Color.White.copy(alpha = 0.9f)
                                                    )
                                                }
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .pointerInput(Unit) {
                                                    awaitPointerEventScope {
                                                        while (true) {
                                                            val event = awaitPointerEvent(
                                                                androidx.compose.ui.input.pointer.PointerEventPass.Initial
                                                            )
                                                            event.changes.forEach { it.consume() }
                                                        }
                                                    }
                                                }
                                                .testTag("mp4_video_tap_shield")
                                        )
                                    }
                                }
                            }
                        }

                        if (showVideoStage) {
                            if (isLandscape) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 24.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1.2f)
                                            .fillMaxHeight(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        mp4VideoFrame(Modifier.fillMaxHeight(0.96f))
                                    }
                                    Column(
                                        modifier = Modifier.weight(0.9f),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        horizontalAlignment = Alignment.Start
                                    ) {
                                        videoAudioTogglePill()
                                        metaBlock()
                                    }
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
                                ) {
                                    videoAudioTogglePill()
                                    mp4VideoFrame(
                                        Modifier
                                            .fillMaxWidth()
                                            .weight(1f, fill = false)
                                    )
                                    Box(modifier = Modifier.padding(horizontal = 10.dp)) {
                                        metaBlock()
                                    }
                                }
                            }
                        } else if (isStudioPreset) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                videoAudioTogglePill()
                                Crossfade(
                                    targetState = visualizerStyle,
                                    animationSpec = tween(300, easing = GalaMotion.StandardCubic),
                                    label = "studioPresetCrossfade",
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .then(stageSwipeModifier)
                                        .testTag("visualizer_studio_stage")
                                ) { style ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(22.dp))
                                    ) {
                                        // Song thumbnail glowing softly behind every remaining visualizer
                                        val onlineThumbBg = activeOnlineStream?.thumbnailUrl?.takeIf { it.isNotBlank() }
                                        if (onlineThumbBg != null) {
                                            AsyncImage(
                                                model = com.example.online.OnlineArtworkUtils.upgradeArtworkUrl(onlineThumbBg, targetSizePx = 480),
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .graphicsLayer {
                                                        scaleX = 1.08f
                                                        scaleY = 1.08f
                                                    }
                                                    .blur(radius = 8.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                                            )
                                        } else {
                                            TrackArtwork(
                                                albumId = track.albumId,
                                                title = track.title,
                                                cornerRadius = 0.dp,
                                                fingerprint = track.fingerprint,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .graphicsLayer {
                                                        scaleX = 1.08f
                                                        scaleY = 1.08f
                                                    }
                                                    .blur(radius = 8.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.Black.copy(alpha = 0.34f))
                                        )
                                        when (style) {
                                            VisualizerStyle.MADARA -> UchihaEyeVisualizer(
                                                style = style,
                                                frame = studioFrame,
                                                isPlaying = snapshot.isPlaying,
                                                bpm = track.bpm,
                                                settings = visualizerSettings,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            else -> Unit
                                        }
                                    }
                                }
                            }
                        } else if (visualizerStyle == VisualizerStyle.FULL_SIMPLE) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 24.dp, vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                videoAudioTogglePill()
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .then(stageSwipeModifier)
                                        .testTag("np_full_simple_stage")
                                )
                                metaBlock()
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                        } else if (isLandscape) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        discBlock()
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        videoAudioTogglePill()
                                        metaBlock()
                                        AnimatedVisibility(
                                            visible = visualizerStyle != VisualizerStyle.HALO,
                                            enter = expandVertically() + fadeIn(),
                                            exit = shrinkVertically() + fadeOut()
                                        ) {
                                            BeatVisualizer(
                                                frame = studioFrame,
                                                style = visualizerStyle,
                                                isPlaying = snapshot.isPlaying,
                                                bounce = visualizerSettings.bounce,
                                                glowIntensity = visualizerSettings.glow,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(52.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    videoAudioTogglePill()
                                    discBlock()
                                    AnimatedVisibility(
                                        visible = visualizerStyle != VisualizerStyle.HALO,
                                        enter = expandVertically() + fadeIn(),
                                        exit = shrinkVertically() + fadeOut()
                                    ) {
                                        BeatVisualizer(
                                            frame = studioFrame,
                                            style = visualizerStyle,
                                            isPlaying = snapshot.isPlaying,
                                            bounce = visualizerSettings.bounce,
                                            glowIntensity = visualizerSettings.glow,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(68.dp)
                                        )
                                    }
                                    metaBlock()
                                }
                            }
                        }
                    }

                    NowPlayingTab.LYRICS -> {
                        SynchronizedLyricsPanel(
                            track = track,
                            lyricsEntity = lyricsEntity,
                            lyricsFetchState = lyricsFetchState,
                            positionMs = snapshot.positionMs,
                            onSeek = onSeek,
                            onImportLrc = onImportLrc,
                            onEditClick = { showLyricsEditor = true },
                            onNudgeOffset = onNudgeLyricsOffset,
                            onFetchOnlineLyrics = onFetchOnlineLyrics
                        )
                    }

                    NowPlayingTab.QUEUE -> {
                        QueuePanel(
                            allTracks = allTracksByBpm,
                            currentTrackFingerprint = track.fingerprint,
                            onPlayTrack = onPlayFromQueueList,
                            onRemove = onRemoveFromQueue,
                            onMove = onMoveQueueItem
                        )
                    }
                }
            }

            // Playback Footer with Seek, Transport, and Bottom Dock (White Gear Icon | Visualizer Pill | Queue Pill)
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 8.dp)
                ) {
                    GalaSlider(
                        value = seekFraction,
                        onValueChange = {
                            isDraggingSeek = true
                            dragSeekFraction = it
                        },
                        onValueChangeFinished = {
                            onSeek((dragSeekFraction * duration).toLong())
                            isDraggingSeek = false
                        },
                        activeColor = atm.primary,
                        inactiveColor = atm.surfaceElevated,
                        modifier = Modifier.testTag("np_seek_slider")
                    )
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            TrackUtils.formatDuration(displayPos),
                            style = MaterialTheme.typography.labelSmall,
                            color = atm.textSecondary
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            TrackUtils.formatDuration(duration),
                            style = MaterialTheme.typography.labelSmall,
                            color = atm.textSecondary
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Transport Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onToggleShuffle, modifier = Modifier.testTag("np_shuffle_button")) {
                            Icon(
                                Icons.Rounded.Shuffle,
                                contentDescription = "Shuffle",
                                tint = if (snapshot.shuffleEnabled) atm.primary else atm.textSecondary,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                        IconButton(onClick = onSkipPrevious, modifier = Modifier.testTag("np_prev_button")) {
                            Icon(
                                Icons.Rounded.SkipPrevious,
                                contentDescription = "Previous",
                                tint = atm.textPrimary,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        val playScale by animateFloatAsState(
                            targetValue = if (snapshot.isPlaying) 1f + visualizerFrame.beatPulse * 0.04f else 1f,
                            animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
                            label = "playBtnScale"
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
                                .testTag("np_play_pause_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isBuffering && activeOnlineStream != null && !snapshot.isPlaying) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 2.8.dp,
                                    color = Color(0xFF04080C)
                                )
                            } else {
                                Icon(
                                    imageVector = if (snapshot.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (snapshot.isPlaying) "Pause" else "Play",
                                    tint = Color(0xFF04080C),
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                        val isResolvingNext = activeOnlineStream != null && upNextState.resolvingPageUrl != null
                        IconButton(
                            onClick = onSkipNext,
                            enabled = !isResolvingNext,
                            modifier = Modifier.testTag("np_next_button")
                        ) {
                            if (isResolvingNext) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.4.dp,
                                    color = atm.primary
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.SkipNext,
                                    contentDescription = "Next",
                                    tint = atm.textPrimary,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                        IconButton(onClick = onCycleRepeat, modifier = Modifier.testTag("np_repeat_button")) {
                            Icon(
                                imageVector = if (snapshot.repeatMode == RepeatModeState.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = "Repeat mode",
                                tint = if (snapshot.repeatMode != RepeatModeState.OFF) atm.primary else atm.textSecondary,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                    }

                    // Bottom Dock hidden smoothly while Mix drawer is expanded
                    AnimatedVisibility(
                        visible = !isMixDrawerExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column {
                            Spacer(modifier = Modifier.height(6.dp))

                            // Bottom Dock: hide visualizer settings & picker in online Video mode
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = if (isOnlineVideoMode) {
                                    Arrangement.Center
                                } else {
                                    Arrangement.spacedBy(8.dp)
                                }
                            ) {
                                if (!isOnlineVideoMode) {
                                    IconButton(
                                        onClick = {
                                            showVisualizerList = false
                                            showVisualizerSettings = true
                                        },
                                        modifier = Modifier.testTag("np_visualizer_settings_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Settings,
                                            contentDescription = "Customize visualizer",
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp)
                                            .clip(CircleShape)
                                            .border(
                                                1.dp,
                                                if (showVisualizerList) atm.primary else Color.White.copy(alpha = 0.18f),
                                                CircleShape
                                            )
                                            .clickable { showVisualizerList = !showVisualizerList }
                                            .testTag("np_visualizer_picker_button"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        FrostedGlassBackdropLayer(
                                            tokens = npGlassTokens,
                                            shape = CircleShape,
                                            tintFill = if (showVisualizerList) {
                                                atm.primary.copy(alpha = if (npGlassTokens.effectiveBlurEnabled) 0.24f else 0.42f)
                                            } else {
                                                Color(0xFF0A0E14).copy(alpha = if (npGlassTokens.effectiveBlurEnabled) 0.22f else 0.56f)
                                            },
                                            useSheen = true,
                                            blurMultiplier = 1.0f,
                                            modifier = Modifier.matchParentSize()
                                        )
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                Icons.Rounded.GraphicEq,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(17.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = visualizerStyle.displayName.substringBefore(' '),
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Icon(
                                                imageVector = if (showVisualizerList) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp,
                                                contentDescription = "Toggle visualizer list",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                Box(
                                    modifier = (if (isOnlineVideoMode) Modifier.width(200.dp) else Modifier.weight(1f))
                                        .height(40.dp)
                                        .clip(CircleShape)
                                        .border(
                                            1.dp,
                                            Color.White.copy(alpha = 0.18f),
                                            CircleShape
                                        )
                                        .clickable {
                                            showVisualizerList = false
                                            onOpenEqualizer()
                                        }
                                        .testTag("now_playing_eq_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    FrostedGlassBackdropLayer(
                                        tokens = npGlassTokens,
                                        shape = CircleShape,
                                        tintFill = Color(0xFF0A0E14).copy(alpha = if (npGlassTokens.effectiveBlurEnabled) 0.22f else 0.56f),
                                        useSheen = true,
                                        blurMultiplier = 1.0f,
                                        modifier = Modifier.matchParentSize()
                                    )
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Equalizer,
                                            contentDescription = "Open Equalizer",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Equalizer",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            // Compact scrollable frosted-glass quick-actions capsule with tap-and-hold name popup
                            val enabledQuickActions = remember(portraitQuickActionsCsv) {
                                portraitQuickActionsCsv.split(',')
                                    .map { it.trim().uppercase(java.util.Locale.ROOT) }
                                    .filter { it.isNotEmpty() }
                                    .distinct()
                            }
                            val haptics = LocalHapticFeedback.current
                            val density = LocalDensity.current
                            var qaTooltipLabel by remember { mutableStateOf<String?>(null) }
                            var qaTooltipTick by remember { mutableIntStateOf(0) }
                            var qaTooltipCenterX by remember { mutableFloatStateOf(0f) }
                            var qaCapsuleOriginX by remember { mutableFloatStateOf(0f) }
                            var qaCapsuleWidthPx by remember { mutableFloatStateOf(0f) }
                            LaunchedEffect(qaTooltipTick) {
                                if (qaTooltipTick > 0) {
                                    kotlinx.coroutines.delay(1800L)
                                    qaTooltipLabel = null
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onGloballyPositioned { coords ->
                                        qaCapsuleOriginX = coords.positionInRoot().x
                                        qaCapsuleWidthPx = coords.size.width.toFloat()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                // Floating tap-and-hold name popup right above the held icon
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = qaTooltipLabel != null,
                                    enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.88f),
                                    exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.9f),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .offset {
                                            val approxHalfW = with(density) { 48.dp.roundToPx() }
                                            val maxX = (qaCapsuleWidthPx.toInt() - approxHalfW * 2).coerceAtLeast(0)
                                            val clampedX = (qaTooltipCenterX.toInt() - approxHalfW).coerceIn(0, maxX)
                                            IntOffset(x = clampedX, y = with(density) { (-34).dp.roundToPx() })
                                        }
                                        .zIndex(30f)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFF141820).copy(alpha = 0.95f),
                                        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.22f)),
                                        shadowElevation = 8.dp,
                                        modifier = Modifier.testTag("np_qa_tooltip")
                                    ) {
                                        Text(
                                            text = qaTooltipLabel.orEmpty(),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 11.sp
                                            ),
                                            color = Color.White,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }

                                // Sleek, relatively small frosted-glass capsule matching sibling player pills
                                Box(
                                    modifier = Modifier
                                        .padding(vertical = 3.dp)
                                        .height(38.dp)
                                        .widthIn(max = 320.dp)
                                        .clip(CircleShape)
                                        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                        .testTag("np_qa_capsule"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    FrostedGlassBackdropLayer(
                                        tokens = npGlassTokens,
                                        shape = CircleShape,
                                        tintFill = Color(0xFF0A0E14).copy(alpha = if (npGlassTokens.effectiveBlurEnabled) 0.22f else 0.56f),
                                        useSheen = true,
                                        blurMultiplier = 1.0f,
                                        modifier = Modifier.matchParentSize()
                                    )
                                    Row(
                                        modifier = Modifier
                                            .horizontalScroll(rememberScrollState())
                                            .padding(horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        @Composable
                                        fun CapsuleActionIcon(
                                            label: String,
                                            icon: androidx.compose.ui.graphics.vector.ImageVector,
                                            active: Boolean = false,
                                            tag: String,
                                            iconSize: androidx.compose.ui.unit.Dp = 18.dp,
                                            onClick: () -> Unit
                                        ) {
                                            var centerXInRoot by remember { mutableFloatStateOf(0f) }
                                            Box(
                                                modifier = Modifier
                                                    .onGloballyPositioned { coords ->
                                                        centerXInRoot = coords.positionInRoot().x + coords.size.width / 2f
                                                    }
                                                    .minimumInteractiveComponentSize()
                                                    .width(42.dp)
                                                    .height(32.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (active) atm.primary.copy(alpha = 0.24f) else Color.Transparent
                                                    )
                                                    .combinedClickable(
                                                        onClick = onClick,
                                                        onLongClick = {
                                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            qaTooltipCenterX = (centerXInRoot - qaCapsuleOriginX).coerceAtLeast(0f)
                                                            qaTooltipLabel = label
                                                            qaTooltipTick++
                                                        }
                                                    )
                                                    .testTag(tag),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = icon,
                                                    contentDescription = label,
                                                    tint = if (active) atm.primary else Color.White.copy(alpha = 0.92f),
                                                    modifier = Modifier.size(iconSize)
                                                )
                                            }
                                        }

                                        enabledQuickActions.forEach { actionKey ->
                                            when (actionKey) {
                                                "FAVORITE" -> CapsuleActionIcon(
                                                    label = if (track.isFavorite) "Liked" else "Like",
                                                    icon = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                    active = track.isFavorite,
                                                    tag = "np_qa_favorite",
                                                    onClick = onToggleFavorite
                                                )
                                                "LYRICS" -> CapsuleActionIcon(
                                                    label = "Lyrics",
                                                    icon = Icons.Rounded.Lyrics,
                                                    active = activeTab == NowPlayingTab.LYRICS,
                                                    tag = "np_qa_lyrics",
                                                    onClick = { activeTab = if (activeTab == NowPlayingTab.LYRICS) NowPlayingTab.PLAYER else NowPlayingTab.LYRICS }
                                                )
                                                "DISLIKE" -> if (activeOnlineStream != null) {
                                                    CapsuleActionIcon(
                                                        label = "Dislike",
                                                        icon = Icons.Rounded.ThumbDown,
                                                        active = false,
                                                        tag = "np_qa_dislike",
                                                        onClick = onDislikeTrack
                                                    )
                                                }
                                                "EQUALIZER" -> CapsuleActionIcon(
                                                    label = "Equalizer",
                                                    icon = Icons.Rounded.Equalizer,
                                                    active = false,
                                                    tag = "np_qa_eq",
                                                    onClick = onOpenEqualizer
                                                )
                                                "SLEEP" -> CapsuleActionIcon(
                                                    label = "Sleep timer",
                                                    icon = Icons.Rounded.Bedtime,
                                                    active = snapshot.sleepTimerEndMs != null,
                                                    tag = "np_qa_sleep",
                                                    onClick = { showSleepTimerDialog = true }
                                                )
                                                "VIDEO" -> if (canSwitchToVideo && activeOnlineStream != null) {
                                                    CapsuleActionIcon(
                                                        label = if (isOnlineVideoMode) "Audio mode" else "Video mode",
                                                        icon = Icons.Rounded.Videocam,
                                                        active = isOnlineVideoMode,
                                                        tag = "np_qa_video",
                                                        onClick = {
                                                            if (isOnlineVideoMode) {
                                                                isVideoModeEnabled = false
                                                                onSwitchToAudioFallback(activeOnlineStream, snapshot.positionMs)
                                                            } else {
                                                                isVideoModeEnabled = true
                                                                onSwitchToVideoMode(activeOnlineStream, snapshot.positionMs)
                                                            }
                                                        }
                                                    )
                                                }
                                                "INFO" -> CapsuleActionIcon(
                                                    label = "Track info",
                                                    icon = Icons.Rounded.Info,
                                                    active = false,
                                                    tag = "np_qa_info",
                                                    onClick = { showAudioInfoDialog = true }
                                                )
                                            }
                                        }
                                        CapsuleActionIcon(
                                            label = "Customize",
                                            icon = Icons.Rounded.Tune,
                                            active = false,
                                            tag = "np_qa_customize",
                                            iconSize = 17.dp,
                                            onClick = { showQuickActionsDialog = true }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Floating Visualizer List Popover anchored directly ABOVE the bottom dock arrow!
                androidx.compose.animation.AnimatedVisibility(
                    visible = showVisualizerList && !isOnlineVideoMode,
                    enter = fadeIn(tween(150)) + scaleIn(
                        initialScale = 0.90f,
                        transformOrigin = TransformOrigin(0.45f, 1f),
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium)
                    ) + slideInVertically(initialOffsetY = { it / 3 }),
                    exit = fadeOut(tween(120)) + scaleOut(
                        targetScale = 0.92f,
                        transformOrigin = TransformOrigin(0.45f, 1f)
                    ) + slideOutVertically(targetOffsetY = { it / 3 }),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 62.dp)
                        .zIndex(20f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = atm.surfaceElevated,
                        border = BorderStroke(1.dp, atm.primary.copy(alpha = 0.48f)),
                        shadowElevation = 16.dp,
                        modifier = Modifier.widthIn(min = 210.dp, max = 260.dp)
                    ) {
                        Column(modifier = Modifier.padding(vertical = 6.dp, horizontal = 6.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "VISUALIZER",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        letterSpacing = 1.2.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = atm.primary
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (dynamicArtEnabled) atm.primary.copy(alpha = 0.18f) else Color(0xFF00E5FF).copy(alpha = 0.18f),
                                    border = BorderStroke(
                                        0.8.dp,
                                        if (dynamicArtEnabled) atm.primary else Color(0xFF00E5FF)
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(50))
                                        .clickable { onToggleDynamicArt(!dynamicArtEnabled) }
                                        .testTag("visualizer_color_mode_toggle")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Palette,
                                            contentDescription = "Toggle color mode",
                                            tint = studioAccent,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = if (dynamicArtEnabled) "Album Art" else "Cyan",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = studioAccent,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            VisualizerStyle.entries.forEach { style ->
                                val selected = style == visualizerStyle
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (selected) atm.primary.copy(alpha = 0.16f) else Color.Transparent
                                        )
                                        .clickable {
                                            onSelectVisualizerStyle(style)
                                            showVisualizerList = false
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                        .testTag("visualizer_option_${style.name.lowercase()}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.GraphicEq,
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
                                            Icons.Rounded.Check,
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

            // Full-height clean frosted Queue overlay (collapsed bar is flat & minimal)
            val drawerBodyHeight = (this@BoxWithConstraints.maxHeight * 0.88f).coerceIn(320.dp, 860.dp)
            UpNextMixDrawer(
                state = upNextState,
                isExpanded = isMixDrawerExpanded,
                isOfflineMode = isOfflineMode,
                isPlaybackPlaying = snapshot.isPlaying,
                tintColor = atm.primary,
                expandedBodyHeight = drawerBodyHeight,
                currentTitle = track.title,
                currentArtist = track.artist,
                currentArtUrl = activeOnlineStream?.thumbnailUrl.orEmpty(),
                currentDurationMs = snapshot.durationMs,
                isShuffleEnabled = snapshot.shuffleEnabled,
                repeatMode = snapshot.repeatMode,
                queueSource = queueSource,
                asState = asQueueState,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeat = onCycleRepeat,
                onPlayPause = onPlayPause,
                onSkipNext = onSkipNext,
                onToggleExpanded = {
                    showVisualizerList = false
                    activeTab = NowPlayingTab.PLAYER
                    isMixDrawerExpanded = !isMixDrawerExpanded
                },
                onSetExpanded = { expanded ->
                    showVisualizerList = false
                    if (expanded) activeTab = NowPlayingTab.PLAYER
                    isMixDrawerExpanded = expanded
                },
                onSelectFilter = onSelectUpNextFilter,
                onPlayTrack = onPlayUpNextTrack,
                onLoadMore = onLoadMoreUpNext,
                onRetry = onRetryUpNext,
                onMoveTrack = onMoveUpNextTrack,
                onRemoveTrack = onRemoveUpNextTrack,
                onQuickSearchQueryChange = onUpNextQuickSearchChange,
                onQuickSearchSubmit = onUpNextQuickSearchSubmit,
                onAddFromQuickSearch = onAddFromUpNextQuickSearch
            )
        }

        val activeStreamVideoId = activeOnlineStream?.youtubeVideoId?.takeIf { it.isNotBlank() }
            ?: activeOnlineStream?.sourcePageUrl?.let { SnapWcMp4Extractor.extractYouTubeVideoId(it) }

        AnimatedVisibility(
            visible = isMixDrawerExpanded,
            enter = GalaMotion.sheetExpandEnter(),
            exit = GalaMotion.sheetExpandExit(),
            modifier = Modifier
                .fillMaxSize()
                .zIndex(30f)
        ) {
            FullQueueOverlay(
                currentTrack = track,
                activeOnlineThumbnailUrl = activeOnlineStream?.thumbnailUrl,
                activeStreamVideoId = activeStreamVideoId,
                currentDurationMs = snapshot.durationMs,
                isPlaybackPlaying = snapshot.isPlaying,
                isOfflineMode = isOfflineMode,
                isShuffleEnabled = snapshot.shuffleEnabled,
                repeatMode = snapshot.repeatMode,
                queueSource = queueSource,
                ytState = upNextState,
                asState = asQueueState,
                onSelectQueueSource = onSelectQueueSource,
                onCollapse = { isMixDrawerExpanded = false },
                onToggleShuffle = onToggleShuffle,
                onCycleRepeat = onCycleRepeat,
                onPlayPause = onPlayPause,
                onSkipNext = onSkipNext,
                onSelectFilter = onSelectUpNextFilter,
                onSelectRadioChip = onSelectUpNextRadioChip,
                onPlayYtTrack = onPlayUpNextTrack,
                onLoadMoreYt = onLoadMoreUpNext,
                onRetryYt = onRetryUpNext,
                onMoveYtTrack = onMoveUpNextTrack,
                onRemoveYtTrack = onRemoveUpNextTrack,
                onQuickSearchQueryChange = onUpNextQuickSearchChange,
                onQuickSearchSubmit = onUpNextQuickSearchSubmit,
                onAddFromQuickSearch = onAddFromUpNextQuickSearch,
                onPlayAsTrack = onPlayAsTrack,
                onRetryAs = onRetryAsQueue,
                onOpenAsInteractiveFallback = onOpenAsInteractiveFallback,
                onMoveAsTrack = onMoveAsTrack,
                onRemoveAsTrack = onRemoveAsTrack,
                preloadCount = queuePreloadCount,
                onSetPreloadCount = onSetQueuePreloadCount,
                preloadedProgressByUrl = queuePreloadProgressByUrl
            )
        }
        } // end CompositionLocalProvider(LocalGlassBackdropState provides npBackdropState)
        } // end else (non-fullscreen Now Playing layout)

        if (asQueueState.showInteractiveFallback) {
            ChosicInteractiveFallbackDialog(
                seedQuery = asQueueState.seedQuery.ifBlank { "${track.title} ${track.artist}".trim() },
                seedTitle = track.title,
                onTracksExtracted = onApplyInteractiveAsTracks,
                onDismiss = onDismissAsInteractiveFallback
            )
        }

        // Translucent flowing energy wave bursting out from the thumbnail disc
        if (themeRipple != null) {
            ThemeEnergyWaveOverlay(
                controller = themeRipple,
                originFilter = EnergyOriginMode.NOW_PLAYING_DISC
            )
        }
    }

    // Visualizer Customization Bottom Sheet (opened by the solid white Gear button)
    if (showVisualizerSettings && !isOnlineVideoMode) {
        ModalBottomSheet(
            onDismissRequest = { showVisualizerSettings = false },
            containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill,
            contentColor = atm.textPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = Color(0xFF05070A),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Visualizer Physics",
                        style = MaterialTheme.typography.titleLarge,
                        color = atm.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { onApplyVisualizerPreset(1.25f, 1.15f, 0.62f, 1.0f) }
                    ) {
                        Text("Reset", color = atm.primary)
                    }
                }

                // Quick Reactivity Presets
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Triple("Subtle", floatArrayOf(0.85f, 0.65f, 0.78f, 0.65f), Unit),
                        Triple("Balanced", floatArrayOf(1.25f, 1.15f, 0.62f, 1.0f), Unit),
                        Triple("Punchy", floatArrayOf(1.65f, 1.55f, 0.48f, 1.3f), Unit),
                        Triple("Club Live", floatArrayOf(2.15f, 1.85f, 0.34f, 1.65f), Unit)
                    ).forEach { (label, vals, _) ->
                        FilterChip(
                            selected = false,
                            onClick = { onApplyVisualizerPreset(vals[0], vals[1], vals[2], vals[3]) },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = atm.surfaceCard,
                                labelColor = atm.textPrimary
                            ),
                            border = BorderStroke(0.8.dp, atm.hairline)
                        )
                    }
                }

                VisualizerParamSlider(
                    label = "Sensitivity",
                    valueText = String.format(Locale.US, "%.2fx", visualizerSettings.sensitivity),
                    value = visualizerSettings.sensitivity,
                    range = 0.4f..2.5f,
                    onChange = onUpdateSensitivity
                )
                VisualizerParamSlider(
                    label = "Bounce",
                    valueText = String.format(Locale.US, "%.2fx", visualizerSettings.bounce),
                    value = visualizerSettings.bounce,
                    range = 0.2f..2.0f,
                    onChange = onUpdateBounce
                )
                VisualizerParamSlider(
                    label = "Damping",
                    valueText = "${(visualizerSettings.damping * 100).roundToInt()}%",
                    value = visualizerSettings.damping,
                    range = 0.15f..0.90f,
                    onChange = onUpdateDamping
                )
                VisualizerParamSlider(
                    label = "Glow Intensity",
                    valueText = String.format(Locale.US, "%.2fx", visualizerSettings.glow),
                    value = visualizerSettings.glow,
                    range = 0.2f..1.8f,
                    onChange = onUpdateGlow
                )
            }
        }
    }

    // Audio Info + Manual BPM/Mood Override Dialog
    if (showAudioInfoDialog) {
        var manualBpm by remember(track.fingerprint) { mutableStateOf((track.bpm ?: 120).toString()) }
        var manualEnergy by remember(track.fingerprint) { mutableFloatStateOf(track.energy ?: 0.5f) }
        var manualMood by remember(track.fingerprint) { mutableStateOf(track.moodTag.takeIf { it != MoodTag.UNANALYZED } ?: MoodTag.WARM) }

        AlertDialog(
            onDismissRequest = { showAudioInfoDialog = false },
            containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill,
            title = { Text("Playback Quality & Details", color = atm.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val isOnline = activeOnlineStream != null
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = atm.surfaceCard.copy(alpha = 0.72f),
                        border = BorderStroke(0.8.dp, atm.hairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                "Actual Stream Information",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = atm.primary
                            )
                            Text("Video resolution: ${activeQualityInfo.videoResolutionLabel}", style = MaterialTheme.typography.bodySmall, color = atm.textPrimary)
                            Text("Audio codec: ${activeQualityInfo.audioCodecLabel} · ${activeQualityInfo.fidelityLabel}", style = MaterialTheme.typography.bodySmall, color = atm.textPrimary)
                            Text("Audio bitrate: ${activeQualityInfo.audioBitrateLabel}", style = MaterialTheme.typography.bodySmall, color = atm.textSecondary)
                            Text("Sample rate: ${activeQualityInfo.sampleRateLabel}", style = MaterialTheme.typography.bodySmall, color = atm.textSecondary)
                            Text("Channels: ${activeQualityInfo.channelConfigLabel}", style = MaterialTheme.typography.bodySmall, color = atm.textSecondary)
                            Text(
                                "Mode: ${activeQualityInfo.deliveryModeLabel.ifBlank { if (isOnline) "Online" else "Local File" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = atm.textSecondary
                            )
                            if (isOnline) {
                                Text(
                                    "Selected: Video ${activeQualityInfo.selectedVideoQuality.label} · Audio ${activeQualityInfo.selectedAudioQuality.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = atm.primary
                                )
                            }
                            androidx.compose.material3.HorizontalDivider(
                                modifier = Modifier.padding(vertical = 2.dp),
                                color = atm.hairline
                            )
                            Text(
                                "Buffer: ${activeQualityInfo.bufferLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = atm.textPrimary
                            )
                            if (!activeQualityInfo.isLocalFile && !activeQualityInfo.isYouTubeIframe) {
                                LinearProgressIndicator(
                                    progress = { (activeQualityInfo.bufferedPercent / 100f).coerceIn(0f, 1f) },
                                    color = atm.primary,
                                    trackColor = Color.White.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape)
                                )
                            }
                            Text(
                                "Network / Cache: ${activeQualityInfo.networkAndCacheLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = atm.textSecondary
                            )
                            if (activeQualityInfo.isActualDecoderInfo) {
                                Text(
                                    "Reported directly by Media3 decoder.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = atm.textTertiary
                                )
                            }
                        }
                    }
                    if (!isOnline) {
                        Text("Format: ${track.formatBadge} (${track.mimeType})", style = MaterialTheme.typography.bodyMedium, color = atm.textSecondary)
                        Text("File Size: ${TrackUtils.formatFileSize(track.sizeBytes)} · Plays: ${track.playCount}", style = MaterialTheme.typography.bodyMedium, color = atm.textSecondary)
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = manualBpm,
                            onValueChange = { manualBpm = it.filter { ch -> ch.isDigit() }.take(3) },
                            label = { Text("Manual BPM override") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Energy: ${(manualEnergy * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = atm.primary)
                        Slider(value = manualEnergy, onValueChange = { manualEnergy = it }, valueRange = 0.05f..1f)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MoodTag.entries.filter { it != MoodTag.UNANALYZED }.forEach { m ->
                                FilterChip(
                                    selected = manualMood == m,
                                    onClick = { manualMood = m },
                                    label = { Text(m.displayName, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = atm.primary.copy(alpha = 0.25f))
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (activeOnlineStream == null) {
                    Button(
                        onClick = {
                            val bpmVal = manualBpm.toIntOrNull()?.coerceIn(40, 240) ?: 120
                            onSaveManualAnalysis(bpmVal, manualEnergy, manualMood)
                            showAudioInfoDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = atm.primary, contentColor = Color(0xFF04080C))
                    ) { Text("Save Tag") }
                } else {
                    TextButton(onClick = { showAudioInfoDialog = false }) { Text("Close", color = atm.primary) }
                }
            },
            dismissButton = {
                if (activeOnlineStream == null) {
                    TextButton(onClick = { showAudioInfoDialog = false }) { Text("Close") }
                }
            }
        )
    }

    if (showQuickActionsDialog) {
        val allOptions = remember {
            listOf(
                "FAVORITE" to "Favorite",
                "LYRICS" to "Lyrics",
                "DISLIKE" to "Not interested",
                "EQUALIZER" to "Equalizer",
                "SLEEP" to "Sleep timer",
                "VIDEO" to "Video / Audio toggle",
                "INFO" to "Stream Info"
            )
        }
        val selected = remember(portraitQuickActionsCsv) {
            portraitQuickActionsCsv.split(',')
                .map { it.trim().uppercase(java.util.Locale.ROOT) }
                .filter { it.isNotEmpty() }
                .toMutableSet()
        }
        AlertDialog(
            onDismissRequest = { showQuickActionsDialog = false },
            containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill,
            title = { Text("Quick Action Buttons", color = atm.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Choose which buttons appear in portrait Now Playing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = atm.textSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    allOptions.forEach { (id, label) ->
                        var checked by remember(id, portraitQuickActionsCsv) { mutableStateOf(id in selected) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    checked = !checked
                                    val nextList = allOptions.map { it.first }.filter { key ->
                                        if (key == id) checked else key in portraitQuickActionsCsv.split(',').map { it.trim().uppercase(java.util.Locale.ROOT) }
                                    }
                                    onUpdatePortraitQuickActionsCsv(nextList.joinToString(","))
                                }
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(label, color = atm.textPrimary, modifier = Modifier.weight(1f))
                            androidx.compose.material3.Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    checked = isChecked
                                    val nextList = allOptions.map { it.first }.filter { key ->
                                        if (key == id) isChecked else key in portraitQuickActionsCsv.split(',').map { it.trim().uppercase(java.util.Locale.ROOT) }
                                    }
                                    onUpdatePortraitQuickActionsCsv(nextList.joinToString(","))
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQuickActionsDialog = false }) {
                    Text("Done", color = atm.primary)
                }
            }
        )
    }

    if (showSleepTimerDialog) {
        AlertDialog(
            onDismissRequest = { showSleepTimerDialog = false },
            containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill,
            title = { Text("Sleep Timer", color = atm.textPrimary) },
            text = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(10, 20, 30, 45, 60).forEach { mins ->
                        OutlinedButton(onClick = {
                            onSetSleepTimer(mins)
                            showSleepTimerDialog = false
                        }) { Text("$mins min") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSetSleepTimer(null)
                    showSleepTimerDialog = false
                }) { Text("Turn Off", color = atm.primary) }
            },
            dismissButton = {
                TextButton(onClick = { showSleepTimerDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showLyricsEditor) {
        var editorText by remember(track.fingerprint, lyricsEntity?.rawLrc) { mutableStateOf(lyricsEntity?.rawLrc.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showLyricsEditor = false },
            containerColor = com.example.ui.theme.LocalGlassTokens.current.modalFill,
            title = { Text("Edit / Paste .lrc Lyrics", color = atm.textPrimary) },
            text = {
                OutlinedTextField(
                    value = editorText,
                    onValueChange = { editorText = it },
                    placeholder = { Text("[00:12.50] Paste timestamped .lrc lines or plain lyrics…") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveLyrics(editorText)
                        showLyricsEditor = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = atm.primary, contentColor = Color(0xFF04080C))
                ) { Text("Save Lyrics") }
            },
            dismissButton = {
                TextButton(onClick = { showLyricsEditor = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun VisualizerParamSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = atm.textPrimary, modifier = Modifier.weight(1f))
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = atm.primary)
        }
        GalaSlider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            activeColor = atm.primary,
            inactiveColor = atm.surfaceCard
        )
    }
}

@Composable
private fun SynchronizedLyricsPanel(
    track: TrackEntity,
    lyricsEntity: LyricsEntity?,
    lyricsFetchState: LyricsFetchState,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    onImportLrc: () -> Unit,
    onEditClick: () -> Unit,
    onNudgeOffset: (Long) -> Unit,
    onFetchOnlineLyrics: (Boolean) -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    val scope = rememberCoroutineScope()
    val parsed = remember(lyricsEntity?.rawLrc) {
        LrcParser.parse(lyricsEntity?.rawLrc.orEmpty())
    }
    val lines = parsed.first
    val totalOffset = (lyricsEntity?.offsetMs ?: 0L) + parsed.second
    val isSynced = remember(lines) { LrcParser.isSynced(lines) }
    val activeIdx = remember(lines, positionMs, totalOffset) {
        LrcParser.findActiveIndex(lines, positionMs, totalOffset)
    }
    val listState = rememberLazyListState()
    var autoFollow by remember(track.fingerprint) { mutableStateOf(true) }
    var lastProgrammaticScroll by remember(track.fingerprint) { mutableStateOf(false) }

    // Auto-fetch online lyrics once per track when no local lyrics are saved and no attempt is already cached/failed
    LaunchedEffect(track.fingerprint) {
        if (lyricsEntity == null && lyricsFetchState is LyricsFetchState.Idle) {
            onFetchOnlineLyrics(true)
        }
    }

    // Pause auto-scroll when the user manually scrolls through lyrics
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && !lastProgrammaticScroll && isSynced) {
            autoFollow = false
        }
        if (!listState.isScrollInProgress) {
            lastProgrammaticScroll = false
        }
    }

    LaunchedEffect(activeIdx, autoFollow) {
        if (activeIdx >= 0 && autoFollow && isSynced) {
            lastProgrammaticScroll = true
            listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
        }
    }

    val isSearching = lyricsFetchState is LyricsFetchState.Searching
    val sourceBadge = when (lyricsEntity?.source) {
        LyricsSource.ONLINE.name -> "LRCLIB"
        LyricsSource.SIDECAR.name -> ".lrc"
        LyricsSource.IMPORTED.name -> "Imported"
        LyricsSource.MANUAL.name -> "Manual"
        LyricsSource.EMBEDDED.name -> "Embedded"
        else -> null
    }
    val headerLabel = when {
        isSearching -> "Searching LRCLIB…"
        isSynced && sourceBadge != null -> "Synced · $sourceBadge · ${TrackUtils.formatOffset(totalOffset)}"
        isSynced -> "Synced · ${TrackUtils.formatOffset(totalOffset)}"
        lines.isNotEmpty() && sourceBadge != null -> "Plain · $sourceBadge"
        lines.isNotEmpty() -> "Plain lyrics"
        else -> "No lyrics yet"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = headerLabel,
                style = MaterialTheme.typography.labelMedium,
                color = atm.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isSynced) {
                TextButton(
                    onClick = { onNudgeOffset(-500L) },
                    modifier = Modifier.testTag("lyrics_offset_minus")
                ) { Text("-0.5s", style = MaterialTheme.typography.labelSmall) }
                TextButton(
                    onClick = { onNudgeOffset(500L) },
                    modifier = Modifier.testTag("lyrics_offset_plus")
                ) { Text("+0.5s", style = MaterialTheme.typography.labelSmall) }
            }
            IconButton(
                onClick = { onFetchOnlineLyrics(false) },
                enabled = !isSearching,
                modifier = Modifier.testTag("lyrics_auto_fetch_icon")
            ) {
                if (isSearching) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = atm.primary
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.CloudDownload,
                        contentDescription = "Auto-fetch lyrics online",
                        tint = atm.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            IconButton(
                onClick = onImportLrc,
                modifier = Modifier.testTag("lyrics_import_icon")
            ) {
                Icon(Icons.Rounded.FileOpen, contentDescription = "Import .lrc file", tint = atm.textSecondary, modifier = Modifier.size(20.dp))
            }
            IconButton(
                onClick = onEditClick,
                modifier = Modifier.testTag("lyrics_edit_icon")
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = "Edit lyrics", tint = atm.textSecondary, modifier = Modifier.size(20.dp))
            }
        }

        if (lines.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (isSearching) {
                    CircularProgressIndicator(
                        color = atm.primary,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(38.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Looking up synced lyrics…",
                        style = MaterialTheme.typography.titleMedium,
                        color = atm.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Checking LRCLIB for \"${track.title}\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = atm.textSecondary,
                        textAlign = TextAlign.Center
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = null,
                        tint = atm.primary.copy(alpha = 0.72f),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    val emptyTitle = when (lyricsFetchState) {
                        is LyricsFetchState.NotFound -> "No online match for \"${track.title}\""
                        is LyricsFetchState.Error -> "Couldn't load lyrics online"
                        else -> "No lyrics saved for \"${track.title}\""
                    }
                    val emptySubtitle = when (lyricsFetchState) {
                        is LyricsFetchState.Error -> lyricsFetchState.message
                        is LyricsFetchState.NotFound -> "Try again, import a companion .lrc file, or paste lyrics manually. Saved lyrics back up to Google Drive."
                        else -> "Fetch synced lyrics automatically from LRCLIB, import a .lrc file, or paste lyrics manually."
                    }
                    Text(
                        text = emptyTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = atm.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = emptySubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = atm.textSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = { onFetchOnlineLyrics(false) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = atm.primary,
                            contentColor = atm.onPrimary
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("lyrics_auto_fetch_button")
                    ) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Auto-fetch Lyrics")
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onImportLrc,
                            border = if (atm.isBorderless) null else BorderStroke(0.8.dp, atm.hairline),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (atm.isBorderless) atm.surfaceCard else Color.Transparent,
                                contentColor = atm.textPrimary
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("lyrics_import_button")
                        ) { Text("Import .lrc") }
                        OutlinedButton(
                            onClick = onEditClick,
                            border = if (atm.isBorderless) null else BorderStroke(0.8.dp, atm.hairline),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (atm.isBorderless) atm.surfaceCard else Color.Transparent,
                                contentColor = atm.textPrimary
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("lyrics_edit_button")
                        ) { Text("Paste / Edit") }
                    }
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0.0f to Color.Transparent,
                                    0.09f to Color.Black,
                                    0.90f to Color.Black,
                                    1.0f to Color.Transparent
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        },
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 48.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    itemsIndexed(
                        items = lines,
                        key = { idx, line -> "${idx}_${line.timeMs}" }
                    ) { idx, line ->
                        val isActive = isSynced && idx == activeIdx
                        val distance = if (activeIdx >= 0 && isSynced) abs(idx - activeIdx) else 1
                        val targetAlpha = when {
                            !isSynced -> 0.88f
                            isActive -> 1f
                            distance == 1 -> 0.56f
                            distance == 2 -> 0.36f
                            else -> 0.24f
                        }
                        val targetColor = if (isActive) {
                            atm.primary
                        } else {
                            atm.textPrimary.copy(alpha = targetAlpha)
                        }
                        val textColor by animateColorAsState(
                            targetValue = targetColor,
                            animationSpec = tween(240),
                            label = "lyricColor"
                        )
                        val scale by animateFloatAsState(
                            targetValue = if (isActive) 1.0f else 0.93f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            label = "lyricScale"
                        )
                        Text(
                            text = line.text,
                            fontFamily = OutfitFontFamily,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            fontSize = if (isSynced) 24.sp else 19.sp,
                            lineHeight = if (isSynced) 32.sp else 26.sp,
                            color = textColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                }
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = line.timeMs >= 0L) {
                                    autoFollow = true
                                    onSeek((line.timeMs + totalOffset).coerceAtLeast(0L))
                                }
                                .padding(vertical = 4.dp, horizontal = 4.dp)
                        )
                    }
                }

                // Floating Sync pill when user manually browses away from the active singing line
                androidx.compose.animation.AnimatedVisibility(
                    visible = isSynced && !autoFollow && activeIdx >= 0,
                    enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.9f),
                    exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.9f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 20.dp, bottom = 14.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = atm.primary,
                        contentColor = atm.onPrimary,
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                autoFollow = true
                                scope.launch {
                                    lastProgrammaticScroll = true
                                    listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
                                }
                            }
                            .testTag("lyrics_resync_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        ) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("Sync", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact, thin, hold-and-draggable Queue list matching the obsidian-cyan theme.
 * Long-press any track row to lift and drag it directly to a new position.
 */
@Composable
private fun QueuePanel(
    allTracks: List<TrackEntity>,
    currentTrackFingerprint: String,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onRemove: (Int) -> Unit,
    onMove: (Int, Int) -> Unit
) {
    val atm = LocalGalaAtmosphere.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val rowStepPx = with(density) { 52.dp.toPx() }

    val localItems = remember { mutableStateListOf<QueueRowItem>() }
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(allTracks) {
        if (draggingIndex == -1) {
            localItems.clear()
            allTracks.forEachIndexed { i, t ->
                localItems.add(QueueRowItem(uid = "${t.fingerprint}_$i", track = t))
            }
        }
    }

    if (localItems.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Queue is empty", style = MaterialTheme.typography.titleMedium, color = atm.textSecondary)
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "QUEUE · ${localItems.size}",
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 1.1.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = atm.primary,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Hold & drag to reorder",
                style = MaterialTheme.typography.labelSmall,
                color = atm.textTertiary
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            itemsIndexed(localItems, key = { _, item -> item.uid }) { idx, rowItem ->
                val item = rowItem.track
                val isCurrent = item.fingerprint == currentTrackFingerprint
                val isDragging = idx == draggingIndex
                val elevationScale by animateFloatAsState(
                    targetValue = if (isDragging) 1.03f else 1f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                    label = "queueDragScale"
                )
                val borderColor by animateColorAsState(
                    targetValue = when {
                        isDragging -> atm.primary
                        isCurrent -> atm.primary.copy(alpha = 0.65f)
                        else -> atm.hairline
                    },
                    label = "queueBorder"
                )
                val rowBg by animateColorAsState(
                    targetValue = when {
                        isDragging -> atm.surfaceElevated
                        isCurrent -> atm.primary.copy(alpha = 0.14f)
                        else -> atm.surfaceCard
                    },
                    label = "queueBg"
                )

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (isDragging) 12f else 0f)
                        .graphicsLayer {
                            translationY = if (isDragging) dragOffsetY else 0f
                            scaleX = elevationScale
                            scaleY = elevationScale
                            shadowElevation = if (isDragging) 18f else 0f
                        }
                        .pointerInput(rowItem.uid) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val found = localItems.indexOfFirst { it.uid == rowItem.uid }
                                    draggingIndex = found
                                    dragOffsetY = 0f
                                },
                                onDragEnd = {
                                    draggingIndex = -1
                                    dragOffsetY = 0f
                                },
                                onDragCancel = {
                                    draggingIndex = -1
                                    dragOffsetY = 0f
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    if (draggingIndex < 0) return@detectDragGesturesAfterLongPress
                                    dragOffsetY += dragAmount.y
                                    val steps = (dragOffsetY / rowStepPx).toInt()
                                    if (steps != 0) {
                                        val targetIdx = (draggingIndex + steps).coerceIn(0, localItems.lastIndex)
                                        if (targetIdx != draggingIndex) {
                                            val fromIdx = draggingIndex
                                            val moved = localItems.removeAt(fromIdx)
                                            localItems.add(targetIdx, moved)
                                            onMove(fromIdx, targetIdx)
                                            dragOffsetY -= (targetIdx - fromIdx) * rowStepPx
                                            draggingIndex = targetIdx
                                        }
                                    }
                                }
                            )
                        }
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onPlayTrack(item, localItems.map { it.track }) },
                    shape = RoundedCornerShape(10.dp),
                    color = rowBg,
                    border = BorderStroke(if (isDragging) 1.2.dp else 0.6.dp, borderColor)
                ) {
                    Row(
                        modifier = Modifier
                            .height(48.dp)
                            .padding(start = 8.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TrackArtwork(
                            albumId = item.albumId,
                            title = item.title,
                            cornerRadius = 7.dp,
                            fingerprint = item.fingerprint,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                                    fontSize = 13.sp
                                ),
                                color = if (isCurrent) atm.primary else atm.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.artist,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = atm.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.DragHandle,
                            contentDescription = "Hold to drag",
                            tint = if (isDragging) atm.primary else atm.textTertiary,
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .size(18.dp)
                        )
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable {
                                    val curIdx = localItems.indexOfFirst { it.uid == rowItem.uid }
                                    if (curIdx in localItems.indices) {
                                        localItems.removeAt(curIdx)
                                        onRemove(curIdx)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove from queue",
                                tint = atm.textTertiary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Applies a center-crop (RESIZE_MODE_ZOOM equivalent) matrix transform on a TextureView
 * so 16:9 / 9:16 video fills the rounded 1:1 container edge-to-edge with zero black bars.
 */
private fun applyTextureViewCenterCrop(
    textureView: android.view.TextureView,
    videoSize: androidx.media3.common.VideoSize
) {
    val viewW = textureView.width.toFloat()
    val viewH = textureView.height.toFloat()
    if (viewW <= 0f || viewH <= 0f) return
    if (videoSize.width <= 0 || videoSize.height <= 0) {
        textureView.setTransform(null)
        return
    }
    val par = videoSize.pixelWidthHeightRatio.takeIf { it > 0f } ?: 1f
    val videoRatio = (videoSize.width.toFloat() * par) / videoSize.height.toFloat()
    val viewRatio = viewW / viewH
    val scaleX: Float
    val scaleY: Float
    if (videoRatio > viewRatio) {
        scaleX = videoRatio / viewRatio
        scaleY = 1f
    } else {
        scaleX = 1f
        scaleY = viewRatio / videoRatio
    }
    val matrix = android.graphics.Matrix()
    matrix.setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
    textureView.setTransform(matrix)
}
