package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.youtube.LibrarySearchFilter
import com.example.data.youtube.YouTubeApiResult
import com.example.data.youtube.YouTubeMusicRepository
import com.example.data.youtube.YouTubeRelatedContent
import com.example.data.youtube.YouTubeRepeatMode
import com.example.data.youtube.YouTubeTrack
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.random.Random

sealed interface YouTubeSearchState {
    data object Idle : YouTubeSearchState
    data object Loading : YouTubeSearchState
    data object MissingKey : YouTubeSearchState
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

sealed interface YouTubePlayerCommand {
    data class LoadVideo(val videoId: String, val autoPlay: Boolean = true) : YouTubePlayerCommand
    data object Play : YouTubePlayerCommand
    data object Pause : YouTubePlayerCommand
    data class SeekTo(val seconds: Float) : YouTubePlayerCommand
    data class SetVolume(val volume: Int) : YouTubePlayerCommand
    data object StopAndClear : YouTubePlayerCommand
}

@OptIn(FlowPreview::class)
class YouTubeMusicViewModel(application: Application) : AndroidViewModel(application) {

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

    private val _playerCommands = MutableSharedFlow<YouTubePlayerCommand>(extraBufferCapacity = 16)
    val playerCommands: SharedFlow<YouTubePlayerCommand> = _playerCommands.asSharedFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    var onRequestPauseLocalAudio: (() -> Unit)? = null

    private var searchJob: Job? = null
    private var loadMoreJob: Job? = null
    private var relatedJob: Job? = null
    private var activeQuery: String = ""

    init {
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
        if (!YouTubeMusicRepository.hasApiKey()) {
            _searchState.value = YouTubeSearchState.MissingKey
            return
        }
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
                }
                is YouTubeApiResult.MissingApiKey -> {
                    _searchState.value = YouTubeSearchState.MissingKey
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
                is YouTubeApiResult.MissingApiKey -> {
                    _searchState.value = YouTubeSearchState.MissingKey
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
        relatedJob?.cancel()
        _queue.value = emptyList()
        _currentIndex.value = -1
        _currentTrack.value = null
        _isPlayerExpanded.value = false
        _isPlaying.value = false
        _isBuffering.value = false
        _positionSec.value = 0f
        _durationSec.value = 0f
        _embedError.value = null
        _relatedState.value = YouTubeRelatedState.Idle
        _playerCommands.tryEmit(YouTubePlayerCommand.StopAndClear)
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
            _playerCommands.tryEmit(YouTubePlayerCommand.SeekTo(0f))
            _playerCommands.tryEmit(YouTubePlayerCommand.Play)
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
            _playerCommands.tryEmit(YouTubePlayerCommand.SeekTo(0f))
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
        if (_currentTrack.value == null) return
        if (_isPlaying.value) {
            _playerCommands.tryEmit(YouTubePlayerCommand.Pause)
        } else {
            onRequestPauseLocalAudio?.invoke()
            _playerCommands.tryEmit(YouTubePlayerCommand.Play)
        }
    }

    fun pauseFromLocalPlayback() {
        if (_isPlaying.value) {
            _playerCommands.tryEmit(YouTubePlayerCommand.Pause)
        }
    }

    fun seekTo(seconds: Float) {
        _positionSec.value = seconds.coerceAtLeast(0f)
        _playerCommands.tryEmit(YouTubePlayerCommand.SeekTo(seconds.coerceAtLeast(0f)))
    }

    fun setVolume(vol: Int) {
        val clamped = vol.coerceIn(0, 100)
        _volume.value = clamped
        _playerCommands.tryEmit(YouTubePlayerCommand.SetVolume(clamped))
    }

    fun expandPlayer() {
        if (_currentTrack.value != null) _isPlayerExpanded.value = true
    }

    fun collapsePlayer() {
        _isPlayerExpanded.value = false
    }

    fun retryEmbed() {
        val t = _currentTrack.value ?: return
        _embedError.value = null
        _playerCommands.tryEmit(YouTubePlayerCommand.LoadVideo(t.videoId, autoPlay = true))
    }

    // --- Callbacks from YouTube IFrame JS bridge ---
    fun onBridgeReady() {
        val t = _currentTrack.value ?: return
        _playerCommands.tryEmit(YouTubePlayerCommand.SetVolume(_volume.value))
        _playerCommands.tryEmit(YouTubePlayerCommand.LoadVideo(t.videoId, autoPlay = true))
    }

    fun onBridgeStateChanged(stateCode: Int) {
        when (stateCode) {
            1 -> { // PLAYING
                onRequestPauseLocalAudio?.invoke()
                _isPlaying.value = true
                _isBuffering.value = false
                _embedError.value = null
            }
            2 -> { // PAUSED
                _isPlaying.value = false
                _isBuffering.value = false
            }
            3 -> { // BUFFERING
                _isBuffering.value = true
            }
            0 -> { // ENDED
                _isPlaying.value = false
                _isBuffering.value = false
                skipNext(autoEnded = true)
            }
            -1, 5 -> { // UNSTARTED / CUED
                _isBuffering.value = false
            }
        }
    }

    fun onBridgeProgress(posSec: Float, durSec: Float) {
        if (!posSec.isNaN() && posSec >= 0f) _positionSec.value = posSec
        if (!durSec.isNaN() && durSec > 0f) _durationSec.value = durSec
    }

    fun onBridgeError(errorCode: Int) {
        _isPlaying.value = false
        _isBuffering.value = false
        _embedError.value = when (errorCode) {
            101, 150 -> "This video can't be played inside an embedded player. Open it on YouTube or try another result."
            152, 153 -> "YouTube restricted embedding for this video (code $errorCode). Tap Retry, pick an Official Audio result, or open on YouTube."
            100 -> "This video was removed or marked private on YouTube."
            2 -> "Invalid YouTube video ID."
            5 -> "HTML5 player error for this video. Try another result."
            else -> "Playback error (code $errorCode). You can still open this video on YouTube."
        }
    }

    private fun startTrack(track: YouTubeTrack, expand: Boolean) {
        _currentTrack.value = track
        _positionSec.value = 0f
        _durationSec.value = (track.durationMs / 1000f).coerceAtLeast(0f)
        _isBuffering.value = true
        _isPlaying.value = false
        _embedError.value = if (!track.embeddable) {
            "The uploader disabled embedded playback for this video. Open it on YouTube or try an official audio version."
        } else null
        if (expand) _isPlayerExpanded.value = true
        _playerCommands.tryEmit(YouTubePlayerCommand.LoadVideo(track.videoId, autoPlay = track.embeddable))
        loadRelatedFor(track)
    }

    private fun loadRelatedFor(track: YouTubeTrack) {
        relatedJob?.cancel()
        if (!YouTubeMusicRepository.hasApiKey()) {
            _relatedState.value = YouTubeRelatedState.Idle
            return
        }
        _relatedState.value = YouTubeRelatedState.Loading
        relatedJob = viewModelScope.launch {
            when (val res = YouTubeMusicRepository.fetchRelated(track)) {
                is YouTubeApiResult.Success -> {
                    _relatedState.value = YouTubeRelatedState.Loaded(res.data)
                }
                is YouTubeApiResult.MissingApiKey -> {
                    _relatedState.value = YouTubeRelatedState.Idle
                }
                is YouTubeApiResult.Error -> {
                    _relatedState.value = YouTubeRelatedState.Error(res.message)
                }
            }
        }
    }
}
