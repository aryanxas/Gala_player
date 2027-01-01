package com.example.video

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.AudioManager
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.BatteryManager
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.TextureView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.core.content.ContextCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import com.example.diagnostics.AppDiagnostics
import com.example.ui.components.GalaMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

@androidx.annotation.OptIn(UnstableApi::class)
private fun buildAllFormatExoPlayer(
    context: Context,
    audioContentType: Int,
    preferExtensionRenderers: Boolean,
    useWakeLock: Boolean = false,
    isPrivateVaultStream: Boolean = false,
    vaultManager: PrivateVaultManager? = null
): ExoPlayer {
    val appCtx = context.applicationContext
    val renderersFactory = DefaultRenderersFactory(appCtx)
        .setExtensionRendererMode(
            if (preferExtensionRenderers) {
                DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            } else {
                DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            }
        )
        .setEnableDecoderFallback(true)

    val extractorsFactory = DefaultExtractorsFactory()
        .setConstantBitrateSeekingEnabled(true)
        .setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS)
        .setTsExtractorTimestampSearchBytes(TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES * 4)

    val dataSourceFactory = if (isPrivateVaultStream && vaultManager != null) {
        EncryptedVaultDataSource.Factory(vaultManager)
    } else {
        DefaultDataSource.Factory(appCtx)
    }
    val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)

    return ExoPlayer.Builder(appCtx, renderersFactory)
        .setMediaSourceFactory(mediaSourceFactory)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(audioContentType)
                .build(),
            true
        )
        .setHandleAudioBecomingNoisy(true)
        .apply {
            if (useWakeLock) setWakeMode(C.WAKE_MODE_LOCAL)
        }
        .build()
}

private fun languageLabelToBcp47(label: String): String? = when (label.trim().lowercase(Locale.US)) {
    "english" -> "en"
    "हिन्दी", "hindi" -> "hi"
    "japanese" -> "ja"
    "spanish" -> "es"
    "korean" -> "ko"
    else -> null
}

private fun buildVideoMediaItem(video: LocalVideoItem, includeMimeHint: Boolean): MediaItem {
    val builder = MediaItem.Builder()
        .setMediaId(video.stableKey)
        .setUri(video.contentUri)
    if (includeMimeHint) {
        val hint = VideoLibraryRepository.mimeTypeForExtension(video.fileName)
            .takeIf { it != "video/*" && it.isNotBlank() }
            ?: video.mimeType.takeIf { it != "video/*" && it.isNotBlank() }
        if (hint != null) {
            builder.setMimeType(hint)
        }
    }
    return builder.build()
}

/**
 * Holds a lightweight background-audio ExoPlayer instance when the user chooses
 * "Play in background" from a video's overflow menu or the fullscreen viewer.
 */
object BackgroundVideoAudioHolder {
    private var bgPlayer: ExoPlayer? = null
    private var bgListener: Player.Listener? = null
    var activeVideoTitle by mutableStateOf<String?>(null)
        private set

    @androidx.annotation.OptIn(UnstableApi::class)
    fun start(context: Context, video: LocalVideoItem, startPositionMs: Long = 0L) {
        if (video.contentUri.scheme == VaultVideoEntry.VAULT_URI_SCHEME) return
        stop()
        val player = buildAllFormatExoPlayer(
            context = context,
            audioContentType = C.AUDIO_CONTENT_TYPE_MUSIC,
            preferExtensionRenderers = false,
            useWakeLock = true
        )
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    stop()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                AppDiagnostics.warn(
                    "VideoBgAudio",
                    "Background audio error for '${video.fileName}': ${error.errorCodeName}",
                    code = error.errorCodeName
                )
                stop()
            }
        }
        player.addListener(listener)
        player.setMediaItem(buildVideoMediaItem(video, includeMimeHint = false), startPositionMs.coerceAtLeast(0L))
        player.prepare()
        player.play()
        bgPlayer = player
        bgListener = listener
        activeVideoTitle = video.fileName
    }

    fun stop() {
        val player = bgPlayer
        val listener = bgListener
        bgPlayer = null
        bgListener = null
        activeVideoTitle = null
        if (player != null) {
            if (listener != null) runCatching { player.removeListener(listener) }
            runCatching { player.release() }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoPlayerViewerOverlay(
    playlist: List<LocalVideoItem>,
    initialIndex: Int,
    settings: VideoPlayerSettings,
    store: VideoPlayerStore,
    onUpdateSettings: (VideoPlayerSettings) -> Unit,
    onPauseMusicPlayer: () -> Unit,
    onShowMessage: (String) -> Unit,
    onClose: () -> Unit,
    vaultManager: PrivateVaultManager? = null,
    isClosing: Boolean = false
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findVideoActivity() }
    val view = LocalView.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    val playlistKeys = remember(playlist) { playlist.map { it.stableKey } }
    var currentIndex by remember(playlistKeys, initialIndex) {
        mutableIntStateOf(initialIndex.coerceIn(0, (playlist.size - 1).coerceAtLeast(0)))
    }
    val currentVideo = playlist.getOrNull(currentIndex) ?: run {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(currentVideo.durationMs) }
    var videoSize by remember { mutableStateOf(VideoSize.UNKNOWN) }
    var aspectMode by remember {
        mutableStateOf(if (settings.rememberAspectRatio) settings.savedAspectMode else VideoAspectMode.FIT)
    }
    var playbackSpeed by remember {
        mutableFloatStateOf(if (settings.rememberSpeed) settings.savedSpeed else 1.0f)
    }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var pendingResumePosMs by remember(currentVideo.stableKey) { mutableStateOf<Long?>(null) }
    var seekOverlayState by remember { mutableStateOf(DoubleTapSeekState()) }
    var centerBurstState by remember { mutableStateOf(CenterBurstState()) }
    var dynamicHudState by remember { mutableStateOf(DynamicIslandHudState()) }
    var lastKnownSystemVol by remember {
        mutableIntStateOf(audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0)
    }
    var lastGestureVolMs by remember { mutableLongStateOf(0L) }
    var isDraggingSeek by remember { mutableStateOf(false) }
    var dragSeekFraction by remember { mutableFloatStateOf(0f) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var clockText by remember { mutableStateOf(currentClock()) }
    var batteryPct by remember { mutableIntStateOf(readBatteryPercent(context)) }
    var handoffToBg by remember { mutableStateOf(false) }
    var subtitleLines by remember { mutableStateOf<List<String>>(emptyList()) }

    // Pro controls: hold-to-2x speed, seek preview thumbnails, 200% audio boost, external subs & track memory
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    var isHoldSpeedActive by remember { mutableStateOf(false) }
    var previousSpeedBeforeHold by remember { mutableFloatStateOf(playbackSpeed) }
    var showAudioSubSheet by remember { mutableStateOf(false) }
    var audioBoostPct by remember { mutableIntStateOf(100) }
    var boostSupported by remember { mutableStateOf(true) }
    var enhancerRef by remember { mutableStateOf<LoudnessEnhancer?>(null) }
    var seekPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val seekExtractor = remember(context) { SeekPreviewFrameExtractor(context) }
    DisposableEffect(seekExtractor) {
        onDispose { seekExtractor.clear() }
    }

    var audioTrackOptions by remember(currentVideo.stableKey) { mutableStateOf<List<PlayerTrackOption>>(emptyList()) }
    var subtitleTrackOptions by remember(currentVideo.stableKey) { mutableStateOf<List<PlayerTrackOption>>(emptyList()) }
    var subtitlesEnabled by remember(currentVideo.stableKey) { mutableStateOf(settings.showSubtitles) }
    var externalSubtitleUri by remember(currentVideo.stableKey) { mutableStateOf<String?>(null) }
    var externalSubtitleName by remember(currentVideo.stableKey) { mutableStateOf<String?>(null) }
    var externalSubtitleCues by remember(currentVideo.stableKey) { mutableStateOf<List<SubtitleCue>>(emptyList()) }
    var subtitleOffsetMs by remember(currentVideo.stableKey) { mutableLongStateOf(0L) }
    var rememberedAudioId by remember(currentVideo.stableKey) { mutableStateOf<String?>(null) }
    var rememberedAudioLang by remember(currentVideo.stableKey) { mutableStateOf<String?>(null) }
    var rememberedSubId by remember(currentVideo.stableKey) { mutableStateOf<String?>(null) }
    var rememberedSubLang by remember(currentVideo.stableKey) { mutableStateOf<String?>(null) }
    var appliedTrackMemKey by remember(currentVideo.stableKey) { mutableStateOf<String?>(null) }

    // Free-form drag-and-drop subtitle positioning state
    var isDraggingSubtitle by remember { mutableStateOf(false) }
    var frozenSubtitleLines by remember { mutableStateOf<List<String>>(emptyList()) }
    var containerSizePx by remember { mutableStateOf(IntSize.Zero) }
    var subtitleSizePx by remember { mutableStateOf(IntSize.Zero) }
    var subtitleLastTopLeftPx by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var dragSubtitleTopLeftPx by remember { mutableStateOf<Pair<Float, Float>?>(null) }

    // Buffered brightness change persisted once on drag end/cancel/dispose instead of 60-120Hz disk writes
    val pendingSavedBrightnessRef = remember { AtomicReference<Float?>(null) }

    // Format compatibility fallback state (scoped per video so software fallback isn't sticky across videos)
    var preferExtensionRenderers by remember(currentVideo.stableKey) { mutableStateOf(false) }
    var triedMimeHint by remember(currentVideo.stableKey) { mutableStateOf(false) }
    var triedExtensionFallback by remember(currentVideo.stableKey) { mutableStateOf(false) }
    var playbackError by remember(currentVideo.stableKey) { mutableStateOf<String?>(null) }
    var retryToken by remember(currentVideo.stableKey) { mutableIntStateOf(0) }
    val pendingFallbackRebuildPosRef = remember { AtomicReference<Pair<String, Long>?>(null) }

    val isPrivateVaultStream = currentVideo.contentUri.scheme == VaultVideoEntry.VAULT_URI_SCHEME

    // Always-fresh references for listeners, gestures, and onDispose
    val latestVideo by rememberUpdatedState(currentVideo)
    val latestIndex by rememberUpdatedState(currentIndex)
    val latestPlaylist by rememberUpdatedState(playlist)
    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestSettings by rememberUpdatedState(settings)
    val latestIsVault by rememberUpdatedState(isPrivateVaultStream)
    val latestHandoffToBg by rememberUpdatedState(handoffToBg)
    val latestOnClose by rememberUpdatedState(onClose)
    val latestOnUpdateSettings by rememberUpdatedState(onUpdateSettings)
    val latestTriedMimeHint by rememberUpdatedState(triedMimeHint)
    val latestTriedExtensionFallback by rememberUpdatedState(triedExtensionFallback)
    val latestPreferExt by rememberUpdatedState(preferExtensionRenderers)
    val latestPendingResumePosMs by rememberUpdatedState(pendingResumePosMs)
    val latestPlaybackError by rememberUpdatedState(playbackError)
    val latestVideoSize by rememberUpdatedState(videoSize)
    val latestAspectMode by rememberUpdatedState(aspectMode)
    val latestPlaybackSpeed by rememberUpdatedState(playbackSpeed)
    val latestIsHoldSpeedActive by rememberUpdatedState(isHoldSpeedActive)
    val latestSubtitlesEnabled by rememberUpdatedState(subtitlesEnabled)
    val latestExternalSubUri by rememberUpdatedState(externalSubtitleUri)
    val latestExternalSubName by rememberUpdatedState(externalSubtitleName)
    val latestSubtitleOffsetMs by rememberUpdatedState(subtitleOffsetMs)
    val latestRememberedAudioId by rememberUpdatedState(rememberedAudioId)
    val latestRememberedAudioLang by rememberUpdatedState(rememberedAudioLang)
    val latestRememberedSubId by rememberUpdatedState(rememberedSubId)
    val latestRememberedSubLang by rememberUpdatedState(rememberedSubLang)
    val latestAppliedTrackMemKey by rememberUpdatedState(appliedTrackMemKey)
    val latestControlsVisible by rememberUpdatedState(controlsVisible)
    val latestSeekOverlayState by rememberUpdatedState(seekOverlayState)
    val latestAudioBoostPct by rememberUpdatedState(audioBoostPct)
    val latestDynamicHudState by rememberUpdatedState(dynamicHudState)
    val latestSeekStepSeconds by rememberUpdatedState(settings.seekStepSeconds)

    // Block screenshots, screen recording, and Recents thumbnails while playing Private Vault videos
    DisposableEffect(isPrivateVaultStream, activity) {
        val win = activity?.window
        val hadSecure = win != null && (win.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        if (isPrivateVaultStream && win != null && !hadSecure) {
            win.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            if (isPrivateVaultStream && win != null && !hadSecure) {
                win.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    // Flush any pending brightness preference once when the viewer exits
    DisposableEffect(Unit) {
        onDispose {
            val finalBright = pendingSavedBrightnessRef.getAndSet(null)
            if (finalBright != null && latestSettings.rememberBrightness) {
                latestOnUpdateSettings(latestSettings.copy(savedBrightness = finalBright))
            }
        }
    }

    // Listen for physical hardware volume button / Bluetooth volume changes so the Dynamic Island HUD pops up
    DisposableEffect(context, audioManager) {
        if (audioManager == null) {
            onDispose { }
        } else {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    if (intent?.action != "android.media.VOLUME_CHANGED_ACTION") return
                    val stream = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1)
                    if (stream != AudioManager.STREAM_MUSIC) return
                    val now = System.currentTimeMillis()
                    val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    val prevVol = lastKnownSystemVol
                    lastKnownSystemVol = curVol
                    if (now - lastGestureVolMs < 110L) return
                    val increased = curVol >= prevVol
                    val overscroll = if (curVol >= maxVol && increased) 0.65f else if (curVol == 0 && !increased) -0.55f else 0f
                    dynamicHudState = DynamicIslandHudState(
                        kind = DynamicHudKind.VOLUME,
                        fraction = (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f),
                        percent = ((curVol * 100f) / maxVol.toFloat()).roundToInt().coerceIn(0, 100),
                        visible = true,
                        pulseId = latestDynamicHudState.pulseId + 1L,
                        overscrollPush = overscroll,
                        boostPct = latestAudioBoostPct,
                        isIncreasePulse = increased
                    )
                }
            }
            val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            onDispose {
                runCatching { context.unregisterReceiver(receiver) }
            }
        }
    }

    val exoPlayer = remember(isPrivateVaultStream, vaultManager, preferExtensionRenderers) {
        buildAllFormatExoPlayer(
            context = context,
            audioContentType = C.AUDIO_CONTENT_TYPE_MOVIE,
            preferExtensionRenderers = preferExtensionRenderers,
            isPrivateVaultStream = isPrivateVaultStream,
            vaultManager = vaultManager
        )
    }

    var audioSessionId by remember(exoPlayer) { mutableIntStateOf(exoPlayer.audioSessionId) }

    // Attach Android LoudnessEnhancer to ExoPlayer's audio session for 100%-200% dialogue boost
    DisposableEffect(exoPlayer, audioSessionId) {
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId <= 0) {
            enhancerRef = null
            onDispose { }
        } else {
            val created = runCatching { LoudnessEnhancer(audioSessionId) }.getOrNull()
            if (created == null) {
                boostSupported = false
                enhancerRef = null
            } else {
                boostSupported = true
                enhancerRef = created
                runCatching {
                    val gainMb = (audioBoostPct - 100).coerceIn(0, 100) * 12
                    created.setTargetGain(gainMb)
                    created.enabled = audioBoostPct > 100
                }
            }
            onDispose {
                if (created != null) {
                    runCatching { created.release() }
                    if (enhancerRef === created) enhancerRef = null
                }
            }
        }
    }

    LaunchedEffect(enhancerRef, audioBoostPct) {
        val enhancer = enhancerRef ?: return@LaunchedEffect
        runCatching {
            val gainMb = (audioBoostPct - 100).coerceIn(0, 100) * 12
            enhancer.setTargetGain(gainMb)
            enhancer.enabled = audioBoostPct > 100
        }
    }

    fun persistCurrentTrackMemory(
        audioId: String? = latestRememberedAudioId,
        audioLang: String? = latestRememberedAudioLang,
        subId: String? = latestRememberedSubId,
        subLang: String? = latestRememberedSubLang,
        subEnabled: Boolean = latestSubtitlesEnabled,
        extUri: String? = latestExternalSubUri,
        extName: String? = latestExternalSubName,
        offsetMs: Long = latestSubtitleOffsetMs
    ) {
        if (latestIsVault) return
        store.saveTrackMemory(
            latestVideo.stableKey,
            VideoTrackMemory(
                audioTrackId = audioId,
                audioLanguage = audioLang,
                subtitleTrackId = subId,
                subtitleLanguage = subLang,
                subtitlesEnabled = subEnabled,
                externalSubtitleUri = extUri,
                externalSubtitleName = extName,
                subtitleOffsetMs = offsetMs
            )
        )
    }

    fun loadExternalSubtitleFromUri(uriString: String, explicitName: String? = null, notifyUser: Boolean = false) {
        coroutineScope.launch {
            val targetKey = latestVideo.stableKey
            val parsed = withContext(Dispatchers.IO) {
                runCatching {
                    val uri = Uri.parse(uriString)
                    val resolvedName = explicitName ?: context.contentResolver.query(
                        uri,
                        arrayOf(OpenableColumns.DISPLAY_NAME),
                        null,
                        null,
                        null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "External subtitles"
                    val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: return@runCatching null
                    val cues = ExternalSubtitleParser.parse(raw)
                    resolvedName to cues
                }.getOrNull()
            }
            if (latestVideo.stableKey != targetKey) return@launch
            if (parsed == null || parsed.second.isEmpty()) {
                if (notifyUser) {
                    onShowMessage("Couldn't read subtitle cues from that file")
                }
                return@launch
            }
            externalSubtitleUri = uriString
            externalSubtitleName = parsed.first
            externalSubtitleCues = parsed.second
            subtitlesEnabled = true
            // Disable embedded text track so external cues never double up
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
            if (notifyUser) {
                persistCurrentTrackMemory(
                    subId = null,
                    subLang = null,
                    subEnabled = true,
                    extUri = uriString,
                    extName = parsed.first
                )
                onShowMessage("Loaded ${parsed.second.size} cues from ${parsed.first}")
            }
        }
    }

    val externalSubPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            loadExternalSubtitleFromUri(uri.toString(), notifyUser = true)
        }
    }

    // Stop audio immediately when the viewer begins fading out instead of lingering during exit animation
    LaunchedEffect(isClosing, exoPlayer) {
        if (isClosing) {
            exoPlayer.pause()
        }
    }

    // Apply preferred audio & subtitle language settings to ExoPlayer
    LaunchedEffect(
        exoPlayer,
        settings.preferredAudioLanguage,
        subtitlesEnabled,
        externalSubtitleCues.isNotEmpty(),
        settings.preferredSubtitleLanguage
    ) {
        val builder = exoPlayer.trackSelectionParameters.buildUpon()
        val audioLang = languageLabelToBcp47(settings.preferredAudioLanguage)
        if (audioLang != null) {
            builder.setPreferredAudioLanguage(audioLang)
        } else {
            builder.setPreferredAudioLanguages()
        }
        val disableEmbeddedText = !subtitlesEnabled || externalSubtitleCues.isNotEmpty()
        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, disableEmbeddedText)
        val subLang = languageLabelToBcp47(settings.preferredSubtitleLanguage)
        if (subLang != null && !disableEmbeddedText) {
            builder.setPreferredTextLanguage(subLang)
        } else {
            builder.setPreferredTextLanguages()
        }
        exoPlayer.trackSelectionParameters = builder.build()
    }

    // Pause background music unambiguously so video audio never collides
    LaunchedEffect(Unit) {
        BackgroundVideoAudioHolder.stop()
        onPauseMusicPlayer()
    }

    // Orientation + keep screen on + brightness + system bars restoration
    DisposableEffect(settings.defaultOrientation, activity) {
        val prevOrientation = activity?.requestedOrientation
        val prevKeep = view.keepScreenOn
        val prevBright = activity?.window?.attributes?.screenBrightness
        view.keepScreenOn = true
        activity?.let { act ->
            when (settings.defaultOrientation) {
                VideoOrientationMode.LANDSCAPE -> act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                VideoOrientationMode.PORTRAIT -> act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                VideoOrientationMode.AUTO -> Unit
            }
            if (settings.rememberBrightness && settings.savedBrightness in 0.05f..1.0f) {
                val lp = act.window.attributes
                lp.screenBrightness = settings.savedBrightness
                act.window.attributes = lp
            }
        }
        onDispose {
            view.keepScreenOn = prevKeep
            if (activity != null && prevOrientation != null) {
                activity.requestedOrientation = prevOrientation
            }
            if (activity != null && prevBright != null) {
                val lp = activity.window.attributes
                lp.screenBrightness = prevBright
                activity.window.attributes = lp
            }
            activity?.window?.let { win ->
                WindowCompat.getInsetsController(win, view).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Immersive fullscreen bars follow controls visibility
    LaunchedEffect(controlsVisible, activity) {
        val win = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(win, view)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (controlsVisible) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Save outgoing video's progress whenever switching within the playlist
    DisposableEffect(currentVideo.stableKey, exoPlayer) {
        val trackedVideo = currentVideo
        val isVaultTracked = isPrivateVaultStream
        onDispose {
            val isRebuildForThis = pendingFallbackRebuildPosRef.get()?.first == trackedVideo.stableKey
            if (!isRebuildForThis && !isVaultTracked && latestPlaybackError == null && latestPendingResumePosMs == null) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration.coerceAtLeast(latestDurationMs)
                if (pos > 0L) {
                    store.savePosition(trackedVideo.stableKey, pos, dur)
                }
            }
        }
    }

    // Load current video & apply resume logic (never record recent/positions for encrypted vault videos)
    LaunchedEffect(currentVideo.stableKey, exoPlayer, retryToken) {
        val isVaultItem = currentVideo.contentUri.scheme == VaultVideoEntry.VAULT_URI_SCHEME
        if (!isVaultItem && retryToken == 0) {
            store.recordRecent(currentVideo.stableKey)
        }
        videoSize = VideoSize.UNKNOWN
        subtitleLines = emptyList()
        durationMs = currentVideo.durationMs
        playbackError = null
        isHoldSpeedActive = false
        val pendingPair = pendingFallbackRebuildPosRef.getAndSet(null)
        val forcedPos = pendingPair?.takeIf { it.first == currentVideo.stableKey }?.second

        // Restore per-video audio/subtitle track memory (never persisted or read for Private Vault items)
        if (!isVaultItem && retryToken == 0) {
            val mem = store.getTrackMemory(currentVideo.stableKey)
            if (mem != null) {
                rememberedAudioId = mem.audioTrackId
                rememberedAudioLang = mem.audioLanguage
                rememberedSubId = mem.subtitleTrackId
                rememberedSubLang = mem.subtitleLanguage
                mem.subtitlesEnabled?.let { subtitlesEnabled = it }
                subtitleOffsetMs = mem.subtitleOffsetMs
                if (!mem.externalSubtitleUri.isNullOrBlank()) {
                    loadExternalSubtitleFromUri(
                        uriString = mem.externalSubtitleUri,
                        explicitName = mem.externalSubtitleName,
                        notifyUser = false
                    )
                }
            }
        }

        val savedPos = if (isVaultItem) 0L else store.getPosition(currentVideo.stableKey)
        val shouldAsk = forcedPos == null && retryToken == 0 && !isVaultItem &&
            settings.resumeMode == VideoResumeMode.ASK && savedPos > 5_000L &&
            (currentVideo.durationMs <= 0L || savedPos < currentVideo.durationMs - 5_000L)
        val startAt = when {
            forcedPos != null -> forcedPos.coerceAtLeast(0L)
            isVaultItem -> 0L
            shouldAsk -> 0L
            settings.resumeMode == VideoResumeMode.RESUME && savedPos > 3_000L -> savedPos
            else -> 0L
        }
        pendingResumePosMs = if (shouldAsk) savedPos else null

        exoPlayer.setMediaItem(
            buildVideoMediaItem(currentVideo, includeMimeHint = triedMimeHint),
            startAt
        )
        exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = !shouldAsk
        isPlaying = !shouldAsk
        isBuffering = true
        positionMs = startAt
    }

    // Bind active TextureView cleanly to whichever ExoPlayer instance is live
    DisposableEffect(exoPlayer, textureViewRef) {
        val tv = textureViewRef
        if (tv != null) {
            exoPlayer.setVideoTextureView(tv)
            applyVideoAspectTransform(tv, videoSize, aspectMode)
        }
        onDispose {
            if (tv != null) {
                runCatching { exoPlayer.clearVideoTextureView(tv) }
            }
        }
    }

    // Player listener & disposal
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    playbackError = null
                    if (exoPlayer.duration > 0L) {
                        durationMs = exoPlayer.duration
                    }
                }
                if (state == Player.STATE_ENDED) {
                    val active = latestVideo
                    if (active.contentUri.scheme != VaultVideoEntry.VAULT_URI_SCHEME) {
                        store.savePosition(active.stableKey, 0L, latestDurationMs)
                    }
                    if (latestSettings.autoplayNext && latestIndex < latestPlaylist.lastIndex) {
                        currentIndex = latestIndex + 1
                    } else if (!latestSettings.autoplayNext) {
                        latestOnClose()
                    }
                }
            }

            override fun onRenderedFirstFrame() {
                isBuffering = false
            }

            override fun onVideoSizeChanged(size: VideoSize) {
                videoSize = size
                textureViewRef?.let { tv -> applyVideoAspectTransform(tv, size, latestAspectMode) }
            }

            override fun onAudioSessionIdChanged(sessionId: Int) {
                audioSessionId = sessionId
            }

            override fun onTracksChanged(tracks: Tracks) {
                val parsedAudio = extractTrackOptions(tracks, C.TRACK_TYPE_AUDIO)
                val parsedSubs = extractTrackOptions(tracks, C.TRACK_TYPE_TEXT)
                audioTrackOptions = parsedAudio
                subtitleTrackOptions = parsedSubs

                val activeKey = latestVideo.stableKey
                if (!latestIsVault && latestAppliedTrackMemKey != activeKey && (parsedAudio.isNotEmpty() || parsedSubs.isNotEmpty())) {
                    appliedTrackMemKey = activeKey
                    val paramsBuilder = exoPlayer.trackSelectionParameters.buildUpon()
                    var changed = false
                    val memAudioId = latestRememberedAudioId
                    val memAudioLang = latestRememberedAudioLang
                    if (memAudioId != null || memAudioLang != null) {
                        val match = parsedAudio.firstOrNull { memAudioId != null && it.id == memAudioId }
                            ?: parsedAudio.firstOrNull { memAudioLang != null && it.language.equals(memAudioLang, ignoreCase = true) }
                        if (match != null) {
                            val group = tracks.groups.getOrNull(match.groupIndex)?.mediaTrackGroup
                            if (group != null) {
                                paramsBuilder.setOverrideForType(TrackSelectionOverride(group, match.trackIndex))
                                changed = true
                            }
                        }
                    }
                    if (latestSubtitlesEnabled && latestExternalSubUri.isNullOrBlank()) {
                        val memSubId = latestRememberedSubId
                        val memSubLang = latestRememberedSubLang
                        if (memSubId != null || memSubLang != null) {
                            val match = parsedSubs.firstOrNull { memSubId != null && it.id == memSubId }
                                ?: parsedSubs.firstOrNull { memSubLang != null && it.language.equals(memSubLang, ignoreCase = true) }
                            if (match != null) {
                                val group = tracks.groups.getOrNull(match.groupIndex)?.mediaTrackGroup
                                if (group != null) {
                                    paramsBuilder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                    paramsBuilder.setOverrideForType(TrackSelectionOverride(group, match.trackIndex))
                                    changed = true
                                }
                            }
                        }
                    }
                    if (changed) {
                        exoPlayer.trackSelectionParameters = paramsBuilder.build()
                    }
                }
            }

            override fun onCues(cueGroup: CueGroup) {
                subtitleLines = cueGroup.cues.mapNotNull { it.text?.toString()?.trim()?.takeIf(String::isNotEmpty) }
            }

            override fun onPlayerError(error: PlaybackException) {
                val active = latestVideo
                val curPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                AppDiagnostics.warn(
                    "VideoPlayer",
                    "Playback error for '${active.fileName}': ${error.errorCodeName} (${error.message})",
                    code = error.errorCodeName
                )
                // Automatic compatibility ladder:
                // 1) Retry once with explicit container MIME hint if file extension is known
                if (!latestTriedMimeHint) {
                    triedMimeHint = true
                    pendingFallbackRebuildPosRef.set(active.stableKey to curPos)
                    retryToken++
                    return
                }
                // 2) Rebuild ExoPlayer preferring FFmpeg software extension renderers
                if (!latestTriedExtensionFallback && !latestPreferExt) {
                    triedExtensionFallback = true
                    pendingFallbackRebuildPosRef.set(active.stableKey to curPos)
                    preferExtensionRenderers = true
                    return
                }
                // 3) Surface clean recoverable error card (with external player option for non-vault files)
                isBuffering = false
                isPlaying = false
                controlsVisible = true
                playbackError = buildString {
                    append("Couldn't decode \"${active.fileName}\"")
                    append(" (${error.errorCodeName.replace("ERROR_CODE_", "").replace('_', ' ').lowercase(Locale.US)})")
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            val active = latestVideo
            val isRebuildForFallback = pendingFallbackRebuildPosRef.get()?.first == active.stableKey
            if (!isRebuildForFallback && !latestIsVault && latestPendingResumePosMs == null) {
                val savePos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val saveDur = exoPlayer.duration.coerceAtLeast(latestDurationMs)
                if (savePos > 0L || latestPlaybackError == null) {
                    store.savePosition(active.stableKey, savePos, saveDur)
                }
                if (latestHandoffToBg) {
                    BackgroundVideoAudioHolder.start(context, active, savePos)
                }
            }
            exoPlayer.release()
        }
    }

    // Update TextureView matrix whenever aspectMode or videoSize changes
    LaunchedEffect(aspectMode, videoSize, textureViewRef) {
        textureViewRef?.let { tv -> applyVideoAspectTransform(tv, videoSize, aspectMode) }
    }

    // Position ticker + clock/battery refresh (stays active while external subtitles are playing so cues stay synced)
    val externalSubsActive = subtitlesEnabled && externalSubtitleCues.isNotEmpty()
    LaunchedEffect(exoPlayer, currentVideo.stableKey, isPlaying, controlsVisible, isDraggingSeek, externalSubsActive) {
        if (!isDraggingSeek) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (exoPlayer.duration > 0L) durationMs = exoPlayer.duration
        }
        if (controlsVisible) {
            clockText = currentClock()
            batteryPct = readBatteryPercent(context)
        }
        if (!isPlaying || (!controlsVisible && !isDraggingSeek && !externalSubsActive)) {
            return@LaunchedEffect
        }
        val intervalMs = if (externalSubsActive) 180L else 350L
        var tick = 0
        while (true) {
            delay(intervalMs)
            if (!isDraggingSeek) {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                if (exoPlayer.duration > 0L) durationMs = exoPlayer.duration
            }
            tick++
            if (controlsVisible && tick % (if (externalSubsActive) 55 else 30) == 0) {
                clockText = currentClock()
                batteryPct = readBatteryPercent(context)
            }
        }
    }

    // Load seek preview frame bubble (in-memory only, skipped for Private Vault streams)
    val dragPreviewPosMs = (dragSeekFraction * durationMs.coerceAtLeast(1L)).toLong()
    val dragPreviewBucket = dragPreviewPosMs / 2_000L
    LaunchedEffect(currentVideo.stableKey, isDraggingSeek, dragPreviewBucket, isPrivateVaultStream) {
        if (!isDraggingSeek || isPrivateVaultStream) {
            seekPreviewBitmap = null
            return@LaunchedEffect
        }
        seekExtractor.getCachedFrame(currentVideo.stableKey, dragPreviewPosMs)?.let {
            seekPreviewBitmap = it
            return@LaunchedEffect
        }
        delay(55L)
        seekPreviewBitmap = seekExtractor.loadFrame(currentVideo, dragPreviewPosMs)
    }

    // Auto-hide controls & transient gesture badge (paused while dragging subtitles)
    LaunchedEffect(controlsVisible, isPlaying, isDraggingSeek, isDraggingSubtitle, showSpeedMenu, showAudioSubSheet, playbackError) {
        if (controlsVisible && isPlaying && !isDraggingSeek && !isDraggingSubtitle && !showSpeedMenu && !showAudioSubSheet && playbackError == null) {
            delay(3_800L)
            controlsVisible = false
        }
    }
    LaunchedEffect(seekOverlayState.pulseId, seekOverlayState.visible) {
        if (seekOverlayState.visible) {
            delay(880L)
            seekOverlayState = seekOverlayState.copy(visible = false)
        }
    }
    LaunchedEffect(centerBurstState.pulseId, centerBurstState.visible) {
        if (centerBurstState.visible) {
            delay(580L)
            centerBurstState = centerBurstState.copy(visible = false)
        }
    }
    LaunchedEffect(dynamicHudState.pulseId, dynamicHudState.visible) {
        if (dynamicHudState.visible) {
            delay(1_450L)
            dynamicHudState = dynamicHudState.copy(visible = false, overscrollPush = 0f)
        }
    }

    BackHandler {
        if (isLocked) {
            isLocked = false
            controlsVisible = true
        } else {
            onClose()
        }
    }

    val seekStepMs = settings.seekStepSeconds * 1000L

    fun triggerSmoothSeek(direction: SeekDirection, tapOffset: Offset = Offset.Zero) {
        val stepSec = latestSeekStepSeconds.coerceAtLeast(1)
        val deltaMs = if (direction == SeekDirection.BACKWARD) -stepSec * 1000L else stepSec * 1000L
        val target = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, latestDurationMs.coerceAtLeast(0L))
        exoPlayer.seekTo(target)
        positionMs = target
        val prev = latestSeekOverlayState
        val (nextDir, nextTotal) = VideoGesturePolicy.accumulateSeek(
            currentDirection = prev.direction,
            currentTotalSeconds = prev.totalSeconds,
            nextDirection = direction,
            stepSeconds = stepSec,
            isCurrentlyActive = prev.visible
        )
        seekOverlayState = DoubleTapSeekState(
            direction = nextDir,
            totalSeconds = nextTotal,
            pulseId = prev.pulseId + 1L,
            visible = true,
            tapOffset = tapOffset
        )
    }

    fun showVolumeHud(nextVol: Int, maxVol: Int, increased: Boolean, overscrollPush: Float = 0f) {
        val safeMax = maxVol.coerceAtLeast(1)
        dynamicHudState = DynamicIslandHudState(
            kind = DynamicHudKind.VOLUME,
            fraction = (nextVol.toFloat() / safeMax.toFloat()).coerceIn(0f, 1f),
            percent = ((nextVol * 100f) / safeMax.toFloat()).roundToInt().coerceIn(0, 100),
            visible = true,
            pulseId = latestDynamicHudState.pulseId + 1L,
            overscrollPush = overscrollPush,
            boostPct = latestAudioBoostPct,
            isIncreasePulse = increased
        )
    }

    fun showBrightnessHud(nextNorm: Float, increased: Boolean, overscrollPush: Float = 0f) {
        val clamped = nextNorm.coerceIn(0.05f, 1.0f)
        dynamicHudState = DynamicIslandHudState(
            kind = DynamicHudKind.BRIGHTNESS,
            fraction = clamped,
            percent = (clamped * 100f).roundToInt().coerceIn(5, 100),
            visible = true,
            pulseId = latestDynamicHudState.pulseId + 1L,
            overscrollPush = overscrollPush,
            boostPct = 100,
            isIncreasePulse = increased
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { containerSizePx = it }
    ) {
        // Video Surface (TextureView so Compose transforms/overlays layer cleanly)
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).also { tv ->
                    textureViewRef = tv
                    tv.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(
                            surface: android.graphics.SurfaceTexture,
                            width: Int,
                            height: Int
                        ) {
                            runCatching { exoPlayer.setVideoTextureView(tv) }
                            applyVideoAspectTransform(tv, latestVideoSize, latestAspectMode)
                        }

                        override fun onSurfaceTextureSizeChanged(
                            surface: android.graphics.SurfaceTexture,
                            width: Int,
                            height: Int
                        ) {
                            applyVideoAspectTransform(tv, latestVideoSize, latestAspectMode)
                        }

                        override fun onSurfaceTextureDestroyed(
                            surface: android.graphics.SurfaceTexture
                        ): Boolean {
                            runCatching { exoPlayer.clearVideoTextureView(tv) }
                            return true
                        }

                        override fun onSurfaceTextureUpdated(
                            surface: android.graphics.SurfaceTexture
                        ) {
                            if (isBuffering) {
                                isBuffering = false
                            }
                        }
                    }
                    tv.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                        applyVideoAspectTransform(v as TextureView, latestVideoSize, latestAspectMode)
                    }
                }
            },
            update = { tv ->
                if (textureViewRef !== tv) {
                    textureViewRef = tv
                    if (tv.isAvailable) {
                        runCatching { exoPlayer.setVideoTextureView(tv) }
                    }
                }
                applyVideoAspectTransform(tv, videoSize, aspectMode)
            },
            modifier = Modifier.fillMaxSize()
        )

        // Touch Gesture Layer: single tap toggles controls, 3-zone double-tap
        // (left = rewind, middle when controls hidden = pause/play, right = forward),
        // press-and-hold engages 2x speed, vertical drag adjusts brightness/volume with bounce physics
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(exoPlayer, isLocked, settings.gestureControl, seekStepMs) {
                    detectTapGestures(
                        onPress = {
                            try {
                                tryAwaitRelease()
                            } finally {
                                if (latestIsHoldSpeedActive) {
                                    isHoldSpeedActive = false
                                    exoPlayer.playbackParameters = PlaybackParameters(latestPlaybackSpeed)
                                }
                            }
                        },
                        onLongPress = {
                            if (isLocked || latestPlaybackError != null || latestPendingResumePosMs != null) return@detectTapGestures
                            if (!latestIsHoldSpeedActive) {
                                previousSpeedBeforeHold = latestPlaybackSpeed
                                isHoldSpeedActive = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                exoPlayer.playbackParameters = PlaybackParameters(2.0f)
                            }
                        },
                        onTap = { controlsVisible = !controlsVisible },
                        onDoubleTap = { offset ->
                            if (isLocked || latestPlaybackError != null || latestPendingResumePosMs != null) return@detectTapGestures
                            when (VideoGesturePolicy.resolveDoubleTapZone(offset.x, size.width.toFloat())) {
                                DoubleTapZone.LEFT_REWIND -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    triggerSmoothSeek(SeekDirection.BACKWARD, offset)
                                }
                                DoubleTapZone.RIGHT_FORWARD -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    triggerSmoothSeek(SeekDirection.FORWARD, offset)
                                }
                                DoubleTapZone.CENTER_TOGGLE -> {
                                    if (!latestControlsVisible) {
                                        val willPlay = !exoPlayer.isPlaying
                                        if (willPlay) exoPlayer.play() else exoPlayer.pause()
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        centerBurstState = CenterBurstState(
                                            isPlaying = willPlay,
                                            pulseId = centerBurstState.pulseId + 1L,
                                            visible = true
                                        )
                                    }
                                }
                            }
                        }
                    )
                }
                .pointerInput(isLocked, settings.gestureControl) {
                    if (!settings.gestureControl) return@pointerInput
                    var volAccum = 0f
                    var volOverscroll = 0f
                    var brightOverscroll = 0f
                    fun flushBrightnessPreference() {
                        val saved = pendingSavedBrightnessRef.getAndSet(null)
                        if (saved != null && latestSettings.rememberBrightness) {
                            latestOnUpdateSettings(latestSettings.copy(savedBrightness = saved))
                        }
                    }
                    fun settleOverscroll() {
                        volOverscroll = 0f
                        brightOverscroll = 0f
                        if (latestDynamicHudState.overscrollPush != 0f) {
                            dynamicHudState = latestDynamicHudState.copy(overscrollPush = 0f)
                        }
                    }
                    detectVerticalDragGestures(
                        onDragStart = {
                            volAccum = 0f
                            volOverscroll = 0f
                            brightOverscroll = 0f
                        },
                        onDragEnd = {
                            volAccum = 0f
                            settleOverscroll()
                            flushBrightnessPreference()
                        },
                        onDragCancel = {
                            volAccum = 0f
                            settleOverscroll()
                            flushBrightnessPreference()
                        }
                    ) { change, dragAmount ->
                        if (isLocked || latestPlaybackError != null || latestPendingResumePosMs != null) return@detectVerticalDragGestures
                        val height = size.height.toFloat().coerceAtLeast(1f)
                        val deltaFraction = (-dragAmount / height) * 1.4f
                        val onLeft = change.position.x < size.width / 2f
                        if (onLeft && activity != null) {
                            val win = activity.window
                            val lp = win.attributes
                            val cur = if (lp.screenBrightness in 0f..1f) {
                                lp.screenBrightness
                            } else {
                                readSystemBrightnessNormalized(context)
                            }
                            val rawNext = cur + deltaFraction
                            val next = rawNext.coerceIn(0.05f, 1.0f)
                            brightOverscroll = when {
                                rawNext > 1.0f -> (brightOverscroll + deltaFraction * 3.5f).coerceIn(0f, 1f)
                                rawNext < 0.05f -> (brightOverscroll + deltaFraction * 3.5f).coerceIn(-1f, 0f)
                                else -> 0f
                            }
                            lp.screenBrightness = next
                            win.attributes = lp
                            if (latestSettings.rememberBrightness) {
                                pendingSavedBrightnessRef.set(next)
                            }
                            showBrightnessHud(next, increased = deltaFraction >= 0f, overscrollPush = brightOverscroll)
                        } else if (!onLeft && audioManager != null) {
                            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                            volAccum += deltaFraction * maxVol
                            val step = volAccum.toInt()
                            if (step != 0) {
                                volAccum -= step
                                val rawNextVol = curVol + step
                                val nextVol = rawNextVol.coerceIn(0, maxVol)
                                if (nextVol != curVol) {
                                    volOverscroll = 0f
                                    lastGestureVolMs = System.currentTimeMillis()
                                    lastKnownSystemVol = nextVol
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showVolumeHud(nextVol, maxVol, increased = step > 0, overscrollPush = 0f)
                                } else {
                                    volOverscroll = (volOverscroll + step * 0.35f).coerceIn(-1f, 1f)
                                    showVolumeHud(nextVol, maxVol, increased = step > 0, overscrollPush = volOverscroll)
                                }
                            } else if ((curVol == maxVol && deltaFraction > 0.01f) || (curVol == 0 && deltaFraction < -0.01f)) {
                                volOverscroll = (volOverscroll + deltaFraction * 2.8f).coerceIn(-1f, 1f)
                                dynamicHudState = latestDynamicHudState.copy(
                                    kind = DynamicHudKind.VOLUME,
                                    fraction = curVol.toFloat() / maxVol.toFloat(),
                                    percent = ((curVol * 100f) / maxVol.toFloat()).roundToInt().coerceIn(0, 100),
                                    visible = true,
                                    overscrollPush = volOverscroll,
                                    boostPct = latestAudioBoostPct,
                                    isIncreasePulse = deltaFraction > 0f
                                )
                            }
                        }
                    }
                }
        )

        // Styled Subtitle Overlay with free-form touch/mouse drag-and-drop positioning
        val liveSubtitleLines = remember(
            subtitlesEnabled,
            externalSubtitleCues,
            positionMs,
            subtitleOffsetMs,
            subtitleLines
        ) {
            when {
                !subtitlesEnabled -> emptyList()
                externalSubtitleCues.isNotEmpty() -> ExternalSubtitleParser.activeCueLinesAt(
                    cues = externalSubtitleCues,
                    positionMs = positionMs,
                    offsetMs = subtitleOffsetMs
                )
                else -> subtitleLines
            }
        }
        val displayedSubtitleLines = if (isDraggingSubtitle && frozenSubtitleLines.isNotEmpty()) {
            frozenSubtitleLines
        } else {
            liveSubtitleLines
        }
        val subStyle = settings.subtitleStyle
        val density = LocalDensity.current
        val subPadPx = with(density) { 12.dp.toPx() }
        val topBarClampPx = with(density) { if (controlsVisible) 58.dp.toPx() else 8.dp.toPx() }
        val bottomBarClampPx = with(density) { if (controlsVisible) 88.dp.toPx() else 8.dp.toPx() }

        if (displayedSubtitleLines.isNotEmpty() && playbackError == null) {
            val isCustomDragged = isDraggingSubtitle || subStyle.positionMode == SubtitlePositionMode.CUSTOM_DRAGGED
            val customTopLeft = if (isCustomDragged && containerSizePx.width > 0 && containerSizePx.height > 0) {
                val activeDrag = dragSubtitleTopLeftPx
                if (activeDrag != null) {
                    SubtitlePositionPolicy.clampTopLeftPx(
                        rawX = activeDrag.first,
                        rawY = activeDrag.second,
                        containerW = containerSizePx.width.toFloat(),
                        containerH = containerSizePx.height.toFloat(),
                        subtitleW = subtitleSizePx.width.toFloat(),
                        subtitleH = subtitleSizePx.height.toFloat(),
                        padPx = subPadPx,
                        topBarPx = topBarClampPx,
                        bottomBarPx = bottomBarClampPx
                    )
                } else {
                    SubtitlePositionPolicy.topLeftFromNormalized(
                        normX = subStyle.customX,
                        normY = subStyle.customY,
                        containerW = containerSizePx.width.toFloat(),
                        containerH = containerSizePx.height.toFloat(),
                        subtitleW = subtitleSizePx.width.toFloat(),
                        subtitleH = subtitleSizePx.height.toFloat(),
                        padPx = subPadPx,
                        topBarPx = topBarClampPx,
                        bottomBarPx = bottomBarClampPx
                    )
                }
            } else null

            val subModifier = if (customTopLeft != null) {
                Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset(customTopLeft.first.roundToInt(), customTopLeft.second.roundToInt()) }
            } else {
                when (subStyle.position) {
                    SubtitlePosition.TOP -> Modifier
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 24.dp, vertical = if (controlsVisible) 74.dp else 28.dp)
                    SubtitlePosition.MID_LOWER -> Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 24.dp)
                        .padding(bottom = if (controlsVisible) 160.dp else 96.dp)
                    SubtitlePosition.BOTTOM -> Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 24.dp)
                        .padding(bottom = if (controlsVisible) 108.dp else 30.dp)
                }
            }
            val needsShadow = subStyle.background == SubtitleBgMode.NONE || subStyle.background == SubtitleBgMode.SOFT
            val latestCustomTopLeft by rememberUpdatedState(customTopLeft)
            val latestDisplayedLines by rememberUpdatedState(displayedSubtitleLines)

            Box(
                modifier = subModifier
                    .onSizeChanged { subtitleSizePx = it }
                    .onGloballyPositioned { coords ->
                        val pos = coords.positionInParent()
                        subtitleLastTopLeftPx = pos.x to pos.y
                    }
                    .pointerInput(isLocked, playbackError, containerSizePx) {
                        if (isLocked || playbackError != null) return@pointerInput
                        detectDragGestures(
                            onDragStart = {
                                haptic.performHapticFeedback(
                                    androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove
                                )
                                frozenSubtitleLines = latestDisplayedLines
                                isDraggingSubtitle = true
                                controlsVisible = false
                                val startPos = latestCustomTopLeft ?: subtitleLastTopLeftPx ?: (subPadPx to subPadPx)
                                dragSubtitleTopLeftPx = startPos
                            },
                            onDragEnd = {
                                val finalPos = dragSubtitleTopLeftPx
                                if (finalPos != null && containerSizePx.width > 0 && containerSizePx.height > 0) {
                                    val clamped = SubtitlePositionPolicy.clampTopLeftPx(
                                        rawX = finalPos.first,
                                        rawY = finalPos.second,
                                        containerW = containerSizePx.width.toFloat(),
                                        containerH = containerSizePx.height.toFloat(),
                                        subtitleW = subtitleSizePx.width.toFloat(),
                                        subtitleH = subtitleSizePx.height.toFloat(),
                                        padPx = subPadPx,
                                        topBarPx = with(density) { 8.dp.toPx() },
                                        bottomBarPx = with(density) { 8.dp.toPx() }
                                    )
                                    val (normX, normY) = SubtitlePositionPolicy.normalizedFromTopLeft(
                                        leftPx = clamped.first,
                                        topPx = clamped.second,
                                        containerW = containerSizePx.width.toFloat(),
                                        containerH = containerSizePx.height.toFloat(),
                                        subtitleW = subtitleSizePx.width.toFloat(),
                                        subtitleH = subtitleSizePx.height.toFloat()
                                    )
                                    latestOnUpdateSettings(
                                        latestSettings.copy(
                                            subtitleStyle = latestSettings.subtitleStyle.copy(
                                                positionMode = SubtitlePositionMode.CUSTOM_DRAGGED,
                                                customX = normX,
                                                customY = normY
                                            )
                                        )
                                    )
                                }
                                isDraggingSubtitle = false
                                dragSubtitleTopLeftPx = null
                                frozenSubtitleLines = emptyList()
                            },
                            onDragCancel = {
                                isDraggingSubtitle = false
                                dragSubtitleTopLeftPx = null
                                frozenSubtitleLines = emptyList()
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val current = dragSubtitleTopLeftPx ?: latestCustomTopLeft ?: subtitleLastTopLeftPx ?: return@detectDragGestures
                                val next = SubtitlePositionPolicy.clampTopLeftPx(
                                    rawX = current.first + dragAmount.x,
                                    rawY = current.second + dragAmount.y,
                                    containerW = containerSizePx.width.toFloat(),
                                    containerH = containerSizePx.height.toFloat(),
                                    subtitleW = subtitleSizePx.width.toFloat(),
                                    subtitleH = subtitleSizePx.height.toFloat(),
                                    padPx = subPadPx,
                                    topBarPx = with(density) { 8.dp.toPx() },
                                    bottomBarPx = with(density) { 8.dp.toPx() }
                                )
                                dragSubtitleTopLeftPx = next
                            }
                        )
                    }
                    .clip(RoundedCornerShape(10.dp))
                    .then(
                        if (isDraggingSubtitle) {
                            Modifier.border(1.2.dp, Color(0xFF3B82F6).copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                        } else Modifier
                    )
                    .background(Color.Black.copy(alpha = subStyle.background.alpha))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("vp_subtitle_overlay")
            ) {
                Text(
                    text = displayedSubtitleLines.joinToString("\n"),
                    color = Color(subStyle.color.argb),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = subStyle.size.fontSp.sp,
                        lineHeight = subStyle.size.lineHeightSp.sp,
                        shadow = if (needsShadow) {
                            Shadow(color = Color.Black.copy(alpha = 0.9f), offset = Offset(0f, 1.5f), blurRadius = 5f)
                        } else {
                            null
                        }
                    ),
                    textAlign = TextAlign.Center
                )
            }
        }

        // Floating Hold-to-2x Speed Pill (shifts down smoothly if Dynamic Island HUD is visible)
        val holdPillTopPadding by animateDpAsState(
            targetValue = if (dynamicHudState.visible) 66.dp else 18.dp,
            animationSpec = spring(dampingRatio = 0.65f, stiffness = 340f),
            label = "hold2xTopPadding"
        )
        AnimatedVisibility(
            visible = isHoldSpeedActive,
            enter = GalaMotion.panelFadeEnter(),
            exit = GalaMotion.panelFadeExit(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = holdPillTopPadding)
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                modifier = Modifier.testTag("vp_hold_2x_badge")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FastForward,
                        contentDescription = null,
                        tint = Color(0xFF60A5FA),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "2× Speed",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }

        if (isBuffering && pendingResumePosMs == null && playbackError == null) {
            CircularProgressIndicator(
                color = Color(0xFF3B82F6),
                strokeWidth = 3.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(40.dp)
            )
        }

        // Recoverable Format / Codec Error Overlay (with Retry, Next, and External Player fallback)
        playbackError?.let { errMsg ->
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF141821).copy(alpha = 0.94f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 28.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = Color(0xFFF59E0B),
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = "Unable to play video",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = errMsg,
                        color = Color.White.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                playbackError = null
                                triedMimeHint = false
                                triedExtensionFallback = false
                                preferExtensionRenderers = false
                                retryToken++
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3B82F6))
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retry")
                        }
                        if (!isPrivateVaultStream) {
                            OutlinedButton(
                                onClick = {
                                    val launched = VideoLibraryRepository.openInExternalPlayer(context, currentVideo)
                                    if (!launched) {
                                        onShowMessage("No external video app found")
                                    }
                                },
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
                            ) {
                                Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("External", color = Color.White)
                            }
                        }
                    }
                    if (currentIndex < playlist.lastIndex) {
                        TextButton(onClick = {
                            playbackError = null
                            currentIndex++
                        }) {
                            Text("Skip to next video", color = Color(0xFF60A5FA))
                        }
                    }
                }
            }
        }

        // Smooth ±10s Directional Seek Ripple Overlay (no flicker on rapid taps)
        DoubleTapSeekOverlay(
            state = seekOverlayState,
            modifier = Modifier.fillMaxSize()
        )

        // Center Play/Pause Burst Icon when double-tapping middle zone with controls hidden
        CenterPlayPauseBurstOverlay(
            state = centerBurstState,
            modifier = Modifier.align(Alignment.Center)
        )

        // Controls Overlay
        AnimatedVisibility(
            visible = controlsVisible,
            enter = GalaMotion.panelFadeEnter(),
            exit = GalaMotion.panelFadeExit(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (isLocked) {
                    IconButton(
                        onClick = { isLocked = false },
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(start = 16.dp)
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.58f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Unlock controls",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                } else {
                    // Top Bar
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent)
                                )
                            )
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.size(52.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Close video",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Text(
                            text = currentVideo.fileName,
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (settings.showClock || settings.showBattery) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (settings.showClock) {
                                    Text(
                                        text = clockText,
                                        color = Color.White.copy(alpha = 0.84f),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                if (settings.showBattery && batteryPct >= 0) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.BatteryStd,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.84f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "$batteryPct%",
                                            color = Color.White.copy(alpha = 0.84f),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        }
                        if (!isPrivateVaultStream) {
                            IconButton(
                                onClick = {
                                    handoffToBg = true
                                    onShowMessage("Playing audio in background")
                                    onClose()
                                },
                                modifier = Modifier.size(52.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Headphones,
                                    contentDescription = "Play in background",
                                    tint = Color.White,
                                    modifier = Modifier.size(25.dp)
                                )
                            }
                        }
                    }

                    // Center Transport Row (Enlarged hitboxes for effortless thumb control)
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                triggerSmoothSeek(SeekDirection.BACKWARD)
                            },
                            modifier = Modifier
                                .size(72.dp)
                                .testTag("vp_btn_rewind")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.44f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.FastRewind,
                                    contentDescription = "Rewind",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            },
                            modifier = Modifier
                                .size(88.dp)
                                .testTag("vp_btn_play_pause")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(74.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.58f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(44.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                triggerSmoothSeek(SeekDirection.FORWARD)
                            },
                            modifier = Modifier
                                .size(72.dp)
                                .testTag("vp_btn_forward")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.44f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.FastForward,
                                    contentDescription = "Forward",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }

                    // Bottom Scrubber & Controls
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.84f))
                                )
                            )
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        val effectiveDuration = durationMs.coerceAtLeast(1L)
                        val sliderFraction = if (isDraggingSeek) dragSeekFraction else (positionMs.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f)
                        val shownPosMs = if (isDraggingSeek) (dragSeekFraction * effectiveDuration).toLong() else positionMs
                        val remainingMs = (effectiveDuration - shownPosMs).coerceAtLeast(0L)

                        // Floating seek preview bubble (16:9 thumbnail + timestamp + delta; frame omitted for vault streams)
                        AnimatedVisibility(
                            visible = isDraggingSeek,
                            enter = GalaMotion.panelFadeEnter(),
                            exit = GalaMotion.panelFadeExit()
                        ) {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                            ) {
                                val density = LocalDensity.current
                                val bubbleWidthDp = if (!isPrivateVaultStream && seekPreviewBitmap != null) 144.dp else 104.dp
                                val maxWidthPx = with(density) { maxWidth.toPx() }
                                val bubbleWidthPx = with(density) { bubbleWidthDp.toPx() }
                                val rawX = maxWidthPx * dragSeekFraction - (bubbleWidthPx / 2f)
                                val clampedX = rawX.coerceIn(0f, (maxWidthPx - bubbleWidthPx).coerceAtLeast(0f))
                                val deltaMs = shownPosMs - positionMs
                                val deltaText = buildString {
                                    append(if (deltaMs >= 0L) "+" else "-")
                                    append(VideoFormatUtils.formatDuration(kotlin.math.abs(deltaMs)))
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFF0E131C).copy(alpha = 0.94f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                    shadowElevation = 8.dp,
                                    modifier = Modifier
                                        .width(bubbleWidthDp)
                                        .offset { IntOffset(clampedX.roundToInt(), 0) }
                                        .testTag("vp_seek_preview_bubble")
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(4.dp)
                                    ) {
                                        val bmp = seekPreviewBitmap?.takeIf { !it.isRecycled && !isPrivateVaultStream }
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "Seek preview frame",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(16f / 9f)
                                                    .clip(RoundedCornerShape(8.dp))
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = VideoFormatUtils.formatDuration(shownPosMs),
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = deltaText,
                                                color = Color(0xFF60A5FA),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = VideoFormatUtils.formatDuration(shownPosMs),
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 12.5.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                modifier = Modifier.padding(end = 6.dp)
                            )
                            Slider(
                                value = sliderFraction,
                                onValueChange = {
                                    isDraggingSeek = true
                                    dragSeekFraction = it
                                },
                                onValueChangeFinished = {
                                    val target = (dragSeekFraction * effectiveDuration).toLong()
                                    exoPlayer.seekTo(target)
                                    positionMs = target
                                    isDraggingSeek = false
                                    seekPreviewBitmap = null
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFF3B82F6),
                                    activeTrackColor = Color(0xFF3B82F6),
                                    inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .padding(horizontal = 4.dp)
                                    .testTag("vp_seek_slider")
                            )
                            Text(
                                text = if (settings.showRemainingTime) {
                                    "-${VideoFormatUtils.formatDuration(remainingMs)}"
                                } else {
                                    VideoFormatUtils.formatDuration(durationMs)
                                },
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 12.5.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { isLocked = true },
                                    modifier = Modifier.size(52.dp)
                                ) {
                                    Icon(Icons.Rounded.LockOpen, contentDescription = "Lock controls", tint = Color.White, modifier = Modifier.size(25.dp))
                                }
                                IconButton(
                                    onClick = { if (currentIndex > 0) currentIndex-- },
                                    enabled = currentIndex > 0,
                                    modifier = Modifier.size(52.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.SkipPrevious,
                                        contentDescription = "Previous video",
                                        tint = if (currentIndex > 0) Color.White else Color.White.copy(alpha = 0.3f),
                                        modifier = Modifier.size(27.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { if (currentIndex < playlist.lastIndex) currentIndex++ },
                                    enabled = currentIndex < playlist.lastIndex,
                                    modifier = Modifier.size(52.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.SkipNext,
                                        contentDescription = "Next video",
                                        tint = if (currentIndex < playlist.lastIndex) Color.White else Color.White.copy(alpha = 0.3f),
                                        modifier = Modifier.size(27.dp)
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // Speed selector with enlarged >=48dp touch target
                                Box {
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .heightIn(min = 48.dp)
                                            .clip(CircleShape)
                                            .clickable { showSpeedMenu = true }
                                            .padding(horizontal = 4.dp)
                                            .testTag("vp_speed_chip"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.White.copy(alpha = 0.16f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(Icons.Rounded.Speed, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                                Text(
                                                    text = "${if (playbackSpeed % 1f == 0f) playbackSpeed.toInt() else playbackSpeed}x",
                                                    color = Color.White,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = showSpeedMenu,
                                        onDismissRequest = { showSpeedMenu = false },
                                        containerColor = Color(0xFF1A1E26)
                                    ) {
                                        listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = "${if (spd % 1f == 0f) spd.toInt() else spd}x",
                                                        color = if (spd == playbackSpeed) Color(0xFF3B82F6) else Color.White,
                                                        fontWeight = if (spd == playbackSpeed) FontWeight.Bold else FontWeight.Normal
                                                    )
                                                },
                                                onClick = {
                                                    playbackSpeed = spd
                                                    exoPlayer.playbackParameters = PlaybackParameters(spd)
                                                    if (settings.rememberSpeed) {
                                                        onUpdateSettings(settings.copy(savedSpeed = spd))
                                                    }
                                                    showSpeedMenu = false
                                                }
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.width(4.dp))

                                // Audio & Subtitles sheet button (highlights dot when boost > 100% or external subs loaded)
                                IconButton(
                                    onClick = { showAudioSubSheet = true },
                                    modifier = Modifier
                                        .size(52.dp)
                                        .testTag("vp_open_audio_sub_button")
                                ) {
                                    Box {
                                        Icon(
                                            imageVector = Icons.Rounded.Subtitles,
                                            contentDescription = "Audio and subtitles",
                                            tint = if (audioBoostPct > 100 || !externalSubtitleName.isNullOrBlank()) {
                                                Color(0xFF60A5FA)
                                            } else {
                                                Color.White
                                            },
                                            modifier = Modifier.size(25.dp)
                                        )
                                        if (audioBoostPct > 100 || !externalSubtitleName.isNullOrBlank()) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF3B82F6))
                                            )
                                        }
                                    }
                                }

                                // Aspect ratio cycle
                                IconButton(
                                    onClick = {
                                        val all = VideoAspectMode.entries
                                        val next = all[(all.indexOf(aspectMode) + 1) % all.size]
                                        aspectMode = next
                                        if (settings.rememberAspectRatio) {
                                            onUpdateSettings(settings.copy(savedAspectMode = next))
                                        }
                                        onShowMessage("Aspect: ${next.label}")
                                    },
                                    modifier = Modifier.size(52.dp)
                                ) {
                                    Icon(Icons.Rounded.AspectRatio, contentDescription = "Aspect ratio", tint = Color.White, modifier = Modifier.size(25.dp))
                                }

                                // Rotate orientation toggle
                                IconButton(
                                    onClick = {
                                        activity?.let { act ->
                                            val isLand = act.resources.configuration.orientation ==
                                                android.content.res.Configuration.ORIENTATION_LANDSCAPE
                                            act.requestedOrientation = if (isLand) {
                                                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                            } else {
                                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                            }
                                        }
                                    },
                                    modifier = Modifier.size(52.dp)
                                ) {
                                    Icon(Icons.Rounded.ScreenRotation, contentDescription = "Rotate screen", tint = Color.White, modifier = Modifier.size(25.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // iPhone Dynamic Island-style floating top volume & brightness bar (always above controls)
        DynamicIslandMediaHud(
            state = dynamicHudState,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // Resume playback prompt ("Ask every time" mode)
        pendingResumePosMs?.let { savedPos ->
            AlertDialog(
                onDismissRequest = {
                    pendingResumePosMs = null
                    exoPlayer.playWhenReady = true
                },
                containerColor = Color(0xFF1A1E26),
                title = { Text("Resume playback?", color = Color.White, fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        "Continue from ${VideoFormatUtils.formatDuration(savedPos)}?",
                        color = Color.White.copy(alpha = 0.78f)
                    )
                },
                dismissButton = {
                    TextButton(onClick = {
                        pendingResumePosMs = null
                        exoPlayer.seekTo(0L)
                        exoPlayer.playWhenReady = true
                    }) {
                        Text("Start over", color = Color.White.copy(alpha = 0.75f))
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        pendingResumePosMs = null
                        exoPlayer.seekTo(savedPos)
                        exoPlayer.playWhenReady = true
                    }) {
                        Text("Resume", color = Color(0xFF3B82F6), fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        // Audio Boost, Track Selector, External Subtitles & Live Style right-side panel
        VideoAudioSubtitlesSheet(
            visible = showAudioSubSheet,
            audioTracks = audioTrackOptions,
            subtitleTracks = subtitleTrackOptions,
            audioBoostPct = audioBoostPct,
            boostSupported = boostSupported,
            subtitlesEnabled = subtitlesEnabled,
            externalSubtitleName = externalSubtitleName,
            subtitleOffsetMs = subtitleOffsetMs,
            subtitleStyle = settings.subtitleStyle,
            onSelectAudioTrack = { option ->
                val builder = exoPlayer.trackSelectionParameters.buildUpon()
                if (option == null) {
                    builder.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                    rememberedAudioId = null
                    rememberedAudioLang = null
                } else {
                    val group = exoPlayer.currentTracks.groups.getOrNull(option.groupIndex)?.mediaTrackGroup
                    if (group != null) {
                        builder.setOverrideForType(TrackSelectionOverride(group, option.trackIndex))
                        rememberedAudioId = option.id
                        rememberedAudioLang = option.language
                    }
                }
                exoPlayer.trackSelectionParameters = builder.build()
                persistCurrentTrackMemory(
                    audioId = option?.id,
                    audioLang = option?.language
                )
            },
            onAudioBoostChange = { nextPct ->
                audioBoostPct = nextPct.coerceIn(100, 200)
            },
            onToggleSubtitles = { enabled ->
                subtitlesEnabled = enabled
                onUpdateSettings(settings.copy(showSubtitles = enabled))
                persistCurrentTrackMemory(subEnabled = enabled)
            },
            onSelectSubtitleTrack = { option ->
                externalSubtitleUri = null
                externalSubtitleName = null
                externalSubtitleCues = emptyList()
                val builder = exoPlayer.trackSelectionParameters.buildUpon()
                if (option == null) {
                    builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    subtitlesEnabled = false
                    rememberedSubId = null
                    rememberedSubLang = null
                } else {
                    val group = exoPlayer.currentTracks.groups.getOrNull(option.groupIndex)?.mediaTrackGroup
                    if (group != null) {
                        subtitlesEnabled = true
                        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        builder.setOverrideForType(TrackSelectionOverride(group, option.trackIndex))
                        rememberedSubId = option.id
                        rememberedSubLang = option.language
                    }
                }
                exoPlayer.trackSelectionParameters = builder.build()
                persistCurrentTrackMemory(
                    subId = option?.id,
                    subLang = option?.language,
                    subEnabled = option != null,
                    extUri = null,
                    extName = null
                )
            },
            onPickExternalSubtitle = {
                externalSubPicker.launch(
                    arrayOf("application/x-subrip", "text/vtt", "text/plain", "*/*")
                )
            },
            onClearExternalSubtitle = {
                externalSubtitleUri = null
                externalSubtitleName = null
                externalSubtitleCues = emptyList()
                persistCurrentTrackMemory(extUri = null, extName = null)
                onShowMessage("External subtitle removed")
            },
            onAdjustSubtitleOffset = { deltaMs ->
                val next = (subtitleOffsetMs + deltaMs).coerceIn(-10_000L, 10_000L)
                subtitleOffsetMs = next
                persistCurrentTrackMemory(offsetMs = next)
            },
            onResetSubtitleOffset = {
                subtitleOffsetMs = 0L
                persistCurrentTrackMemory(offsetMs = 0L)
            },
            onUpdateSubtitleStyle = { nextStyle ->
                onUpdateSettings(settings.copy(subtitleStyle = nextStyle))
            },
            onDismiss = { showAudioSubSheet = false }
        )
    }
}

private fun extractTrackOptions(tracks: Tracks, trackType: Int): List<PlayerTrackOption> {
    val result = mutableListOf<PlayerTrackOption>()
    tracks.groups.forEachIndexed { groupIdx, group ->
        if (group.type != trackType) return@forEachIndexed
        for (trackIdx in 0 until group.length) {
            if (!group.isTrackSupported(trackIdx)) continue
            val fmt = group.getTrackFormat(trackIdx)
            val langTag = fmt.language?.takeIf { it.isNotBlank() && !it.equals("und", ignoreCase = true) }
            val displayLang = langTag?.let {
                runCatching { Locale.forLanguageTag(it).displayLanguage }.getOrNull()?.takeIf(String::isNotBlank)
            }
            val label = fmt.label?.takeIf(String::isNotBlank)
                ?: displayLang
                ?: if (trackType == C.TRACK_TYPE_AUDIO) "Audio track ${result.size + 1}" else "Subtitle ${result.size + 1}"
            val subParts = buildList {
                if (!langTag.isNullOrBlank()) add(langTag.uppercase(Locale.US))
                if (trackType == C.TRACK_TYPE_AUDIO && fmt.channelCount > 0) {
                    add(if (fmt.channelCount == 2) "Stereo" else "${fmt.channelCount}ch")
                }
                if (fmt.sampleMimeType != null) {
                    add(fmt.sampleMimeType!!.substringAfter('/').uppercase(Locale.US))
                }
            }
            result.add(
                PlayerTrackOption(
                    id = fmt.id ?: "g${groupIdx}_t${trackIdx}_${langTag.orEmpty()}",
                    label = label,
                    subLabel = subParts.joinToString(" · "),
                    language = langTag,
                    groupIndex = groupIdx,
                    trackIndex = trackIdx,
                    isSelected = group.isTrackSelected(trackIdx)
                )
            )
        }
    }
    return result
}

private fun applyVideoAspectTransform(
    textureView: TextureView,
    videoSize: VideoSize,
    aspectMode: VideoAspectMode
) {
    val viewW = textureView.width.toFloat()
    val viewH = textureView.height.toFloat()
    if (viewW <= 0f || viewH <= 0f) return
    @Suppress("DEPRECATION")
    val rotation = ((videoSize.unappliedRotationDegrees % 360) + 360) % 360
    if (videoSize.width <= 0 || videoSize.height <= 0) {
        textureView.setTransform(null)
        return
    }
    if (aspectMode == VideoAspectMode.FILL && rotation == 0) {
        textureView.setTransform(null)
        return
    }
    val par = videoSize.pixelWidthHeightRatio.takeIf { it > 0f } ?: 1f
    val rawW = videoSize.width.toFloat() * par
    val rawH = videoSize.height.toFloat()
    val rotated = rotation == 90 || rotation == 270
    val effectiveW = if (rotated) rawH else rawW
    val effectiveH = if (rotated) rawW else rawH
    val videoRatio = effectiveW / effectiveH
    val viewRatio = viewW / viewH
    val targetW: Float
    val targetH: Float
    when (aspectMode) {
        VideoAspectMode.FILL -> {
            targetW = viewW
            targetH = viewH
        }
        VideoAspectMode.ZOOM -> {
            if (videoRatio > viewRatio) {
                targetW = viewH * videoRatio
                targetH = viewH
            } else {
                targetW = viewW
                targetH = viewW / videoRatio
            }
        }
        VideoAspectMode.FIT -> {
            if (videoRatio > viewRatio) {
                targetW = viewW
                targetH = viewW / videoRatio
            } else {
                targetW = viewH * videoRatio
                targetH = viewH
            }
        }
    }
    val baseW = if (rotated) viewH else viewW
    val baseH = if (rotated) viewW else viewH
    val matrix = Matrix()
    if (rotation != 0) {
        matrix.postRotate(rotation.toFloat(), viewW / 2f, viewH / 2f)
    }
    matrix.postScale(targetW / baseW, targetH / baseH, viewW / 2f, viewH / 2f)
    textureView.setTransform(matrix)
}

private fun readSystemBrightnessNormalized(context: Context): Float = runCatching {
    val raw = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
    (raw / 255f).coerceIn(0.05f, 1.0f)
}.getOrDefault(0.5f)

private fun currentClock(): String =
    runCatching { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) }.getOrDefault("")

private fun readBatteryPercent(context: Context): Int = runCatching {
    val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    val lvl = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
    if (lvl in 0..100) {
        lvl
    } else {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (level >= 0 && scale > 0) (level * 100) / scale else -1
    }
}.getOrDefault(-1)

private tailrec fun Context.findVideoActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findVideoActivity()
    else -> null
}
