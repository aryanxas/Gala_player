package com.example.video

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.graphics.Matrix
import android.media.AudioManager
import android.os.BatteryManager
import android.provider.Settings
import android.view.TextureView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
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
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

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
    var gestureFeedback by remember { mutableStateOf<String?>(null) }
    var gestureIsBrightness by remember { mutableStateOf(false) }
    var isDraggingSeek by remember { mutableStateOf(false) }
    var dragSeekFraction by remember { mutableFloatStateOf(0f) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var clockText by remember { mutableStateOf(currentClock()) }
    var batteryPct by remember { mutableIntStateOf(readBatteryPercent(context)) }
    var handoffToBg by remember { mutableStateOf(false) }
    var subtitleLines by remember { mutableStateOf<List<String>>(emptyList()) }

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

    val exoPlayer = remember(isPrivateVaultStream, vaultManager, preferExtensionRenderers) {
        buildAllFormatExoPlayer(
            context = context,
            audioContentType = C.AUDIO_CONTENT_TYPE_MOVIE,
            preferExtensionRenderers = preferExtensionRenderers,
            isPrivateVaultStream = isPrivateVaultStream,
            vaultManager = vaultManager
        )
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
        settings.showSubtitles,
        settings.preferredSubtitleLanguage
    ) {
        val builder = exoPlayer.trackSelectionParameters.buildUpon()
        val audioLang = languageLabelToBcp47(settings.preferredAudioLanguage)
        if (audioLang != null) {
            builder.setPreferredAudioLanguage(audioLang)
        } else {
            builder.setPreferredAudioLanguages()
        }
        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !settings.showSubtitles)
        val subLang = languageLabelToBcp47(settings.preferredSubtitleLanguage)
        if (subLang != null && settings.showSubtitles) {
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
        val pendingPair = pendingFallbackRebuildPosRef.getAndSet(null)
        val forcedPos = pendingPair?.takeIf { it.first == currentVideo.stableKey }?.second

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

            override fun onVideoSizeChanged(size: VideoSize) {
                videoSize = size
                textureViewRef?.let { tv -> applyVideoAspectTransform(tv, size, latestAspectMode) }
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

    // Position ticker + clock/battery refresh (pauses polling when paused or controls are hidden)
    LaunchedEffect(exoPlayer, currentVideo.stableKey, isPlaying, controlsVisible, isDraggingSeek) {
        if (!isDraggingSeek) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (exoPlayer.duration > 0L) durationMs = exoPlayer.duration
        }
        if (controlsVisible) {
            clockText = currentClock()
            batteryPct = readBatteryPercent(context)
        }
        if (!isPlaying || (!controlsVisible && !isDraggingSeek)) {
            return@LaunchedEffect
        }
        var tick = 0
        while (true) {
            delay(350L)
            if (!isDraggingSeek) {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                if (exoPlayer.duration > 0L) durationMs = exoPlayer.duration
            }
            tick++
            if (controlsVisible && tick % 30 == 0) {
                clockText = currentClock()
                batteryPct = readBatteryPercent(context)
            }
        }
    }

    // Auto-hide controls & transient gesture badge
    LaunchedEffect(controlsVisible, isPlaying, isDraggingSeek, showSpeedMenu, playbackError) {
        if (controlsVisible && isPlaying && !isDraggingSeek && !showSpeedMenu && playbackError == null) {
            delay(3_800L)
            controlsVisible = false
        }
    }
    LaunchedEffect(gestureFeedback) {
        if (gestureFeedback != null) {
            delay(950L)
            gestureFeedback = null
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Video Surface (TextureView so Compose transforms/overlays layer cleanly)
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    textureViewRef = this
                    addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                        applyVideoAspectTransform(v as TextureView, latestVideoSize, latestAspectMode)
                    }
                }
            },
            update = { tv ->
                if (textureViewRef !== tv) {
                    textureViewRef = tv
                }
                applyVideoAspectTransform(tv, videoSize, aspectMode)
            },
            modifier = Modifier.fillMaxSize()
        )

        // Touch Gesture Layer: single tap toggles controls, double-tap seeks left/right, vertical drag brightness/volume
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(exoPlayer, isLocked, settings.gestureControl, seekStepMs) {
                    detectTapGestures(
                        onTap = { controlsVisible = !controlsVisible },
                        onDoubleTap = { offset ->
                            if (isLocked || latestPlaybackError != null || latestPendingResumePosMs != null) return@detectTapGestures
                            val isLeft = offset.x < size.width / 2f
                            val delta = if (isLeft) -seekStepMs else seekStepMs
                            val target = (exoPlayer.currentPosition + delta).coerceIn(0L, latestDurationMs.coerceAtLeast(0L))
                            exoPlayer.seekTo(target)
                            positionMs = target
                            gestureIsBrightness = false
                            gestureFeedback = if (isLeft) "-${settings.seekStepSeconds}s" else "+${settings.seekStepSeconds}s"
                        }
                    )
                }
                .pointerInput(isLocked, settings.gestureControl) {
                    if (!settings.gestureControl) return@pointerInput
                    var volAccum = 0f
                    fun flushBrightnessPreference() {
                        val saved = pendingSavedBrightnessRef.getAndSet(null)
                        if (saved != null && latestSettings.rememberBrightness) {
                            latestOnUpdateSettings(latestSettings.copy(savedBrightness = saved))
                        }
                    }
                    detectVerticalDragGestures(
                        onDragStart = { volAccum = 0f },
                        onDragEnd = {
                            volAccum = 0f
                            flushBrightnessPreference()
                        },
                        onDragCancel = {
                            volAccum = 0f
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
                            val next = (cur + deltaFraction).coerceIn(0.05f, 1.0f)
                            lp.screenBrightness = next
                            win.attributes = lp
                            if (latestSettings.rememberBrightness) {
                                pendingSavedBrightnessRef.set(next)
                            }
                            gestureIsBrightness = true
                            gestureFeedback = "${(next * 100).toInt()}%"
                        } else if (!onLeft && audioManager != null) {
                            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                            volAccum += deltaFraction * maxVol
                            val step = volAccum.toInt()
                            if (step != 0) {
                                volAccum -= step
                                val nextVol = (curVol + step).coerceIn(0, maxVol)
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                                gestureIsBrightness = false
                                gestureFeedback = "Vol ${(nextVol * 100) / maxVol}%"
                            }
                        }
                    }
                }
        )

        // Embedded Subtitle Overlay (respects showSubtitles setting)
        if (settings.showSubtitles && subtitleLines.isNotEmpty() && playbackError == null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 24.dp, vertical = if (controlsVisible) 108.dp else 30.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.62f))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = subtitleLines.joinToString("\n"),
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        lineHeight = 20.sp
                    ),
                    textAlign = TextAlign.Center
                )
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

        // Transient brightness / volume / seek pill
        AnimatedVisibility(
            visible = gestureFeedback != null,
            enter = GalaMotion.panelFadeEnter(),
            exit = GalaMotion.panelFadeExit(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.72f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (gestureIsBrightness) Icons.Rounded.Brightness6 else Icons.Rounded.VolumeUp,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = gestureFeedback.orEmpty(),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }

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
                            .padding(start = 18.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.58f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Unlock controls",
                            tint = Color.White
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
                        IconButton(onClick = onClose) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Close video",
                                tint = Color.White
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
                            IconButton(onClick = {
                                handoffToBg = true
                                onShowMessage("Playing audio in background")
                                onClose()
                            }) {
                                Icon(
                                    imageVector = Icons.Rounded.Headphones,
                                    contentDescription = "Play in background",
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    // Center Transport Row
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(22.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val t = (exoPlayer.currentPosition - seekStepMs).coerceAtLeast(0L)
                                exoPlayer.seekTo(t)
                                positionMs = t
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.42f))
                        ) {
                            Icon(
                                Icons.Rounded.FastRewind,
                                contentDescription = "Rewind",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            },
                            modifier = Modifier
                                .size(66.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.56f))
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                val t = (exoPlayer.currentPosition + seekStepMs).coerceAtMost(durationMs.coerceAtLeast(0L))
                                exoPlayer.seekTo(t)
                                positionMs = t
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.42f))
                        ) {
                            Icon(
                                Icons.Rounded.FastForward,
                                contentDescription = "Forward",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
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

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = VideoFormatUtils.formatDuration(shownPosMs),
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall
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
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFF3B82F6),
                                    activeTrackColor = Color(0xFF3B82F6),
                                    inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 8.dp)
                            )
                            Text(
                                text = if (settings.showRemainingTime) {
                                    "-${VideoFormatUtils.formatDuration(remainingMs)}"
                                } else {
                                    VideoFormatUtils.formatDuration(durationMs)
                                },
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { isLocked = true }) {
                                    Icon(Icons.Rounded.LockOpen, contentDescription = "Lock controls", tint = Color.White)
                                }
                                IconButton(
                                    onClick = { if (currentIndex > 0) currentIndex-- },
                                    enabled = currentIndex > 0
                                ) {
                                    Icon(
                                        Icons.Rounded.SkipPrevious,
                                        contentDescription = "Previous video",
                                        tint = if (currentIndex > 0) Color.White else Color.White.copy(alpha = 0.3f)
                                    )
                                }
                                IconButton(
                                    onClick = { if (currentIndex < playlist.lastIndex) currentIndex++ },
                                    enabled = currentIndex < playlist.lastIndex
                                ) {
                                    Icon(
                                        Icons.Rounded.SkipNext,
                                        contentDescription = "Next video",
                                        tint = if (currentIndex < playlist.lastIndex) Color.White else Color.White.copy(alpha = 0.3f)
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // Speed selector
                                Box {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.White.copy(alpha = 0.14f),
                                        modifier = Modifier
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null
                                            ) { showSpeedMenu = true }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Rounded.Speed, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                            Text(
                                                text = "${if (playbackSpeed % 1f == 0f) playbackSpeed.toInt() else playbackSpeed}x",
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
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

                                // Aspect ratio cycle
                                IconButton(onClick = {
                                    val all = VideoAspectMode.entries
                                    val next = all[(all.indexOf(aspectMode) + 1) % all.size]
                                    aspectMode = next
                                    if (settings.rememberAspectRatio) {
                                        onUpdateSettings(settings.copy(savedAspectMode = next))
                                    }
                                    onShowMessage("Aspect: ${next.label}")
                                }) {
                                    Icon(Icons.Rounded.AspectRatio, contentDescription = "Aspect ratio", tint = Color.White)
                                }

                                // Rotate orientation toggle
                                IconButton(onClick = {
                                    activity?.let { act ->
                                        val isLand = act.resources.configuration.orientation ==
                                            android.content.res.Configuration.ORIENTATION_LANDSCAPE
                                        act.requestedOrientation = if (isLand) {
                                            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                        } else {
                                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                        }
                                    }
                                }) {
                                    Icon(Icons.Rounded.ScreenRotation, contentDescription = "Rotate screen", tint = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }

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
    }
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
