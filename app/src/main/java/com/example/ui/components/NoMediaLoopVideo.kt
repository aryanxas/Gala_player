package com.example.ui.components

import android.graphics.SurfaceTexture
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import java.util.concurrent.atomic.AtomicBoolean

private const val NO_MEDIA_VIDEO_ASSET_URI = "asset:///no_media_loop.mp4"
private const val DEFAULT_NO_MEDIA_ASPECT_RATIO = 166f / 230f

/**
 * Loops the bundled empty-state video verbatim with no filters, cropping,
 * tinting, or overlays—only rounded sides.
 */
@OptIn(UnstableApi::class)
@Composable
fun NoMediaLoopVideo(
    modifier: Modifier = Modifier,
    height: Dp = 210.dp,
    cornerRadius: Dp = 24.dp
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var videoAspectRatio by remember { mutableFloatStateOf(DEFAULT_NO_MEDIA_ASPECT_RATIO) }
    val isReleased = remember { AtomicBoolean(false) }

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context.applicationContext).build().apply {
            volume = 0f
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .build()
            setMediaItem(MediaItem.fromUri(Uri.parse(NO_MEDIA_VIDEO_ASSET_URI)))
            repeatMode = Player.REPEAT_MODE_ALL
            playWhenReady = true
            prepare()
        }
    }

    DisposableEffect(exoPlayer) {
        isReleased.set(false)
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) /
                        videoSize.height.toFloat()
                    if (ratio.isFinite() && ratio > 0.1f) {
                        videoAspectRatio = ratio
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!isReleased.get()) {
                    runCatching {
                        exoPlayer.seekToDefaultPosition()
                        exoPlayer.prepare()
                        exoPlayer.playWhenReady = true
                    }
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            if (isReleased.compareAndSet(false, true)) {
                runCatching {
                    exoPlayer.removeListener(listener)
                    exoPlayer.clearVideoSurface()
                    exoPlayer.release()
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (isReleased.get()) return@LifecycleEventObserver
            runCatching {
                when (event) {
                    Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> exoPlayer.pause()
                    Lifecycle.Event.ON_RESUME -> {
                        exoPlayer.playWhenReady = true
                        exoPlayer.play()
                    }
                    else -> Unit
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = false
                var activeSurface: Surface? = null
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(
                        surface: SurfaceTexture,
                        width: Int,
                        height: Int
                    ) {
                        if (isReleased.get()) return
                        activeSurface?.release()
                        val s = Surface(surface)
                        activeSurface = s
                        runCatching { exoPlayer.setVideoSurface(s) }
                    }

                    override fun onSurfaceTextureSizeChanged(
                        surface: SurfaceTexture,
                        width: Int,
                        height: Int
                    ) = Unit

                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                        if (!isReleased.get()) {
                            runCatching { exoPlayer.clearVideoSurface(activeSurface) }
                        }
                        runCatching { activeSurface?.release() }
                        activeSurface = null
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                }
                val existing = surfaceTexture
                if (existing != null && !isReleased.get()) {
                    val s = Surface(existing)
                    activeSurface = s
                    runCatching { exoPlayer.setVideoSurface(s) }
                }
            }
        },
        update = { view ->
            if (!view.isAvailable || isReleased.get()) return@AndroidView
            runCatching {
                if (exoPlayer.playbackState == Player.STATE_IDLE) {
                    exoPlayer.prepare()
                }
            }
        },
        modifier = modifier
            .height(height)
            .aspectRatio(videoAspectRatio)
            .clip(RoundedCornerShape(cornerRadius))
            .testTag("no_media_loop_video")
    )
}
