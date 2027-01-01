package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.CircleShape
import kotlin.math.roundToInt
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.TrackEntity
import com.example.model.AtmosphereMode
import com.example.model.VisualizerSettings
import com.example.model.VisualizerStyle
import androidx.compose.ui.res.painterResource
import com.example.R
import com.example.online.OnlineViewModel
import com.example.online.QueueSource
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.EnergyOriginMode
import com.example.ui.components.FloatingMiniPlayer
import com.example.ui.components.GalaEntrySplash
import com.example.ui.components.GalaMotion
import com.example.ui.components.LocalCustomAppLogo
import com.example.ui.components.LocalCustomTrackArtwork
import com.example.feedback.LocalUiFeedback
import com.example.ui.components.LandscapeFullscreenVideoControlsChrome
import com.example.ui.components.LocalThemeRippleController
import com.example.ui.components.OnlineMiniPlayerBar
import com.example.ui.components.ThemeEnergyBackdropCanvas
import com.example.ui.components.ThemeEnergyWaveOverlay
import com.example.ui.components.YouTubeIframeController
import com.example.ui.components.YouTubeIframePlayerView
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.example.online.ChosicPlaylistGenerator
import com.example.ui.components.rememberThemeRippleController
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.TextFields
import com.example.ui.screens.BrowserScreen
import com.example.ui.screens.EqualizerScreen
import com.example.ui.screens.FontSelectorScreen
import com.example.ui.screens.GlassStudioScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.NowPlayingOverlay
import com.example.ui.screens.PlaylistsScreen
import com.example.ui.screens.SettingsSyncScreen
import com.example.ui.screens.VideoPlayerScreen
import com.example.ui.theme.GalaTheme
import com.example.ui.theme.GlassWallpaperBackdrop
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.computeTargetAtmosphere
import com.example.ui.theme.FrostedGlassBackdropLayer
import com.example.ui.theme.LocalGlassBackdropState
import com.example.ui.theme.crystalGlassChrome
import com.example.ui.theme.crystalGlassRim
import com.example.ui.theme.glassBackdropSource
import com.example.ui.theme.rememberGlassBackdropState
import com.example.ui.easteregg.LocalSecretEggController
import com.example.ui.easteregg.PROTOCOL_69_SLIDES
import com.example.ui.easteregg.Protocol69BackdropImages
import com.example.ui.easteregg.SecretEggController
import com.example.ui.easteregg.SecretEggMode
import com.example.ui.easteregg.SecretEggOverlayHost
import com.example.ui.easteregg.protocol69SlideFor
import com.example.ui.easteregg.secretEggAtmosphereOverride
import com.example.ui.viewmodel.AppUpdateViewModel
import com.example.ui.viewmodel.BrowserViewModel
import com.example.ui.viewmodel.GalaViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class GalaDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("Home", Icons.Rounded.Home, Icons.Outlined.Home),
    LIBRARY("Library", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
    PLAYLISTS("Playlists", Icons.Rounded.QueueMusic, Icons.Outlined.QueueMusic),
    BROWSER("Browser", Icons.Rounded.Public, Icons.Outlined.Public),
    VIDEOS("Video Player", Icons.Rounded.VideoLibrary, Icons.Outlined.VideoLibrary)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalaApp(
    viewModel: GalaViewModel,
    incomingAudioUri: Uri? = null,
    onConsumeIncomingUri: () -> Unit = {},
    incomingSharedUrl: String? = null,
    onConsumeIncomingSharedUrl: () -> Unit = {},
    incomingNavDestination: String? = null,
    onConsumeIncomingNavDestination: () -> Unit = {}
) {
    val context = LocalContext.current
    val uiFeedback = remember(context) {
        (context.applicationContext as? com.example.GalaApplication)?.uiFeedback
    }
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val artColors by viewModel.extractedArtColors.collectAsStateWithLifecycle()
    val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
    val hiddenTracks by viewModel.hiddenTracks.collectAsStateWithLifecycle()
    val customAppLogoPath by viewModel.customAppLogoPath.collectAsStateWithLifecycle()
    val custom69Slides by viewModel.protocol69CustomSlides.collectAsStateWithLifecycle()
    val customTrackArtPaths by viewModel.customTrackArtPaths.collectAsStateWithLifecycle()
    val customTrackTitles by viewModel.customTrackTitles.collectAsStateWithLifecycle()
    val filteredTracks by viewModel.filteredSortedTracks.collectAsStateWithLifecycle()
    val currentTrack by viewModel.currentTrack.collectAsStateWithLifecycle()
    val activeOnlineStream by viewModel.activeOnlineStream.collectAsStateWithLifecycle()
    val activeQualityInfo by viewModel.activeQualityInfo.collectAsStateWithLifecycle()
    val videoSize by viewModel.videoSize.collectAsStateWithLifecycle()
    val hasRenderedFirstFrame by viewModel.hasRenderedFirstFrame.collectAsStateWithLifecycle()
    val isPlaybackBuffering by viewModel.isPlaybackBuffering.collectAsStateWithLifecycle()
    val positionMsFlow = remember(context) {
        (context.applicationContext as? com.example.GalaApplication)?.playbackClient?.positionMsFlow
    }
    val positionMsProvider: () -> Long = remember(positionMsFlow, viewModel) {
        if (positionMsFlow != null) {
            { positionMsFlow.value }
        } else {
            { viewModel.playbackSnapshot.value.positionMs }
        }
    }
    // Root GalaApp ignores 120ms positionMs ticks so BrowserScreen and other screens do not recompose 8x/sec.
    // Live position consumers (mini players, NowPlayingOverlay, SecretEgg, Browser docked bar) subscribe locally.
    val playbackSnapshot by remember(viewModel) {
        viewModel.playbackSnapshot.distinctUntilChanged { old, new ->
            old.copy(positionMs = 0L) == new.copy(positionMs = 0L)
        }
    }.collectAsStateWithLifecycle(initialValue = com.example.model.PlaybackSnapshot())
    val currentLyrics by viewModel.currentLyrics.collectAsStateWithLifecycle()
    val lyricsFetchState by viewModel.lyricsFetchState.collectAsStateWithLifecycle()
    val queueTracks by viewModel.queueTracks.collectAsStateWithLifecycle()
    val allTracksByBpm by viewModel.allTracksByBpm.collectAsStateWithLifecycle()
    val playlists by viewModel.allPlaylists.collectAsStateWithLifecycle()
    val eqPresets by viewModel.eqPresets.collectAsStateWithLifecycle()
    val eqHardware by viewModel.eqHardwareState.collectAsStateWithLifecycle()
    val draftBands by viewModel.draftBandLevels.collectAsStateWithLifecycle()
    val draftBass by viewModel.draftBassBoost.collectAsStateWithLifecycle()
    val draftVirt by viewModel.draftVirtualizer.collectAsStateWithLifecycle()
    val draftReverb by viewModel.draftReverb.collectAsStateWithLifecycle()
    val analysisProgress by viewModel.analysisProgress.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val bpmRange by viewModel.bpmFilterRange.collectAsStateWithLifecycle()
    val selectedHomeMood by viewModel.selectedHomeMood.collectAsStateWithLifecycle()
    val galaPreferState by viewModel.galaPreferState.collectAsStateWithLifecycle()
    var askedPermissionOnce by rememberSaveable { mutableStateOf(false) }

    var showSplash by rememberSaveable { mutableStateOf(true) }
    var destination by rememberSaveable { mutableStateOf(GalaDestination.HOME) }
    var isVideoFullscreenOpen by remember { mutableStateOf(false) }
    val visibleDestinations = remember(preferences.offlineMode) {
        if (preferences.offlineMode) {
            listOf(
                GalaDestination.HOME,
                GalaDestination.LIBRARY,
                GalaDestination.PLAYLISTS,
                GalaDestination.VIDEOS
            )
        } else {
            listOf(
                GalaDestination.HOME,
                GalaDestination.LIBRARY,
                GalaDestination.PLAYLISTS,
                GalaDestination.BROWSER
            )
        }
    }
    var showStudioOverlay by rememberSaveable { mutableStateOf(false) }
    var showMusicTasteOverlay by rememberSaveable { mutableStateOf(false) }
    var showPerfDiagnosticsOverlay by rememberSaveable { mutableStateOf(false) }
    var showFontSelectorOverlay by rememberSaveable { mutableStateOf(false) }
    var showGlassStudioOverlay by rememberSaveable { mutableStateOf(false) }
    var showEqualizerOverlay by rememberSaveable { mutableStateOf(false) }
    var isNowPlayingExpanded by rememberSaveable { mutableStateOf(false) }
    var homeFontPreviewId by remember { mutableStateOf<String?>(null) }
    var homeFontPreviewScope by remember { mutableStateOf<com.example.ui.theme.FontScope?>(null) }
    var homeFontPreviewWeight by remember { mutableStateOf<com.example.ui.theme.TextWeightLevel?>(null) }
    val customFonts by viewModel.customFonts.collectAsStateWithLifecycle()
    var trackForMenu by remember { mutableStateOf<TrackEntity?>(null) }
    var menuOpenedFromLibrary by remember { mutableStateOf(false) }
    var trackForRename by remember { mutableStateOf<TrackEntity?>(null) }
    var pendingCoverTrackFp by remember { mutableStateOf<String?>(null) }
    var trackForPlaylistAdd by remember { mutableStateOf<TrackEntity?>(null) }

    val appUpdateViewModel: AppUpdateViewModel = viewModel()
    val onlineViewModel: OnlineViewModel = viewModel()
    val browserViewModel: BrowserViewModel = viewModel()
    LaunchedEffect(preferences.offlineMode) {
        onlineViewModel.setOfflineMode(preferences.offlineMode)
        if (preferences.offlineMode && destination == GalaDestination.BROWSER) {
            destination = GalaDestination.VIDEOS
        } else if (!preferences.offlineMode && destination == GalaDestination.VIDEOS && !isVideoFullscreenOpen) {
            destination = GalaDestination.BROWSER
        }
    }
    val updateState by appUpdateViewModel.uiState.collectAsStateWithLifecycle()
    val showUpdateDialog by appUpdateViewModel.showDialog.collectAsStateWithLifecycle()
    val onlineUiState by onlineViewModel.uiState.collectAsStateWithLifecycle()
    val upNextState by onlineViewModel.upNextState.collectAsStateWithLifecycle()
    val queueSource by onlineViewModel.activeQueueSource.collectAsStateWithLifecycle()
    val asQueueState by onlineViewModel.asQueueState.collectAsStateWithLifecycle()
    val queuePreloadProgress by onlineViewModel.queuePreloadProgress.collectAsStateWithLifecycle()
    LaunchedEffect(preferences.playlistPreloadFullCount) {
        onlineViewModel.setQueuePreloadCount(preferences.playlistPreloadFullCount)
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val playLocalTrack: (TrackEntity, List<TrackEntity>) -> Unit = remember(viewModel, onlineViewModel) {
        { track, list ->
            onlineViewModel.cancelPendingPlaybackResolve()
            onlineViewModel.clearActiveOnlineMarker()
            viewModel.playTrackFromList(track, list)
        }
    }
    val applyOfflineMode: (Boolean) -> Unit = remember(viewModel, onlineViewModel) {
        { nextOffline ->
            onlineViewModel.setOfflineMode(nextOffline)
            if (nextOffline) {
                onlineViewModel.clearActiveOnlineMarker()
                viewModel.clearOnlineStream()
            }
            viewModel.setOfflineMode(nextOffline)
        }
    }

    // Display model so NowPlayingOverlay stays open and fluid for both local and online tracks
    val nowPlayingDisplayTrack = remember(currentTrack, activeOnlineStream, onlineUiState.likedUrls) {
        val s = activeOnlineStream
        if (s != null) {
            val likedKey = s.sourcePageUrl.ifBlank { s.streamUrl }
            TrackEntity(
                fingerprint = "online:${s.sourcePageUrl.ifBlank { s.streamUrl.hashCode().toString() }}",
                contentUri = s.streamUrl,
                title = s.title.ifBlank { "Online Track" },
                artist = s.artist.ifBlank { s.providerLabel },
                album = s.providerLabel,
                albumId = -1L,
                durationMs = (s.durationSeconds * 1000L).coerceAtLeast(1L),
                sizeBytes = 0L,
                dateAddedMs = 0L,
                mimeType = s.mimeType,
                formatBadge = s.formatName,
                bitrateBps = s.bitrateKbps * 1000,
                isFavorite = likedKey in onlineUiState.likedUrls
            )
        } else {
            currentTrack
        }
    }

    // Auto-populate Up Next queue (SoundCloud related items for SC tracks, or radio search)
    LaunchedEffect(
        currentTrack?.fingerprint,
        activeOnlineStream?.sourcePageUrl,
        preferences.offlineMode
    ) {
        if (preferences.offlineMode) {
            onlineViewModel.cancelUpNextForOffline()
            return@LaunchedEffect
        }
        val activeStream = activeOnlineStream
        val seedTitle = activeStream?.title ?: currentTrack?.title ?: return@LaunchedEffect
        val seedArtist = activeStream?.artist ?: currentTrack?.artist.orEmpty()
        val seedUrl = activeStream?.sourcePageUrl.orEmpty()
        if (seedTitle.isNotBlank()) {
            onlineViewModel.loadUpNextForSong(
                title = seedTitle,
                artist = seedArtist,
                sourcePageUrl = seedUrl
            )
        }
    }

    // Active YouTube IFrame player handle bridged to GalaViewModel transport controls
    val activeYtControllerRef = remember { mutableStateOf<YouTubeIframeController?>(null) }
    var ytVideoSlotRect by remember { mutableStateOf<Rect?>(null) }
    var isYtVideoSlotVisible by remember { mutableStateOf(false) }
    var isYtVideoFullscreen by remember { mutableStateOf(false) }
    var exitYtFullscreenTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(isNowPlayingExpanded) {
        if (!isNowPlayingExpanded) {
            isYtVideoFullscreen = false
        }
    }

    // Keep CPU, Wi-Fi, and process alive in the background while YouTube IFrame plays/buffers
    // by promoting GalaPlaybackService into a real foreground service with a transport notification.
    val ytBgContext = LocalContext.current.applicationContext
    val galaAppInstance = ytBgContext as? com.example.GalaApplication
    val isYtIframeStream = activeOnlineStream?.isYouTubeIframe == true
    val ytNotifTitle = activeOnlineStream?.title.orEmpty()
    val ytNotifArtist = activeOnlineStream?.artist.orEmpty()
    val ytNotifArtworkUrl = activeOnlineStream?.thumbnailUrl.orEmpty()
    val isYtIframePlayingOrBuffering = isYtIframeStream && (playbackSnapshot.isPlaying || isPlaybackBuffering)
    var wasYtIframeActive by remember { mutableStateOf(false) }
    LaunchedEffect(ytBgContext, isYtIframeStream, ytNotifTitle, ytNotifArtist, ytNotifArtworkUrl, isYtIframePlayingOrBuffering) {
        if (isYtIframeStream) {
            wasYtIframeActive = true
            val intent = android.content.Intent(ytBgContext, com.example.playback.GalaPlaybackService::class.java).apply {
                action = com.example.playback.GalaPlaybackService.ACTION_SYNC_EXTERNAL
                putExtra(com.example.playback.GalaPlaybackService.EXTRA_EXT_TITLE, ytNotifTitle)
                putExtra(com.example.playback.GalaPlaybackService.EXTRA_EXT_ARTIST, ytNotifArtist)
                putExtra(com.example.playback.GalaPlaybackService.EXTRA_EXT_ARTWORK_URL, ytNotifArtworkUrl)
                putExtra(com.example.playback.GalaPlaybackService.EXTRA_EXT_PLAYING, isYtIframePlayingOrBuffering)
            }
            runCatching {
                if (isYtIframePlayingOrBuffering) {
                    androidx.core.content.ContextCompat.startForegroundService(ytBgContext, intent)
                } else {
                    ytBgContext.startService(intent)
                }
            }
        } else if (wasYtIframeActive) {
            wasYtIframeActive = false
            val stopIntent = android.content.Intent(ytBgContext, com.example.playback.GalaPlaybackService::class.java).apply {
                action = com.example.playback.GalaPlaybackService.ACTION_STOP_EXTERNAL
            }
            runCatching { ytBgContext.startService(stopIntent) }
        }
    }
    DisposableEffect(ytBgContext) {
        onDispose {
            val stopIntent = android.content.Intent(ytBgContext, com.example.playback.GalaPlaybackService::class.java).apply {
                action = com.example.playback.GalaPlaybackService.ACTION_STOP_EXTERNAL
            }
            runCatching { ytBgContext.startService(stopIntent) }
        }
    }

    // Shared background-safe auto-advance helper: holds a short CPU wake lock during the async
    // resolve gap, checks live offlineMode (never stale closure), and directly loads the next
    // YouTube IFrame video without waiting for a Compose frame while the screen is off.
    val latestOfflineMode by androidx.compose.runtime.rememberUpdatedState(preferences.offlineMode)
    val advanceOnlineTrack: () -> Unit = remember(viewModel, onlineViewModel, ytBgContext) {
        {
            if (!latestOfflineMode && !viewModel.preferences.value.offlineMode) {
                val transitionLock = runCatching {
                    val pm = ytBgContext.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
                    pm?.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "GalaPlayer:OnlineAdvance")?.apply {
                        setReferenceCounted(false)
                        acquire(30_000L)
                    }
                }.getOrNull()
                val cur = viewModel.activeOnlineStream.value
                val started = try {
                    onlineViewModel.skipInUpNext(
                        forward = true,
                        currentTitle = cur?.title,
                        currentArtist = cur?.artist,
                        userInitiatedSkip = false
                    ) { nextStream ->
                        try {
                            if (!latestOfflineMode && !viewModel.preferences.value.offlineMode && viewModel.activeOnlineStream.value != null) {
                                viewModel.playOnlineStream(nextStream)
                                if (nextStream.isYouTubeIframe && nextStream.youtubeVideoId.isNotBlank()) {
                                    activeYtControllerRef.value?.loadVideo(nextStream.youtubeVideoId, 0f)
                                }
                            }
                        } finally {
                            runCatching {
                                if (transitionLock?.isHeld == true) transitionLock.release()
                            }
                        }
                    }
                } catch (_: Throwable) {
                    false
                }
                if (!started) {
                    viewModel.resetAutoAdvanceGuard()
                    runCatching {
                        if (transitionLock?.isHeld == true) transitionLock.release()
                    }
                }
            }
        }
    }

    LaunchedEffect(galaAppInstance, advanceOnlineTrack) {
        val app = galaAppInstance ?: return@LaunchedEffect
        app.externalPlaybackActions.collect { action ->
            when (action) {
                com.example.playback.GalaPlaybackService.ACTION_EXT_TOGGLE_PLAY -> {
                    viewModel.togglePlayPause()
                }
                com.example.playback.GalaPlaybackService.ACTION_EXT_PAUSE -> {
                    viewModel.pausePlayback()
                }
                com.example.playback.GalaPlaybackService.ACTION_EXT_PLAY -> {
                    viewModel.resumeExternalPlayback()
                }
                com.example.playback.GalaPlaybackService.ACTION_EXT_NEXT -> {
                    advanceOnlineTrack()
                }
                com.example.playback.GalaPlaybackService.ACTION_EXT_PREV -> {
                    if (!latestOfflineMode && !viewModel.preferences.value.offlineMode) {
                        val cur = viewModel.activeOnlineStream.value
                        onlineViewModel.skipInUpNext(
                            forward = false,
                            currentTitle = cur?.title,
                            currentArtist = cur?.artist,
                            userInitiatedSkip = true
                        ) { prevStream ->
                            viewModel.playOnlineStream(prevStream)
                            if (prevStream.isYouTubeIframe && prevStream.youtubeVideoId.isNotBlank()) {
                                activeYtControllerRef.value?.loadVideo(prevStream.youtubeVideoId, 0f)
                            }
                        }
                    }
                }
                com.example.playback.GalaPlaybackService.ACTION_EXT_SEEK_FORWARD_10S -> {
                    val snap = viewModel.playbackSnapshot.value
                    val dur = snap.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                    viewModel.seekTo((snap.positionMs + 10_000L).coerceAtMost(dur))
                }
                com.example.playback.GalaPlaybackService.ACTION_EXT_SEEK_BACK_10S -> {
                    val snap = viewModel.playbackSnapshot.value
                    viewModel.seekTo((snap.positionMs - 10_000L).coerceAtLeast(0L))
                }
            }
        }
    }

    // Auto-advance to the next suggestion when an online stream finishes
    DisposableEffect(viewModel, onlineViewModel, advanceOnlineTrack) {
        viewModel.setOnOnlineTrackEnded {
            advanceOnlineTrack()
        }
        viewModel.setOnOnlineStreamAuthExpired { expiredStream, positionMs ->
            if (!latestOfflineMode && !viewModel.preferences.value.offlineMode) {
                onlineViewModel.reResolveExpiredStream(expiredStream, positionMs) { freshStream, resumePos ->
                    viewModel.playOnlineStream(
                        stream = freshStream,
                        seekPositionMs = resumePos,
                        isRetry = true
                    )
                }
            }
        }
        viewModel.setOnExternalPlayPause { shouldPlay ->
            val ctrl = activeYtControllerRef.value
            if (shouldPlay) ctrl?.play() else ctrl?.pause()
        }
        viewModel.setOnExternalSeekTo { positionMs ->
            activeYtControllerRef.value?.seekTo((positionMs / 1000f).coerceAtLeast(0f))
        }
        onDispose {
            viewModel.setOnOnlineTrackEnded(null)
            viewModel.setOnOnlineStreamAuthExpired(null)
            viewModel.setOnExternalPlayPause(null)
            viewModel.setOnExternalSeekTo(null)
        }
    }

    // Audio read permission launcher
    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else Manifest.permission.READ_EXTERNAL_STORAGE

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { }
    )

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                viewModel.scanDeviceMusic()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            } else {
                // Users can always pick files via zero-permission SAF
                viewModel.scanDeviceMusic()
            }
        }
    )

    val requestScanDevice = {
        val granted = ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        if (granted) viewModel.scanDeviceMusic()
        else audioPermissionLauncher.launch(audioPermission)
    }

    // Zero-permission SAF Audio File Picker
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris -> if (uris.isNotEmpty()) viewModel.importAudioFiles(uris) }
    )

    // .lrc Lyrics File Picker
    val lrcPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri -> uri?.let { viewModel.importLrcUriForCurrent(it) } }
    )

    // Zero-permission Android Photo Pickers for in-app logo & Library song cover art
    val customAppLogoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> uri?.let { viewModel.setCustomAppLogo(it) } }
    )
    val customTrackCoverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            val fp = pendingCoverTrackFp
            pendingCoverTrackFp = null
            if (uri != null && fp != null) {
                viewModel.setCustomTrackArtwork(fp, uri)
            }
        }
    )
    val protocol69PhotosPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                viewModel.addProtocol69Backdrops(uris)
            }
        }
    )

    LaunchedEffect(Unit) {
        viewModel.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }
    LaunchedEffect(playbackSnapshot.playbackError) {
        playbackSnapshot.playbackError?.let { err ->
            snackbarHostState.showSnackbar(err)
            viewModel.clearPlaybackError()
        }
    }
    // Auto-scan phone storage once splash finishes (no preloaded test tracks)
    LaunchedEffect(showSplash) {
        if (!showSplash) {
            appUpdateViewModel.checkOnLaunchIfNeeded(isOfflineMode = preferences.offlineMode)
            val granted = ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.registerMediaStoreObserver()
                viewModel.syncRefreshLibrary(showToast = allTracks.isEmpty())
            } else if (!askedPermissionOnce) {
                askedPermissionOnce = true
                audioPermissionLauncher.launch(audioPermission)
            }
        }
    }
    // Silent auto-rescan & resume installer handoff on foreground; auto-switch Video mode to
    // audio-only when backgrounded or locked (skipping rotation/config changes).
    var lastBackgroundAudioSwitchUrl by remember { mutableStateOf("") }
    var offlineCacheUsedBytes by remember { mutableLongStateOf(0L) }
    LaunchedEffect(showStudioOverlay, preferences.offlineMediaCacheMaxMb) {
        if (showStudioOverlay) {
            offlineCacheUsedBytes = withContext(Dispatchers.IO) {
                galaAppInstance?.mediaCache?.cacheSizeBytes() ?: 0L
            }
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    lastBackgroundAudioSwitchUrl = ""
                    appUpdateViewModel.onHostResumed(context)
                    if (ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED) {
                        viewModel.registerMediaStoreObserver()
                        viewModel.syncRefreshLibrary(showToast = false)
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    val isConfigChange = (context as? android.app.Activity)?.isChangingConfigurations == true
                    val curStream = viewModel.activeOnlineStream.value
                    val isActivelyPlaying = viewModel.playbackSnapshot.value.isPlaying
                    val streamKey = curStream?.sourcePageUrl?.ifBlank { curStream.streamUrl }.orEmpty()
                    if (!isConfigChange &&
                        !latestOfflineMode &&
                        !viewModel.preferences.value.offlineMode &&
                        curStream != null &&
                        curStream.hasVideo &&
                        !curStream.isYouTubeIframe &&
                        isActivelyPlaying &&
                        streamKey.isNotBlank() &&
                        lastBackgroundAudioSwitchUrl != streamKey
                    ) {
                        lastBackgroundAudioSwitchUrl = streamKey
                        val resumePosMs = positionMsProvider().coerceAtLeast(0L)
                        onlineViewModel.fallbackToSoundCloudAudio(
                            stream = curStream,
                            positionMs = resumePosMs,
                            reasonLabel = "Audio mode · Background"
                        ) { audioStream, resumePos ->
                            if (!latestOfflineMode && !viewModel.preferences.value.offlineMode && viewModel.activeOnlineStream.value != null) {
                                viewModel.playOnlineStream(
                                    stream = audioStream,
                                    seekPositionMs = resumePos,
                                    isRetry = true
                                )
                            }
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // Handle audio file opened externally via ACTION_VIEW
    LaunchedEffect(incomingAudioUri) {
        if (incomingAudioUri != null) {
            viewModel.importAudioFiles(listOf(incomingAudioUri))
            onConsumeIncomingUri()
        }
    }

    // Handle links shared from YouTube, Instagram, Facebook, browsers via ACTION_SEND
    var activeSharedUrl by remember { mutableStateOf<String?>(null) }
    var browserOpenDownloadsTrigger by remember { mutableIntStateOf(0) }
    LaunchedEffect(incomingSharedUrl) {
        if (!incomingSharedUrl.isNullOrBlank()) {
            activeSharedUrl = incomingSharedUrl
            onConsumeIncomingSharedUrl()
        }
    }
    LaunchedEffect(incomingNavDestination) {
        val route = com.example.share.GalaNotificationRoutes.normalize(incomingNavDestination)
        if (route != null) {
            when (route) {
                com.example.share.GalaNotificationRoutes.DEST_VIDEOS -> destination = GalaDestination.VIDEOS
                com.example.share.GalaNotificationRoutes.DEST_PLAYLISTS -> destination = GalaDestination.PLAYLISTS
                com.example.share.GalaNotificationRoutes.DEST_BROWSER -> destination = GalaDestination.BROWSER
                com.example.share.GalaNotificationRoutes.DEST_BROWSER_DOWNLOADS -> {
                    browserOpenDownloadsTrigger++
                    destination = GalaDestination.BROWSER
                }
            }
            onConsumeIncomingNavDestination()
        }
    }

    val mixCounts by produceState(initialValue = emptyMap<String, Int>(), allTracks, playlists) {
        value = withContext(Dispatchers.Default) {
            viewModel.builtInSmartMixes.associate { it.id to viewModel.tracksForSmartMix(it).size }
        }
    }

    val themeRipple = rememberThemeRippleController()
    val secretEgg = remember { SecretEggController() }
    LaunchedEffect(secretEgg) {
        secretEgg.onProtocol69Triggered = { viewModel.activateProtocol69() }
        secretEgg.onProtocol69Disabled = { viewModel.setProtocol69Enabled(false) }
    }
    LaunchedEffect(preferences.protocol69Enabled) {
        secretEgg.syncProtocol69(preferences.protocol69Enabled)
    }
    var prevDestination by remember { mutableStateOf(destination) }
    LaunchedEffect(destination) {
        if (prevDestination != GalaDestination.BROWSER &&
            destination == GalaDestination.BROWSER &&
            preferences.protocol69Enabled
        ) {
            viewModel.playEffect69Sound()
        }
        prevDestination = destination
    }
    val all69Slides = remember(custom69Slides) { PROTOCOL_69_SLIDES + custom69Slides }
    var protocol69ShuffleSeed by remember { mutableIntStateOf(0) }
    val protocol69ShuffleOrder = remember(all69Slides.size, protocol69ShuffleSeed) {
        List(all69Slides.size) { it }.shuffled(kotlin.random.Random(System.currentTimeMillis() + protocol69ShuffleSeed))
    }
    var protocol69MinuteTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(secretEgg.activeMode, all69Slides.size) {
        if (secretEgg.activeMode == SecretEggMode.PROTOCOL_69) {
            while (true) {
                delay(60_000L)
                val nextTick = protocol69MinuteTick + 1
                protocol69MinuteTick = nextTick
                if (all69Slides.size > 1 && nextTick % all69Slides.size == 0) {
                    protocol69ShuffleSeed++
                }
            }
        }
    }
    val activePageKey = when {
        showEqualizerOverlay -> "EQUALIZER"
        isNowPlayingExpanded -> "NOW_PLAYING"
        showStudioOverlay -> "STUDIO"
        else -> destination.name
    }
    val active69Slide = if (secretEgg.activeMode == SecretEggMode.PROTOCOL_69) {
        protocol69SlideFor(
            pageKey = activePageKey,
            tick = protocol69MinuteTick,
            slides = all69Slides,
            shuffledOrder = protocol69ShuffleOrder
        )
    } else null
    val secretOverride = active69Slide?.atmosphere ?: secretEggAtmosphereOverride(secretEgg.activeMode)
    val targetAtm = remember(preferences.atmosphereMode, preferences.dynamicArtEnabled, artColors, secretOverride) {
        secretOverride ?: computeTargetAtmosphere(preferences.atmosphereMode, preferences.dynamicArtEnabled, artColors)
    }

    val activeThemeTrackKey = activeOnlineStream?.sourcePageUrl?.takeIf { it.isNotBlank() }
        ?: activeOnlineStream?.thumbnailUrl?.takeIf { it.isNotBlank() }
        ?: currentTrack?.fingerprint
    LaunchedEffect(activeThemeTrackKey) {
        val originMode = when {
            isNowPlayingExpanded -> EnergyOriginMode.NOW_PLAYING_DISC
            destination == GalaDestination.HOME -> EnergyOriginMode.HOME_CAPSULE
            else -> EnergyOriginMode.MINI_THUMB
        }
        themeRipple.triggerTrackPulse(activeThemeTrackKey, originMode)
    }

    LaunchedEffect(targetAtm, preferences.atmosphereMode, preferences.dynamicArtEnabled, artColors, secretEgg.triggerCount) {
        val sig = "${secretEgg.activeMode.name}|${preferences.atmosphereMode.name}|${preferences.dynamicArtEnabled}|${targetAtm.primary.value}|${targetAtm.backgroundTop.value}|${targetAtm.backgroundBase.value}"
        val originMode = when {
            isNowPlayingExpanded -> EnergyOriginMode.NOW_PLAYING_DISC
            destination == GalaDestination.HOME -> EnergyOriginMode.HOME_CAPSULE
            else -> EnergyOriginMode.MINI_THUMB
        }
        themeRipple.onTargetThemeChanged(
            signature = sig,
            targetPrimary = targetAtm.primary,
            targetSecondary = targetAtm.secondary,
            targetBgTop = targetAtm.backgroundTop,
            targetBgBase = targetAtm.backgroundBase,
            originMode = originMode
        )
    }

    val baseDensity = LocalDensity.current
    val scaledRootDensity = remember(baseDensity, preferences.uiScalePreset) {
        val clampedFontScale = baseDensity.fontScale.coerceIn(0.85f, 1.12f)
        val effectiveDensity = (baseDensity.density * preferences.uiScalePreset.scaleFactor).coerceIn(1.0f, 5.0f)
        Density(
            density = effectiveDensity,
            fontScale = clampedFontScale
        )
    }

    val effectiveFontId = homeFontPreviewId ?: preferences.selectedFontId
    val effectiveFontScope = homeFontPreviewScope ?: preferences.fontScope
    val effectiveTextWeight = homeFontPreviewWeight ?: preferences.textWeightLevel
    val activeFontOption = remember(context, effectiveFontId, customFonts) {
        com.example.ui.theme.GalaFontResolver.findOption(
            context = context,
            selectedId = effectiveFontId,
            customFonts = customFonts,
            fontStore = viewModel.customFontStore
        )
    }
    val activeTypography = remember(activeFontOption, effectiveFontScope, effectiveTextWeight) {
        com.example.ui.theme.buildGalaTypography(activeFontOption, effectiveFontScope, effectiveTextWeight)
    }
    val appliedFontOption = remember(context, preferences.selectedFontId, activeFontOption, effectiveFontId, customFonts) {
        if (effectiveFontId == preferences.selectedFontId) {
            activeFontOption
        } else {
            com.example.ui.theme.GalaFontResolver.findOption(
                context = context,
                selectedId = preferences.selectedFontId,
                customFonts = customFonts,
                fontStore = viewModel.customFontStore
            )
        }
    }

    val mainBackdropState = rememberGlassBackdropState()

    CompositionLocalProvider(
        LocalDensity provides scaledRootDensity,
        com.example.ui.theme.LocalActiveFontMeta provides com.example.ui.theme.ActiveFontMeta(
            id = activeFontOption.id,
            displayName = activeFontOption.displayName,
            scope = effectiveFontScope
        ),
        LocalCustomAppLogo provides customAppLogoPath,
        LocalCustomTrackArtwork provides customTrackArtPaths,
        LocalThemeRippleController provides themeRipple,
        LocalGlassBackdropState provides mainBackdropState,
        LocalUiFeedback provides uiFeedback,
        LocalSecretEggController provides secretEgg
    ) {
    GalaTheme(
        mode = preferences.atmosphereMode,
        dynamicArtEnabled = preferences.dynamicArtEnabled,
        artColors = artColors,
        overrideAtmosphere = secretOverride,
        typography = activeTypography,
        glassConfig = preferences.glassConfig
    ) {
        val atm = LocalGalaAtmosphere.current
        val glassTokens = LocalGlassTokens.current
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    themeRipple.rootOriginInWindow = coords.positionInRoot()
                }
        ) {
            val isWide = maxWidth >= 600.dp
            val inBrowser = destination == GalaDestination.BROWSER

            val hasFullscreenOverlay = isNowPlayingExpanded || showStudioOverlay || showMusicTasteOverlay || showPerfDiagnosticsOverlay || showEqualizerOverlay || showGlassStudioOverlay || showFontSelectorOverlay
            val rootDepthScale by animateFloatAsState(
                targetValue = if (hasFullscreenOverlay) 0.96f else 1f,
                animationSpec = GalaMotion.cubicFloatSpec(
                    durationMs = if (hasFullscreenOverlay) GalaMotion.OVERLAY_ENTER_MS else GalaMotion.OVERLAY_EXIT_MS,
                    easing = if (hasFullscreenOverlay) GalaMotion.EmphasizedDecel else GalaMotion.FluidEase
                ),
                label = "rootDepthScale"
            )
            val rootDepthAlpha by animateFloatAsState(
                targetValue = if (hasFullscreenOverlay) 0.82f else 1f,
                animationSpec = GalaMotion.cubicFloatSpec(
                    durationMs = if (hasFullscreenOverlay) GalaMotion.OVERLAY_ENTER_MS else GalaMotion.OVERLAY_EXIT_MS,
                    easing = GalaMotion.StandardCubic
                ),
                label = "rootDepthAlpha"
            )

            // Persistent hidden Chosic WebView kept attached behind the opaque main UI
            // with real layout dimensions (390dp x 844dp) so autocomplete and getBoundingClientRect work reliably.
            var chosicWebViewGen by remember { mutableIntStateOf(0) }
            var hiddenChosicWebViewRef by remember { mutableStateOf<android.webkit.WebView?>(null) }
            DisposableEffect(chosicWebViewGen) {
                onDispose {
                    val dead = hiddenChosicWebViewRef
                    hiddenChosicWebViewRef = null
                    if (dead != null) {
                        ChosicPlaylistGenerator.detachPersistentWebView(dead)
                        runCatching {
                            dead.stopLoading()
                            dead.loadUrl("about:blank")
                            dead.removeAllViews()
                            dead.destroy()
                        }
                    }
                }
            }
            androidx.compose.runtime.key(chosicWebViewGen) {
                AndroidView(
                    factory = { ctx ->
                        android.webkit.WebView(ctx).apply {
                            hiddenChosicWebViewRef = this
                            isClickable = false
                            isFocusable = false
                            isFocusableInTouchMode = false
                            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                            ChosicPlaylistGenerator.attachPersistentWebView(
                                webView = this,
                                onRendererCrash = { chosicWebViewGen++ }
                            )
                        }
                    },
                    modifier = Modifier
                        .size(390.dp, 844.dp)
                        .alpha(0.01f)
                        .zIndex(-100f)
                )
            }

            // Recorded Z0–Z2 backdrop layer sampled & blurred by Z3 floating chrome (mini-player, nav dock, search bar)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(atm.backgroundBase)
                    .graphicsLayer {
                        scaleX = rootDepthScale
                        scaleY = rootDepthScale
                        alpha = rootDepthAlpha
                    }
                    .glassBackdropSource(
                        state = mainBackdropState,
                        enabled = !inBrowser && !isVideoFullscreenOpen && glassTokens.effectiveBlurEnabled
                    )
            ) {
            CompositionLocalProvider(LocalGlassBackdropState provides null) {
            // Z0–Z1: Custom wallpaper crossfade + dark optical scrim + edge vignette + anti-banding grain
            if (!inBrowser && active69Slide == null) {
                GlassWallpaperBackdrop(
                    wallpaperPath = preferences.glassConfig.wallpaperPath,
                    dimAlpha = preferences.glassConfig.wallpaperDimAlpha,
                    antiBandingGrain = preferences.glassConfig.antiBandingGrain,
                    fallbackTop = atm.backgroundTop,
                    fallbackBase = atm.backgroundBase
                )
            }

            // Radial theme emergence backdrop sweeping seamlessly from capsule / thumbnail
            if (!inBrowser && preferences.glassConfig.wallpaperPath == null && active69Slide == null) {
                ThemeEnergyBackdropCanvas(
                    controller = themeRipple,
                    atm = atm
                )
            }

            // Restrained ambient radial glow across background (skipped in OLED Neon for true #000000 black)
            if (!inBrowser && atm.mode != AtmosphereMode.OLED_NEON && preferences.glassConfig.wallpaperPath == null && active69Slide == null) {
                val glowColor = atm.glowPrimary
                val glowAlpha = if (playbackSnapshot.isPlaying) 0.13f else 0.08f
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = glowAlpha }
                        .drawWithCache {
                            val radius = (maxOf(size.width, size.height) * 0.72f).coerceAtLeast(1f)
                            val glowBrush = Brush.radialGradient(
                                colors = listOf(glowColor.copy(alpha = 1f), Color.Transparent),
                                center = Offset(size.width * 0.5f, size.height * 0.35f),
                                radius = radius
                            )
                            onDrawBehind {
                                drawRect(brush = glowBrush)
                            }
                        }
                )
            }

            // Full-opacity lightly blurred per-page rotating image behind content when THE 69 Effect is active
            if (!inBrowser && active69Slide != null) {
                Protocol69BackdropImages(slide = active69Slide)
            }

            Row(modifier = Modifier.fillMaxSize()) {
                if (isWide && !inBrowser && !isVideoFullscreenOpen) {
                    NavigationRail(
                        containerColor = glassTokens.dockFill,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.statusBars)
                    ) {
                        Spacer(modifier = Modifier.height(16.dp))
                        visibleDestinations.forEach { dest ->
                            val selected = destination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (destination != dest) uiFeedback?.tabSwitch()
                                    destination = dest
                                },
                                icon = {
                                    when (dest) {
                                        GalaDestination.BROWSER -> Icon(
                                            painter = painterResource(R.drawable.ic_gala_browser_hex_g),
                                            contentDescription = dest.label,
                                            modifier = Modifier.size(21.dp)
                                        )
                                        GalaDestination.VIDEOS -> Icon(
                                            painter = painterResource(R.drawable.gala_video_logo_v),
                                            contentDescription = dest.label,
                                            modifier = Modifier.size(21.dp)
                                        )
                                        else -> Icon(
                                            if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    }
                                },
                                label = { Text(dest.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = atm.primary,
                                    selectedTextColor = atm.primary,
                                    indicatorColor = atm.primary.copy(alpha = 0.2f),
                                    unselectedIconColor = atm.textSecondary,
                                    unselectedTextColor = atm.textSecondary
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    val hasAnyMiniPlayer = currentTrack != null || activeOnlineStream != null
                    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    val bottomReserved = if (isWide) {
                        (if (hasAnyMiniPlayer) 96.dp else 16.dp) + navBottomInset
                    } else {
                        (if (hasAnyMiniPlayer) 168.dp else 88.dp) + navBottomInset
                    }
                    val screenPadding = PaddingValues(top = 36.dp, bottom = bottomReserved)

                    AnimatedContent(
                        targetState = destination,
                        transitionSpec = {
                            val fromIdx = visibleDestinations.indexOf(initialState).takeIf { it >= 0 } ?: initialState.ordinal
                            val toIdx = visibleDestinations.indexOf(targetState).takeIf { it >= 0 } ?: targetState.ordinal
                            GalaMotion.directionalTabTransition(forward = toIdx >= fromIdx)
                        },
                        label = "navContent",
                        modifier = Modifier.fillMaxSize()
                    ) { dest ->
                        when (dest) {
                            GalaDestination.HOME -> HomeScreen(
                                tracks = allTracks,
                                currentTrack = currentTrack,
                                isPlaying = playbackSnapshot.isPlaying,
                                isScanning = isScanning,
                                selectedMood = selectedHomeMood,
                                preferences = preferences,
                                analysisProgress = analysisProgress,
                                smartMixes = viewModel.builtInSmartMixes,
                                mixCounts = mixCounts,
                                onSelectMood = viewModel::selectHomeMood,
                                onScanDevice = requestScanDevice,
                                onImportFiles = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                                onPlayTrack = { t, list ->
                                    uiFeedback?.buttonTap()
                                    playLocalTrack(t, list)
                                },
                                onTrackMore = {
                                    uiFeedback?.buttonTap()
                                    menuOpenedFromLibrary = false
                                    trackForMenu = it
                                },
                                onPlaySmartMix = {
                                    uiFeedback?.buttonTap()
                                    onlineViewModel.cancelPendingPlaybackResolve()
                                    onlineViewModel.clearActiveOnlineMarker()
                                    viewModel.playSmartMix(it)
                                },
                                onQuickBpmFilter = { range ->
                                    uiFeedback?.tabSwitch()
                                    viewModel.setBpmFilterRange(range)
                                    destination = GalaDestination.LIBRARY
                                },
                                onCycleAtmosphere = {
                                    uiFeedback?.buttonTap()
                                    viewModel.cycleAtmosphereMode()
                                },
                                onToggleOffline = {
                                    applyOfflineMode(!preferences.offlineMode)
                                },
                                onOpenNowPlaying = {
                                    if (nowPlayingDisplayTrack != null) {
                                        uiFeedback?.buttonTap()
                                        isNowPlayingExpanded = true
                                    }
                                },
                                onOpenStudio = {
                                    uiFeedback?.buttonTap()
                                    showStudioOverlay = true
                                },
                                searchQuery = searchQuery,
                                onSearchChange = { query ->
                                    if (secretEgg.tryLibraryCode(query)) {
                                        viewModel.updateSearchQuery("")
                                    } else {
                                        viewModel.updateSearchQuery(query)
                                    }
                                },
                                onlineViewModel = onlineViewModel,
                                activeOnlineStreamTitle = activeOnlineStream?.title,
                                activeOnlineStreamPageUrl = activeOnlineStream?.sourcePageUrl,
                                isOnlineStreamPlaying = activeOnlineStream != null && playbackSnapshot.isPlaying,
                                onPlayResolvedOnlineStream = { resolved ->
                                    viewModel.playOnlineStream(resolved)
                                },
                                onAddOnlineToUpNext = { onlineTrack ->
                                    val added = onlineViewModel.addTrackToUpNext(onlineTrack)
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(
                                            if (added) "Added to Up Next Mix" else "Already in Up Next Mix"
                                        )
                                    }
                                },
                                onOpenManageTaste = {
                                    uiFeedback?.buttonTap()
                                    showMusicTasteOverlay = true
                                },
                                contentPadding = PaddingValues(bottom = bottomReserved)
                            )

                            GalaDestination.LIBRARY -> {
                                val onlineLibState by onlineViewModel.uiState.collectAsStateWithLifecycle()
                                LaunchedEffect(preferences.offlineMode) {
                                    if (!preferences.offlineMode) {
                                        onlineViewModel.loadLibraryGenreRelated(forceRefresh = true)
                                    }
                                }
                                LibraryScreen(
                                    allTracks = allTracks,
                                    filteredTracks = filteredTracks,
                                    currentTrack = currentTrack,
                                    isPlaying = playbackSnapshot.isPlaying,
                                    isScanning = isScanning,
                                    searchQuery = searchQuery,
                                    sortOption = preferences.sortOption,
                                    bpmFilterRange = bpmRange,
                                    analysisProgress = analysisProgress,
                                    onSearchChange = { query ->
                                        if (secretEgg.tryLibraryCode(query)) {
                                            viewModel.updateSearchQuery("")
                                        } else {
                                            viewModel.updateSearchQuery(query)
                                        }
                                    },
                                    onSortChange = viewModel::setSortOption,
                                    onBpmFilterChange = viewModel::setBpmFilterRange,
                                    onScanDevice = requestScanDevice,
                                    onImportFiles = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                                    onStartAnalysis = viewModel::startAnalysis,
                                    onPauseAnalysis = viewModel::pauseAnalysis,
                                    onPlayTrack = { t, list ->
                                        uiFeedback?.buttonTap()
                                        playLocalTrack(t, list)
                                    },
                                    onTrackMore = {
                                        uiFeedback?.buttonTap()
                                        menuOpenedFromLibrary = true
                                        trackForMenu = it
                                    },
                                    onOpenStudio = {
                                        uiFeedback?.buttonTap()
                                        showStudioOverlay = true
                                    },
                                    onlineHistoryTracks = onlineLibState.recentTracks,
                                    onlineGenreRelatedTracks = onlineLibState.libraryRelatedTracks,
                                    onlineRelatedGenreLabel = onlineLibState.libraryRelatedGenreLabel,
                                    isLoadingRelated = onlineLibState.isLoadingLibraryRelated,
                                    isOfflineMode = preferences.offlineMode,
                                    activeOnlineStreamTitle = activeOnlineStream?.title,
                                    activeOnlineStreamPageUrl = activeOnlineStream?.sourcePageUrl,
                                    isOnlineStreamPlaying = activeOnlineStream != null && playbackSnapshot.isPlaying,
                                    resolvingOnlinePageUrl = onlineLibState.resolvingPageUrl,
                                    onlineLikedUrls = onlineLibState.likedUrls,
                                    onPlayOnlineTrack = { list, track ->
                                        uiFeedback?.buttonTap()
                                        onlineViewModel.setQueueAndPlay(list, track) { resolved ->
                                            viewModel.playOnlineStream(resolved)
                                        }
                                    },
                                    onToggleOnlineLike = { track ->
                                        uiFeedback?.buttonTap()
                                        onlineViewModel.toggleLike(track)
                                    },
                                    onAddOnlineToUpNext = { onlineTrack ->
                                        val added = onlineViewModel.addTrackToUpNext(onlineTrack)
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar(
                                                if (added) "Added to Up Next Mix" else "Already in Up Next Mix"
                                            )
                                        }
                                    },
                                    onRefreshRelated = {
                                        uiFeedback?.buttonTap()
                                        onlineViewModel.loadLibraryGenreRelated(forceRefresh = true)
                                    },
                                    onlineSearchResults = onlineLibState.librarySearchResults,
                                    isSearchingOnline = onlineLibState.isSearchingLibrary,
                                    onOnlineSearchQuery = { q ->
                                        onlineViewModel.searchLibraryOnline(q, recordHistory = false)
                                    },
                                    onOnlineSearchSubmit = { q ->
                                        onlineViewModel.searchLibraryOnline(q, recordHistory = true)
                                    },
                                    onOpenNowPlaying = {
                                        if (nowPlayingDisplayTrack != null) {
                                            uiFeedback?.buttonTap()
                                            isNowPlayingExpanded = true
                                        }
                                    },
                                    contentPadding = PaddingValues(bottom = bottomReserved)
                                )
                            }

                            GalaDestination.PLAYLISTS -> {
                                val onlinePlaylistsState by onlineViewModel.uiState.collectAsStateWithLifecycle()
                                val savedSongsStore = galaAppInstance?.savedSongsStore
                                val savedEntries = savedSongsStore?.savedEntries?.collectAsStateWithLifecycle()?.value.orEmpty()
                                val downloadingIds = savedSongsStore?.downloadingIds?.collectAsStateWithLifecycle()?.value.orEmpty()
                                val downloadProgress = savedSongsStore?.downloadProgress?.collectAsStateWithLifecycle()?.value.orEmpty()
                                val downloadMetrics = savedSongsStore?.downloadMetrics?.collectAsStateWithLifecycle()?.value.orEmpty()
                                val isPreloadingSongs = savedSongsStore?.isPreloading?.collectAsStateWithLifecycle()?.value ?: false
                                val preloadStatus = savedSongsStore?.preloadStatus?.collectAsStateWithLifecycle()?.value

                                PlaylistsScreen(
                                    allLibraryTracks = allTracks,
                                    userPlaylists = playlists,
                                    getTracksForPlaylist = viewModel::tracksForPlaylist,
                                    currentTrack = currentTrack,
                                    isPlaying = playbackSnapshot.isPlaying,
                                    onPlayTrackList = { t, list ->
                                        playLocalTrack(t, list)
                                    },
                                    onShufflePlaylist = { list ->
                                        onlineViewModel.cancelPendingPlaybackResolve()
                                        onlineViewModel.clearActiveOnlineMarker()
                                        viewModel.playPlaylistShuffled(list)
                                    },
                                    onCreatePlaylist = viewModel::createPlaylist,
                                    onRenamePlaylist = viewModel::renamePlaylist,
                                    onDeletePlaylist = viewModel::deletePlaylist,
                                    onAddTracksToPlaylist = viewModel::addTracksToPlaylist,
                                    onMoveTrackInPlaylist = viewModel::moveTrackInPlaylist,
                                    onRemoveFromPlaylist = viewModel::removeTrackFromPlaylist,
                                    onlineRecentTracks = onlinePlaylistsState.recentTracks,
                                    onlineLikedTracks = onlinePlaylistsState.likedTracks,
                                    savedSongEntries = savedEntries,
                                    downloadingSongIds = downloadingIds,
                                    downloadProgressById = downloadProgress,
                                    downloadMetricsById = downloadMetrics,
                                    isPreloadingSongs = isPreloadingSongs,
                                    preloadStatus = preloadStatus,
                                    preloadFullCount = preferences.playlistPreloadFullCount,
                                    activeOnlineStreamPageUrl = activeOnlineStream?.sourcePageUrl,
                                    onPlayOnlineTrack = { track, list ->
                                        uiFeedback?.buttonTap()
                                        val offlineStream = savedSongsStore?.buildOfflineStream(track.pageUrl)
                                        if (offlineStream != null) {
                                            viewModel.playOnlineStream(offlineStream)
                                        } else if (!preferences.offlineMode) {
                                            onlineViewModel.setQueueAndPlay(list, track) { resolved ->
                                                viewModel.playOnlineStream(resolved)
                                            }
                                        } else {
                                            coroutineScope.launch {
                                                snackbarHostState.showSnackbar("Download this song first to play in offline mode")
                                            }
                                        }
                                    },
                                    onDownloadOnlineTrack = { track ->
                                        uiFeedback?.buttonTap()
                                        savedSongsStore?.downloadTrack(
                                            track = track,
                                            audioQuality = preferences.audioQualityPreference
                                        ) { res ->
                                            coroutineScope.launch {
                                                val msg = res.fold(
                                                    onSuccess = { "Saved \"${it.title}\" to internal memory" },
                                                    onFailure = { it.message ?: "Failed to save song" }
                                                )
                                                snackbarHostState.showSnackbar(msg)
                                            }
                                        }
                                    },
                                    onRemoveSavedSong = { id ->
                                        uiFeedback?.buttonTap()
                                        savedSongsStore?.removeSavedSong(id)
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar("Removed saved offline copy")
                                        }
                                    },
                                    onSaveSongById = { rawInput ->
                                        uiFeedback?.buttonTap()
                                        savedSongsStore?.saveByIdOrUrl(
                                            rawInput = rawInput,
                                            audioQuality = preferences.audioQualityPreference
                                        ) { res ->
                                            coroutineScope.launch {
                                                val msg = res.fold(
                                                    onSuccess = { "Saved \"${it.title}\" to internal memory" },
                                                    onFailure = { it.message ?: "Could not download song ID" }
                                                )
                                                snackbarHostState.showSnackbar(msg)
                                            }
                                        }
                                    },
                                    onSelectPreloadFullCount = { count ->
                                        uiFeedback?.tabSwitch()
                                        viewModel.setPlaylistPreloadFullCount(count)
                                    },
                                    onPreloadSongsFully = { tracks, count ->
                                        uiFeedback?.buttonTap()
                                        savedSongsStore?.preloadSongsFully(
                                            tracks = tracks,
                                            maxCount = count,
                                            audioQuality = preferences.audioQualityPreference
                                        ) { saved, failed ->
                                            coroutineScope.launch {
                                                val msg = buildString {
                                                    append("Saved $saved full song${if (saved == 1) "" else "s"}")
                                                    if (failed > 0) append(" ($failed failed)")
                                                }
                                                snackbarHostState.showSnackbar(msg)
                                            }
                                        }
                                    },
                                    contentPadding = PaddingValues(bottom = bottomReserved)
                                )
                            }

                            GalaDestination.BROWSER -> BrowserScreen(
                                browserViewModel = browserViewModel,
                                openDownloadsTrigger = browserOpenDownloadsTrigger,
                                onSendUrlToMediaDownloader = { url -> activeSharedUrl = url },
                                isOfflineMode = preferences.offlineMode,
                                currentTrack = currentTrack,
                                activeOnlineStream = activeOnlineStream,
                                isPlaying = playbackSnapshot.isPlaying,
                                positionMs = 0L,
                                positionMsProvider = positionMsProvider,
                                durationMs = playbackSnapshot.durationMs,
                                isBuffering = isPlaybackBuffering,
                                onSkipNext = {
                                    val curStream = activeOnlineStream
                                    if (curStream != null) {
                                        onlineViewModel.skipInUpNext(
                                            forward = true,
                                            currentTitle = curStream.title,
                                            currentArtist = curStream.artist,
                                            userInitiatedSkip = true
                                        ) { nextStream ->
                                            viewModel.playOnlineStream(nextStream)
                                        }
                                    } else {
                                        viewModel.skipNext()
                                    }
                                },
                                onGoOnline = { applyOfflineMode(false) },
                                onOpenStudio = {
                                    uiFeedback?.buttonTap()
                                    showStudioOverlay = true
                                },
                                onOpenNowPlaying = {
                                    if (nowPlayingDisplayTrack != null) {
                                        uiFeedback?.buttonTap()
                                        isNowPlayingExpanded = true
                                    }
                                },
                                onTogglePlayPause = {
                                    uiFeedback?.buttonTap()
                                    viewModel.togglePlayPause()
                                },
                                onCloseOnlineStream = {
                                    uiFeedback?.buttonTap()
                                    onlineViewModel.clearActiveOnlineMarker()
                                    viewModel.clearOnlineStream()
                                },
                                onShowMessage = { msg ->
                                    coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                                },
                                onExitBrowser = {
                                    uiFeedback?.tabSwitch()
                                    destination = GalaDestination.HOME
                                },
                                contentPadding = PaddingValues(0.dp)
                            )

                            GalaDestination.VIDEOS -> VideoPlayerScreen(
                                contentPadding = PaddingValues(bottom = bottomReserved),
                                onPauseMusicPlayer = {
                                    viewModel.pausePlayback()
                                },
                                onShowMessage = { msg ->
                                    coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                                },
                                onFullscreenViewerChanged = { isOpen ->
                                    isVideoFullscreenOpen = isOpen
                                }
                            )
                        }
                    }

                    if (inBrowser) {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .padding(top = 64.dp, start = 12.dp, end = 12.dp)
                        ) { data ->
                            Snackbar(
                                containerColor = glassTokens.dockFill,
                                contentColor = atm.textPrimary,
                                actionContentColor = atm.primary,
                                shape = RoundedCornerShape(16.dp),
                                action = data.visuals.actionLabel?.let { label ->
                                    {
                                        TextButton(onClick = { data.performAction() }) {
                                            Text(label, color = atm.primary)
                                        }
                                    }
                                }
                            ) {
                                Text(
                                    text = data.visuals.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } // end if (inBrowser)
                    } // end Box(weight(1f))
                } // end Row
            } // end CompositionLocalProvider(LocalGlassBackdropState provides null)
            } // end glassBackdropSource(mainBackdropState)

                    // Persistent Floating Mini Player + Pill Navigation Bar (hidden in Browser & fullscreen Video Player)
                    AnimatedVisibility(
                        visible = !inBrowser && !isVideoFullscreenOpen,
                        enter = GalaMotion.dockShowEnter(),
                        exit = GalaMotion.dockHideExit(),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                    ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = if (isWide) 80.dp else 0.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = if (glassTokens.effectiveBlurEnabled) {
                                        listOf(
                                            Color.Transparent,
                                            atm.backgroundBase.copy(alpha = 0.34f),
                                            atm.backgroundBase.copy(alpha = 0.62f)
                                        )
                                    } else {
                                        listOf(
                                            Color.Transparent,
                                            atm.backgroundBase.copy(alpha = 0.78f),
                                            atm.backgroundBase
                                        )
                                    }
                                )
                            )
                    ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!inBrowser) {
                            SnackbarHost(hostState = snackbarHostState) { data ->
                                Snackbar(
                                    containerColor = glassTokens.dockFill,
                                    contentColor = atm.textPrimary,
                                    actionContentColor = atm.primary,
                                    shape = RoundedCornerShape(16.dp),
                                    action = data.visuals.actionLabel?.let { label ->
                                        {
                                            TextButton(onClick = { data.performAction() }) {
                                                Text(label, color = atm.primary)
                                            }
                                        }
                                    },
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                ) {
                                    Text(
                                        text = data.visuals.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = homeFontPreviewId != null && !showFontSelectorOverlay && !showGlassStudioOverlay && !showStudioOverlay,
                            enter = GalaMotion.dockShowEnter(),
                            exit = GalaMotion.dockHideExit()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = atm.surfaceElevated,
                                border = BorderStroke(1.dp, atm.primary.copy(alpha = 0.55f)),
                                tonalElevation = 6.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_font_preview_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.TextFields,
                                        contentDescription = null,
                                        tint = atm.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Previewing ${activeFontOption.displayName}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = atm.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = (homeFontPreviewScope ?: preferences.fontScope).shortLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = atm.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            uiFeedback?.buttonTap()
                                            showFontSelectorOverlay = true
                                        },
                                        modifier = Modifier.testTag("home_font_preview_fonts_button")
                                    ) {
                                        Text("Fonts", color = atm.textPrimary, maxLines = 1)
                                    }
                                    TextButton(
                                        onClick = {
                                            uiFeedback?.buttonTap()
                                            val applyId = homeFontPreviewId ?: preferences.selectedFontId
                                            val applyScope = homeFontPreviewScope ?: preferences.fontScope
                                            val applyWeight = homeFontPreviewWeight ?: preferences.textWeightLevel
                                            homeFontPreviewId = null
                                            homeFontPreviewScope = null
                                            homeFontPreviewWeight = null
                                            viewModel.setSelectedFontId(applyId)
                                            viewModel.setFontScope(applyScope)
                                            viewModel.setTextWeightLevel(applyWeight)
                                        },
                                        modifier = Modifier.testTag("home_font_preview_apply_button")
                                    ) {
                                        Text("Apply", color = atm.primary, maxLines = 1)
                                    }
                                    androidx.compose.material3.IconButton(
                                        onClick = {
                                            uiFeedback?.buttonTap()
                                            homeFontPreviewId = null
                                            homeFontPreviewScope = null
                                            homeFontPreviewWeight = null
                                        },
                                        modifier = Modifier.testTag("home_font_preview_dismiss_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Dismiss font preview",
                                            tint = atm.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Single fixed-slot mini player morphs smoothly between Online, Local, and None (no double-height stacking)
                        val miniSlotMode = when {
                            activeOnlineStream != null -> 2
                            currentTrack != null -> 1
                            else -> 0
                        }
                        AnimatedContent(
                            targetState = miniSlotMode,
                            transitionSpec = {
                                GalaMotion.miniPlayerTransition(toOnline = targetState >= initialState)
                            },
                            label = "miniPlayerSlot"
                        ) { slotMode ->
                            when (slotMode) {
                                2 -> activeOnlineStream?.let { stream ->
                                    GalaPositionScope(positionMsFlow, positionMsProvider) { livePosMs ->
                                        OnlineMiniPlayerBar(
                                            stream = stream,
                                            isPlaying = playbackSnapshot.isPlaying,
                                            isBuffering = isPlaybackBuffering,
                                            positionMs = livePosMs,
                                            durationMs = playbackSnapshot.durationMs,
                                            isResolvingNext = onlineUiState.isResolvingStream,
                                            onExpand = {
                                                uiFeedback?.buttonTap()
                                                isNowPlayingExpanded = true
                                            },
                                            onPlayPause = {
                                                uiFeedback?.buttonTap()
                                                viewModel.togglePlayPause()
                                            },
                                            onSkipNext = {
                                                uiFeedback?.trackChange(forward = true)
                                                onlineViewModel.skipInUpNext(
                                                    forward = true,
                                                    currentTitle = stream.title,
                                                    currentArtist = stream.artist,
                                                    userInitiatedSkip = true
                                                ) { nextStream ->
                                                    viewModel.playOnlineStream(nextStream)
                                                }
                                            },
                                            onSkipPrevious = {
                                                uiFeedback?.trackChange(forward = false)
                                                val handled = onlineViewModel.skipInUpNext(
                                                    forward = false,
                                                    currentTitle = stream.title,
                                                    currentArtist = stream.artist
                                                ) { prevStream ->
                                                    viewModel.playOnlineStream(prevStream)
                                                }
                                                if (!handled) viewModel.seekTo(0L)
                                            },
                                            swipeToChangeEnabled = preferences.swipeToChangeEnabled && destination != GalaDestination.BROWSER,
                                            onClose = {
                                                uiFeedback?.buttonTap()
                                                onlineViewModel.clearActiveOnlineMarker()
                                                viewModel.clearOnlineStream()
                                            }
                                        )
                                    }
                                }
                                1 -> currentTrack?.let { track ->
                                    GalaVisualizerScope(viewModel.visualizerFrame) { vizFrame ->
                                        GalaPositionScope(positionMsFlow, positionMsProvider) { livePosMs ->
                                            FloatingMiniPlayer(
                                                track = track,
                                                isPlaying = playbackSnapshot.isPlaying,
                                                positionMs = livePosMs,
                                                durationMs = playbackSnapshot.durationMs.coerceAtLeast(track.durationMs),
                                                visualizerFrame = vizFrame,
                                                onExpand = {
                                                    uiFeedback?.buttonTap()
                                                    isNowPlayingExpanded = true
                                                },
                                                onPlayPause = {
                                                    uiFeedback?.buttonTap()
                                                    viewModel.togglePlayPause()
                                                },
                                                onSkipNext = {
                                                    uiFeedback?.trackChange(forward = true)
                                                    viewModel.skipNext()
                                                },
                                                onSkipPrevious = {
                                                    uiFeedback?.trackChange(forward = false)
                                                    viewModel.skipPrevious()
                                                },
                                                onToggleFavorite = {
                                                    uiFeedback?.toggleChanged(!track.isFavorite)
                                                    viewModel.toggleFavorite(track)
                                                },
                                                swipeToChangeEnabled = preferences.swipeToChangeEnabled && destination != GalaDestination.BROWSER
                                            )
                                        }
                                    }
                                }
                                else -> Spacer(modifier = Modifier.height(0.dp))
                            }
                        }

                        if (!isWide) {
                            val navShape = RoundedCornerShape(36.dp)
                            val navThemeTint = androidx.compose.ui.graphics.lerp(
                                glassTokens.bottomNavFill.copy(alpha = 1f),
                                atm.primary,
                                if (atm.mode == AtmosphereMode.OLED_NEON) 0.10f else 0.14f
                            ).copy(
                                alpha = if (glassTokens.effectiveBlurEnabled) {
                                    glassTokens.bottomNavFill.alpha.coerceIn(0.24f, 0.56f)
                                } else {
                                    glassTokens.bottomNavFill.alpha.coerceIn(0.54f, 0.78f)
                                }
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp)
                                    .clip(navShape)
                                    .border(
                                        width = 0.9.dp,
                                        brush = Brush.verticalGradient(
                                            listOf(
                                                androidx.compose.ui.graphics.lerp(Color.White, atm.primary, 0.35f)
                                                    .copy(alpha = glassTokens.rimTopColor.alpha.coerceIn(0.18f, 0.36f)),
                                                androidx.compose.ui.graphics.lerp(Color.White, atm.primary, 0.25f)
                                                    .copy(alpha = glassTokens.rimBottomColor.alpha.coerceIn(0.08f, 0.18f))
                                            )
                                        ),
                                        shape = navShape
                                    )
                            ) {
                                FrostedGlassBackdropLayer(
                                    tokens = glassTokens,
                                    shape = navShape,
                                    tintFill = navThemeTint,
                                    useSheen = true,
                                    blurMultiplier = 1.0f,
                                    modifier = Modifier.matchParentSize()
                                )
                                BoxWithConstraints(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 5.dp, vertical = 5.dp)
                                ) {
                                    val tabCount = visibleDestinations.size.coerceAtLeast(1)
                                    val tabWidth = maxWidth / tabCount
                                    val activeIndex = visibleDestinations.indexOf(destination).coerceAtLeast(0)
                                    val tabProgress by animateFloatAsState(
                                        targetValue = activeIndex.toFloat(),
                                        animationSpec = GalaMotion.cubicFloatSpec(
                                            durationMs = GalaMotion.INDICATOR_MS,
                                            easing = GalaMotion.FluidEase
                                        ),
                                        label = "bottomNavIndicatorFloat"
                                    )
                                    val tabWidthPx = with(LocalDensity.current) { tabWidth.toPx() }
                                    // Subtle cubic-bezier horizontal stretch pulse while gliding between tabs
                                    val pillStretch = remember { Animatable(1f) }
                                    var didSelectTabOnce by remember { mutableStateOf(false) }
                                    LaunchedEffect(destination) {
                                        if (!didSelectTabOnce) {
                                            didSelectTabOnce = true
                                        } else {
                                            pillStretch.snapTo(1.09f)
                                            pillStretch.animateTo(
                                                targetValue = 1f,
                                                animationSpec = GalaMotion.cubicFloatSpec(
                                                    durationMs = GalaMotion.INDICATOR_MS,
                                                    easing = GalaMotion.TactilePopCubic
                                                )
                                            )
                                        }
                                    }
                                    val pillShape = RoundedCornerShape(32.dp)
                                    // Smooth gliding theme-tinted glass highlight pill
                                    Box(
                                        modifier = Modifier
                                            .width(tabWidth)
                                            .height(54.dp)
                                            .graphicsLayer {
                                                translationX = tabWidthPx * tabProgress
                                                scaleX = pillStretch.value
                                                scaleY = 1f - (pillStretch.value - 1f) * 0.25f
                                            }
                                            .clip(pillShape)
                                            .background(
                                                Brush.verticalGradient(
                                                    colors = listOf(
                                                        atm.primary.copy(alpha = 0.30f),
                                                        atm.primary.copy(alpha = 0.14f)
                                                    )
                                                )
                                            )
                                            .border(
                                                width = 0.95.dp,
                                                brush = Brush.verticalGradient(
                                                    colors = listOf(
                                                        androidx.compose.ui.graphics.lerp(Color.White, atm.primary, 0.45f).copy(alpha = 0.52f),
                                                        atm.primary.copy(alpha = 0.22f)
                                                    )
                                                ),
                                                shape = pillShape
                                            )
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        visibleDestinations.forEach { dest ->
                                            val selected = destination == dest
                                            val interactionSource = remember { MutableInteractionSource() }
                                            val isPressed by interactionSource.collectIsPressedAsState()
                                            val iconScale by animateFloatAsState(
                                                targetValue = when {
                                                    isPressed -> 0.88f
                                                    selected -> 1.08f
                                                    else -> 1.0f
                                                },
                                                animationSpec = GalaMotion.cubicFloatSpec(
                                                    durationMs = 220,
                                                    easing = GalaMotion.TactilePopCubic
                                                ),
                                                label = "navIconScale_${dest.name}"
                                            )
                                            val tint by animateColorAsState(
                                                targetValue = if (selected) {
                                                    androidx.compose.ui.graphics.lerp(Color.White, atm.primary, 0.20f)
                                                } else {
                                                    glassTokens.textSecondary
                                                },
                                                animationSpec = tween(220, easing = GalaMotion.StandardCubic),
                                                label = "navTint_${dest.name}"
                                            )
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(54.dp)
                                                    .clip(pillShape)
                                                    .clickable(
                                                        interactionSource = interactionSource,
                                                        indication = null
                                                    ) {
                                                        if (destination != dest) uiFeedback?.tabSwitch()
                                                        destination = dest
                                                    }
                                                    .testTag("nav_tab_${dest.name.lowercase()}"),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                when (dest) {
                                                    GalaDestination.BROWSER -> Icon(
                                                        painter = painterResource(R.drawable.ic_gala_browser_hex_g),
                                                        contentDescription = dest.label,
                                                        tint = tint,
                                                        modifier = Modifier
                                                            .size(21.dp)
                                                            .graphicsLayer {
                                                                scaleX = iconScale
                                                                scaleY = iconScale
                                                            }
                                                    )
                                                    GalaDestination.VIDEOS -> Icon(
                                                        painter = painterResource(R.drawable.gala_video_logo_v),
                                                        contentDescription = dest.label,
                                                        tint = tint,
                                                        modifier = Modifier
                                                            .size(21.dp)
                                                            .graphicsLayer {
                                                                scaleX = iconScale
                                                                scaleY = iconScale
                                                            }
                                                    )
                                                    else -> Icon(
                                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                        contentDescription = dest.label,
                                                        tint = tint,
                                                        modifier = Modifier
                                                            .size(22.dp)
                                                            .graphicsLayer {
                                                                scaleX = iconScale
                                                                scaleY = iconScale
                                                            }
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = dest.label,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = if (dest == GalaDestination.VIDEOS) 10.5.sp else MaterialTheme.typography.labelSmall.fontSize,
                                                        fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Medium
                                                    ),
                                                    color = tint,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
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

            // Studio & Sync Overlay (opened from Home & Library header buttons)
            AnimatedVisibility(
                visible = showStudioOverlay,
                enter = GalaMotion.overlaySlideIn(),
                exit = GalaMotion.overlaySlideOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(listOf(atm.backgroundTop, atm.backgroundBase))
                        )
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                ) {
                    if (active69Slide != null) {
                        Protocol69BackdropImages(slide = active69Slide)
                    }
                    SettingsSyncScreen(
                        preferences = preferences,
                        trackCount = allTracks.size,
                        onSelectAtmosphere = viewModel::setAtmosphereMode,
                        onSelectUiScale = viewModel::setUiScalePreset,
                        activeFontLabel = appliedFontOption.displayName,
                        activeFontScopeLabel = preferences.fontScope.shortLabel,
                        onOpenFonts = { showFontSelectorOverlay = true },
                        activeGlassLabel = "${if (preferences.glassConfig.blurRadiusDp > 0.5f) "On" else "Off"} · ${(preferences.glassConfig.surfaceAlpha * 100).roundToInt()}% tint",
                        onOpenGlassStudio = { showGlassStudioOverlay = true },
                        onToggleDynamicArt = viewModel::setDynamicArtEnabled,
                        onToggleSwipeToChange = viewModel::setSwipeToChangeEnabled,
                        onToggleOfflineMode = { enabled ->
                            applyOfflineMode(enabled)
                        },
                        onSelectVisualizerStyle = viewModel::setVisualizerStyle,
                        onResetStudio = viewModel::resetAllStudioSettings,
                        onScanDevice = requestScanDevice,
                        onImportFiles = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                        onReanalyzeAll = { viewModel.startAnalysis(forceReanalyze = true) },
                        onDeleteHistoryAndReset = {
                            onlineViewModel.resetSearchHistoryAndFresh()
                            viewModel.deleteHistoryAndResetFresh {
                                showStudioOverlay = false
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Search history deleted — starting fresh")
                                }
                            }
                        },
                        updateState = updateState,
                        onCheckUpdates = {
                            appUpdateViewModel.checkForUpdates(manual = true, isOfflineMode = preferences.offlineMode)
                        },
                        onOpenAvailableUpdate = appUpdateViewModel::openDialog,
                        onSaveUpdateRepo = appUpdateViewModel::saveRepoSlug,
                        onToggleAutoCheckUpdates = appUpdateViewModel::setAutoCheckUpdates,
                        hiddenTracks = hiddenTracks,
                        onUnhideTrack = viewModel::unhideTrack,
                        onUnhideAllTracks = viewModel::unhideAllTracks,
                        customAppLogoPath = customAppLogoPath,
                        onPickCustomAppLogo = {
                            customAppLogoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onResetCustomAppLogo = viewModel::resetCustomAppLogo,
                        onSelectLauncherIconStyle = viewModel::setLauncherIconStyle,
                        onToggleSoundMaster = viewModel::setSoundEffectsEnabled,
                        onToggleSoundButtons = viewModel::setSoundOnButtons,
                        onToggleSoundTabs = viewModel::setSoundOnTabs,
                        onToggleSoundTogglesSliders = viewModel::setSoundOnTogglesSliders,
                        onToggleSoundTrackChange = viewModel::setSoundOnTrackChange,
                        onToggleSoundBassFull = viewModel::setSoundOnBassFull,
                        onToggleHapticsMaster = viewModel::setHapticsEnabled,
                        onToggleHapticButtons = viewModel::setHapticOnButtons,
                        onToggleHapticTabs = viewModel::setHapticOnTabs,
                        onToggleHapticTogglesSliders = viewModel::setHapticOnTogglesSliders,
                        onToggleHapticTrackChange = viewModel::setHapticOnTrackChange,
                        onToggleProtocol69 = { enabled ->
                            viewModel.setProtocol69Enabled(enabled)
                            secretEgg.syncProtocol69(enabled)
                        },
                        custom69Slides = custom69Slides,
                        onAddProtocol69Photos = {
                            protocol69PhotosPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onRemoveProtocol69Photo = viewModel::removeProtocol69Backdrop,
                        onClearProtocol69Photos = viewModel::clearProtocol69Backdrops,
                        onShuffleNextProtocol69 = {
                            val nextTick = protocol69MinuteTick + 1
                            protocol69MinuteTick = nextTick
                            if (all69Slides.size > 1 && nextTick % all69Slides.size == 0) {
                                protocol69ShuffleSeed++
                            }
                        },
                        onOpenMusicTaste = {
                            showMusicTasteOverlay = true
                        },
                        onOpenPerfDiagnostics = {
                            showPerfDiagnosticsOverlay = true
                        },
                        onSelectVideoQuality = viewModel::setVideoQualityPreference,
                        onSelectAudioQuality = viewModel::setAudioQualityPreference,
                        offlineCacheUsedBytes = offlineCacheUsedBytes,
                        onSelectOfflineCacheMaxMb = { maxMb ->
                            viewModel.setOfflineMediaCacheMaxMb(maxMb)
                            coroutineScope.launch {
                                offlineCacheUsedBytes = withContext(Dispatchers.IO) {
                                    galaAppInstance?.mediaCache?.cacheSizeBytes() ?: 0L
                                }
                            }
                        },
                        onSelectEarbudSingleTap = viewModel::setEarbudSingleTapAction,
                        onSelectEarbudDoubleTap = viewModel::setEarbudDoubleTapAction,
                        onSelectEarbudTripleTap = viewModel::setEarbudTripleTapAction,
                        onClearCaches = {
                            coroutineScope.launch {
                                galaAppInstance?.clearAllAppCaches()
                                offlineCacheUsedBytes = 0L
                                snackbarHostState.showSnackbar("Feed, artwork & offline media caches cleared")
                            }
                        },
                        onBack = {
                            uiFeedback?.buttonTap()
                            showStudioOverlay = false
                        },
                        contentPadding = PaddingValues(bottom = 24.dp)
                    )
                }
            }

            // Your Music Taste & Manage Preferences Overlay
            AnimatedVisibility(
                visible = showMusicTasteOverlay,
                enter = GalaMotion.overlaySlideIn(),
                exit = GalaMotion.overlaySlideOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                ) {
                    com.example.ui.screens.MusicTasteScreen(
                        onlineViewModel = onlineViewModel,
                        onBack = {
                            uiFeedback?.buttonTap()
                            showMusicTasteOverlay = false
                        },
                        onMessage = { msg ->
                            coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    )
                }
            }

            // Developer Performance Diagnostics Overlay
            AnimatedVisibility(
                visible = showPerfDiagnosticsOverlay,
                enter = GalaMotion.overlaySlideIn(),
                exit = GalaMotion.overlaySlideOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                ) {
                    com.example.ui.screens.PerformanceDiagnosticsScreen(
                        onBack = {
                            uiFeedback?.buttonTap()
                            showPerfDiagnosticsOverlay = false
                        }
                    )
                }
            }

            // Crystal Glass Studio Overlay (Settings > Appearance > Glassmorphism)
            AnimatedVisibility(
                visible = showGlassStudioOverlay,
                enter = GalaMotion.overlaySlideIn(),
                exit = GalaMotion.overlaySlideOut()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    GlassWallpaperBackdrop(
                        wallpaperPath = preferences.glassConfig.wallpaperPath,
                        dimAlpha = preferences.glassConfig.wallpaperDimAlpha,
                        antiBandingGrain = preferences.glassConfig.antiBandingGrain,
                        fallbackTop = atm.backgroundTop,
                        fallbackBase = atm.backgroundBase
                    )
                    GlassStudioScreen(
                        config = preferences.glassConfig,
                        onSelectPreset = viewModel::setGlassPreset,
                        onSurfaceAlphaChange = viewModel::setGlassSurfaceAlpha,
                        onBlurRadiusChange = viewModel::setGlassBlurRadius,
                        onWallpaperDimChange = viewModel::setGlassWallpaperDim,
                        onRimIntensityChange = viewModel::setGlassRimIntensity,
                        onToggleGrain = viewModel::setGlassAntiBandingGrain,
                        onToggleDynamicCoverAccent = viewModel::setGlassDynamicCoverAccent,
                        onToggleAutoReduceBlur = viewModel::setGlassAutoReduceBlur,
                        onPickWallpaper = viewModel::importCustomWallpaper,
                        onResetWallpaper = viewModel::resetCustomWallpaper,
                        onResetDefaults = viewModel::resetGlassDefaults,
                        onBack = {
                            uiFeedback?.buttonTap()
                            showGlassStudioOverlay = false
                        }
                    )
                }
            }

            // Font Selector Overlay (Settings > Appearance > Fonts)
            AnimatedVisibility(
                visible = showFontSelectorOverlay,
                enter = GalaMotion.overlaySlideIn(),
                exit = GalaMotion.overlaySlideOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(listOf(atm.backgroundTop, atm.backgroundBase))
                        )
                ) {
                    if (active69Slide != null) {
                        Protocol69BackdropImages(slide = active69Slide)
                    }
                    FontSelectorScreen(
                        appliedFontId = preferences.selectedFontId,
                        appliedScope = preferences.fontScope,
                        appliedTextWeight = preferences.textWeightLevel,
                        customFonts = customFonts,
                        fontStore = viewModel.customFontStore,
                        onApplyFont = { id, scope, weight ->
                            homeFontPreviewId = null
                            homeFontPreviewScope = null
                            homeFontPreviewWeight = null
                            viewModel.setSelectedFontId(id)
                            viewModel.setFontScope(scope)
                            viewModel.setTextWeightLevel(weight)
                        },
                        onResetDefault = {
                            homeFontPreviewId = null
                            homeFontPreviewScope = null
                            homeFontPreviewWeight = null
                            viewModel.resetFontToDefault()
                        },
                        onPreviewOnHome = { opt, scope, weight ->
                            homeFontPreviewId = opt.id
                            homeFontPreviewScope = scope
                            homeFontPreviewWeight = weight
                            showFontSelectorOverlay = false
                            showStudioOverlay = false
                            destination = GalaDestination.HOME
                        },
                        onImportFont = { uri, displayName, originalName, onImported ->
                            viewModel.importCustomFont(uri, displayName, originalName, onImported)
                        },
                        onDeleteCustomFont = viewModel::deleteCustomFont,
                        onBack = {
                            uiFeedback?.buttonTap()
                            showFontSelectorOverlay = false
                        }
                    )
                }
            }

            // Full-Screen Expandable Now Playing Sheet with fluid cubic-bezier transition
            AnimatedVisibility(
                visible = isNowPlayingExpanded && nowPlayingDisplayTrack != null,
                enter = GalaMotion.sheetExpandEnter(),
                exit = GalaMotion.sheetExpandExit()
            ) {
                nowPlayingDisplayTrack?.let { track ->
                    val liveSnapshot by viewModel.playbackSnapshot.collectAsStateWithLifecycle()
                    GalaVisualizerScope(viewModel.visualizerFrame) { vizFrame ->
                        NowPlayingOverlay(
                            track = track,
                            snapshot = liveSnapshot,
                            lyricsEntity = currentLyrics,
                            queueTracks = queueTracks,
                            allTracksByBpm = allTracksByBpm,
                            visualizerFrame = vizFrame,
                            visualizerStyle = preferences.visualizerStyle,
                            visualizerSettings = VisualizerSettings(
                                sensitivity = preferences.visualizerSensitivity,
                                bounce = preferences.visualizerBounce,
                                damping = preferences.visualizerDamping,
                                glow = preferences.visualizerGlow
                            ),
                            onCollapse = {
                                uiFeedback?.buttonTap()
                                isNowPlayingExpanded = false
                            },
                            onPlayPause = {
                                uiFeedback?.buttonTap()
                                viewModel.togglePlayPause()
                            },
                            onSeek = viewModel::seekTo,
                            onSkipNext = {
                                uiFeedback?.trackChange(forward = true)
                                val curStream = activeOnlineStream
                                if (curStream != null) {
                                    onlineViewModel.skipInUpNext(
                                        forward = true,
                                        currentTitle = curStream.title,
                                        currentArtist = curStream.artist,
                                        userInitiatedSkip = true
                                    ) { nextStream ->
                                        viewModel.playOnlineStream(nextStream)
                                    }
                                } else {
                                    viewModel.skipNext()
                                }
                            },
                            onSkipPrevious = {
                                uiFeedback?.trackChange(forward = false)
                                val curStream = activeOnlineStream
                                if (curStream != null) {
                                    val handled = onlineViewModel.skipInUpNext(
                                        forward = false,
                                        currentTitle = curStream.title,
                                        currentArtist = curStream.artist
                                    ) { prevStream ->
                                        viewModel.playOnlineStream(prevStream)
                                    }
                                    if (!handled) viewModel.seekTo(0L)
                                } else {
                                    viewModel.skipPrevious()
                                }
                            },
                            onToggleShuffle = {
                                uiFeedback?.toggleChanged(!playbackSnapshot.shuffleEnabled)
                                viewModel.toggleShuffle()
                            },
                            onCycleRepeat = {
                                uiFeedback?.buttonTap()
                                viewModel.cycleRepeat()
                            },
                            onToggleFavorite = {
                                val curStream = activeOnlineStream
                                if (curStream != null) {
                                    uiFeedback?.toggleChanged(!track.isFavorite)
                                    onlineViewModel.toggleLikeForStream(curStream)
                                } else {
                                    uiFeedback?.toggleChanged(!track.isFavorite)
                                    viewModel.toggleFavorite(track)
                                }
                            },
                            onSelectVisualizerStyle = { style ->
                                uiFeedback?.buttonTap()
                                viewModel.setVisualizerStyle(style)
                            },
                            eyeLayoutModeName = preferences.eyeLayoutMode,
                            eyeSpinIntensityName = preferences.eyeSpinIntensity,
                            onSelectEyeLayoutMode = viewModel::setEyeLayoutMode,
                            onSelectEyeSpinIntensity = viewModel::setEyeSpinIntensity,
                            onUpdateSensitivity = viewModel::setVisualizerSensitivity,
                            onUpdateBounce = viewModel::setVisualizerBounce,
                            onUpdateDamping = viewModel::setVisualizerDamping,
                            onUpdateGlow = viewModel::setVisualizerGlow,
                            onApplyVisualizerPreset = { s, b, d, g ->
                                uiFeedback?.buttonTap()
                                viewModel.applyVisualizerPreset(s, b, d, g)
                            },
                            onOpenEqualizer = {
                                uiFeedback?.tabSwitch()
                                showEqualizerOverlay = true
                            },
                            onImportLrc = { lrcPickerLauncher.launch(arrayOf("*/*")) },
                            onSaveLyrics = { raw -> viewModel.saveLyricsForCurrent(raw) },
                            onNudgeLyricsOffset = viewModel::nudgeLyricsOffset,
                            lyricsFetchState = lyricsFetchState,
                            onFetchOnlineLyrics = { auto -> viewModel.fetchOnlineLyricsForCurrent(autoTriggered = auto) },
                            onPlayFromQueueList = { selected, orderedList ->
                                playLocalTrack(selected, orderedList)
                            },
                            onRemoveFromQueue = viewModel::removeFromQueue,
                            onMoveQueueItem = viewModel::moveQueueItem,
                            onSetSleepTimer = viewModel::setSleepTimerMinutes,
                            dynamicArtEnabled = preferences.dynamicArtEnabled,
                            onToggleDynamicArt = viewModel::setDynamicArtEnabled,
                            onSaveManualAnalysis = { bpm, energy, mood ->
                                if (activeOnlineStream == null) {
                                    viewModel.updateManualAnalysis(track.fingerprint, bpm, energy, mood)
                                }
                            },
                            swipeToChangeEnabled = preferences.swipeToChangeEnabled,
                            activeOnlineStream = activeOnlineStream,
                            isSwitchingVideoMode = onlineUiState.isSwitchingVideoMode,
                            activeQualityInfo = activeQualityInfo,
                            videoSize = videoSize,
                            hasRenderedFirstFrame = hasRenderedFirstFrame,
                            onAttachVideoTextureView = viewModel::attachVideoTextureView,
                            onClearVideoTextureView = viewModel::clearVideoTextureView,
                            onYouTubeControllerReady = { ctrl ->
                                activeYtControllerRef.value = ctrl
                            },
                            onYouTubeControllerDisposed = {
                                activeYtControllerRef.value = null
                                viewModel.updateExternalPlaybackState(isPlaying = false, isBuffering = false)
                            },
                            onYouTubeStateChanged = viewModel::updateExternalPlaybackState,
                            onYouTubeProgressChanged = viewModel::updateExternalProgress,
                            onYouTubeDurationChanged = viewModel::updateExternalDuration,
                            onYouTubeEnded = {
                                advanceOnlineTrack()
                            },
                            onYouTubeError = { failedStream, positionMs ->
                                if (!preferences.offlineMode) {
                                    onlineViewModel.fallbackToSoundCloudAudio(
                                        stream = failedStream,
                                        positionMs = positionMs,
                                        reasonLabel = "Audio mode · YT Music"
                                    ) { audioStream, resumePos ->
                                        viewModel.playOnlineStream(
                                            stream = audioStream,
                                            seekPositionMs = resumePos,
                                            isRetry = true
                                        )
                                    }
                                }
                            },
                            onSwitchToAudioFallback = { ytStream, positionMs ->
                                if (!preferences.offlineMode) {
                                    onlineViewModel.fallbackToSoundCloudAudio(
                                        stream = ytStream,
                                        positionMs = positionMs,
                                        reasonLabel = "Audio mode · YT Music",
                                        positionProvider = { viewModel.playbackSnapshot.value.positionMs }
                                    ) { audioStream, resumePos ->
                                        viewModel.playOnlineStream(
                                            stream = audioStream,
                                            seekPositionMs = resumePos,
                                            isRetry = true
                                        )
                                    }
                                }
                            },
                            onSwitchToVideoMode = { audioStream, positionMs ->
                                if (!preferences.offlineMode) {
                                    onlineViewModel.switchToVideoMode(
                                        stream = audioStream,
                                        positionMs = positionMs,
                                        positionProvider = { viewModel.playbackSnapshot.value.positionMs }
                                    ) { videoStream, resumePos ->
                                        viewModel.playOnlineStream(
                                            stream = videoStream,
                                            seekPositionMs = resumePos,
                                            isRetry = true
                                        )
                                    }
                                }
                            },
                            isOfflineMode = preferences.offlineMode,
                            upNextState = upNextState,
                            queuePreloadCount = preferences.playlistPreloadFullCount,
                            onSetQueuePreloadCount = { count ->
                                viewModel.setPlaylistPreloadFullCount(count)
                                onlineViewModel.setQueuePreloadCount(count)
                            },
                            queuePreloadProgressByUrl = queuePreloadProgress,
                            onSelectUpNextFilter = { filter ->
                                uiFeedback?.tabSwitch()
                                onlineViewModel.selectUpNextFilter(filter)
                            },
                            onSelectUpNextRadioChip = { chip ->
                                uiFeedback?.tabSwitch()
                                onlineViewModel.selectYtRadioChip(chip)
                            },
                            onPlayUpNextTrack = { onlineTrack ->
                                uiFeedback?.buttonTap()
                                onlineViewModel.resolveForPlayback(
                                    track = onlineTrack,
                                    keepExistingQueue = true
                                ) { stream ->
                                    viewModel.playOnlineStream(stream)
                                }
                            },
                            onLoadMoreUpNext = {
                                uiFeedback?.buttonTap()
                                onlineViewModel.loadMoreUpNext()
                            },
                            onRetryUpNext = {
                                onlineViewModel.loadUpNextForSong(
                                    title = track.title,
                                    artist = track.artist,
                                    sourcePageUrl = activeOnlineStream?.sourcePageUrl.orEmpty(),
                                    forceRefresh = true
                                )
                            },
                            onMoveUpNextTrack = onlineViewModel::moveUpNextItem,
                            onRemoveUpNextTrack = onlineViewModel::removeFromUpNext,
                            onUpNextQuickSearchChange = onlineViewModel::onQuickSearchQueryChange,
                            onUpNextQuickSearchSubmit = onlineViewModel::runQuickSearch,
                            onAddFromUpNextQuickSearch = { onlineTrack ->
                                val added = onlineViewModel.addTrackToUpNext(onlineTrack)
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (added) "Added to Up Next Mix" else "Already in Up Next Mix"
                                    )
                                }
                            },
                            queueSource = queueSource,
                            asQueueState = asQueueState,
                            onSelectQueueSource = { source: QueueSource ->
                                uiFeedback?.tabSwitch()
                                val seedId = activeOnlineStream?.sourcePageUrl?.takeIf { it.isNotBlank() }
                                    ?: track.fingerprint
                                onlineViewModel.selectQueueSource(
                                    source = source,
                                    seedTrackId = seedId,
                                    seedTitle = track.title,
                                    seedArtist = track.artist
                                )
                            },
                            onPlayAsTrack = { asTrack ->
                                uiFeedback?.buttonTap()
                                onlineViewModel.playAsTrack(asTrack) { stream ->
                                    viewModel.playOnlineStream(stream)
                                }
                            },
                            onRetryAsQueue = {
                                val seedId = activeOnlineStream?.sourcePageUrl?.takeIf { it.isNotBlank() }
                                    ?: track.fingerprint
                                onlineViewModel.ensureAsQueueForSeed(
                                    seedTrackId = seedId,
                                    seedTitle = track.title,
                                    seedArtist = track.artist,
                                    forceRefresh = true
                                )
                            },
                            onOpenAsInteractiveFallback = onlineViewModel::openAsInteractiveFallback,
                            onDismissAsInteractiveFallback = onlineViewModel::dismissAsInteractiveFallback,
                            onApplyInteractiveAsTracks = { tracksJson, seedMatchedLabel ->
                                val seedId = activeOnlineStream?.sourcePageUrl?.takeIf { it.isNotBlank() }
                                    ?: track.fingerprint
                                onlineViewModel.applyInteractiveAsTracks(
                                    seedTrackId = seedId,
                                    seedTitle = track.title,
                                    seedArtist = track.artist,
                                    tracksJson = tracksJson,
                                    seedMatchedLabel = seedMatchedLabel
                                )
                            },
                            onMoveAsTrack = onlineViewModel::moveAsTrack,
                            onRemoveAsTrack = onlineViewModel::removeAsTrack,
                            onYtVideoSlotChanged = { rect, visible ->
                                ytVideoSlotRect = rect
                                isYtVideoSlotVisible = visible
                            },
                            onYtVideoFullscreenChanged = { isFs ->
                                isYtVideoFullscreen = isFs
                            },
                            exitFullscreenRequestTick = exitYtFullscreenTick,
                            portraitQuickActionsCsv = preferences.portraitQuickActionsCsv,
                            onUpdatePortraitQuickActionsCsv = viewModel::setPortraitQuickActionsCsv,
                            onDislikeTrack = {
                                val curStream = activeOnlineStream
                                if (curStream != null) {
                                    val t = com.example.online.OnlineTrack(
                                        title = curStream.title,
                                        artist = curStream.artist,
                                        pageUrl = curStream.sourcePageUrl,
                                        durationSeconds = curStream.durationSeconds,
                                        thumbnailUrl = curStream.thumbnailUrl,
                                        service = com.example.online.OnlineService.YOUTUBE_MUSIC,
                                        genre = curStream.genre,
                                        resolvedVideoId = curStream.youtubeVideoId
                                    )
                                    onlineViewModel.dislikeTrack(t, genreHint = curStream.genre)
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("We'll show less like \"${curStream.title}\"")
                                    }
                                    advanceOnlineTrack()
                                } else {
                                    viewModel.hideTrack(track)
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Hidden \"${track.title}\" from library")
                                    }
                                    viewModel.skipNext()
                                }
                            },
                            isBuffering = isPlaybackBuffering
                        )
                    }
                }
            }

            // Persistent background-capable YouTube IFrame player: sits pixel-aligned inside
            // Now Playing's 1:1 rounded video frame when visible, and shrinks to 1dp behind the UI
            // (never disposed/paused) when collapsed, in Lyrics/Queue/Browser, or screen-off.
            val persistentYtStream = activeOnlineStream?.takeIf {
                it.isYouTubeIframe && it.youtubeVideoId.isNotBlank()
            }
            if (persistentYtStream != null) {
                val slot = ytVideoSlotRect
                val origin = themeRipple.rootOriginInWindow
                val localDensity = LocalDensity.current
                val canDisplayYtInline = isNowPlayingExpanded &&
                    isYtVideoSlotVisible &&
                    slot != null &&
                    slot.width > 1f &&
                    slot.height > 1f &&
                    !showEqualizerOverlay &&
                    !showStudioOverlay &&
                    !showGlassStudioOverlay &&
                    !showFontSelectorOverlay &&
                    !asQueueState.showInteractiveFallback
                val ytContainerModifier = if (canDisplayYtInline && slot != null) {
                    val slotW = with(localDensity) { slot.width.toDp() }
                    val slotH = with(localDensity) { slot.height.toDp() }
                    val offX = (slot.left - origin.x).roundToInt()
                    val offY = (slot.top - origin.y).roundToInt()
                    Modifier
                        .offset { IntOffset(offX, offY) }
                        .size(slotW, slotH)
                        .clip(RoundedCornerShape(if (isYtVideoFullscreen) 0.dp else 18.dp))
                        .zIndex(2f)
                } else {
                    Modifier
                        .offset { IntOffset(0, 0) }
                        .size(1.dp)
                        .graphicsLayer { alpha = 0.01f }
                        .zIndex(-10f)
                }
                Box(modifier = ytContainerModifier) {
                    YouTubeIframePlayerView(
                        videoId = persistentYtStream.youtubeVideoId,
                        startSeconds = (positionMsProvider() / 1000f).coerceAtLeast(0f),
                        posterUrl = persistentYtStream.thumbnailUrl,
                        isVisibleInStage = canDisplayYtInline,
                        backgroundPlayback = true,
                        videoContentScale = if (canDisplayYtInline && !isYtVideoFullscreen) 1.78f else 1f,
                        onControllerReady = { ctrl ->
                            activeYtControllerRef.value = ctrl
                        },
                        onControllerDisposed = {
                            activeYtControllerRef.value = null
                            viewModel.updateExternalPlaybackState(isPlaying = false, isBuffering = false)
                        },
                        onStateChanged = viewModel::updateExternalPlaybackState,
                        onProgressChanged = viewModel::updateExternalProgress,
                        onDurationChanged = viewModel::updateExternalDuration,
                        onEnded = {
                            advanceOnlineTrack()
                        },
                        onError = {
                            if (!preferences.offlineMode) {
                                val failedStream = viewModel.activeOnlineStream.value ?: persistentYtStream
                                onlineViewModel.fallbackToSoundCloudAudio(
                                    stream = failedStream,
                                    positionMs = positionMsProvider(),
                                    reasonLabel = "Audio mode · YT Music"
                                ) { audioStream, resumePos ->
                                    viewModel.playOnlineStream(
                                        stream = audioStream,
                                        seekPositionMs = resumePos,
                                        isRetry = true
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Render fullscreen YT IFrame tap-shield and auto-hiding controls ABOVE the zIndex(2f) WebView.
                if (canDisplayYtInline && isYtVideoFullscreen && slot != null) {
                    nowPlayingDisplayTrack?.let { fsTrack ->
                        val slotW = with(localDensity) { slot.width.toDp() }
                        val slotH = with(localDensity) { slot.height.toDp() }
                        val offX = (slot.left - origin.x).roundToInt()
                        val offY = (slot.top - origin.y).roundToInt()
                        val liveFsSnapshot by viewModel.playbackSnapshot.collectAsStateWithLifecycle()
                        val fsDuration = liveFsSnapshot.durationMs.coerceAtLeast(fsTrack.durationMs).coerceAtLeast(1L)
                        LandscapeFullscreenVideoControlsChrome(
                            track = fsTrack,
                            snapshot = liveFsSnapshot,
                            durationMs = fsDuration,
                            isResolvingNext = upNextState.resolvingPageUrl != null,
                            qualityBadge = "",
                            onPlayPause = {
                                uiFeedback?.buttonTap()
                                viewModel.togglePlayPause()
                            },
                            onSeek = viewModel::seekTo,
                            onSkipNext = {
                                uiFeedback?.trackChange(forward = true)
                                onlineViewModel.skipInUpNext(
                                    forward = true,
                                    currentTitle = persistentYtStream.title,
                                    currentArtist = persistentYtStream.artist,
                                    userInitiatedSkip = true
                                ) { nextStream ->
                                    viewModel.playOnlineStream(nextStream)
                                }
                            },
                            onSkipPrevious = {
                                uiFeedback?.trackChange(forward = false)
                                val handled = onlineViewModel.skipInUpNext(
                                    forward = false,
                                    currentTitle = persistentYtStream.title,
                                    currentArtist = persistentYtStream.artist
                                ) { prevStream ->
                                    viewModel.playOnlineStream(prevStream)
                                }
                                if (!handled) viewModel.seekTo(0L)
                            },
                            onToggleFavorite = {
                                uiFeedback?.toggleChanged(!fsTrack.isFavorite)
                                onlineViewModel.toggleLikeForStream(persistentYtStream)
                            },
                            onCycleRepeat = {
                                uiFeedback?.buttonTap()
                                viewModel.cycleRepeat()
                            },
                            onSwitchToAudioMode = {
                                if (!preferences.offlineMode) {
                                    val curStream = viewModel.activeOnlineStream.value ?: persistentYtStream
                                    onlineViewModel.fallbackToSoundCloudAudio(
                                        stream = curStream,
                                        positionMs = positionMsProvider(),
                                        reasonLabel = "Audio mode · YT Music"
                                    ) { audioStream, resumePos ->
                                        viewModel.playOnlineStream(
                                            stream = audioStream,
                                            seekPositionMs = resumePos,
                                            isRetry = true
                                        )
                                    }
                                }
                            },
                            onExitFullscreen = {
                                exitYtFullscreenTick++
                            },
                            modifier = Modifier
                                .offset { IntOffset(offX, offY) }
                                .size(slotW, slotH)
                                .zIndex(4f)
                        )
                    }
                }
            }

            // Equalizer Overlay (opened from inside the player menu)
            AnimatedVisibility(
                visible = showEqualizerOverlay,
                enter = GalaMotion.overlaySlideIn(),
                exit = GalaMotion.overlaySlideOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(listOf(atm.backgroundTop, atm.backgroundBase))
                        )
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                ) {
                    if (active69Slide != null) {
                        Protocol69BackdropImages(slide = active69Slide)
                    }
                    EqualizerScreen(
                        eqEnabled = preferences.eqEnabled,
                        presets = eqPresets,
                        activePresetId = preferences.activeEqPresetId,
                        bandLevels = draftBands,
                        bassBoost = draftBass,
                        virtualizer = draftVirt,
                        reverbPreset = draftReverb,
                        playbackSpeed = preferences.playbackSpeed,
                        hardwareState = eqHardware,
                        onToggleEnabled = viewModel::setEqEnabled,
                        onSelectPreset = viewModel::selectEqPreset,
                        onUpdateBand = viewModel::updateDraftBand,
                        onUpdateBass = viewModel::updateDraftBass,
                        onUpdateVirtualizer = viewModel::updateDraftVirtualizer,
                        onUpdateReverb = viewModel::updateDraftReverb,
                        onChangePlaybackSpeed = viewModel::setPlaybackSpeed,
                        onSaveCustomPreset = viewModel::saveCurrentAsCustomPreset,
                        onDeletePreset = viewModel::deleteCustomEqPreset,
                        onBack = {
                            uiFeedback?.buttonTap()
                            showEqualizerOverlay = false
                        },
                        contentPadding = PaddingValues(bottom = 24.dp)
                    )
                }
            }

            // Translucent flowing energy wave sweeping across the app (non-Now-Playing origins)
            if (!isNowPlayingExpanded && !inBrowser) {
                ThemeEnergyWaveOverlay(
                    controller = themeRipple
                )
            }

            // Secret visual-only cosmic & DJ mode overlay (only subscribe to FFT frames while active)
            if (secretEgg.activeMode != SecretEggMode.NONE) {
                GalaVisualizerScope(viewModel.visualizerFrame) { vizFrame ->
                    GalaPositionScope(positionMsFlow, positionMsProvider) { livePosMs ->
                        SecretEggOverlayHost(
                            controller = secretEgg,
                            visualizerFrame = vizFrame,
                            trackTitle = currentTrack?.let { customTrackTitles[it.fingerprint] ?: it.title },
                            isPlaying = playbackSnapshot.isPlaying,
                            positionMs = livePosMs,
                            durationMs = playbackSnapshot.durationMs.coerceAtLeast(currentTrack?.durationMs ?: 0L),
                            onTogglePlayPause = {
                                viewModel.togglePlayPause()
                            },
                            onSeek = viewModel::seekTo
                        )
                    }
                }
            }

            // Live Home adaptation when a track reaches >=50% playback (once per track)
            LaunchedEffect(viewModel, onlineViewModel) {
                var lastHalfAdaptedKey = ""
                viewModel.playbackSnapshot.collect { snap ->
                    val dur = snap.durationMs
                    if (snap.isPlaying && dur > 10_000L && snap.positionMs >= dur / 2L) {
                        val online = viewModel.activeOnlineStream.value
                        val local = viewModel.currentTrack.value
                        if (online != null && online.sourcePageUrl.isNotBlank()) {
                            val key = "sc|${online.sourcePageUrl}"
                            if (lastHalfAdaptedKey != key) {
                                lastHalfAdaptedKey = key
                                onlineViewModel.adaptHomeForPlayedTrack(
                                    title = online.title,
                                    artist = online.artist,
                                    sourcePageUrl = online.sourcePageUrl,
                                    genreHint = "",
                                    force = true
                                )
                            }
                        } else if (local != null) {
                            val key = "loc|${local.fingerprint}"
                            if (lastHalfAdaptedKey != key) {
                                lastHalfAdaptedKey = key
                                viewModel.recordLocalTrackCompletedHalf(local)
                                if (!viewModel.preferences.value.offlineMode) {
                                    onlineViewModel.adaptHomeForPlayedTrack(
                                        title = local.title,
                                        artist = local.artist,
                                        sourcePageUrl = "",
                                        genreHint = local.moodTag.displayName,
                                        force = true
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Gala Player Entry Animation (no onboarding preferences or tutorial overlay on fresh start)
            if (showSplash) {
                GalaEntrySplash(onFinished = { showSplash = false })
            }
        }

        // Track Options Bottom Sheet
        trackForMenu?.let { track ->
            ModalBottomSheet(
                onDismissRequest = { trackForMenu = null },
                containerColor = glassTokens.modalFill,
                contentColor = atm.textPrimary
            ) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text(track.title, style = MaterialTheme.typography.titleLarge, color = atm.textPrimary, maxLines = 1)
                    Text("${track.artist} · ${track.formatBadge}", style = MaterialTheme.typography.bodyMedium, color = atm.textSecondary)
                    Spacer(modifier = Modifier.height(12.dp))
                    SheetActionRow(Icons.Rounded.PlayArrow, "Play now") {
                        playLocalTrack(track, allTracks)
                        trackForMenu = null
                    }
                    SheetActionRow(Icons.Rounded.QueuePlayNext, "Play next") {
                        viewModel.addToQueueNext(track)
                        trackForMenu = null
                    }
                    SheetActionRow(Icons.Rounded.QueueMusic, "Start Up Next Radio") {
                        viewModel.playUpNextRadio(track)
                        trackForMenu = null
                    }
                    SheetActionRow(
                        if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        if (track.isFavorite) "Remove from Favorites" else "Add to Favorites"
                    ) {
                        viewModel.toggleFavorite(track)
                        trackForMenu = null
                    }
                    SheetActionRow(Icons.Rounded.PlaylistAdd, "Add to playlist") {
                        trackForPlaylistAdd = track
                        trackForMenu = null
                    }
                    SheetActionRow(Icons.Rounded.VisibilityOff, "Not interested (show less)") {
                        viewModel.markTrackNotInterested(track)
                        trackForMenu = null
                    }
                    if (menuOpenedFromLibrary) {
                        SheetActionRow(Icons.Rounded.Edit, "Rename song") {
                            trackForRename = track
                            trackForMenu = null
                        }
                        SheetActionRow(Icons.Rounded.Image, "Change cover image") {
                            pendingCoverTrackFp = track.fingerprint
                            trackForMenu = null
                            customTrackCoverPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        if (customTrackArtPaths.containsKey(track.fingerprint)) {
                            SheetActionRow(Icons.Rounded.RestartAlt, "Remove custom cover") {
                                viewModel.removeCustomTrackArtwork(track.fingerprint)
                                trackForMenu = null
                            }
                        }
                    }
                    SheetActionRow(Icons.Rounded.VisibilityOff, "Hide from library") {
                        trackForMenu = null
                        viewModel.hideTrack(track)
                        coroutineScope.launch {
                            val res = snackbarHostState.showSnackbar(
                                message = "Hidden \"${track.title}\"",
                                actionLabel = "Undo",
                                duration = SnackbarDuration.Short
                            )
                            if (res == SnackbarResult.ActionPerformed) {
                                viewModel.unhideTrack(track.fingerprint)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                }
            }
        }

        // Rename Song Dialog (opened only from Library tab 3-dot menu)
        trackForRename?.let { track ->
            var editedTitle by remember(track.fingerprint) { mutableStateOf(track.title) }
            val hasCustomTitle = customTrackTitles.containsKey(track.fingerprint)
            AlertDialog(
                onDismissRequest = { trackForRename = null },
                containerColor = glassTokens.modalFill,
                title = { Text("Rename Song", color = atm.textPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = editedTitle,
                            onValueChange = { editedTitle = it },
                            label = { Text("Song title") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rename_song_input")
                        )
                        if (hasCustomTitle) {
                            TextButton(
                                onClick = {
                                    viewModel.resetTrackTitle(track.fingerprint)
                                    trackForRename = null
                                }
                            ) {
                                Text("Reset to original title", color = atm.secondary)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (editedTitle.isNotBlank()) {
                                viewModel.renameTrack(track.fingerprint, editedTitle)
                                trackForRename = null
                            }
                        }
                    ) { Text("Save") }
                },
                dismissButton = {
                    TextButton(onClick = { trackForRename = null }) { Text("Cancel") }
                }
            )
        }

        // Add-to-Playlist Picker Dialog
        trackForPlaylistAdd?.let { track ->
            val manualPlaylists = playlists.filter { !it.isSmart }
            AlertDialog(
                onDismissRequest = { trackForPlaylistAdd = null },
                containerColor = glassTokens.modalFill,
                title = { Text("Add to Playlist", color = atm.textPrimary) },
                text = {
                    if (manualPlaylists.isEmpty()) {
                        Text("Create a playlist in the Playlists tab first.", style = MaterialTheme.typography.bodyMedium, color = atm.textSecondary)
                    } else {
                        Column(
                            modifier = Modifier
                                .heightIn(max = 320.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            manualPlaylists.forEach { pl ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            viewModel.addTrackToPlaylist(pl.id, track)
                                            trackForPlaylistAdd = null
                                        }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = atm.primary, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(pl.name, style = MaterialTheme.typography.bodyLarge, color = atm.textPrimary)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { trackForPlaylistAdd = null }) { Text("Close") }
                }
            )
        }

        // GitHub Releases In-App Update Dialog
        if (showUpdateDialog) {
            AppUpdateDialog(
                state = updateState,
                onStartDownload = appUpdateViewModel::startDownload,
                onCancelDownload = appUpdateViewModel::cancelDownload,
                onProceedInstall = {
                    appUpdateViewModel.proceedWithInstall(context)?.let { msg ->
                        coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                },
                onSaveApkToDownloads = {
                    appUpdateViewModel.saveUpdateToDownloads { msg ->
                        coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                },
                onUninstallCurrent = {
                    appUpdateViewModel.uninstallCurrentVersion(context)?.let { msg ->
                        coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                },
                onSkipVersion = appUpdateViewModel::skipVersion,
                onDismiss = appUpdateViewModel::dismissDialog
            )
        }

        AnimatedVisibility(
            visible = !activeSharedUrl.isNullOrBlank(),
            enter = fadeIn(tween(180)) + slideInVertically(tween(240)) { it / 6 },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { it / 6 }
        ) {
            activeSharedUrl?.let { sharedLink ->
                com.example.ui.screens.ShareDownloadOverlay(
                    sharedUrl = sharedLink,
                    onDismiss = { activeSharedUrl = null },
                    onOpenInBrowser = { url ->
                        activeSharedUrl = null
                        browserViewModel.newTab(initialUrl = url)
                        destination = GalaDestination.BROWSER
                    },
                    onStartFormatDownload = { media, opt ->
                        val mgr = galaAppInstance?.shareMediaDownloadManager
                        mgr?.startFormatDownload(media, opt) { res ->
                            coroutineScope.launch {
                                val msg = res.fold(
                                    onSuccess = { "Saved to ${it.displayPath}" },
                                    onFailure = { it.message ?: "Download failed" }
                                )
                                snackbarHostState.showSnackbar(msg)
                            }
                        }
                        if (opt.category == com.example.share.ShareFormatCategory.VIDEO) {
                            destination = GalaDestination.VIDEOS
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Downloading video — tracking in Video Player")
                            }
                        } else if (opt.category == com.example.share.ShareFormatCategory.MUSIC) {
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Downloading audio in background…")
                            }
                        } else {
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Downloading image in background…")
                            }
                        }
                    },
                    onStartSubtitleDownload = { media, sub ->
                        val mgr = galaAppInstance?.shareMediaDownloadManager
                        mgr?.startSubtitleDownload(media, sub) { res ->
                            coroutineScope.launch {
                                val msg = res.fold(
                                    onSuccess = { "Saved subtitles to ${it.displayPath}" },
                                    onFailure = { it.message ?: "Subtitle download failed" }
                                )
                                snackbarHostState.showSnackbar(msg)
                            }
                        }
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("Downloading subtitles in background…")
                        }
                    },
                    onDownloadFinished = { done ->
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("Saved to ${done.displayPath}")
                        }
                    }
                )
            }
        }

    }
    }
}

@Composable
private fun SheetActionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    val atm = LocalGalaAtmosphere.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = atm.primary, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = atm.textPrimary)
    }
}

@Composable
private fun GalaVisualizerScope(
    flow: kotlinx.coroutines.flow.StateFlow<com.example.model.VisualizerFrame>,
    content: @Composable (com.example.model.VisualizerFrame) -> Unit
) {
    val frame by flow.collectAsStateWithLifecycle()
    content(frame)
}

@Composable
private fun GalaPositionScope(
    flow: kotlinx.coroutines.flow.StateFlow<Long>?,
    fallback: () -> Long,
    content: @Composable (Long) -> Unit
) {
    if (flow != null) {
        val posMs by flow.collectAsStateWithLifecycle()
        content(posMs)
    } else {
        content(fallback())
    }
}
