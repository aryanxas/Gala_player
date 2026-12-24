package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.os.Handler
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.example.GalaApplication
import com.example.data.youtube.LibrarySearchFilter
import com.example.data.youtube.NewPipeOkHttpDownloader
import com.example.data.youtube.NewPipeYouTubeClient
import com.example.data.youtube.YouTubeApiResult
import com.example.data.youtube.YouTubeErrorMapper
import com.example.data.youtube.YouTubeMusicRepository
import com.example.data.youtube.YouTubeRelatedContent
import com.example.data.youtube.YouTubeRepeatMode
import com.example.data.youtube.YouTubeSessionStore
import com.example.data.youtube.YouTubeTrack
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.random.Random

sealed interface YouTubeSearchState {
    data object Idle : YouTubeSearchState
    data object Loading : YouTubeSearchState
    data class Error(val message: String, val isQuotaExceeded: Boolean = false) : YouTubeSearchState
    data class Success(
        val query: String,
        val items: List<YouTubeTrack>,
        val nextPageToken: String?,
        val isLoadingMore: Boolean = false
    ) : YouTubeSearchState
}

sealed interface YouTubeRelatedState {
    data object Idle : YouTubeRelatedState
    data object Loading : YouTubeRelatedState
    data class Loaded(val content: YouTubeRelatedContent) : YouTubeRelatedState
    data class Error(val message: String) : YouTubeRelatedState
}

sealed interface YouTubePreviewState {
    data object Idle : YouTubePreviewState
    data class Loading(val videoId: String) : YouTubePreviewState
    data class Playing(
        val videoId: String,
        val progress: Float,
        val elapsedMs: Long,
        val durationMs: Long
    ) : YouTubePreviewState
}

sealed interface WebPlayerCommand {
    data object Play : WebPlayerCommand
    data object Pause : WebPlayerCommand
    data class SeekTo(val seconds: Float) : WebPlayerCommand
    data class SetVolume(val volume: Int) : WebPlayerCommand
}

@OptIn(UnstableApi::class)
@kotlin.OptIn(FlowPreview::class)
class YouTubeMusicViewModel(application: Application) : AndroidViewModel(application) {

    private val galaApp = application as GalaApplication

    private val _searchFilter = MutableStateFlow(LibrarySearchFilter.ALL)
    val searchFilter: StateFlow<LibrarySearchFilter> = _searchFilter.asStateFlow()

    private val queryInput = MutableStateFlow("")
    private val _searchState = MutableStateFlow<YouTubeSearchState>(YouTubeSearchState.Idle)
    val searchState: StateFlow<YouTubeSearchState> = _searchState.asStateFlow()

    private val _relatedState = MutableStateFlow<YouTubeRelatedState>(YouTubeRelatedState.Idle)
    val relatedState: StateFlow<YouTubeRelatedState> = _relatedState.asStateFlow()

    private val _queue = MutableStateFlow<List<YouTubeTrack>>(emptyList())
    val queue: StateFlow<List<YouTubeTrack>> = _queue.asStateFlow()

    private val _currentIndex = MutableStateFlow(-1)
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    private val _currentTrack = MutableStateFlow<YouTubeTrack?>(null)
    val currentTrack: StateFlow<YouTubeTrack?> = _currentTrack.asStateFlow()

    private val _isPlayerExpanded = MutableStateFlow(false)
    val isPlayerExpanded: StateFlow<Boolean> = _isPlayerExpanded.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isBuffering = MutableStateFlow(false)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _positionSec = MutableStateFlow(0f)
    val positionSec: StateFlow<Float> = _positionSec.asStateFlow()

    private val _durationSec = MutableStateFlow(0f)
    val durationSec: StateFlow<Float> = _durationSec.asStateFlow()

    private val _volume = MutableStateFlow(100)
    val volume: StateFlow<Int> = _volume.asStateFlow()

    private val _shuffleEnabled = MutableStateFlow(false)
    val shuffleEnabled: StateFlow<Boolean> = _shuffleEnabled.asStateFlow()

    private val _repeatMode = MutableStateFlow(YouTubeRepeatMode.OFF)
    val repeatMode: StateFlow<YouTubeRepeatMode> = _repeatMode.asStateFlow()

    private val _embedError = MutableStateFlow<String?>(null)
    val embedError: StateFlow<String?> = _embedError.asStateFlow()

    private val _isLoginRequiredError = MutableStateFlow(false)
    val isLoginRequiredError: StateFlow<Boolean> = _isLoginRequiredError.asStateFlow()

    private val _showSignInDialog = MutableStateFlow(false)
    val showSignInDialog: StateFlow<Boolean> = _showSignInDialog.asStateFlow()

    val isYouTubeSignedIn: StateFlow<Boolean> = YouTubeSessionStore.isSignedIn

    private val _audioSessionId = MutableStateFlow(0)
    val audioSessionId: StateFlow<Int> = _audioSessionId.asStateFlow()

    private val _isVideoMode = MutableStateFlow(false)
    val isVideoMode: StateFlow<Boolean> = _isVideoMode.asStateFlow()

    private val _hasVideoStream = MutableStateFlow(false)
    val hasVideoStream: StateFlow<Boolean> = _hasVideoStream.asStateFlow()

    private val _activeQualityLabel = MutableStateFlow("Extracting…")
    val activeQualityLabel: StateFlow<String> = _activeQualityLabel.asStateFlow()

    private val _nativePlayerFlow = MutableStateFlow<ExoPlayer?>(null)
    val nativePlayer: StateFlow<ExoPlayer?> = _nativePlayerFlow.asStateFlow()

    private val _useWebFallback = MutableStateFlow(false)
    val useWebFallback: StateFlow<Boolean> = _useWebFallback.asStateFlow()

    private val _webPlayerCommand = MutableSharedFlow<WebPlayerCommand>(extraBufferCapacity = 16)
    val webPlayerCommand: SharedFlow<WebPlayerCommand> = _webPlayerCommand.asSharedFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private val _previewState = MutableStateFlow<YouTubePreviewState>(YouTubePreviewState.Idle)
    val previewState: StateFlow<YouTubePreviewState> = _previewState.asStateFlow()

    var onRequestPauseLocalAudio: (() -> Unit)? = null

    private var searchJob: Job? = null
    private var loadMoreJob: Job? = null
    private var relatedJob: Job? = null
    private var extractJob: Job? = null
    private var progressTickerJob: Job? = null

    private var mainPlayer: ExoPlayer? = null
    private var activeMediaBundle: NewPipeYouTubeClient.ExtractedPlayableMedia? = null
    private var activeCandidateList: List<NewPipeYouTubeClient.PlayableStreamCandidate> = emptyList()
    private var activeCandidateIndex: Int = 0
    private var didRetryFreshExtract: Boolean = false
    private var pendingResumePositionMs: Long = 0L
    private var webFallbackDisabledForSession: Boolean = false

    private var previewJob: Job? = null
    private var previewTickerJob: Job? = null
    private var previewPlayer: ExoPlayer? = null
    private var previewActiveTrack: YouTubeTrack? = null
    private var previewCandidateUrls: List<String> = emptyList()
    private var previewCandidateIndex: Int = 0
    private var previewDidRetryFresh: Boolean = false
    private var activeQuery: String = ""

    private val httpDataSourceFactory: DefaultHttpDataSource.Factory by lazy {
        DefaultHttpDataSource.Factory()
            .setUserAgent(NewPipeOkHttpDownloader.DEFAULT_USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(25_000)
            .setDefaultRequestProperties(
                mapOf(
                    "Referer" to "https://www.youtube.com/",
                    "Origin" to "https://www.youtube.com"
                )
            )
    }

    private companion object {
        const val MAX_PREVIEW_DURATION_MS = 30_000L
    }

    init {
        NewPipeYouTubeClient.initialize(galaApp)
        syncHttpDataSourceHeaders()
        viewModelScope.launch {
            queryInput
                .debounce(450L)
                .distinctUntilChanged()
                .collect { q ->
                    val trimmed = q.trim()
                    if (trimmed.isEmpty()) {
                        searchJob?.cancel()
                        loadMoreJob?.cancel()
                        activeQuery = ""
                        _searchState.value = YouTubeSearchState.Idle
                    } else if (_searchFilter.value != LibrarySearchFilter.MY_SONGS) {
                        executeSearch(trimmed)
                    }
                }
        }
    }

    private fun getOrCreateMainPlayer(): ExoPlayer {
        mainPlayer?.let { return it }

        // Attach PcmVisualizerProcessor into ExoPlayer's AudioSink so Live Beat Visualizer
        // reacts to the real decoded PCM audio stream with zero RECORD_AUDIO permission.
        val renderersFactory = object : DefaultRenderersFactory(galaApp) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(galaApp.visualizerProcessor))
                    .build()
            }
        }

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 15_000,
                /* maxBufferMs = */ 45_000,
                /* bufferForPlaybackMs = */ 400,
                /* bufferForPlaybackAfterRebufferMs = */ 900
            )
            .setBackBuffer(
                /* backBufferDurationMs = */ 10_000,
                /* retainBackBufferFromKeyframe = */ true
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val created = ExoPlayer.Builder(galaApp, renderersFactory)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpDataSourceFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        created.volume = (_volume.value / 100f).coerceIn(0f, 1f)
        created.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId > 0) {
                    _audioSessionId.value = audioSessionId
                    if (created.isPlaying || created.playWhenReady) {
                        galaApp.effectsController.attachToSession(audioSessionId)
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        _isBuffering.value = true
                    }
                    Player.STATE_READY -> {
                        _isBuffering.value = false
                        _embedError.value = null
                        val durMs = created.duration
                        if (durMs > 0L) {
                            _durationSec.value = durMs / 1000f
                        }
                        if (created.audioSessionId != C.AUDIO_SESSION_ID_UNSET && created.audioSessionId > 0) {
                            _audioSessionId.value = created.audioSessionId
                            if (created.playWhenReady) {
                                galaApp.effectsController.attachToSession(created.audioSessionId)
                            }
                        }
                    }
                    Player.STATE_ENDED -> {
                        _isPlaying.value = false
                        _isBuffering.value = false
                        galaApp.bassHapticsEngine.setPlaying(false)
                        galaApp.visualizerProcessor.decayToSilence()
                        skipNext(autoEnded = true)
                    }
                    Player.STATE_IDLE -> {
                        _isBuffering.value = false
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _isPlaying.value = isPlaying
                galaApp.bassHapticsEngine.setPlaying(isPlaying)
                if (isPlaying) {
                    stopPreview()
                    onRequestPauseLocalAudio?.invoke()
                    val session = created.audioSessionId
                    if (session != C.AUDIO_SESSION_ID_UNSET && session > 0) {
                        _audioSessionId.value = session
                        galaApp.effectsController.attachToSession(session)
                    }
                    startMainProgressTicker(created)
                } else {
                    galaApp.visualizerProcessor.decayToSilence()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                handleMainPlaybackError(error)
            }
        })

        mainPlayer = created
        _nativePlayerFlow.value = created
        return created
    }

    private fun buildMediaSource(candidate: NewPipeYouTubeClient.PlayableStreamCandidate): MediaSource {
        val progressiveFactory = ProgressiveMediaSource.Factory(httpDataSourceFactory)
        return when (candidate) {
            is NewPipeYouTubeClient.PlayableStreamCandidate.AudioOnly -> {
                progressiveFactory.createMediaSource(MediaItem.fromUri(candidate.url))
            }
            is NewPipeYouTubeClient.PlayableStreamCandidate.MuxedVideo -> {
                progressiveFactory.createMediaSource(MediaItem.fromUri(candidate.url))
            }
            is NewPipeYouTubeClient.PlayableStreamCandidate.AdaptiveMerged -> {
                val videoSource = progressiveFactory.createMediaSource(MediaItem.fromUri(candidate.videoUrl))
                val audioSource = progressiveFactory.createMediaSource(MediaItem.fromUri(candidate.audioUrl))
                MergingMediaSource(true, true, videoSource, audioSource)
            }
        }
    }

    private fun playCandidate(
        candidate: NewPipeYouTubeClient.PlayableStreamCandidate,
        startPositionMs: Long = 0L,
        autoPlay: Boolean = true
    ) {
        val player = getOrCreateMainPlayer()
        _isBuffering.value = true
        _embedError.value = null
        _activeQualityLabel.value = candidate.label

        val source = buildMediaSource(candidate)
        player.stop()
        player.setMediaSource(source, startPositionMs.coerceAtLeast(0L))
        player.playWhenReady = autoPlay
        player.prepare()
    }

    private fun handleMainPlaybackError(error: PlaybackException) {
        val track = _currentTrack.value ?: return
        val resumeMs = mainPlayer?.currentPosition?.coerceAtLeast(0L) ?: pendingResumePositionMs
        pendingResumePositionMs = resumeMs

        val nextIdx = activeCandidateIndex + 1
        if (nextIdx < activeCandidateList.size) {
            activeCandidateIndex = nextIdx
            playCandidate(activeCandidateList[nextIdx], startPositionMs = resumeMs, autoPlay = true)
            return
        }

        // If we failed in Video Mode, automatically fall back to Audio-Only candidates
        val bundle = activeMediaBundle
        if (_isVideoMode.value && bundle != null && bundle.audioCandidates.isNotEmpty()) {
            _isVideoMode.value = false
            activeCandidateList = bundle.audioCandidates
            activeCandidateIndex = 0
            _toastEvents.tryEmit("Switched to audio stream for smooth playback")
            playCandidate(activeCandidateList.first(), startPositionMs = resumeMs, autoPlay = true)
            return
        }

        // One fresh re-extract in case the signed CDN URL expired (ExoPlayer 2003 / HTTP 403 / 410)
        val errText = "${error.errorCodeName} ${error.message.orEmpty()}"
        val looksExpiredCdn = YouTubeErrorMapper.isExpiredCdnError(error.errorCode, errText)
        val looksAuthOrForbidden = YouTubeErrorMapper.isBotOrAuthError(errText) ||
            NewPipeYouTubeClient.isLoginRequiredMessage(errText)
        if (looksAuthOrForbidden) {
            NewPipeYouTubeClient.invalidatePoTokenCache()
        }
        if (!didRetryFreshExtract) {
            didRetryFreshExtract = true
            YouTubeMusicRepository.evictPreviewUrls(track.videoId)
            _activeQualityLabel.value = when {
                looksAuthOrForbidden -> "Bot check — trying another engine…"
                looksExpiredCdn -> "Refreshing stream link…"
                else -> "Refreshing stream…"
            }
            extractAndPlayTrack(track, forceRefresh = true, resumePositionMs = resumeMs)
            return
        }

        _isPlaying.value = false
        _isBuffering.value = false
        galaApp.bassHapticsEngine.setPlaying(false)
        galaApp.visualizerProcessor.decayToSilence()
        if (looksAuthOrForbidden && !webFallbackDisabledForSession) {
            activateWebFallback(track)
        } else {
            _isLoginRequiredError.value = looksAuthOrForbidden
            _activeQualityLabel.value = "Unavailable"
            _embedError.value = YouTubeErrorMapper.toFriendlyErrorMessage(
                rawMessage = errText,
                isLoginRequired = looksAuthOrForbidden
            )
        }
    }

    private fun startMainProgressTicker(player: ExoPlayer) {
        if (progressTickerJob?.isActive == true) return
        progressTickerJob = viewModelScope.launch {
            while (isActive && _currentTrack.value != null) {
                val posMs = player.currentPosition.coerceAtLeast(0L)
                val durMs = player.duration
                _positionSec.value = posMs / 1000f
                if (durMs > 0L) {
                    _durationSec.value = durMs / 1000f
                }
                delay(250L)
            }
        }
    }

    fun setSearchFilter(filter: LibrarySearchFilter) {
        _searchFilter.value = filter
        val trimmed = queryInput.value.trim()
        if (filter != LibrarySearchFilter.MY_SONGS && trimmed.isNotEmpty() && activeQuery != trimmed) {
            executeSearch(trimmed)
        }
    }

    fun onQueryChanged(rawQuery: String) {
        queryInput.value = rawQuery
    }

    fun triggerImmediateSearch(rawQuery: String = queryInput.value) {
        val trimmed = rawQuery.trim()
        queryInput.value = trimmed
        if (trimmed.isEmpty()) {
            _searchState.value = YouTubeSearchState.Idle
            return
        }
        if (_searchFilter.value == LibrarySearchFilter.MY_SONGS) {
            _searchFilter.value = LibrarySearchFilter.ALL
        }
        executeSearch(trimmed)
    }

    private fun executeSearch(query: String) {
        searchJob?.cancel()
        loadMoreJob?.cancel()
        activeQuery = query
        _searchState.value = YouTubeSearchState.Loading
        searchJob = viewModelScope.launch {
            when (val res = YouTubeMusicRepository.searchMusic(query, pageToken = null)) {
                is YouTubeApiResult.Success -> {
                    _searchState.value = YouTubeSearchState.Success(
                        query = query,
                        items = res.data.items,
                        nextPageToken = res.data.nextPageToken,
                        isLoadingMore = false
                    )
                    res.data.items.firstOrNull()?.let { YouTubeMusicRepository.prefetchTopTrack(it) }
                }
                is YouTubeApiResult.Error -> {
                    _searchState.value = YouTubeSearchState.Error(res.message, res.isQuotaExceeded)
                }
            }
        }
    }

    fun loadMoreResults() {
        val current = _searchState.value as? YouTubeSearchState.Success ?: return
        val nextToken = current.nextPageToken ?: return
        if (current.isLoadingMore) return
        _searchState.value = current.copy(isLoadingMore = true)
        loadMoreJob?.cancel()
        loadMoreJob = viewModelScope.launch {
            when (val res = YouTubeMusicRepository.searchMusic(current.query, pageToken = nextToken)) {
                is YouTubeApiResult.Success -> {
                    val existingIds = current.items.mapTo(HashSet()) { it.videoId }
                    val merged = current.items + res.data.items.filterNot { it.videoId in existingIds }
                    _searchState.value = current.copy(
                        items = merged,
                        nextPageToken = res.data.nextPageToken,
                        isLoadingMore = false
                    )
                }
                is YouTubeApiResult.Error -> {
                    _searchState.value = current.copy(isLoadingMore = false)
                    _toastEvents.tryEmit(res.message)
                }
            }
        }
    }

    fun playNow(track: YouTubeTrack, contextList: List<YouTubeTrack> = emptyList(), expand: Boolean = true) {
        if (!YouTubeMusicRepository.isValidVideoId(track.videoId)) {
            _toastEvents.tryEmit("Invalid YouTube video ID")
            return
        }
        stopPreview()
        onRequestPauseLocalAudio?.invoke()
        val nextQueue = when {
            contextList.isNotEmpty() -> {
                val dedup = contextList.distinctBy { it.videoId }
                if (dedup.any { it.videoId == track.videoId }) dedup else listOf(track) + dedup
            }
            _queue.value.any { it.videoId == track.videoId } -> _queue.value
            else -> listOf(track) + _queue.value
        }
        val idx = nextQueue.indexOfFirst { it.videoId == track.videoId }.coerceAtLeast(0)
        _queue.value = nextQueue
        _currentIndex.value = idx
        startTrack(nextQueue[idx], expand = expand)
    }

    fun playNext(track: YouTubeTrack) {
        val currentList = _queue.value.toMutableList()
        if (currentList.isEmpty()) {
            playNow(track, listOf(track), expand = false)
            return
        }
        val existingIdx = currentList.indexOfFirst { it.videoId == track.videoId }
        val activeIdx = _currentIndex.value.coerceIn(0, currentList.lastIndex)
        if (existingIdx == activeIdx) {
            _toastEvents.tryEmit("Already playing \"${track.title}\"")
            return
        }
        if (existingIdx >= 0) {
            currentList.removeAt(existingIdx)
        }
        val adjustedActiveIdx = if (existingIdx in 0 until activeIdx) activeIdx - 1 else activeIdx
        val insertIdx = (adjustedActiveIdx + 1).coerceIn(0, currentList.size)
        currentList.add(insertIdx, track)
        _queue.value = currentList
        _currentIndex.value = adjustedActiveIdx
        _toastEvents.tryEmit("Playing next: ${track.title}")
    }

    fun addToQueue(track: YouTubeTrack) {
        val currentList = _queue.value
        if (currentList.isEmpty()) {
            playNow(track, listOf(track), expand = false)
            return
        }
        if (currentList.any { it.videoId == track.videoId }) {
            _toastEvents.tryEmit("Already in YouTube queue")
            return
        }
        _queue.value = currentList + track
        _toastEvents.tryEmit("Added to queue")
    }

    fun removeFromQueue(index: Int) {
        val currentList = _queue.value.toMutableList()
        if (index !in currentList.indices) return
        val wasCurrent = index == _currentIndex.value
        currentList.removeAt(index)
        if (currentList.isEmpty()) {
            clearQueue()
            return
        }
        _queue.value = currentList
        when {
            wasCurrent -> {
                val nextIdx = index.coerceIn(0, currentList.lastIndex)
                _currentIndex.value = nextIdx
                startTrack(currentList[nextIdx], expand = _isPlayerExpanded.value)
            }
            index < _currentIndex.value -> {
                _currentIndex.value = (_currentIndex.value - 1).coerceAtLeast(0)
            }
        }
    }

    fun clearQueue() {
        stopPreview()
        extractJob?.cancel()
        relatedJob?.cancel()
        progressTickerJob?.cancel()
        progressTickerJob = null
        mainPlayer?.run {
            stop()
            clearMediaItems()
        }
        activeMediaBundle = null
        activeCandidateList = emptyList()
        activeCandidateIndex = 0
        didRetryFreshExtract = false
        _queue.value = emptyList()
        _currentIndex.value = -1
        _currentTrack.value = null
        _isPlayerExpanded.value = false
        _isPlaying.value = false
        _isBuffering.value = false
        _hasVideoStream.value = false
        _positionSec.value = 0f
        _durationSec.value = 0f
        _embedError.value = null
        _useWebFallback.value = false
        _relatedState.value = YouTubeRelatedState.Idle
        galaApp.bassHapticsEngine.setPlaying(false)
        galaApp.visualizerProcessor.decayToSilence()
    }

    fun jumpToQueueIndex(index: Int) {
        val list = _queue.value
        if (index !in list.indices) return
        onRequestPauseLocalAudio?.invoke()
        _currentIndex.value = index
        startTrack(list[index], expand = _isPlayerExpanded.value)
    }

    fun skipNext(autoEnded: Boolean = false) {
        val list = _queue.value
        if (list.isEmpty()) return
        val cur = _currentIndex.value.coerceIn(0, list.lastIndex)

        if (autoEnded && _repeatMode.value == YouTubeRepeatMode.ONE) {
            mainPlayer?.let { p ->
                p.seekTo(0L)
                p.playWhenReady = true
                p.play()
            }
            return
        }

        val nextIdx = when {
            _shuffleEnabled.value && list.size > 1 -> {
                var candidate = cur
                while (candidate == cur) {
                    candidate = Random.nextInt(list.size)
                }
                candidate
            }
            cur < list.lastIndex -> cur + 1
            _repeatMode.value == YouTubeRepeatMode.ALL -> 0
            else -> {
                if (autoEnded) _isPlaying.value = false
                return
            }
        }
        onRequestPauseLocalAudio?.invoke()
        _currentIndex.value = nextIdx
        startTrack(list[nextIdx], expand = _isPlayerExpanded.value)
    }

    fun skipPrevious() {
        val list = _queue.value
        if (list.isEmpty()) return
        if (_positionSec.value > 4f) {
            seekTo(0f)
            return
        }
        val cur = _currentIndex.value.coerceIn(0, list.lastIndex)
        val prevIdx = when {
            cur > 0 -> cur - 1
            _repeatMode.value == YouTubeRepeatMode.ALL -> list.lastIndex
            else -> 0
        }
        onRequestPauseLocalAudio?.invoke()
        _currentIndex.value = prevIdx
        startTrack(list[prevIdx], expand = _isPlayerExpanded.value)
    }

    fun toggleShuffle() {
        _shuffleEnabled.value = !_shuffleEnabled.value
    }

    fun cycleRepeat() {
        _repeatMode.value = when (_repeatMode.value) {
            YouTubeRepeatMode.OFF -> YouTubeRepeatMode.ALL
            YouTubeRepeatMode.ALL -> YouTubeRepeatMode.ONE
            YouTubeRepeatMode.ONE -> YouTubeRepeatMode.OFF
        }
    }

    fun togglePlayPause() {
        val track = _currentTrack.value ?: return
        if (_useWebFallback.value) {
            if (_isPlaying.value) {
                _webPlayerCommand.tryEmit(WebPlayerCommand.Pause)
            } else {
                stopPreview()
                onRequestPauseLocalAudio?.invoke()
                _webPlayerCommand.tryEmit(WebPlayerCommand.Play)
            }
            return
        }
        val player = mainPlayer
        if (player == null || player.playbackState == Player.STATE_IDLE) {
            onRequestPauseLocalAudio?.invoke()
            extractAndPlayTrack(track, forceRefresh = false, resumePositionMs = (_positionSec.value * 1000f).toLong())
            return
        }
        if (_isPlaying.value || player.isPlaying) {
            player.pause()
        } else {
            stopPreview()
            onRequestPauseLocalAudio?.invoke()
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
            }
            if (player.audioSessionId != C.AUDIO_SESSION_ID_UNSET && player.audioSessionId > 0) {
                galaApp.effectsController.attachToSession(player.audioSessionId)
            }
            player.play()
        }
    }

    fun pauseFromLocalPlayback() {
        stopPreview()
        if (_useWebFallback.value) {
            _webPlayerCommand.tryEmit(WebPlayerCommand.Pause)
        }
        mainPlayer?.let { p ->
            if (p.isPlaying || p.playWhenReady) {
                p.pause()
            }
        }
    }

    fun toggleVideoMode() {
        val bundle = activeMediaBundle ?: return
        val nextVideo = !_isVideoMode.value
        val candidates = if (nextVideo) bundle.videoCandidates else bundle.audioCandidates
        if (candidates.isEmpty()) {
            _toastEvents.tryEmit(if (nextVideo) "Video stream unavailable for this track" else "Audio stream unavailable")
            return
        }
        val resumeMs = mainPlayer?.currentPosition?.coerceAtLeast(0L) ?: (_positionSec.value * 1000f).toLong()
        val wasPlaying = mainPlayer?.isPlaying == true || _isPlaying.value
        _isVideoMode.value = nextVideo
        activeCandidateList = candidates
        activeCandidateIndex = 0
        didRetryFreshExtract = false
        playCandidate(candidates.first(), startPositionMs = resumeMs, autoPlay = wasPlaying)
    }

    fun togglePreview(track: YouTubeTrack) {
        val current = _previewState.value
        val activeId = when (current) {
            is YouTubePreviewState.Loading -> current.videoId
            is YouTubePreviewState.Playing -> current.videoId
            YouTubePreviewState.Idle -> null
        }
        if (activeId == track.videoId) {
            stopPreview()
            return
        }

        stopPreview()
        onRequestPauseLocalAudio?.invoke()
        if (_isPlaying.value) {
            mainPlayer?.pause()
        }

        _previewState.value = YouTubePreviewState.Loading(track.videoId)
        previewActiveTrack = track
        previewCandidateUrls = emptyList()
        previewCandidateIndex = 0
        previewDidRetryFresh = false

        previewJob = viewModelScope.launch {
            when (val res = YouTubeMusicRepository.extractAudioStreamUrls(track, forceRefresh = false)) {
                is YouTubeApiResult.Success -> {
                    if (previewActiveTrack?.videoId != track.videoId) return@launch
                    previewCandidateUrls = res.data
                    previewCandidateIndex = 0
                    startExoPreview(track, res.data.first())
                }
                is YouTubeApiResult.Error -> {
                    if (previewActiveTrack?.videoId == track.videoId) {
                        stopPreview()
                        _toastEvents.tryEmit(res.message)
                    }
                }
            }
        }
    }

    fun stopPreview() {
        previewJob?.cancel()
        previewJob = null
        previewTickerJob?.cancel()
        previewTickerJob = null
        previewActiveTrack = null
        previewCandidateUrls = emptyList()
        previewCandidateIndex = 0
        previewDidRetryFresh = false
        previewPlayer?.run {
            stop()
            clearMediaItems()
        }
        if (_previewState.value != YouTubePreviewState.Idle) {
            _previewState.value = YouTubePreviewState.Idle
        }
    }

    private fun getOrCreatePreviewPlayer(): ExoPlayer {
        previewPlayer?.let { return it }
        return ExoPlayer.Builder(galaApp)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpDataSourceFactory))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .build()
            .also { created ->
                created.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        when (playbackState) {
                            Player.STATE_READY -> {
                                val active = previewActiveTrack ?: return
                                if (created.playWhenReady) {
                                    startPreviewTickerIfNeeded(created, active)
                                }
                            }
                            Player.STATE_ENDED -> stopPreview()
                        }
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        val active = previewActiveTrack ?: return
                        if (isPlaying) {
                            startPreviewTickerIfNeeded(created, active)
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        handlePreviewPlaybackError(error)
                    }
                })
                previewPlayer = created
            }
    }

    private fun startExoPreview(track: YouTubeTrack, streamUrl: String) {
        val player = getOrCreatePreviewPlayer()
        previewTickerJob?.cancel()
        previewTickerJob = null
        _previewState.value = YouTubePreviewState.Loading(track.videoId)
        player.stop()
        player.setMediaItem(MediaItem.fromUri(streamUrl))
        player.prepare()
        player.playWhenReady = true
    }

    private fun handlePreviewPlaybackError(error: PlaybackException) {
        val track = previewActiveTrack ?: run {
            stopPreview()
            return
        }
        val nextIndex = previewCandidateIndex + 1
        if (nextIndex < previewCandidateUrls.size) {
            previewCandidateIndex = nextIndex
            startExoPreview(track, previewCandidateUrls[nextIndex])
            return
        }
        if (!previewDidRetryFresh) {
            previewDidRetryFresh = true
            previewTickerJob?.cancel()
            previewTickerJob = null
            _previewState.value = YouTubePreviewState.Loading(track.videoId)
            YouTubeMusicRepository.evictPreviewUrls(track.videoId)
            previewJob?.cancel()
            previewJob = viewModelScope.launch {
                when (val res = YouTubeMusicRepository.extractAudioStreamUrls(track, forceRefresh = true)) {
                    is YouTubeApiResult.Success -> {
                        if (previewActiveTrack?.videoId != track.videoId) return@launch
                        previewCandidateUrls = res.data
                        previewCandidateIndex = 0
                        startExoPreview(track, res.data.first())
                    }
                    is YouTubeApiResult.Error -> {
                        if (previewActiveTrack?.videoId == track.videoId) {
                            stopPreview()
                            _toastEvents.tryEmit("Preview failed to stream. Tap the song to play in full.")
                        }
                    }
                }
            }
            return
        }
        stopPreview()
        _toastEvents.tryEmit("Preview couldn't stream (${error.errorCodeName}). Tap the song to play in full.")
    }

    private fun startPreviewTickerIfNeeded(player: ExoPlayer, track: YouTubeTrack) {
        if (previewTickerJob?.isActive == true) return
        val baseCapMs = if (track.durationMs > 0L) minOf(track.durationMs, MAX_PREVIEW_DURATION_MS) else MAX_PREVIEW_DURATION_MS
        val initialPos = player.currentPosition.coerceAtLeast(0L)
        _previewState.value = YouTubePreviewState.Playing(
            videoId = track.videoId,
            progress = (initialPos.toFloat() / baseCapMs.coerceAtLeast(1L)).coerceIn(0f, 1f),
            elapsedMs = initialPos,
            durationMs = baseCapMs
        )
        previewTickerJob = viewModelScope.launch {
            while (isActive && previewActiveTrack?.videoId == track.videoId) {
                delay(200L)
                if (!player.isPlaying) continue
                val pos = player.currentPosition.coerceAtLeast(0L)
                val durRaw = player.duration
                val effectiveCap = if (durRaw > 0L) minOf(durRaw, MAX_PREVIEW_DURATION_MS) else baseCapMs
                if (pos >= effectiveCap) {
                    stopPreview()
                    break
                }
                _previewState.value = YouTubePreviewState.Playing(
                    videoId = track.videoId,
                    progress = (pos.toFloat() / effectiveCap.coerceAtLeast(1L)).coerceIn(0f, 1f),
                    elapsedMs = pos,
                    durationMs = effectiveCap
                )
            }
        }
    }

    fun seekTo(seconds: Float) {
        val safeSec = seconds.coerceAtLeast(0f)
        _positionSec.value = safeSec
        if (_useWebFallback.value) {
            _webPlayerCommand.tryEmit(WebPlayerCommand.SeekTo(safeSec))
        } else {
            mainPlayer?.seekTo((safeSec * 1000f).toLong())
        }
    }

    fun setVolume(vol: Int) {
        val clamped = vol.coerceIn(0, 100)
        _volume.value = clamped
        if (_useWebFallback.value) {
            _webPlayerCommand.tryEmit(WebPlayerCommand.SetVolume(clamped))
        }
        mainPlayer?.volume = clamped / 100f
    }

    fun expandPlayer() {
        if (_currentTrack.value != null) _isPlayerExpanded.value = true
    }

    fun collapsePlayer() {
        _isPlayerExpanded.value = false
    }

    fun retryPlayback() {
        val t = _currentTrack.value ?: return
        _embedError.value = null
        _isLoginRequiredError.value = false
        _useWebFallback.value = false
        didRetryFreshExtract = false
        syncHttpDataSourceHeaders()
        YouTubeMusicRepository.evictPreviewUrls(t.videoId)
        extractAndPlayTrack(t, forceRefresh = true, resumePositionMs = (_positionSec.value * 1000f).toLong())
    }

    fun openSignInDialog() {
        _showSignInDialog.value = true
    }

    fun dismissSignInDialog() {
        _showSignInDialog.value = false
    }

    fun onYouTubeSignInCompleted(rawCookieHeader: String) {
        YouTubeSessionStore.saveCookies(rawCookieHeader)
        NewPipeYouTubeClient.invalidatePoTokenCache()
        YouTubeMusicRepository.clearAllCaches()
        syncHttpDataSourceHeaders()
        _showSignInDialog.value = false
        _isLoginRequiredError.value = false
        _useWebFallback.value = false
        _toastEvents.tryEmit("Signed in to YouTube. Retrying stream…")
        val current = _currentTrack.value
        if (current != null) {
            didRetryFreshExtract = false
            extractAndPlayTrack(
                current,
                forceRefresh = true,
                resumePositionMs = (_positionSec.value * 1000f).toLong()
            )
        }
    }

    fun signOutYouTube() {
        YouTubeSessionStore.clearCookiesAndSession()
        NewPipeYouTubeClient.invalidatePoTokenCache()
        YouTubeMusicRepository.clearAllCaches()
        syncHttpDataSourceHeaders()
        _toastEvents.tryEmit("Signed out and cleared YouTube cookies.")
    }

    fun onWebPlayerReady() {
        if (!_useWebFallback.value) return
        _isBuffering.value = false
        _embedError.value = null
    }

    fun onWebPlayerStateChanged(isPlaying: Boolean, isBuffering: Boolean, isEnded: Boolean) {
        if (!_useWebFallback.value) return
        _isBuffering.value = isBuffering
        _isPlaying.value = isPlaying
        if (isPlaying) {
            stopPreview()
            onRequestPauseLocalAudio?.invoke()
            _activeQualityLabel.value = "Web Player"
        }
        if (isEnded) {
            _isPlaying.value = false
            _isBuffering.value = false
            skipNext(autoEnded = true)
        }
    }

    fun onWebPlayerProgress(posSec: Float, durSec: Float) {
        if (!_useWebFallback.value) return
        _positionSec.value = posSec.coerceAtLeast(0f)
        if (durSec > 0f) {
            _durationSec.value = durSec
        }
    }

    fun onWebPlayerFatalError(message: String) {
        if (!_useWebFallback.value) return
        _isPlaying.value = false
        _isBuffering.value = false
        _useWebFallback.value = false
        _isLoginRequiredError.value = true
        _activeQualityLabel.value = "Unavailable"
        _embedError.value = YouTubeErrorMapper.toFriendlyErrorMessage(
            rawMessage = message,
            isLoginRequired = true
        )
    }

    fun onWebRendererExhausted() {
        webFallbackDisabledForSession = true
        _useWebFallback.value = false
        _isPlaying.value = false
        _isBuffering.value = false
        _isLoginRequiredError.value = false
        _activeQualityLabel.value = "Unavailable"
        _embedError.value = "Web player unavailable on this device. Tap Retry for native stream."
        _toastEvents.tryEmit("Web player paused after repeated crashes on this device.")
    }

    private fun activateWebFallback(track: YouTubeTrack) {
        if (webFallbackDisabledForSession) {
            _isPlaying.value = false
            _isBuffering.value = false
            _useWebFallback.value = false
            _isLoginRequiredError.value = true
            _activeQualityLabel.value = "Unavailable"
            _embedError.value = "Web player unavailable on this device. Tap Retry for native stream."
            return
        }
        stopPreview()
        mainPlayer?.let { p ->
            p.playWhenReady = false
            p.stop()
            p.clearMediaItems()
        }
        _embedError.value = null
        _isLoginRequiredError.value = false
        _useWebFallback.value = true
        _isBuffering.value = true
        _isPlaying.value = false
        _activeQualityLabel.value = "Web Player"
        onRequestPauseLocalAudio?.invoke()
        _toastEvents.tryEmit("Switched to Web Player for \"${track.title}\"")
    }

    private fun syncHttpDataSourceHeaders() {
        val headers = LinkedHashMap<String, String>()
        headers["Referer"] = "https://www.youtube.com/"
        headers["Origin"] = "https://www.youtube.com"
        YouTubeSessionStore.getCookieHeader()?.takeIf { it.isNotBlank() }?.let { cookies ->
            headers["Cookie"] = cookies
        }
        httpDataSourceFactory.setDefaultRequestProperties(headers)
    }

    private fun startTrack(track: YouTubeTrack, expand: Boolean) {
        stopPreview()
        extractJob?.cancel()
        relatedJob?.cancel()
        mainPlayer?.let { p ->
            p.playWhenReady = false
            p.stop()
            p.clearMediaItems()
        }
        _currentTrack.value = track
        _positionSec.value = 0f
        _durationSec.value = (track.durationMs / 1000f).coerceAtLeast(0f)
        _isBuffering.value = true
        _isPlaying.value = false
        _hasVideoStream.value = false
        _embedError.value = null
        _isLoginRequiredError.value = false
        _useWebFallback.value = false
        _activeQualityLabel.value = "Extracting stream…"
        activeMediaBundle = null
        activeCandidateList = emptyList()
        activeCandidateIndex = 0
        didRetryFreshExtract = false
        pendingResumePositionMs = 0L

        if (expand) _isPlayerExpanded.value = true
        extractAndPlayTrack(track, forceRefresh = false, resumePositionMs = 0L, triggerRelated = true)
    }

    private fun extractAndPlayTrack(
        track: YouTubeTrack,
        forceRefresh: Boolean,
        resumePositionMs: Long,
        triggerRelated: Boolean = false
    ) {
        extractJob?.cancel()
        _isBuffering.value = true
        _embedError.value = null
        _isLoginRequiredError.value = false
        _activeQualityLabel.value = "Extracting stream…"
        extractJob = viewModelScope.launch {
            val res = withTimeoutOrNull(22_000L) {
                YouTubeMusicRepository.extractPlayableStreams(track, forceRefresh = forceRefresh)
            }
            if (_currentTrack.value?.videoId != track.videoId) return@launch

            if (res == null) {
                _isPlaying.value = false
                _isBuffering.value = false
                _activeQualityLabel.value = "Timed out"
                _embedError.value = "Couldn't load stream in time. Tap Retry to try again."
                if (triggerRelated) loadRelatedFor(track)
                return@launch
            }

            when (res) {
                is YouTubeApiResult.Success -> {
                    val bundle = res.data
                    activeMediaBundle = bundle
                    if (bundle.durationSec > 0f && _durationSec.value <= 0f) {
                        _durationSec.value = bundle.durationSec
                    }
                    _hasVideoStream.value = bundle.videoCandidates.any {
                        it is NewPipeYouTubeClient.PlayableStreamCandidate.AdaptiveMerged ||
                            it is NewPipeYouTubeClient.PlayableStreamCandidate.MuxedVideo
                    }
                    val list = if (_isVideoMode.value && bundle.videoCandidates.isNotEmpty()) {
                        bundle.videoCandidates
                    } else {
                        bundle.audioCandidates.ifEmpty { bundle.videoCandidates }
                    }
                    if (list.isEmpty()) {
                        _isBuffering.value = false
                        _activeQualityLabel.value = "Unavailable"
                        _embedError.value = YouTubeErrorMapper.toFriendlyErrorMessage(
                            rawMessage = "No playable stream available",
                            isLoginRequired = false
                        )
                        if (triggerRelated) loadRelatedFor(track)
                        return@launch
                    }
                    activeCandidateList = list
                    activeCandidateIndex = 0
                    playCandidate(list.first(), startPositionMs = resumePositionMs, autoPlay = true)
                    if (triggerRelated) loadRelatedFor(track)
                }
                is YouTubeApiResult.Error -> {
                    val isBlocked = res.isLoginRequired ||
                        NewPipeYouTubeClient.isLoginRequiredMessage(res.message) ||
                        YouTubeErrorMapper.isBotOrAuthError(res.message)
                    if (isBlocked) {
                        activateWebFallback(track)
                    } else {
                        _isPlaying.value = false
                        _isBuffering.value = false
                        _isLoginRequiredError.value = false
                        _activeQualityLabel.value = "Unavailable"
                        _embedError.value = YouTubeErrorMapper.toFriendlyErrorMessage(
                            rawMessage = res.message,
                            isLoginRequired = false
                        )
                    }
                    if (triggerRelated) loadRelatedFor(track)
                }
            }
        }
    }

    private fun loadRelatedFor(track: YouTubeTrack) {
        relatedJob?.cancel()
        _relatedState.value = YouTubeRelatedState.Loading
        relatedJob = viewModelScope.launch {
            when (val res = YouTubeMusicRepository.fetchRelated(track)) {
                is YouTubeApiResult.Success -> {
                    _relatedState.value = YouTubeRelatedState.Loaded(res.data)
                }
                is YouTubeApiResult.Error -> {
                    _relatedState.value = YouTubeRelatedState.Error(res.message)
                }
            }
        }
    }

    override fun onCleared() {
        stopPreview()
        extractJob?.cancel()
        progressTickerJob?.cancel()
        relatedJob?.cancel()
        mainPlayer?.release()
        mainPlayer = null
        _nativePlayerFlow.value = null
        previewPlayer?.release()
        previewPlayer = null
        super.onCleared()
    }
}
