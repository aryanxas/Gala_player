package com.example.ui

import android.Manifest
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.QueueMusic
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
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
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
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.BrowserBeatPlayerCircle
import com.example.ui.components.BrowserHoldToCollapseMiniBar
import com.example.ui.components.EnergyOriginMode
import com.example.ui.components.FloatingMiniPlayer
import com.example.ui.components.GalaEntrySplash
import com.example.ui.components.GalaMotion
import com.example.ui.components.LocalCustomAppLogo
import com.example.ui.components.LocalCustomTrackArtwork
import com.example.feedback.LocalUiFeedback
import com.example.ui.components.LocalThemeRippleController
import com.example.ui.components.ThemeEnergyBackdropCanvas
import com.example.ui.components.ThemeEnergyWaveOverlay
import com.example.data.youtube.YouTubeSessionStore
import com.example.ui.components.YouTubeFirstLaunchPromptDialog
import com.example.ui.components.YouTubePlayerHost
import com.example.ui.components.YouTubeSignInDialog
import com.example.ui.components.rememberThemeRippleController
import com.example.ui.screens.BrowserScreen
import com.example.ui.screens.EqualizerScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.NowPlayingOverlay
import com.example.ui.screens.PlaylistsScreen
import com.example.ui.screens.SettingsSyncScreen
import com.example.ui.theme.GalaTheme
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.computeTargetAtmosphere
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
import com.example.ui.viewmodel.YouTubeMusicViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class GalaDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("Home", Icons.Rounded.Home, Icons.Outlined.Home),
    LIBRARY("Library", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
    PLAYLISTS("Playlists", Icons.Rounded.QueueMusic, Icons.Outlined.QueueMusic),
    EQUALIZER("EQ", Icons.Rounded.Equalizer, Icons.Outlined.Equalizer),
    BROWSER("Browser", Icons.Rounded.Public, Icons.Outlined.Public)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalaApp(
    viewModel: GalaViewModel,
    incomingAudioUri: Uri? = null,
    onConsumeIncomingUri: () -> Unit = {}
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
    val playbackSnapshot by viewModel.playbackSnapshot.collectAsStateWithLifecycle()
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
    var askedPermissionOnce by rememberSaveable { mutableStateOf(false) }

    var showSplash by rememberSaveable { mutableStateOf(true) }
    var showFirstLaunchSignInPrompt by rememberSaveable { mutableStateOf(false) }
    var destination by rememberSaveable { mutableStateOf(GalaDestination.HOME) }
    var showStudioOverlay by rememberSaveable { mutableStateOf(false) }
    var browserChromeHidden by remember { mutableStateOf(false) }
    var browserPlayerExpanded by rememberSaveable { mutableStateOf(false) }
    var browserCircleX by rememberSaveable { mutableStateOf<Float?>(null) }
    var browserCircleY by rememberSaveable { mutableStateOf<Float?>(null) }
    var autoCollapseTick by remember { mutableStateOf(0) }
    var isNowPlayingExpanded by rememberSaveable { mutableStateOf(false) }
    var trackForMenu by remember { mutableStateOf<TrackEntity?>(null) }
    var menuOpenedFromLibrary by remember { mutableStateOf(false) }
    var trackForRename by remember { mutableStateOf<TrackEntity?>(null) }
    var pendingCoverTrackFp by remember { mutableStateOf<String?>(null) }
    var trackForPlaylistAdd by remember { mutableStateOf<TrackEntity?>(null) }

    val browserViewModel: BrowserViewModel = viewModel()
    val appUpdateViewModel: AppUpdateViewModel = viewModel()
    val youtubeViewModel: YouTubeMusicViewModel = viewModel()
    val updateState by appUpdateViewModel.uiState.collectAsStateWithLifecycle()
    val showUpdateDialog by appUpdateViewModel.showDialog.collectAsStateWithLifecycle()
    val ytSearchFilter by youtubeViewModel.searchFilter.collectAsStateWithLifecycle()
    val ytSearchState by youtubeViewModel.searchState.collectAsStateWithLifecycle()
    val ytRelatedState by youtubeViewModel.relatedState.collectAsStateWithLifecycle()
    val ytQueue by youtubeViewModel.queue.collectAsStateWithLifecycle()
    val ytCurrentIndex by youtubeViewModel.currentIndex.collectAsStateWithLifecycle()
    val ytCurrentTrack by youtubeViewModel.currentTrack.collectAsStateWithLifecycle()
    val ytPlayerExpanded by youtubeViewModel.isPlayerExpanded.collectAsStateWithLifecycle()
    val ytIsPlaying by youtubeViewModel.isPlaying.collectAsStateWithLifecycle()
    val ytIsBuffering by youtubeViewModel.isBuffering.collectAsStateWithLifecycle()
    val ytPositionSec by youtubeViewModel.positionSec.collectAsStateWithLifecycle()
    val ytDurationSec by youtubeViewModel.durationSec.collectAsStateWithLifecycle()
    val ytVolume by youtubeViewModel.volume.collectAsStateWithLifecycle()
    val ytShuffleEnabled by youtubeViewModel.shuffleEnabled.collectAsStateWithLifecycle()
    val ytRepeatMode by youtubeViewModel.repeatMode.collectAsStateWithLifecycle()
    val ytEmbedError by youtubeViewModel.embedError.collectAsStateWithLifecycle()
    val ytLoginRequiredError by youtubeViewModel.isLoginRequiredError.collectAsStateWithLifecycle()
    val ytShowSignInDialog by youtubeViewModel.showSignInDialog.collectAsStateWithLifecycle()
    val ytIsSignedIn by youtubeViewModel.isYouTubeSignedIn.collectAsStateWithLifecycle()
    val ytAudioSessionId by youtubeViewModel.audioSessionId.collectAsStateWithLifecycle()
    val ytIsVideoMode by youtubeViewModel.isVideoMode.collectAsStateWithLifecycle()
    val ytHasVideoStream by youtubeViewModel.hasVideoStream.collectAsStateWithLifecycle()
    val ytQualityLabel by youtubeViewModel.activeQualityLabel.collectAsStateWithLifecycle()
    val ytNativePlayer by youtubeViewModel.nativePlayer.collectAsStateWithLifecycle()
    val ytUseWebFallback by youtubeViewModel.useWebFallback.collectAsStateWithLifecycle()
    val ytPreviewState by youtubeViewModel.previewState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(youtubeViewModel, playbackSnapshot.isPlaying) {
        youtubeViewModel.onRequestPauseLocalAudio = {
            if (viewModel.playbackSnapshot.value.isPlaying) {
                viewModel.togglePlayPause()
            }
        }
    }
    LaunchedEffect(youtubeViewModel) {
        youtubeViewModel.toastEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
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
            if (!preferences.offlineMode && !ytIsSignedIn && !YouTubeSessionStore.hasSeenFirstLaunchSignInPrompt()) {
                delay(650L)
                if (!ytIsSignedIn && !YouTubeSessionStore.hasSeenFirstLaunchSignInPrompt()) {
                    showFirstLaunchSignInPrompt = true
                }
            }
        }
    }
    // Silent auto-rescan & resume installer handoff whenever app returns to foreground
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                appUpdateViewModel.onHostResumed(context)
                if (ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED) {
                    viewModel.registerMediaStoreObserver()
                    viewModel.syncRefreshLibrary(showToast = false)
                }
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
    // Whenever entering Browser mode, contract the music bar into the beat-bouncing circle
    LaunchedEffect(destination) {
        if (destination == GalaDestination.BROWSER) {
            browserPlayerExpanded = false
            autoCollapseTick = 0
        }
    }
    // 1-second cooldown before contracting the expanded mini-player bar back into the circle on outside tap
    LaunchedEffect(autoCollapseTick, browserPlayerExpanded) {
        if (browserPlayerExpanded && autoCollapseTick > 0) {
            kotlinx.coroutines.delay(1_000L)
            browserPlayerExpanded = false
            autoCollapseTick = 0
        }
    }

    val mixCounts = remember(allTracks, playlists) {
        viewModel.builtInSmartMixes.associate { it.id to viewModel.tracksForSmartMix(it).size }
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

    LaunchedEffect(currentTrack?.fingerprint) {
        val originMode = when {
            isNowPlayingExpanded -> EnergyOriginMode.NOW_PLAYING_DISC
            destination == GalaDestination.HOME -> EnergyOriginMode.HOME_CAPSULE
            else -> EnergyOriginMode.MINI_THUMB
        }
        themeRipple.triggerTrackPulse(currentTrack?.fingerprint, originMode)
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

    CompositionLocalProvider(
        LocalCustomAppLogo provides customAppLogoPath,
        LocalCustomTrackArtwork provides customTrackArtPaths,
        LocalThemeRippleController provides themeRipple,
        LocalUiFeedback provides uiFeedback,
        LocalSecretEggController provides secretEgg
    ) {
    GalaTheme(
        mode = preferences.atmosphereMode,
        dynamicArtEnabled = preferences.dynamicArtEnabled,
        artColors = artColors,
        overrideAtmosphere = secretOverride
    ) {
        val atm = LocalGalaAtmosphere.current
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    themeRipple.rootOriginInWindow = coords.positionInRoot()
                }
        ) {
            val isWide = maxWidth >= 600.dp

            // Radial theme emergence backdrop sweeping seamlessly from capsule / thumbnail
            ThemeEnergyBackdropCanvas(
                controller = themeRipple,
                atm = atm
            )

            // Subtle ambient radial glow across background (skipped in OLED Neon for true #000000 black)
            if (atm.mode != AtmosphereMode.OLED_NEON) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    atm.glowPrimary.copy(alpha = if (playbackSnapshot.isPlaying) 0.22f else 0.14f),
                                    Color.Transparent
                                ),
                                radius = 900f
                            )
                        )
                )
            }

            // Full-opacity lightly blurred per-page rotating image behind content when THE 69 Effect is active
            if (active69Slide != null) {
                Protocol69BackdropImages(slide = active69Slide)
            }

            Row(modifier = Modifier.fillMaxSize()) {
                if (isWide) {
                    NavigationRail(
                        containerColor = atm.surfaceCard,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.statusBars)
                    ) {
                        Spacer(modifier = Modifier.height(16.dp))
                        GalaDestination.entries.forEach { dest ->
                            val selected = destination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (destination != dest) uiFeedback?.tabSwitch()
                                    destination = dest
                                },
                                icon = {
                                    if (dest == GalaDestination.BROWSER) {
                                        Icon(
                                            painter = painterResource(
                                                if (selected) R.drawable.ic_galaxy_filled else R.drawable.ic_galaxy_outlined
                                            ),
                                            contentDescription = dest.label,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    } else {
                                        Icon(
                                            if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    }
                                },
                                label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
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
                    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    val bottomReserved = if (isWide) {
                        (if (currentTrack != null) 96.dp else 16.dp) + navBottomInset
                    } else {
                        (if (currentTrack != null) 168.dp else 88.dp) + navBottomInset
                    }
                    val screenPadding = PaddingValues(top = 36.dp, bottom = bottomReserved)

                    AnimatedContent(
                        targetState = destination,
                        transitionSpec = {
                            GalaMotion.directionalTabTransition(
                                forward = targetState.ordinal >= initialState.ordinal
                            )
                        },
                        label = "navContent",
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.statusBars)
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
                                    youtubeViewModel.pauseFromLocalPlayback()
                                    viewModel.playTrackFromList(t, list)
                                },
                                onTrackMore = {
                                    uiFeedback?.buttonTap()
                                    menuOpenedFromLibrary = false
                                    trackForMenu = it
                                },
                                onPlaySmartMix = {
                                    uiFeedback?.buttonTap()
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
                                    val nextOffline = !preferences.offlineMode
                                    if (nextOffline) youtubeViewModel.stopPreview()
                                    viewModel.setOfflineMode(nextOffline)
                                },
                                onOpenNowPlaying = {
                                    if (currentTrack != null) {
                                        uiFeedback?.buttonTap()
                                        isNowPlayingExpanded = true
                                    }
                                },
                                onOpenStudio = {
                                    uiFeedback?.buttonTap()
                                    showStudioOverlay = true
                                },
                                searchQuery = searchQuery,
                                searchFilter = ytSearchFilter,
                                youtubeSearchState = ytSearchState,
                                currentYouTubeVideoId = ytCurrentTrack?.videoId,
                                isYouTubePlaying = ytIsPlaying,
                                onSearchChange = { query ->
                                    if (secretEgg.tryLibraryCode(query)) {
                                        viewModel.updateSearchQuery("")
                                        youtubeViewModel.onQueryChanged("")
                                    } else {
                                        viewModel.updateSearchQuery(query)
                                        youtubeViewModel.onQueryChanged(query)
                                    }
                                },
                                onSearchFilterChange = { filter ->
                                    uiFeedback?.tabSwitch()
                                    youtubeViewModel.setSearchFilter(filter)
                                },
                                onYouTubeSearchSubmit = {
                                    if (!preferences.offlineMode) {
                                        youtubeViewModel.triggerImmediateSearch(searchQuery)
                                    }
                                },
                                onYouTubeLoadMore = youtubeViewModel::loadMoreResults,
                                onPlayYouTubeTrack = { track, list ->
                                    uiFeedback?.buttonTap()
                                    if (playbackSnapshot.isPlaying) viewModel.togglePlayPause()
                                    youtubeViewModel.playNow(track, list, expand = true)
                                },
                                onPlayYouTubeNext = { track ->
                                    uiFeedback?.buttonTap()
                                    youtubeViewModel.playNext(track)
                                },
                                onAddYouTubeToQueue = { track ->
                                    uiFeedback?.buttonTap()
                                    youtubeViewModel.addToQueue(track)
                                },
                                previewState = ytPreviewState,
                                onTogglePreview = { track ->
                                    uiFeedback?.buttonTap()
                                    youtubeViewModel.togglePreview(track)
                                },
                                contentPadding = PaddingValues(bottom = bottomReserved)
                            )

                            GalaDestination.LIBRARY -> LibraryScreen(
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
                                        youtubeViewModel.onQueryChanged("")
                                    } else {
                                        viewModel.updateSearchQuery(query)
                                        youtubeViewModel.onQueryChanged(query)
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
                                    youtubeViewModel.pauseFromLocalPlayback()
                                    viewModel.playTrackFromList(t, list)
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
                                searchFilter = ytSearchFilter,
                                youtubeSearchState = ytSearchState,
                                currentYouTubeVideoId = ytCurrentTrack?.videoId,
                                isYouTubePlaying = ytIsPlaying,
                                onSearchFilterChange = { filter ->
                                    uiFeedback?.tabSwitch()
                                    youtubeViewModel.setSearchFilter(filter)
                                },
                                onYouTubeSearchSubmit = {
                                    youtubeViewModel.triggerImmediateSearch(searchQuery)
                                },
                                onYouTubeLoadMore = youtubeViewModel::loadMoreResults,
                                onPlayYouTubeTrack = { track, list ->
                                    uiFeedback?.buttonTap()
                                    if (playbackSnapshot.isPlaying) viewModel.togglePlayPause()
                                    youtubeViewModel.playNow(track, list, expand = true)
                                },
                                onPlayYouTubeNext = { track ->
                                    uiFeedback?.buttonTap()
                                    youtubeViewModel.playNext(track)
                                },
                                onAddYouTubeToQueue = { track ->
                                    uiFeedback?.buttonTap()
                                    youtubeViewModel.addToQueue(track)
                                },
                                previewState = ytPreviewState,
                                onTogglePreview = { track ->
                                    uiFeedback?.buttonTap()
                                    youtubeViewModel.togglePreview(track)
                                },
                                isOfflineMode = preferences.offlineMode,
                                onDisableOffline = { viewModel.setOfflineMode(false) },
                                contentPadding = PaddingValues(bottom = bottomReserved)
                            )

                            GalaDestination.PLAYLISTS -> PlaylistsScreen(
                                allLibraryTracks = allTracks,
                                userPlaylists = playlists,
                                getTracksForPlaylist = viewModel::tracksForPlaylist,
                                currentTrack = currentTrack,
                                isPlaying = playbackSnapshot.isPlaying,
                                onPlayTrackList = { t, list ->
                                    youtubeViewModel.pauseFromLocalPlayback()
                                    viewModel.playTrackFromList(t, list)
                                },
                                onShufflePlaylist = viewModel::playPlaylistShuffled,
                                onCreatePlaylist = viewModel::createPlaylist,
                                onRenamePlaylist = viewModel::renamePlaylist,
                                onDeletePlaylist = viewModel::deletePlaylist,
                                onAddTracksToPlaylist = viewModel::addTracksToPlaylist,
                                onMoveTrackInPlaylist = viewModel::moveTrackInPlaylist,
                                onRemoveFromPlaylist = viewModel::removeTrackFromPlaylist,
                                contentPadding = PaddingValues(bottom = bottomReserved)
                            )

                            GalaDestination.EQUALIZER -> EqualizerScreen(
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
                                contentPadding = PaddingValues(bottom = bottomReserved)
                            )

                            GalaDestination.BROWSER -> BrowserScreen(
                                browserViewModel = browserViewModel,
                                isOfflineMode = preferences.offlineMode,
                                hasActiveTrack = currentTrack != null,
                                onGoOnline = { viewModel.setOfflineMode(false) },
                                onOpenNowPlaying = {
                                    if (currentTrack != null) isNowPlayingExpanded = true
                                    else coroutineScope.launch { snackbarHostState.showSnackbar("Play a track first") }
                                },
                                onImportDownloadedAudio = { uri ->
                                    viewModel.importAudioFiles(listOf(uri))
                                },
                                onRescanLibrary = {
                                    viewModel.syncRefreshLibrary(showToast = false)
                                },
                                onShowMessage = { msg ->
                                    coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                                },
                                onChromeHiddenChange = { hidden -> browserChromeHidden = hidden },
                                onExitBrowser = { destination = GalaDestination.HOME },
                                onOutsideTapMiniPlayer = {
                                    if (browserPlayerExpanded) {
                                        autoCollapseTick++
                                    }
                                },
                                onTouchInsideMiniPlayer = {
                                    autoCollapseTick = 0
                                },
                                miniPlayerSlot = if (browserPlayerExpanded) {
                                    currentTrack?.let { track ->
                                        {
                                            GalaVisualizerScope(viewModel.visualizerFrame) { vizFrame ->
                                                BrowserHoldToCollapseMiniBar(
                                                    track = track,
                                                    isPlaying = playbackSnapshot.isPlaying,
                                                    positionMs = playbackSnapshot.positionMs,
                                                    durationMs = playbackSnapshot.durationMs.coerceAtLeast(track.durationMs),
                                                    visualizerFrame = vizFrame,
                                                    onExpandNowPlaying = { isNowPlayingExpanded = true },
                                                    onPlayPause = viewModel::togglePlayPause,
                                                    onSkipNext = viewModel::skipNext,
                                                    onSkipPrevious = viewModel::skipPrevious,
                                                    onToggleFavorite = { viewModel.toggleFavorite(track) },
                                                    onHoldCollapseToCircle = { browserPlayerExpanded = false },
                                                    swipeToChangeEnabled = preferences.swipeToChangeEnabled
                                                )
                                            }
                                        }
                                    }
                                } else null,
                                contentPadding = PaddingValues(bottom = 0.dp)
                            )
                        }
                    }

                    val inBrowserMode = destination == GalaDestination.BROWSER

                    // Persistent Floating Mini Player + Pill Navigation Bar (non-browser modes)
                    if (!inBrowserMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        atm.backgroundBase.copy(alpha = 0.78f),
                                        atm.backgroundBase
                                    )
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
                        SnackbarHost(hostState = snackbarHostState)

                        AnimatedVisibility(
                            visible = currentTrack != null,
                            enter = slideInVertically { it } + fadeIn(),
                            exit = slideOutVertically { it } + fadeOut()
                        ) {
                            currentTrack?.let { track ->
                                GalaVisualizerScope(viewModel.visualizerFrame) { vizFrame ->
                                    FloatingMiniPlayer(
                                        track = track,
                                        isPlaying = playbackSnapshot.isPlaying,
                                        positionMs = playbackSnapshot.positionMs,
                                        durationMs = playbackSnapshot.durationMs.coerceAtLeast(track.durationMs),
                                        visualizerFrame = vizFrame,
                                        onExpand = {
                                            uiFeedback?.buttonTap()
                                            isNowPlayingExpanded = true
                                        },
                                        onPlayPause = {
                                            uiFeedback?.buttonTap()
                                            if (!playbackSnapshot.isPlaying) {
                                                youtubeViewModel.pauseFromLocalPlayback()
                                            }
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
                                        swipeToChangeEnabled = preferences.swipeToChangeEnabled && destination != GalaDestination.EQUALIZER
                                    )
                                }
                            }
                        }

                        if (!isWide) {
                            Surface(
                                shape = RoundedCornerShape(26.dp),
                                color = atm.surfaceElevated,
                                border = BorderStroke(0.8.dp, atm.hairline),
                                tonalElevation = 8.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                BoxWithConstraints(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 6.dp)
                                ) {
                                    val tabCount = GalaDestination.entries.size
                                    val tabWidth = maxWidth / tabCount
                                    val indicatorOffset by animateDpAsState(
                                        targetValue = tabWidth * destination.ordinal,
                                        animationSpec = GalaMotion.bouncyDpSpring(),
                                        label = "bottomNavIndicator"
                                    )
                                    // Elastic jelly stretch pulse when hopping between tabs
                                    val pillStretch = remember { Animatable(1f) }
                                    var didSelectTabOnce by remember { mutableStateOf(false) }
                                    LaunchedEffect(destination) {
                                        if (!didSelectTabOnce) {
                                            didSelectTabOnce = true
                                        } else {
                                            pillStretch.snapTo(1.16f)
                                            pillStretch.animateTo(
                                                targetValue = 1f,
                                                animationSpec = spring(dampingRatio = 0.48f, stiffness = 420f)
                                            )
                                        }
                                    }
                                    // Bouncy gliding pill indicator behind active tab
                                    Box(
                                        modifier = Modifier
                                            .width(tabWidth)
                                            .height(52.dp)
                                            .graphicsLayer {
                                                translationX = indicatorOffset.toPx()
                                                scaleX = pillStretch.value
                                                scaleY = 1f - (pillStretch.value - 1f) * 0.45f
                                            }
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(atm.primary.copy(alpha = 0.20f))
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        GalaDestination.entries.forEach { dest ->
                                            val selected = destination == dest
                                            val interactionSource = remember { MutableInteractionSource() }
                                            val isPressed by interactionSource.collectIsPressedAsState()
                                            val iconScale by animateFloatAsState(
                                                targetValue = when {
                                                    isPressed -> 0.84f
                                                    selected -> 1.16f
                                                    else -> 1.0f
                                                },
                                                animationSpec = spring(
                                                    dampingRatio = 0.46f,
                                                    stiffness = Spring.StiffnessMedium
                                                ),
                                                label = "navIconScale_${dest.name}"
                                            )
                                            val iconLift by animateDpAsState(
                                                targetValue = if (selected) (-1.5).dp else 0.dp,
                                                animationSpec = GalaMotion.bouncyDpSpring(),
                                                label = "navIconLift_${dest.name}"
                                            )
                                            val tint by animateColorAsState(
                                                targetValue = if (selected) atm.primary else atm.textSecondary,
                                                animationSpec = tween(180),
                                                label = "navTint_${dest.name}"
                                            )
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(52.dp)
                                                    .clip(RoundedCornerShape(18.dp))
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
                                                if (dest == GalaDestination.BROWSER) {
                                                    Icon(
                                                        painter = painterResource(
                                                            if (selected) R.drawable.ic_galaxy_filled else R.drawable.ic_galaxy_outlined
                                                        ),
                                                        contentDescription = dest.label,
                                                        tint = tint,
                                                        modifier = Modifier
                                                            .size(22.dp)
                                                            .graphicsLayer {
                                                                scaleX = iconScale
                                                                scaleY = iconScale
                                                                translationY = iconLift.toPx()
                                                            }
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                        contentDescription = dest.label,
                                                        tint = tint,
                                                        modifier = Modifier
                                                            .size(22.dp)
                                                            .graphicsLayer {
                                                                scaleX = iconScale
                                                                scaleY = iconScale
                                                                translationY = iconLift.toPx()
                                                            }
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = dest.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = tint,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }
                    } else {
                        // In Browser mode: keep snackbar host at top so alerts never cover the docked bar
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )

                        // Contracted draggable beat-bouncing music thumbnail circle (hold 2s to expand to full bar)
                        val activeBrowserTrack = currentTrack
                        if (!browserPlayerExpanded && !browserChromeHidden && activeBrowserTrack != null) {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .windowInsetsPadding(WindowInsets.statusBars)
                                    .windowInsetsPadding(WindowInsets.navigationBars)
                            ) {
                                val density = LocalDensity.current
                                val circleSize = 58.dp
                                val circlePx = with(density) { circleSize.toPx() }
                                val marginPx = with(density) { 14.dp.toPx() }
                                val maxW = with(density) { maxWidth.toPx() }
                                val maxH = with(density) { maxHeight.toPx() }
                                val defaultY = (maxH - circlePx - with(density) { 78.dp.toPx() }).coerceAtLeast(marginPx)
                                val currentX = (browserCircleX ?: marginPx).coerceIn(0f, (maxW - circlePx).coerceAtLeast(0f))
                                val currentY = (browserCircleY ?: defaultY).coerceIn(0f, (maxH - circlePx).coerceAtLeast(0f))

                                GalaVisualizerScope(viewModel.visualizerFrame) { vizFrame ->
                                    BrowserBeatPlayerCircle(
                                        track = activeBrowserTrack,
                                        isPlaying = playbackSnapshot.isPlaying,
                                        positionMs = playbackSnapshot.positionMs,
                                        durationMs = playbackSnapshot.durationMs.coerceAtLeast(activeBrowserTrack.durationMs),
                                        visualizerFrame = vizFrame,
                                        offsetX = currentX,
                                        offsetY = currentY,
                                        circleSize = circleSize,
                                        onDragBy = { delta ->
                                            val baseX = browserCircleX ?: marginPx
                                            val baseY = browserCircleY ?: defaultY
                                            browserCircleX = (baseX + delta.x).coerceIn(0f, (maxW - circlePx).coerceAtLeast(0f))
                                            browserCircleY = (baseY + delta.y).coerceIn(0f, (maxH - circlePx).coerceAtLeast(0f))
                                        },
                                        onTapExpandBar = { browserPlayerExpanded = true },
                                        onHoldTransformToBar = { browserPlayerExpanded = true }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Studio & Sync Overlay (opened from Home & Library header buttons)
            AnimatedVisibility(
                visible = showStudioOverlay,
                enter = slideInHorizontally(
                    animationSpec = GalaMotion.intOffsetSpring(),
                    initialOffsetX = { it }
                ) + fadeIn(androidx.compose.animation.core.tween(220)),
                exit = slideOutHorizontally(
                    animationSpec = GalaMotion.intOffsetSpring(),
                    targetOffsetX = { it }
                ) + fadeOut(androidx.compose.animation.core.tween(180))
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
                        onToggleDynamicArt = viewModel::setDynamicArtEnabled,
                        onToggleSwipeToChange = viewModel::setSwipeToChangeEnabled,
                        onToggleOfflineMode = { enabled ->
                            if (enabled) youtubeViewModel.stopPreview()
                            viewModel.setOfflineMode(enabled)
                        },
                        onSelectVisualizerStyle = viewModel::setVisualizerStyle,
                        onResetStudio = viewModel::resetAllStudioSettings,
                        onScanDevice = requestScanDevice,
                        onImportFiles = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                        onReanalyzeAll = { viewModel.startAnalysis(forceReanalyze = true) },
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
                        onToggleHapticBassBeat = viewModel::setHapticOnBassBeat,
                        onBassIntensityChange = viewModel::setBassVibrationIntensity,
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
                        isYouTubeSignedIn = ytIsSignedIn,
                        onSignInToYouTube = youtubeViewModel::openSignInDialog,
                        onSignOutYouTube = youtubeViewModel::signOutYouTube,
                        onBack = {
                            uiFeedback?.buttonTap()
                            showStudioOverlay = false
                        },
                        contentPadding = PaddingValues(bottom = 24.dp)
                    )
                }
            }

            // Full-Screen Expandable Now Playing Sheet with fluid spring + scale transition
            AnimatedVisibility(
                visible = isNowPlayingExpanded && currentTrack != null,
                enter = slideInVertically(
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
                    initialOffsetY = { it }
                ) + scaleIn(
                    initialScale = 0.94f,
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
                ) + fadeIn(androidx.compose.animation.core.tween(240)),
                exit = slideOutVertically(
                    animationSpec = spring(dampingRatio = 0.90f, stiffness = Spring.StiffnessMedium),
                    targetOffsetY = { it }
                ) + scaleOut(targetScale = 0.96f) + fadeOut(androidx.compose.animation.core.tween(190))
            ) {
                currentTrack?.let { track ->
                    GalaVisualizerScope(viewModel.visualizerFrame) { vizFrame ->
                        NowPlayingOverlay(
                            track = track,
                            snapshot = playbackSnapshot,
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
                                if (!playbackSnapshot.isPlaying) {
                                    youtubeViewModel.pauseFromLocalPlayback()
                                }
                                viewModel.togglePlayPause()
                            },
                            onSeek = viewModel::seekTo,
                            onSkipNext = {
                                uiFeedback?.trackChange(forward = true)
                                viewModel.skipNext()
                            },
                            onSkipPrevious = {
                                uiFeedback?.trackChange(forward = false)
                                viewModel.skipPrevious()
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
                                uiFeedback?.toggleChanged(!track.isFavorite)
                                viewModel.toggleFavorite(track)
                            },
                            onSelectVisualizerStyle = { style ->
                                uiFeedback?.buttonTap()
                                viewModel.setVisualizerStyle(style)
                            },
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
                                isNowPlayingExpanded = false
                                destination = GalaDestination.EQUALIZER
                            },
                            onImportLrc = { lrcPickerLauncher.launch(arrayOf("*/*")) },
                            onSaveLyrics = { raw -> viewModel.saveLyricsForCurrent(raw) },
                            onNudgeLyricsOffset = viewModel::nudgeLyricsOffset,
                            lyricsFetchState = lyricsFetchState,
                            onFetchOnlineLyrics = { auto -> viewModel.fetchOnlineLyricsForCurrent(autoTriggered = auto) },
                            onPlayFromQueueList = { selected, orderedList ->
                                youtubeViewModel.pauseFromLocalPlayback()
                                viewModel.playTrackFromList(selected, orderedList)
                            },
                            onRemoveFromQueue = viewModel::removeFromQueue,
                            onMoveQueueItem = viewModel::moveQueueItem,
                            onSetSleepTimer = viewModel::setSleepTimerMinutes,
                            dynamicArtEnabled = preferences.dynamicArtEnabled,
                            onToggleDynamicArt = viewModel::setDynamicArtEnabled,
                            onSaveManualAnalysis = { bpm, energy, mood ->
                                viewModel.updateManualAnalysis(track.fingerprint, bpm, energy, mood)
                            },
                            swipeToChangeEnabled = preferences.swipeToChangeEnabled
                        )
                    }
                }
            }

            // Translucent flowing energy wave sweeping across the app (non-Now-Playing origins)
            if (!isNowPlayingExpanded) {
                ThemeEnergyWaveOverlay(
                    controller = themeRipple
                )
            }

            // Native Media3 / ExoPlayer YouTube Player (mini-bar + expandable sheet with Queue, Related & Live Visualizer)
            if (ytCurrentTrack != null) {
                val ytBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                val ytBottomClearance = if (currentTrack != null && destination != GalaDestination.BROWSER) {
                    156.dp + ytBottomInset
                } else {
                    84.dp + ytBottomInset
                }
                GalaVisualizerScope(viewModel.visualizerFrame) { vizFrame ->
                    YouTubePlayerHost(
                        currentTrack = ytCurrentTrack,
                        queue = ytQueue,
                        currentIndex = ytCurrentIndex,
                        relatedState = ytRelatedState,
                        isExpanded = ytPlayerExpanded,
                        isPlaying = ytIsPlaying,
                        isBuffering = ytIsBuffering,
                        positionSec = ytPositionSec,
                        durationSec = ytDurationSec,
                        volume = ytVolume,
                        shuffleEnabled = ytShuffleEnabled,
                        repeatMode = ytRepeatMode,
                        embedError = ytEmbedError,
                        isLoginRequiredError = ytLoginRequiredError,
                        isYouTubeSignedIn = ytIsSignedIn,
                        nativePlayer = ytNativePlayer,
                        visualizerFrame = vizFrame,
                        audioSessionId = ytAudioSessionId,
                        isVideoMode = ytIsVideoMode,
                        hasVideoStream = ytHasVideoStream,
                        activeQualityLabel = ytQualityLabel,
                        bottomBarClearance = ytBottomClearance,
                        onExpand = youtubeViewModel::expandPlayer,
                        onCollapse = youtubeViewModel::collapsePlayer,
                        onCloseAndClear = youtubeViewModel::clearQueue,
                        onPlayPause = youtubeViewModel::togglePlayPause,
                        onNext = { youtubeViewModel.skipNext(autoEnded = false) },
                        onPrevious = youtubeViewModel::skipPrevious,
                        onSeek = youtubeViewModel::seekTo,
                        onVolumeChange = youtubeViewModel::setVolume,
                        onToggleShuffle = youtubeViewModel::toggleShuffle,
                        onCycleRepeat = youtubeViewModel::cycleRepeat,
                        onToggleVideoMode = youtubeViewModel::toggleVideoMode,
                        onPlayTrackNow = { track, list ->
                            if (playbackSnapshot.isPlaying) viewModel.togglePlayPause()
                            youtubeViewModel.playNow(track, list, expand = true)
                        },
                        onPlayNext = youtubeViewModel::playNext,
                        onAddToQueue = youtubeViewModel::addToQueue,
                        onJumpToQueueIndex = youtubeViewModel::jumpToQueueIndex,
                        onRemoveFromQueue = youtubeViewModel::removeFromQueue,
                        onClearQueue = youtubeViewModel::clearQueue,
                        onRetryPlayback = youtubeViewModel::retryPlayback,
                        onSignInToYouTube = youtubeViewModel::openSignInDialog,
                        useWebFallback = ytUseWebFallback,
                        webPlayerCommands = youtubeViewModel.webPlayerCommand,
                        onWebPlayerReady = youtubeViewModel::onWebPlayerReady,
                        onWebPlayerStateChanged = youtubeViewModel::onWebPlayerStateChanged,
                        onWebPlayerProgress = youtubeViewModel::onWebPlayerProgress,
                        onWebPlayerFatalError = youtubeViewModel::onWebPlayerFatalError,
                        onWebRendererExhausted = youtubeViewModel::onWebRendererExhausted
                    )
                }
            }

            if (showFirstLaunchSignInPrompt) {
                YouTubeFirstLaunchPromptDialog(
                    onSignInNow = {
                        YouTubeSessionStore.markFirstLaunchSignInPromptSeen()
                        showFirstLaunchSignInPrompt = false
                        youtubeViewModel.openSignInDialog()
                    },
                    onSkip = {
                        YouTubeSessionStore.markFirstLaunchSignInPromptSeen()
                        showFirstLaunchSignInPrompt = false
                    }
                )
            }

            if (ytShowSignInDialog) {
                YouTubeSignInDialog(
                    onDismiss = youtubeViewModel::dismissSignInDialog,
                    onSignedIn = youtubeViewModel::onYouTubeSignInCompleted
                )
            }

            // Secret visual-only cosmic & DJ mode overlay (no sound, no vibration)
            GalaVisualizerScope(viewModel.visualizerFrame) { vizFrame ->
                SecretEggOverlayHost(
                    controller = secretEgg,
                    visualizerFrame = vizFrame,
                    trackTitle = currentTrack?.let { customTrackTitles[it.fingerprint] ?: it.title },
                    isPlaying = playbackSnapshot.isPlaying,
                    positionMs = playbackSnapshot.positionMs,
                    durationMs = playbackSnapshot.durationMs.coerceAtLeast(currentTrack?.durationMs ?: 0L),
                    onTogglePlayPause = {
                        if (!playbackSnapshot.isPlaying) {
                            youtubeViewModel.pauseFromLocalPlayback()
                        }
                        viewModel.togglePlayPause()
                    },
                    onSeek = viewModel::seekTo
                )
            }

            // Gala Player Entry Animation
            if (showSplash) {
                GalaEntrySplash(onFinished = { showSplash = false })
            }
        }

        // Track Options Bottom Sheet
        trackForMenu?.let { track ->
            ModalBottomSheet(
                onDismissRequest = { trackForMenu = null },
                containerColor = atm.surfaceElevated,
                contentColor = atm.textPrimary
            ) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text(track.title, style = MaterialTheme.typography.titleLarge, color = atm.textPrimary, maxLines = 1)
                    Text("${track.artist} · ${track.formatBadge}", style = MaterialTheme.typography.bodyMedium, color = atm.textSecondary)
                    Spacer(modifier = Modifier.height(12.dp))
                    SheetActionRow(Icons.Rounded.PlayArrow, "Play now") {
                        youtubeViewModel.pauseFromLocalPlayback()
                        viewModel.playTrackFromList(track, allTracks)
                        trackForMenu = null
                    }
                    SheetActionRow(Icons.Rounded.QueuePlayNext, "Play next") {
                        viewModel.addToQueueNext(track)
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
                containerColor = atm.surfaceElevated,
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
                containerColor = atm.surfaceElevated,
                title = { Text("Add to Playlist", color = atm.textPrimary) },
                text = {
                    if (manualPlaylists.isEmpty()) {
                        Text("Create a playlist in the Playlists tab first.", style = MaterialTheme.typography.bodyMedium, color = atm.textSecondary)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
