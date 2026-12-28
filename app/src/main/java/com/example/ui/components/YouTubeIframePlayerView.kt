package com.example.ui.components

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
 * Lightweight handle bridging Compose transport controls (Play/Pause, Seek) to the
 * active [YouTubePlayer] instance inside [YouTubeIframePlayerView].
 */
class YouTubeIframeController {
    @Volatile
    private var player: YouTubePlayer? = null

    @Volatile
    var loadedVideoId: String? = null
        private set

    internal fun attach(youTubePlayer: YouTubePlayer) {
        player = youTubePlayer
    }

    internal fun detach() {
        runCatching { player?.pause() }
        player = null
        loadedVideoId = null
    }

    fun loadVideo(videoId: String, startSeconds: Float = 0f) {
        if (!YOUTUBE_VIDEO_ID_REGEX.matches(videoId)) return
        val active = player ?: return
        loadedVideoId = videoId
        active.loadVideo(videoId, startSeconds.coerceAtLeast(0f))
    }

    fun play() {
        player?.play()
    }

    fun pause() {
        player?.pause()
    }

    fun seekTo(seconds: Float) {
        player?.seekTo(seconds.coerceAtLeast(0f))
    }
}

/**
 * Embeds the official YouTube IFrame Player API via `androidyoutubeplayer:core`
 * with full lifecycle awareness (`lifecycleOwner.lifecycle.addObserver`).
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
    var playerViewRef by remember { mutableStateOf<YouTubePlayerView?>(null) }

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

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            update = { view ->
                view.keepScreenOn = isVisibleInStage
                view.enableBackgroundPlayback(backgroundPlayback)
            },
            factory = { ctx ->
                YouTubePlayerView(ctx).apply {
                    keepScreenOn = isVisibleInStage
                    enableAutomaticInitialization = false
                    // Do NOT attach lifecycleOwner observer when backgroundPlayback is enabled:
                    // LegacyYouTubePlayerView.onStop$core_release() unconditionally calls pause().
                    // Instead, keep playback alive in background/lock-screen and release in onDispose().
                    enableBackgroundPlayback(backgroundPlayback)
                    playerViewRef = this

                    val listener = object : AbstractYouTubePlayerListener() {
                        override fun onReady(youTubePlayer: YouTubePlayer) {
                            controller.attach(youTubePlayer)
                            isPlayerReady = true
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
                                    currentOnStateChanged(true, false)
                                }
                                PlayerConstants.PlayerState.PAUSED ->
                                    currentOnStateChanged(false, false)
                                PlayerConstants.PlayerState.BUFFERING ->
                                    currentOnStateChanged(false, true)
                                PlayerConstants.PlayerState.ENDED -> {
                                    currentOnStateChanged(false, false)
                                    currentOnEnded()
                                }
                                PlayerConstants.PlayerState.UNSTARTED,
                                PlayerConstants.PlayerState.VIDEO_CUED,
                                PlayerConstants.PlayerState.UNKNOWN -> Unit
                            }
                        }

                        override fun onCurrentSecond(youTubePlayer: YouTubePlayer, second: Float) {
                            if (second >= 0f && !second.isNaN()) {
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
                }
            }
        )

        // Cover YouTube's initial paused/title/watermark chrome until video frames actually play.
        AnimatedVisibility(
            visible = isVisibleInStage && !hasStartedPlayingForVideo,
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
                            .background(Color.Black.copy(alpha = 0.35f))
                    )
                }
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
    }
}
