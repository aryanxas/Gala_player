package com.example.ui.components

import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.diagnostics.AppDiagnostics
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView

private val YOUTUBE_VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")

/**
 * Intercepts and swallows all touch, long-press, hover, and focus events so nothing
 * can reach the embedded YouTube WebView and trigger its native pause/controls overlay.
 */
private class TapShieldFrameLayout(context: Context) : FrameLayout(context) {
    init {
        descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        isFocusable = false
        isFocusableInTouchMode = false
        isClickable = true
        isLongClickable = true
        isHapticFeedbackEnabled = false
        setOnLongClickListener { true }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent?): Boolean = true

    @Suppress("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent?): Boolean = true

    override fun dispatchGenericMotionEvent(event: MotionEvent?): Boolean = true
}

@Suppress("ClickableViewAccessibility")
private fun disableWebViewInteraction(root: View) {
    if (root is WebView) {
        root.isFocusable = false
        root.isFocusableInTouchMode = false
        root.isClickable = false
        root.isLongClickable = false
        root.isHapticFeedbackEnabled = false
        root.setOnTouchListener { _, _ -> true }
        root.setOnLongClickListener { true }
        root.setOnHoverListener { _, _ -> true }
        return
    }
    if (root is ViewGroup) {
        for (i in 0 until root.childCount) {
            disableWebViewInteraction(root.getChildAt(i))
        }
    }
}

/**
 * Lightweight handle bridging Compose transport controls (Play/Pause, Seek) to the
 * active [YouTubePlayer] instance inside [YouTubeIframePlayerView].
 */
class YouTubeIframeController {
    @Volatile
    private var player: YouTubePlayer? = null

    @Volatile
    var loadedVideoId: String? = null
        private set

    @Volatile
    var userRequestedPause: Boolean = false
        internal set

    internal fun attach(youTubePlayer: YouTubePlayer) {
        player = youTubePlayer
    }

    internal fun detach() {
        userRequestedPause = true
        runCatching { player?.pause() }
        player = null
        loadedVideoId = null
    }

    fun loadVideo(videoId: String, startSeconds: Float = 0f) {
        if (!YOUTUBE_VIDEO_ID_REGEX.matches(videoId)) return
        val active = player ?: return
        userRequestedPause = false
        loadedVideoId = videoId
        active.loadVideo(videoId, startSeconds.coerceAtLeast(0f))
    }

    fun play() {
        userRequestedPause = false
        player?.play()
    }

    fun pause() {
        userRequestedPause = true
        player?.pause()
    }

    fun seekTo(seconds: Float) {
        player?.seekTo(seconds.coerceAtLeast(0f))
    }
}

/**
 * Embeds the official YouTube IFrame Player API via `androidyoutubeplayer:core`
 * with full tap shielding so the embedded WebView never receives accidental touches
 * or pops up YouTube's pause/controls overlay.
 * Automatically reports playback state, position, duration, end-of-track, and errors
 * so Gala Player can sync its native transport bar or seamlessly fall back to audio.
 */
@Composable
fun YouTubeIframePlayerView(
    videoId: String,
    startSeconds: Float = 0f,
    posterUrl: String = "",
    isVisibleInStage: Boolean = true,
    backgroundPlayback: Boolean = true,
    videoContentScale: Float = 1f,
    onControllerReady: (YouTubeIframeController) -> Unit,
    onControllerDisposed: () -> Unit,
    onStateChanged: (isPlaying: Boolean, isBuffering: Boolean) -> Unit,
    onProgressChanged: (positionMs: Long) -> Unit,
    onDurationChanged: (durationMs: Long) -> Unit,
    onEnded: () -> Unit,
    onError: (PlayerConstants.PlayerError) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val safeVideoId = remember(videoId) {
        videoId.trim().takeIf { YOUTUBE_VIDEO_ID_REGEX.matches(it) }
    }

    val currentVideoId by rememberUpdatedState(safeVideoId)
    val currentStartSeconds by rememberUpdatedState(startSeconds)
    val currentOnStateChanged by rememberUpdatedState(onStateChanged)
    val currentOnProgressChanged by rememberUpdatedState(onProgressChanged)
    val currentOnDurationChanged by rememberUpdatedState(onDurationChanged)
    val currentOnEnded by rememberUpdatedState(onEnded)
    val currentOnError by rememberUpdatedState(onError)
    val currentOnControllerReady by rememberUpdatedState(onControllerReady)
    val currentOnControllerDisposed by rememberUpdatedState(onControllerDisposed)

    if (safeVideoId == null) {
        LaunchedEffect(videoId) {
            AppDiagnostics.warn(
                "YTIframe",
                "Rejected invalid YouTube videoId",
                code = "YT_BAD_ID"
            )
            currentOnError(PlayerConstants.PlayerError.INVALID_PARAMETER_IN_REQUEST)
        }
        Box(modifier = modifier.fillMaxSize().background(Color.Black))
        return
    }

    val controller = remember { YouTubeIframeController() }
    var isPlayerReady by remember { mutableStateOf(false) }
    var hasStartedPlayingForVideo by remember(safeVideoId) { mutableStateOf(false) }
    var isPlayerPaused by remember(safeVideoId) { mutableStateOf(false) }
    var hasEndedForVideo by remember(safeVideoId) { mutableStateOf(false) }
    var unexpectedPauseRecoveries by remember(safeVideoId) { mutableStateOf(0) }
    var lastReportedSecond by remember(safeVideoId) { mutableFloatStateOf(-1f) }
    var playerViewRef by remember { mutableStateOf<YouTubePlayerView?>(null) }
    var lastAppliedBackgroundPlayback by remember { mutableStateOf<Boolean?>(null) }

    val iFramePlayerOptions = remember(context) {
        IFramePlayerOptions.Builder(context.applicationContext)
            .controls(0)
            .rel(0)
            .ivLoadPolicy(3)
            .ccLoadPolicy(0)
            .fullscreen(0)
            .autoplay(1)
            .origin("https://${context.packageName}")
            .build()
    }

    // Load a new video whenever the active track changes after initial readiness
    LaunchedEffect(safeVideoId, isPlayerReady) {
        if (isPlayerReady && controller.loadedVideoId != safeVideoId) {
            controller.loadVideo(safeVideoId, currentStartSeconds)
        }
    }

    // Stall watchdog: if YouTube IFrame stays unstarted/buffering for too long without user pause,
    // retry loading once before triggering audio fallback so the player never sits stuck at 0:00.
    LaunchedEffect(safeVideoId, isPlayerReady, hasStartedPlayingForVideo, isPlayerPaused) {
        if (!isPlayerReady || hasStartedPlayingForVideo || isPlayerPaused) return@LaunchedEffect
        kotlinx.coroutines.delay(8_500L)
        if (!hasStartedPlayingForVideo && !controller.userRequestedPause && !hasEndedForVideo) {
            AppDiagnostics.warn("YTIframe", "Stalled at start for $safeVideoId — retrying load", code = "YT_STALL_RETRY")
            controller.loadVideo(safeVideoId, currentStartSeconds)
            kotlinx.coroutines.delay(8_500L)
            if (!hasStartedPlayingForVideo && !controller.userRequestedPause && !hasEndedForVideo) {
                AppDiagnostics.warn("YTIframe", "Stall retry timed out for $safeVideoId — falling back", code = "YT_STALL_FALLBACK")
                currentOnStateChanged(false, false)
                currentOnError(PlayerConstants.PlayerError.UNKNOWN)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            controller.pause()
            playerViewRef?.let { view ->
                runCatching { view.release() }
            }
            playerViewRef = null
            controller.detach()
            currentOnControllerDisposed()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(Color.Black)
    ) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = videoContentScale
                    scaleY = videoContentScale
                },
            update = { _ ->
                playerViewRef?.let { view ->
                    if (view.keepScreenOn != isVisibleInStage) {
                        view.keepScreenOn = isVisibleInStage
                    }
                    if (lastAppliedBackgroundPlayback != backgroundPlayback) {
                        lastAppliedBackgroundPlayback = backgroundPlayback
                        view.enableBackgroundPlayback(backgroundPlayback)
                    }
                }
            },
            factory = { ctx ->
                val ytView = YouTubePlayerView(ctx).apply {
                    keepScreenOn = isVisibleInStage
                    enableAutomaticInitialization = false
                    // Do NOT attach lifecycleOwner observer when backgroundPlayback is enabled:
                    // LegacyYouTubePlayerView.onStop$core_release() unconditionally calls pause().
                    // Instead, keep playback alive in background/lock-screen and release in onDispose().
                    enableBackgroundPlayback(backgroundPlayback)
                    lastAppliedBackgroundPlayback = backgroundPlayback
                    playerViewRef = this

                    val listener = object : AbstractYouTubePlayerListener() {
                        override fun onReady(youTubePlayer: YouTubePlayer) {
                            controller.attach(youTubePlayer)
                            isPlayerReady = true
                            disableWebViewInteraction(this@apply)
                            post { disableWebViewInteraction(this@apply) }
                            currentOnControllerReady(controller)
                            currentVideoId?.let { vid ->
                                controller.loadVideo(vid, currentStartSeconds)
                            }
                            AppDiagnostics.info(
                                "YTIframe",
                                "YouTube IFrame player ready",
                                code = "YT_IFRAME_READY"
                            )
                        }

                        override fun onStateChange(
                            youTubePlayer: YouTubePlayer,
                            state: PlayerConstants.PlayerState
                        ) {
                            when (state) {
                                PlayerConstants.PlayerState.PLAYING -> {
                                    hasStartedPlayingForVideo = true
                                    isPlayerPaused = false
                                    hasEndedForVideo = false
                                    unexpectedPauseRecoveries = 0
                                    currentOnStateChanged(true, false)
                                }
                                PlayerConstants.PlayerState.PAUSED -> {
                                    if (!controller.userRequestedPause &&
                                        hasStartedPlayingForVideo &&
                                        !hasEndedForVideo &&
                                        unexpectedPauseRecoveries < 2
                                    ) {
                                        unexpectedPauseRecoveries += 1
                                        postDelayed({
                                            if (!controller.userRequestedPause && !hasEndedForVideo) {
                                                runCatching { youTubePlayer.play() }
                                            }
                                        }, 250L)
                                        currentOnStateChanged(false, true)
                                    } else {
                                        isPlayerPaused = true
                                        currentOnStateChanged(false, false)
                                    }
                                }
                                PlayerConstants.PlayerState.BUFFERING -> {
                                    currentOnStateChanged(false, true)
                                }
                                PlayerConstants.PlayerState.ENDED -> {
                                    if (!hasEndedForVideo) {
                                        hasEndedForVideo = true
                                        isPlayerPaused = true
                                        currentOnStateChanged(false, false)
                                        currentOnEnded()
                                    }
                                }
                                PlayerConstants.PlayerState.UNSTARTED,
                                PlayerConstants.PlayerState.VIDEO_CUED,
                                PlayerConstants.PlayerState.UNKNOWN -> Unit
                            }
                        }

                        override fun onCurrentSecond(youTubePlayer: YouTubePlayer, second: Float) {
                            if (second >= 0f && !second.isNaN()) {
                                if (lastReportedSecond >= 0f && second > lastReportedSecond + 0.1f) {
                                    hasStartedPlayingForVideo = true
                                    isPlayerPaused = false
                                }
                                lastReportedSecond = second
                                currentOnProgressChanged((second * 1000f).toLong())
                            }
                        }

                        override fun onVideoDuration(youTubePlayer: YouTubePlayer, duration: Float) {
                            if (duration > 0f && !duration.isNaN()) {
                                currentOnDurationChanged((duration * 1000f).toLong())
                            }
                        }

                        override fun onError(
                            youTubePlayer: YouTubePlayer,
                            error: PlayerConstants.PlayerError
                        ) {
                            AppDiagnostics.warn(
                                "YTIframe",
                                "YouTube IFrame playback error: $error",
                                code = "YT_ERR_${error.name}"
                            )
                            currentOnError(error)
                        }
                    }

                    // handleNetworkEvents = true lets the library auto-recover after connectivity drops
                    initialize(listener, handleNetworkEvents = true, playerOptions = iFramePlayerOptions)
                    disableWebViewInteraction(this)
                    post { disableWebViewInteraction(this) }
                }

                TapShieldFrameLayout(ctx).apply {
                    addView(
                        ytView,
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    )
                }
            }
        )

        // Cover YouTube's initial loading chrome and paused overlay (pause button / title / more videos).
        // Kept outside videoContentScale so the poster & spinner render at crisp 1:1 scale.
        val showCoverOverlay = isVisibleInStage && (!hasStartedPlayingForVideo || isPlayerPaused)
        AnimatedVisibility(
            visible = showCoverOverlay,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (posterUrl.isNotBlank()) {
                    AsyncImage(
                        model = posterUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = if (!hasStartedPlayingForVideo) 0.35f else 0.22f))
                    )
                }
                if (!hasStartedPlayingForVideo) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }

        // Compose-level transparent tap shield blocking all pointer events over the video stage.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
                .testTag("yt_video_tap_shield")
        )
    }
}
