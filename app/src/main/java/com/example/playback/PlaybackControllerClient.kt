package com.example.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.local.TrackEntity
import com.example.diagnostics.AppDiagnostics
import com.example.model.PlaybackSnapshot
import com.example.model.RepeatModeState
import com.example.online.ResolvedAudioStream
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
    private var bufferingTimeoutJob: Job? = null
    private var playQueueGeneration: Long = 0L
    private var isHydratingQueue: Boolean = false
    private var cachedQueueFingerprints: List<String> = emptyList()

    private val _snapshot = MutableStateFlow(PlaybackSnapshot())
    val snapshot: StateFlow<PlaybackSnapshot> = _snapshot.asStateFlow()

    /** Lightweight playback position stream for smooth, zero-recomposition progress bars (e.g. Browser docked bar). */
    private val _positionMsFlow = MutableStateFlow(0L)
    val positionMsFlow: StateFlow<Long> = _positionMsFlow.asStateFlow()

    private val _activeOnlineStream = MutableStateFlow<ResolvedAudioStream?>(null)
    val activeOnlineStream: StateFlow<ResolvedAudioStream?> = _activeOnlineStream.asStateFlow()

    private val _isBuffering = MutableStateFlow(false)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _videoSize = MutableStateFlow(VideoSize.UNKNOWN)
    val videoSize: StateFlow<VideoSize> = _videoSize.asStateFlow()

    private val _hasRenderedFirstFrame = MutableStateFlow(false)
    val hasRenderedFirstFrame: StateFlow<Boolean> = _hasRenderedFirstFrame.asStateFlow()

    private val _activeQualityInfo = MutableStateFlow(ActivePlaybackQualityInfo())
    val activeQualityInfo: StateFlow<ActivePlaybackQualityInfo> = _activeQualityInfo.asStateFlow()

    private var pendingVideoTextureView: java.lang.ref.WeakReference<TextureView>? = null
    private val retriedStreamUrls = mutableSetOf<String>()
    private var userPausedOnline: Boolean = false
    private var autoAdvancedForStreamKey: String = ""

    var onOnlineTrackEnded: (() -> Unit)? = null
    var onOnlineStreamAuthExpired: ((ResolvedAudioStream, Long) -> Unit)? = null
    var onExternalPlayPause: ((Boolean) -> Unit)? = null
    var onExternalSeekTo: ((Long) -> Unit)? = null

    private fun currentOnlineStreamKey(): String {
        val s = _activeOnlineStream.value ?: return ""
        return "${s.youtubeVideoId}|${s.sourcePageUrl}|${s.streamUrl}"
    }

    private fun triggerOnlineTrackEndedOnce() {
        val key = currentOnlineStreamKey()
        if (key.isBlank() || autoAdvancedForStreamKey == key) return
        autoAdvancedForStreamKey = key
        onOnlineTrackEnded?.invoke()
    }

    fun resetAutoAdvanceGuard() {
        autoAdvancedForStreamKey = ""
    }

    private fun isOnlineMediaId(mediaId: String?): Boolean =
        mediaId != null && (mediaId.startsWith("online:") || mediaId.startsWith("yt:"))

    fun connect() {
        if (controllerFuture != null) return
        val token = SessionToken(context, ComponentName(context, GalaPlaybackService::class.java))
        controllerFuture = MediaController.Builder(context, token).buildAsync().also { future ->
            future.addListener(
                {
                    runCatching { future.get() }.getOrNull()?.let { mediaController ->
                        controller = mediaController
                        attachListener(mediaController)
                        pendingVideoTextureView?.get()?.let { tv ->
                            if (tv.isAttachedToWindow) {
                                mediaController.setVideoTextureView(tv)
                            }
                        }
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

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (_activeOnlineStream.value != null && _activeOnlineStream.value?.isYouTubeIframe != true) {
                    if (!playWhenReady) {
                        if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST ||
                            reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY ||
                            reason == Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE
                        ) {
                            userPausedOnline = true
                        }
                    } else if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST ||
                        reason == Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE
                    ) {
                        userPausedOnline = false
                    }
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                _videoSize.value = videoSize
                if (videoSize.width > 0 && videoSize.height > 0 && _activeOnlineStream.value?.isYouTubeIframe != true) {
                    _activeQualityInfo.update { old ->
                        old.copy(
                            hasVideo = true,
                            videoWidth = videoSize.width,
                            videoHeight = videoSize.height,
                            isActualDecoderInfo = true
                        )
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (_activeOnlineStream.value?.isYouTubeIframe == true) return
                updateQualityInfoFromTracks(tracks)
            }

            override fun onRenderedFirstFrame() {
                if (_activeOnlineStream.value?.isYouTubeIframe != true) {
                    _hasRenderedFirstFrame.value = true
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                // Ignore idle/stopped callbacks emitted while YouTube IFrame owns playback
                if (_activeOnlineStream.value?.isYouTubeIframe == true) return
                val buffering = playbackState == Player.STATE_BUFFERING
                _isBuffering.value = buffering
                val isOnline = _activeOnlineStream.value != null || isOnlineMediaId(controller?.currentMediaItem?.mediaId)
                if (playbackState == Player.STATE_READY && isOnline && _activeOnlineStream.value?.hasVideo == true) {
                    pendingVideoTextureView?.get()?.let { tv ->
                        if (tv.isAttachedToWindow) {
                            controller?.setVideoTextureView(tv)
                        }
                    }
                }
                if (buffering && isOnline) {
                    startBufferingTimeout()
                } else {
                    bufferingTimeoutJob?.cancel()
                    bufferingTimeoutJob = null
                }
                if (playbackState == Player.STATE_ENDED && isOnline) {
                    triggerOnlineTrackEndedOnce()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (_activeOnlineStream.value?.isYouTubeIframe == true) return
                bufferingTimeoutJob?.cancel()
                bufferingTimeoutJob = null
                _isBuffering.value = false
                val isOnline = _activeOnlineStream.value != null || isOnlineMediaId(controller?.currentMediaItem?.mediaId)
                if (isOnline) {
                    val httpCode = (error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
                    val stream = _activeOnlineStream.value
                    val isExpiredStatus = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS &&
                        (httpCode == 401 || httpCode == 403 || httpCode == 410)
                    val shouldFallbackToAudio = stream != null && stream.hasVideo
                    if ((isExpiredStatus || shouldFallbackToAudio) && stream != null && retriedStreamUrls.add(stream.streamUrl)) {
                        val savedPosMs = controller?.currentPosition?.coerceAtLeast(0L) ?: 0L
                        AppDiagnostics.warn(
                            "Player",
                            if (shouldFallbackToAudio) {
                                "MP4 stream error for '${stream.title}' — auto-falling back to YT Music audio at ${savedPosMs}ms"
                            } else {
                                "Stream HTTP $httpCode for '${stream.title}' — attempting auto-recovery at ${savedPosMs}ms"
                            },
                            code = httpCode?.let { "HTTP_$it" } ?: error.errorCodeName
                        )
                        _isBuffering.value = true
                        startBufferingTimeout(allowIdleRecovery = true)
                        onOnlineStreamAuthExpired?.invoke(stream, savedPosMs)
                        return
                    }
                    val detail = buildString {
                        append(error.cause?.message ?: error.message ?: error.errorCodeName)
                        if (httpCode != null) append(" (HTTP $httpCode)")
                    }
                    AppDiagnostics.error("Player", "Online stream failed: $detail", code = httpCode?.let { "HTTP_$it" } ?: error.errorCodeName, throwable = error)
                    _snapshot.update {
                        it.copy(
                            isPlaying = false,
                            playbackError = "Stream error: $detail"
                        )
                    }
                } else {
                    _snapshot.update {
                        it.copy(
                            isPlaying = false,
                            playbackError = "Unable to decode this audio format (${error.errorCodeName}). Try converting or another file."
                        )
                    }
                }
            }
        })
    }

    private fun startBufferingTimeout(allowIdleRecovery: Boolean = false) {
        bufferingTimeoutJob?.cancel()
        val isVideoStream = _activeOnlineStream.value?.hasVideo == true
        val timeoutMs = if (isVideoStream) 12_000L else 20_000L
        bufferingTimeoutJob = scope.launch {
            delay(timeoutMs)
            val c = controller ?: return@launch
            if (_activeOnlineStream.value?.isYouTubeIframe == true) return@launch
            if (userPausedOnline) return@launch
            val stillStuck = c.playbackState == Player.STATE_BUFFERING ||
                (allowIdleRecovery && _isBuffering.value)
            if (stillStuck) {
                val stream = _activeOnlineStream.value
                val streamTitle = stream?.title.orEmpty()
                AppDiagnostics.warn(
                    "Player",
                    "Stream buffering timed out after ${timeoutMs / 1000}s${if (streamTitle.isNotBlank()) " for '$streamTitle'" else ""}",
                    code = "BUFFER_TIMEOUT"
                )
                if (stream != null && retriedStreamUrls.add(stream.streamUrl)) {
                    val savedPosMs = c.currentPosition.coerceAtLeast(0L)
                    onOnlineStreamAuthExpired?.invoke(stream, savedPosMs)
                    return@launch
                }
                c.stop()
                _isBuffering.value = false
                _snapshot.update {
                    it.copy(
                        isPlaying = false,
                        playbackError = "Stream buffering timed out. Retrying next track or tap play."
                    )
                }
            }
        }
    }

    private fun syncState(player: MediaController, forceQueueRebuild: Boolean = false) {
        val repeat = when (player.repeatMode) {
            Player.REPEAT_MODE_ONE -> RepeatModeState.ONE
            Player.REPEAT_MODE_ALL -> RepeatModeState.ALL
            else -> RepeatModeState.OFF
        }
        val shuffleNow = player.shuffleModeEnabled

        // While YouTube IFrame owns playback, ExoPlayer is intentionally cleared/stopped.
        // Never let its empty callbacks clobber the active YT fingerprint, playing flag, or progress.
        if (_activeOnlineStream.value?.isYouTubeIframe == true) {
            _snapshot.update { old ->
                old.copy(
                    shuffleEnabled = shuffleNow,
                    repeatMode = repeat
                )
            }
            return
        }

        val count = player.mediaItemCount
        val queue = if (isHydratingQueue && cachedQueueFingerprints.size > count) {
            // Preserve full optimistic queue while >64-track async hydration completes
            cachedQueueFingerprints
        } else if (forceQueueRebuild || cachedQueueFingerprints.size != count) {
            ArrayList<String>(count).also { list ->
                for (i in 0 until count) {
                    list.add(player.getMediaItemAt(i).mediaId)
                }
            }.also { cachedQueueFingerprints = it }
        } else {
            cachedQueueFingerprints
        }
        val currentFp = player.currentMediaItem?.mediaId
        val isPlayingNow = player.isPlaying
        val posMs = player.currentPosition.coerceAtLeast(0L)
        val durMs = player.duration.coerceAtLeast(0L)
        val queueIdx = player.currentMediaItemIndex
        _positionMsFlow.value = posMs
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

    private fun resolveConnectionTypeLabel(): String = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            ?: return@runCatching "Unknown"
        val net = cm.activeNetwork ?: return@runCatching "Offline"
        val caps = cm.getNetworkCapabilities(net) ?: return@runCatching "Offline"
        when {
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Online"
        }
    }.getOrDefault("Unknown")

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            var tickCount = 0
            while (true) {
                val online = _activeOnlineStream.value
                val shouldSampleStats = (tickCount % 8 == 0)
                if (online?.isYouTubeIframe != true) {
                    controller?.let { c ->
                        if (c.isPlaying) {
                            val posMs = c.currentPosition.coerceAtLeast(0L)
                            val durMs = c.duration.coerceAtLeast(0L)
                            _positionMsFlow.value = posMs
                            _snapshot.update {
                                it.copy(
                                    positionMs = posMs,
                                    durationMs = durMs
                                )
                            }
                        } else if (online != null && !userPausedOnline && !_isBuffering.value) {
                            val durMs = c.duration.coerceAtLeast(online.durationSeconds * 1000L)
                            val posMs = c.currentPosition.coerceAtLeast(_snapshot.value.positionMs)
                            if (c.playbackState == Player.STATE_ENDED ||
                                (durMs > 5_000L && posMs >= durMs - 600L)
                            ) {
                                triggerOnlineTrackEndedOnce()
                            }
                        }
                        if (shouldSampleStats) {
                            val bufPos = c.bufferedPosition.coerceAtLeast(0L)
                            val bufPct = c.bufferedPercentage.coerceIn(0, 100)
                            val connLabel = resolveConnectionTypeLabel()
                            val cacheLabel = if (online != null) {
                                val app = context.applicationContext as? com.example.GalaApplication
                                if (app == null) {
                                    "Streaming"
                                } else if (online.separateAudioUrl.isNotBlank()) {
                                    val videoCached = app.mediaCache.isUrlCached(online.streamUrl)
                                    val audioCached = app.mediaCache.isUrlCached(online.separateAudioUrl)
                                    when {
                                        videoCached && audioCached -> "Cached offline"
                                        videoCached || audioCached -> "Partial cache"
                                        else -> "Streaming"
                                    }
                                } else {
                                    if (app.mediaCache.isUrlCached(online.streamUrl)) "Cached offline" else "Streaming"
                                }
                            } else {
                                "On-device"
                            }
                            _activeQualityInfo.update { old ->
                                if (old.bufferedPercent == bufPct &&
                                    old.connectionTypeLabel == connLabel &&
                                    old.cacheStatusLabel == cacheLabel &&
                                    old.bufferedPositionMs == bufPos
                                ) {
                                    old
                                } else {
                                    old.copy(
                                        bufferedPositionMs = bufPos,
                                        bufferedPercent = bufPct,
                                        connectionTypeLabel = connLabel,
                                        cacheStatusLabel = cacheLabel
                                    )
                                }
                            }
                        }
                    }
                } else {
                    if (!userPausedOnline && !_isBuffering.value) {
                        val snap = _snapshot.value
                        val durMs = snap.durationMs.coerceAtLeast(online.durationSeconds * 1000L)
                        if (!snap.isPlaying && durMs > 5_000L && snap.positionMs >= durMs - 600L) {
                            triggerOnlineTrackEndedOnce()
                        }
                    }
                    if (shouldSampleStats) {
                        val connLabel = resolveConnectionTypeLabel()
                        _activeQualityInfo.update { old ->
                            if (old.connectionTypeLabel == connLabel && old.cacheStatusLabel == "YT Music IFrame") {
                                old
                            } else {
                                old.copy(
                                    connectionTypeLabel = connLabel,
                                    cacheStatusLabel = "YT Music IFrame"
                                )
                            }
                        }
                    }
                }
                tickCount++
                delay(120L) // Crisp ~8Hz tick for smooth synchronized lyrics & scrub bar
            }
        }
    }

    fun playQueue(tracks: List<TrackEntity>, startIndex: Int = 0) {
        val c = controller ?: return
        if (tracks.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        val targetTrack = tracks[safeIndex]
        val wasYtIframe = _activeOnlineStream.value?.isYouTubeIframe == true

        // Synchronously halt any active YouTube IFrame playback before starting local ExoPlayer
        if (wasYtIframe) {
            onExternalPlayPause?.invoke(false)
        }

        val gen = ++playQueueGeneration
        playQueueJob?.cancel()
        isHydratingQueue = false
        bufferingTimeoutJob?.cancel()
        bufferingTimeoutJob = null
        retriedStreamUrls.clear()
        _isBuffering.value = false
        _activeOnlineStream.value = null
        _videoSize.value = VideoSize.UNKNOWN
        _hasRenderedFirstFrame.value = false
        _activeQualityInfo.value = ActivePlaybackQualityInfo(
            isLocalFile = true,
            hasVideo = false,
            audioMimeType = targetTrack.mimeType,
            audioBitrateKbps = (targetTrack.bitrateBps / 1000).coerceAtLeast(0),
            sampleRateHz = targetTrack.sampleRateHz.coerceAtLeast(0),
            isLossless = StreamQualitySelectionPolicy.isLosslessFormat(targetTrack.mimeType, targetTrack.formatBadge),
            deliveryModeLabel = "Local File",
            isActualDecoderInfo = false
        )

        // Optimistic frame-0 snapshot prevents mini-player / theme / progress flicker
        val optimisticFps = tracks.map { it.fingerprint }
        cachedQueueFingerprints = optimisticFps
        _positionMsFlow.value = 0L
        _snapshot.update { old ->
            old.copy(
                currentTrackFingerprint = targetTrack.fingerprint,
                isPlaying = true,
                positionMs = 0L,
                durationMs = targetTrack.durationMs.coerceAtLeast(0L),
                queueFingerprints = optimisticFps,
                queueIndex = safeIndex,
                playbackError = null
            )
        }

        if (tracks.size <= 64) {
            val items = tracks.map { it.toMediaItem() }
            c.setMediaItems(items, safeIndex, 0L)
            c.prepare()
            c.play()
        } else {
            // Start tapped track IMMEDIATELY over Binder IPC; hydrate the rest of the queue asynchronously
            isHydratingQueue = true
            c.setMediaItem(targetTrack.toMediaItem(), 0L)
            c.prepare()
            c.play()
            playQueueJob = scope.launch {
                try {
                    val (beforeItems, afterItems) = withContext(Dispatchers.Default) {
                        val before = if (safeIndex > 0) {
                            tracks.subList(0, safeIndex).map { it.toMediaItem() }
                        } else emptyList()
                        val after = if (safeIndex < tracks.lastIndex) {
                            tracks.subList(safeIndex + 1, tracks.size).map { it.toMediaItem() }
                        } else emptyList()
                        before to after
                    }
                    if (gen != playQueueGeneration || _activeOnlineStream.value != null) return@launch
                    val activeController = controller ?: return@launch
                    if (activeController.currentMediaItem?.mediaId != targetTrack.fingerprint) return@launch
                    if (beforeItems.isNotEmpty()) {
                        activeController.addMediaItems(0, beforeItems)
                    }
                    if (afterItems.isNotEmpty()) {
                        activeController.addMediaItems(afterItems)
                    }
                } finally {
                    if (gen == playQueueGeneration) {
                        isHydratingQueue = false
                    }
                }
            }
        }
    }

    fun playSingle(track: TrackEntity) {
        playQueue(listOf(track), 0)
    }

    /**
     * Plays a freshly resolved online audio stream directly through GalaPlaybackService
     * without persisting the expiring stream URL to disk or local history.
     */
    fun playOnlineStream(
        stream: ResolvedAudioStream,
        seekPositionMs: Long = 0L,
        isRetry: Boolean = false
    ) {
        val c = controller
        if (c == null) {
            _snapshot.update {
                it.copy(playbackError = "Audio player is still starting. Please try again.")
            }
            return
        }
        val wasYtIframe = _activeOnlineStream.value?.isYouTubeIframe == true
        if (!stream.isYouTubeIframe && wasYtIframe) {
            onExternalPlayPause?.invoke(false)
        }
        if (!isRetry) {
            retriedStreamUrls.clear()
        }
        playQueueGeneration++
        playQueueJob?.cancel()
        bufferingTimeoutJob?.cancel()
        bufferingTimeoutJob = null
        val safeSeek = seekPositionMs.coerceAtLeast(0L)
        val initialDur = (stream.durationSeconds * 1000L).coerceAtLeast(0L)

        _activeOnlineStream.value = stream
        _videoSize.value = VideoSize.UNKNOWN
        _hasRenderedFirstFrame.value = false
        _isBuffering.value = true
        userPausedOnline = false
        autoAdvancedForStreamKey = ""
        _activeQualityInfo.value = ActivePlaybackQualityInfo(
            isLocalFile = false,
            isYouTubeIframe = stream.isYouTubeIframe,
            hasVideo = stream.hasVideo,
            videoWidth = stream.videoWidth,
            videoHeight = stream.videoHeight,
            videoCodec = stream.videoCodec,
            videoMimeType = if (stream.hasVideo) stream.mimeType else "",
            audioCodec = stream.audioCodec,
            audioMimeType = if (stream.hasVideo) "" else stream.mimeType,
            audioBitrateKbps = stream.bitrateKbps.coerceAtLeast(0),
            sampleRateHz = stream.audioSampleRateHz.coerceAtLeast(0),
            channelCount = stream.audioChannels.coerceAtLeast(0),
            isLossless = stream.audioIsLossless,
            deliveryModeLabel = stream.deliveryModeLabel.ifBlank {
                when {
                    stream.isYouTubeIframe -> "YT Music IFrame"
                    stream.separateAudioUrl.isNotBlank() -> "Dual Stream (Video + Max Audio)"
                    stream.hasVideo -> "Muxed Video"
                    else -> "Direct Audio"
                }
            },
            selectedVideoQuality = stream.videoQualitySelected,
            selectedAudioQuality = stream.audioQualitySelected,
            isActualDecoderInfo = false
        )

        // YouTube IFrame Player handles rendering & audio; stop ExoPlayer so two sources never overlap.
        if (stream.isYouTubeIframe) {
            _positionMsFlow.value = safeSeek
            _snapshot.update {
                it.copy(
                    currentTrackFingerprint = "yt:${stream.youtubeVideoId}",
                    isPlaying = false,
                    positionMs = safeSeek,
                    durationMs = initialDur,
                    playbackError = null
                )
            }
            c.stop()
            c.clearMediaItems()
            return
        }

        val mediaId = "online:${stream.streamUrl.hashCode()}"
        _positionMsFlow.value = safeSeek
        _snapshot.update {
            it.copy(
                currentTrackFingerprint = mediaId,
                isPlaying = false,
                positionMs = safeSeek,
                durationMs = initialDur,
                playbackError = null
            )
        }

        val extras = if (stream.separateAudioUrl.isNotBlank()) {
            Bundle().apply {
                putString(GalaPlaybackService.EXTRA_SEPARATE_AUDIO_URL, stream.separateAudioUrl)
                val containerMime = stream.separateAudioMime.trim()
                if (containerMime.startsWith("audio/", ignoreCase = true) ||
                    containerMime.equals(MimeTypes.APPLICATION_M3U8, ignoreCase = true)
                ) {
                    putString(GalaPlaybackService.EXTRA_SEPARATE_AUDIO_MIME, containerMime)
                }
            }
        } else null

        val metadata = MediaMetadata.Builder()
            .setTitle(stream.title)
            .setArtist(stream.artist)
            .setArtworkUri(stream.thumbnailUrl.takeIf { it.isNotBlank() }?.let(Uri::parse))
            .setIsPlayable(true)
            .setIsBrowsable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .apply { if (extras != null) setExtras(extras) }
            .build()

        val isHls = stream.mimeType.equals(MimeTypes.APPLICATION_M3U8, ignoreCase = true) ||
            stream.streamUrl.contains(".m3u8", ignoreCase = true) ||
            stream.formatName.contains("HLS", ignoreCase = true)

        val mediaItemBuilder = MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(Uri.parse(stream.streamUrl))
            .setMediaMetadata(metadata)

        if (isHls) {
            mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }

        val mediaItem = mediaItemBuilder.build()

        if (safeSeek > 0L) {
            c.setMediaItem(mediaItem, safeSeek)
        } else {
            c.setMediaItem(mediaItem)
        }
        c.prepare()
        c.play()
        startBufferingTimeout()
    }

    private fun updateQualityInfoFromTracks(tracks: Tracks) {
        var vWidth = 0
        var vHeight = 0
        var vCodec = ""
        var vMime = ""
        var aCodec = ""
        var aMime = ""
        var aBitrateKbps = 0
        var aSampleRate = 0
        var aChannels = 0
        var hasVideoTrack = false

        for (group in tracks.groups) {
            if (!group.isSelected) continue
            for (i in 0 until group.length) {
                if (!group.isTrackSelected(i)) continue
                val fmt = group.getTrackFormat(i)
                when (group.type) {
                    C.TRACK_TYPE_VIDEO -> {
                        hasVideoTrack = true
                        if (fmt.width > 0) vWidth = fmt.width
                        if (fmt.height > 0) vHeight = fmt.height
                        if (!fmt.codecs.isNullOrBlank()) vCodec = fmt.codecs!!
                        if (!fmt.sampleMimeType.isNullOrBlank()) vMime = fmt.sampleMimeType!!
                    }
                    C.TRACK_TYPE_AUDIO -> {
                        if (!fmt.codecs.isNullOrBlank()) aCodec = fmt.codecs!!
                        if (!fmt.sampleMimeType.isNullOrBlank()) aMime = fmt.sampleMimeType!!
                        val rawBps = when {
                            fmt.averageBitrate > 0 -> fmt.averageBitrate
                            fmt.bitrate > 0 -> fmt.bitrate
                            fmt.peakBitrate > 0 -> fmt.peakBitrate
                            else -> 0
                        }
                        if (rawBps > 0) aBitrateKbps = rawBps / 1000
                        if (fmt.sampleRate > 0) aSampleRate = fmt.sampleRate
                        if (fmt.channelCount > 0) aChannels = fmt.channelCount
                    }
                }
            }
        }

        val online = _activeOnlineStream.value
        _activeQualityInfo.update { old ->
            val resolvedAudioMime = aMime.ifBlank { old.audioMimeType }
            val resolvedAudioCodec = aCodec.ifBlank { old.audioCodec }
            val resolvedSampleRate = if (aSampleRate > 0) aSampleRate else old.sampleRateHz
            val resolvedChannels = if (aChannels > 0) aChannels else old.channelCount
            val resolvedBitrate = if (aBitrateKbps > 0) aBitrateKbps else old.audioBitrateKbps
            val isLossless = StreamQualitySelectionPolicy.isLosslessFormat(
                mimeType = resolvedAudioMime,
                formatName = online?.formatName.orEmpty(),
                codec = resolvedAudioCodec
            )
            old.copy(
                hasVideo = hasVideoTrack || old.hasVideo,
                videoWidth = if (vWidth > 0) vWidth else old.videoWidth,
                videoHeight = if (vHeight > 0) vHeight else old.videoHeight,
                videoCodec = vCodec.ifBlank { old.videoCodec },
                videoMimeType = vMime.ifBlank { old.videoMimeType },
                audioCodec = resolvedAudioCodec,
                audioMimeType = resolvedAudioMime,
                audioBitrateKbps = resolvedBitrate,
                sampleRateHz = resolvedSampleRate,
                channelCount = resolvedChannels,
                isLossless = isLossless,
                isActualDecoderInfo = true
            )
        }
    }

    fun clearOnlineStream() {
        val wasYtIframe = _activeOnlineStream.value?.isYouTubeIframe == true
        if (wasYtIframe) {
            onExternalPlayPause?.invoke(false)
        }
        playQueueGeneration++
        playQueueJob?.cancel()
        bufferingTimeoutJob?.cancel()
        bufferingTimeoutJob = null
        retriedStreamUrls.clear()
        _isBuffering.value = false
        _activeOnlineStream.value = null
        _videoSize.value = VideoSize.UNKNOWN
        controller?.let { c ->
            if (isOnlineMediaId(c.currentMediaItem?.mediaId)) {
                c.stop()
                c.clearMediaItems()
            }
        }
        _snapshot.update { old ->
            if (isOnlineMediaId(old.currentTrackFingerprint)) {
                _positionMsFlow.value = 0L
                old.copy(
                    currentTrackFingerprint = null,
                    isPlaying = false,
                    positionMs = 0L,
                    durationMs = 0L,
                    playbackError = null
                )
            } else old
        }
    }

    fun attachVideoTextureView(textureView: TextureView?) {
        if (textureView == null) {
            pendingVideoTextureView = null
            controller?.clearVideoTextureView(null)
            return
        }
        pendingVideoTextureView = java.lang.ref.WeakReference(textureView)
        controller?.setVideoTextureView(textureView)
    }

    fun clearVideoTextureView(textureView: TextureView?) {
        val current = pendingVideoTextureView?.get()
        if (textureView == null || current === textureView) {
            pendingVideoTextureView = null
            controller?.clearVideoTextureView(textureView)
        }
    }

    fun updateExternalPlaybackState(isPlaying: Boolean, isBuffering: Boolean) {
        if (_activeOnlineStream.value?.isYouTubeIframe != true) return
        _isBuffering.value = isBuffering
        _snapshot.update { old ->
            val nextIsPlaying = isPlaying && !isBuffering
            old.copy(
                isPlaying = nextIsPlaying,
                playbackError = if (nextIsPlaying) null else old.playbackError
            )
        }
    }

    fun updateExternalProgress(positionMs: Long) {
        if (_activeOnlineStream.value?.isYouTubeIframe != true) return
        val safeMs = positionMs.coerceAtLeast(0L)
        _positionMsFlow.value = safeMs
        _snapshot.update { it.copy(positionMs = safeMs) }
    }

    fun updateExternalDuration(durationMs: Long) {
        if (_activeOnlineStream.value?.isYouTubeIframe != true) return
        if (durationMs > 0L) {
            _snapshot.update { it.copy(durationMs = durationMs) }
        }
    }

    fun pausePlayback() {
        userPausedOnline = true
        if (_activeOnlineStream.value?.isYouTubeIframe == true) {
            _snapshot.update { it.copy(isPlaying = false) }
            onExternalPlayPause?.invoke(false)
            return
        }
        controller?.pause()
    }

    fun resumeExternalPlayback() {
        userPausedOnline = false
        if (_activeOnlineStream.value?.isYouTubeIframe == true) {
            _isBuffering.value = true
            _snapshot.update { it.copy(playbackError = null) }
            onExternalPlayPause?.invoke(true)
            return
        }
        val c = controller ?: return
        if (c.playbackState == Player.STATE_IDLE && c.mediaItemCount > 0) {
            c.prepare()
        } else if (c.playbackState == Player.STATE_ENDED) {
            autoAdvancedForStreamKey = ""
            c.seekTo(0L)
        }
        c.play()
    }

    fun togglePlayPause() {
        if (_activeOnlineStream.value?.isYouTubeIframe == true) {
            val currentlyActive = _snapshot.value.isPlaying || (_isBuffering.value && !userPausedOnline)
            val shouldPlay = !currentlyActive
            userPausedOnline = !shouldPlay
            if (shouldPlay) {
                _isBuffering.value = true
                _snapshot.update { it.copy(playbackError = null) }
            } else {
                _isBuffering.value = false
                _snapshot.update { it.copy(isPlaying = false) }
            }
            onExternalPlayPause?.invoke(shouldPlay)
            return
        }
        val c = controller ?: return
        if (c.isPlaying) {
            userPausedOnline = true
            c.pause()
        } else {
            userPausedOnline = false
            _snapshot.update { it.copy(playbackError = null) }
            if (c.playbackState == Player.STATE_IDLE && c.mediaItemCount > 0) {
                c.prepare()
            } else if (c.playbackState == Player.STATE_ENDED) {
                autoAdvancedForStreamKey = ""
                c.seekTo(0L)
            }
            c.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val safeMs = positionMs.coerceAtLeast(0L)
        _positionMsFlow.value = safeMs
        if (_activeOnlineStream.value?.isYouTubeIframe == true) {
            _snapshot.update { it.copy(positionMs = safeMs) }
            onExternalSeekTo?.invoke(safeMs)
            return
        }
        val c = controller ?: return
        c.seekTo(safeMs)
        _snapshot.update { it.copy(positionMs = safeMs) }
    }

    fun skipNext() {
        if (_activeOnlineStream.value?.isYouTubeIframe == true) return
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
        if (_activeOnlineStream.value?.isYouTubeIframe == true) return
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
        if (_activeOnlineStream.value?.isYouTubeIframe == true) return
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
        if (_activeOnlineStream.value?.isYouTubeIframe == true) return
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
    }

    fun cycleRepeat() {
        if (_activeOnlineStream.value?.isYouTubeIframe == true) return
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
        bufferingTimeoutJob?.cancel()
        tickerJob?.cancel()
        sleepTimerJob?.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
    }
}
