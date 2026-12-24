package com.example.ui.components

import android.net.Uri
import android.view.TextureView
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.example.browser.BrowserSecurityHelper
import com.example.browser.SniffedVideo
import com.example.model.TrackUtils
import com.example.ui.theme.LocalGalaAtmosphere
import kotlinx.coroutines.delay

/**
 * Lightweight in-app ExoPlayer dialog for streaming sniffed or extracted media online
 * using the captured browser headers (Referer, Origin, User-Agent, Cookie).
 * Uses TextureView + custom M3 controls so no extra media3-ui dependency is required.
 */
@OptIn(UnstableApi::class)
@Composable
fun OnlineMediaPlayerDialog(
    video: SniffedVideo,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val atm = LocalGalaAtmosphere.current
    val streamUrl = remember(video) {
        video.streamUrl?.takeIf { BrowserSecurityHelper.isSafeHttpUrl(it) } ?: video.url
    }

    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var videoAspect by remember { mutableStateOf(16f / 9f) }
    var isSeeking by remember { mutableStateOf(false) }
    var dragPosMs by remember { mutableLongStateOf(0L) }

    val player = remember(streamUrl) {
        val headers = buildMap {
            video.referer?.takeIf { it.isNotBlank() }?.let { put("Referer", it) }
            video.origin?.takeIf { it.isNotBlank() }?.let { put("Origin", it) }
            video.cookie?.takeIf { it.isNotBlank() }?.let { put("Cookie", it) }
        }
        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(25_000)
            .apply {
                video.userAgent?.takeIf { it.isNotBlank() }?.let { setUserAgent(it) }
                if (headers.isNotEmpty()) setDefaultRequestProperties(headers)
            }
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(Uri.parse(streamUrl)))
                playWhenReady = true
                prepare()
            }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    durationMs = player.duration.coerceAtLeast(0L)
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoAspect = (videoSize.width.toFloat() / videoSize.height.toFloat()).coerceIn(0.45f, 2.6f)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                errorText = error.localizedMessage?.take(120) ?: "Unable to stream this media online."
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player, isSeeking) {
        while (true) {
            if (!isSeeking) {
                positionMs = player.currentPosition.coerceAtLeast(0L)
                val d = player.duration
                if (d > 0L) durationMs = d
            }
            delay(250L)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = atm.surfaceElevated,
            border = BorderStroke(1.dp, atm.primary.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("online_media_player_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = video.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = atm.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = buildList {
                            add("Online Preview")
                            video.resolution?.takeIf { it.isNotBlank() }?.let { add(it) }
                            if (video.fileSizeBytes > 0L) add(BrowserSecurityHelper.formatByteSize(video.fileSizeBytes))
                        }.joinToString(" · ")
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = atm.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("online_player_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close online player",
                            tint = atm.textSecondary
                        )
                    }
                }

                // Video / Audio stage
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(if (video.isAudioOnly) 16f / 7f else videoAspect)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF06080B)),
                    contentAlignment = Alignment.Center
                ) {
                    if (!video.isAudioOnly) {
                        AndroidView(
                            factory = { ctx ->
                                TextureView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    player.setVideoTextureView(this)
                                }
                            },
                            update = { view ->
                                player.setVideoTextureView(view)
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = atm.primary.copy(alpha = 0.16f),
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.AudioFile,
                                    contentDescription = null,
                                    tint = atm.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }

                    if (isBuffering && errorText == null) {
                        CircularProgressIndicator(
                            color = atm.primary,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    errorText?.let { err ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.78f))
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFFF8E96)
                            )
                        }
                    }
                }

                // Scrubber + transport controls
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val displayedPos = if (isSeeking) dragPosMs else positionMs
                    val maxDur = durationMs.coerceAtLeast(1L)
                    Slider(
                        value = (displayedPos.toFloat() / maxDur.toFloat()).coerceIn(0f, 1f),
                        onValueChange = { frac ->
                            isSeeking = true
                            dragPosMs = (frac * maxDur).toLong()
                        },
                        onValueChangeFinished = {
                            player.seekTo(dragPosMs)
                            positionMs = dragPosMs
                            isSeeking = false
                        },
                        enabled = durationMs > 0L,
                        colors = SliderDefaults.colors(
                            thumbColor = atm.primary,
                            activeTrackColor = atm.primary,
                            inactiveTrackColor = atm.surfaceCard
                        ),
                        modifier = Modifier.testTag("online_player_seek_slider")
                    )
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = TrackUtils.formatDuration(displayedPos),
                            style = MaterialTheme.typography.labelSmall,
                            color = atm.textSecondary
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = if (durationMs > 0L) TrackUtils.formatDuration(durationMs) else "--:--",
                            style = MaterialTheme.typography.labelSmall,
                            color = atm.textSecondary
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { player.seekTo((player.currentPosition - 10_000L).coerceAtLeast(0L)) },
                        modifier = Modifier.testTag("online_player_back10_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay10,
                            contentDescription = "Back 10 seconds",
                            tint = atm.textPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Surface(
                        shape = CircleShape,
                        color = atm.primary,
                        onClick = {
                            if (player.isPlaying) {
                                player.pause()
                            } else {
                                if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
                                player.play()
                            }
                        },
                        modifier = Modifier
                            .size(56.dp)
                            .testTag("online_player_play_pause_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color(0xFF04080C),
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    IconButton(
                        onClick = {
                            val target = player.currentPosition + 10_000L
                            player.seekTo(if (durationMs > 0L) target.coerceAtMost(durationMs) else target)
                        },
                        modifier = Modifier.testTag("online_player_fwd10_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forward10,
                            contentDescription = "Forward 10 seconds",
                            tint = atm.textPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }
}
