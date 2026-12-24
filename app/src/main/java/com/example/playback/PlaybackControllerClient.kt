package com.example.playback

import android.content.ComponentName
import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.local.TrackEntity
import com.example.model.PlaybackSnapshot
import com.example.model.RepeatModeState
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(UnstableApi::class)
class PlaybackControllerClient(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var tickerJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var playQueueJob: Job? = null
    private var cachedQueueFingerprints: List<String> = emptyList()

    private val _snapshot = MutableStateFlow(PlaybackSnapshot())
    val snapshot: StateFlow<PlaybackSnapshot> = _snapshot.asStateFlow()

    fun connect() {
        if (controllerFuture != null) return
        val token = SessionToken(context, ComponentName(context, GalaPlaybackService::class.java))
        controllerFuture = MediaController.Builder(context, token).buildAsync().also { future ->
            future.addListener(
                {
                    runCatching { future.get() }.getOrNull()?.let { mediaController ->
                        controller = mediaController
                        attachListener(mediaController)
                        syncState(mediaController, forceQueueRebuild = true)
                        startTicker()
                    }
                },
                MoreExecutors.directExecutor()
            )
        }
    }

    private fun attachListener(player: MediaController) {
        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                val timelineChanged = events.contains(Player.EVENT_TIMELINE_CHANGED)
                syncState(player as MediaController, forceQueueRebuild = timelineChanged)
            }

            override fun onPlayerError(error: PlaybackException) {
                _snapshot.update {
                    it.copy(
                        isPlaying = false,
                        playbackError = "Unable to decode this audio format (${error.errorCodeName}). Try converting or another file."
                    )
                }
            }
        })
    }

    private fun syncState(player: MediaController, forceQueueRebuild: Boolean = false) {
        val count = player.mediaItemCount
        val queue = if (forceQueueRebuild || cachedQueueFingerprints.size != count) {
            ArrayList<String>(count).also { list ->
                for (i in 0 until count) {
                    list.add(player.getMediaItemAt(i).mediaId)
                }
            }.also { cachedQueueFingerprints = it }
        } else {
            cachedQueueFingerprints
        }
        val repeat = when (player.repeatMode) {
            Player.REPEAT_MODE_ONE -> RepeatModeState.ONE
            Player.REPEAT_MODE_ALL -> RepeatModeState.ALL
            else -> RepeatModeState.OFF
        }
        val currentFp = player.currentMediaItem?.mediaId
        val isPlayingNow = player.isPlaying
        val posMs = player.currentPosition.coerceAtLeast(0L)
        val durMs = player.duration.coerceAtLeast(0L)
        val shuffleNow = player.shuffleModeEnabled
        val queueIdx = player.currentMediaItemIndex
        _snapshot.update { old ->
            old.copy(
                currentTrackFingerprint = currentFp,
                isPlaying = isPlayingNow,
                positionMs = posMs,
                durationMs = durMs,
                shuffleEnabled = shuffleNow,
                repeatMode = repeat,
                queueFingerprints = queue,
                queueIndex = queueIdx,
                playbackError = if (isPlayingNow) null else old.playbackError
            )
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (true) {
                controller?.let { c ->
                    if (c.isPlaying) {
                        _snapshot.update {
                            it.copy(
                                positionMs = c.currentPosition.coerceAtLeast(0L),
                                durationMs = c.duration.coerceAtLeast(0L)
                            )
                        }
                    }
                }
                delay(120L) // Crisp ~8Hz tick for smooth synchronized lyrics & scrub bar
            }
        }
    }

    fun playQueue(tracks: List<TrackEntity>, startIndex: Int = 0) {
        val c = controller ?: return
        if (tracks.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        _snapshot.update { it.copy(playbackError = null) }
        playQueueJob?.cancel()
        if (tracks.size <= 16) {
            val items = tracks.map { it.toMediaItem() }
            c.setMediaItems(items, safeIndex, 0L)
            c.prepare()
            c.play()
        } else {
            playQueueJob = scope.launch {
                val items = withContext(Dispatchers.Default) {
                    tracks.map { it.toMediaItem() }
                }
                val activeController = controller ?: return@launch
                activeController.setMediaItems(items, safeIndex, 0L)
                activeController.prepare()
                activeController.play()
            }
        }
    }

    fun playSingle(track: TrackEntity) {
        playQueue(listOf(track), 0)
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.isPlaying) {
            c.pause()
        } else {
            _snapshot.update { it.copy(playbackError = null) }
            if (c.playbackState == Player.STATE_IDLE && c.mediaItemCount > 0) {
                c.prepare()
            } else if (c.playbackState == Player.STATE_ENDED) {
                c.seekTo(0L)
            }
            c.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val c = controller ?: return
        c.seekTo(positionMs.coerceAtLeast(0L))
        _snapshot.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun skipNext() {
        val c = controller ?: return
        if (c.mediaItemCount <= 0) return
        _snapshot.update { it.copy(playbackError = null) }
        when {
            c.hasNextMediaItem() -> c.seekToNextMediaItem()
            c.mediaItemCount > 1 -> {
                val nextIndex = if (c.shuffleModeEnabled) {
                    val firstShuffled = c.currentTimeline.getFirstWindowIndex(true)
                    if (firstShuffled != C.INDEX_UNSET && firstShuffled != c.currentMediaItemIndex) {
                        firstShuffled
                    } else {
                        (c.currentMediaItemIndex + 1) % c.mediaItemCount
                    }
                } else {
                    0
                }
                c.seekTo(nextIndex, 0L)
            }
            else -> c.seekTo(0, 0L)
        }
        if (c.playbackState == Player.STATE_IDLE || c.playbackState == Player.STATE_ENDED) {
            c.prepare()
        }
        c.play()
    }

    fun skipPrevious() {
        val c = controller ?: return
        if (c.mediaItemCount <= 0) return
        _snapshot.update { it.copy(playbackError = null) }
        if (c.currentPosition > 3_000L) {
            c.seekTo(0L)
        } else when {
            c.hasPreviousMediaItem() -> c.seekToPreviousMediaItem()
            c.mediaItemCount > 1 -> {
                val prevIndex = if (c.shuffleModeEnabled) {
                    val lastShuffled = c.currentTimeline.getLastWindowIndex(true)
                    if (lastShuffled != C.INDEX_UNSET && lastShuffled != c.currentMediaItemIndex) {
                        lastShuffled
                    } else {
                        (c.currentMediaItemIndex - 1 + c.mediaItemCount) % c.mediaItemCount
                    }
                } else {
                    c.mediaItemCount - 1
                }
                c.seekTo(prevIndex, 0L)
            }
            else -> c.seekTo(0, 0L)
        }
        if (c.playbackState == Player.STATE_IDLE || c.playbackState == Player.STATE_ENDED) {
            c.prepare()
        }
        c.play()
    }

    fun jumpToQueueIndex(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount) {
            _snapshot.update { it.copy(playbackError = null) }
            c.seekTo(index, 0L)
            if (c.playbackState == Player.STATE_IDLE || c.playbackState == Player.STATE_ENDED) {
                c.prepare()
            }
            c.play()
        }
    }

    fun removeFromQueue(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount) {
            c.removeMediaItem(index)
        }
    }

    fun addToQueueNext(track: TrackEntity) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) {
            _snapshot.update { it.copy(playbackError = null) }
            c.setMediaItem(track.toMediaItem())
            c.prepare()
            c.play()
            return
        }
        val currentIdx = c.currentMediaItemIndex.coerceAtLeast(0)
        val insertIndex = (currentIdx + 1).coerceIn(0, c.mediaItemCount)
        c.addMediaItem(insertIndex, track.toMediaItem())
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val c = controller ?: return
        if (fromIndex in 0 until c.mediaItemCount && toIndex in 0 until c.mediaItemCount && fromIndex != toIndex) {
            c.moveMediaItem(fromIndex, toIndex)
        }
    }

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
    }

    fun cycleRepeat() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun setPlaybackSpeedAndPitch(rate: Float) {
        val c = controller ?: return
        val safe = rate.coerceIn(0.60f, 1.40f)
        c.playbackParameters = PlaybackParameters(safe, safe)
    }

    fun setSleepTimerMinutes(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _snapshot.update { it.copy(sleepTimerEndMs = null) }
            return
        }
        val endMs = System.currentTimeMillis() + minutes * 60_000L
        _snapshot.update { it.copy(sleepTimerEndMs = endMs) }
        sleepTimerJob = scope.launch {
            delay(minutes * 60_000L)
            controller?.pause()
            _snapshot.update { it.copy(sleepTimerEndMs = null) }
        }
    }

    fun clearError() {
        _snapshot.update { it.copy(playbackError = null) }
    }

    fun release() {
        playQueueJob?.cancel()
        tickerJob?.cancel()
        sleepTimerJob?.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
    }
}
