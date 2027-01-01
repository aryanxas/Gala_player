package com.example.online

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.os.SystemClock
import com.example.diagnostics.AppDiagnostics
import com.example.diagnostics.PerformanceTracker
import com.example.engine.taste.FeedPaginationState
import com.example.engine.taste.MusicGenreCatalog
import com.example.engine.taste.PreferenceBackupCodec
import com.example.engine.taste.RecommendationBucket
import com.example.engine.taste.RecommendationEngine
import com.example.engine.taste.TastePrefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.Page

enum class OnlineSearchFilter(val label: String) {
    SONGS("Songs"),
    PLAYLISTS("Playlists")
}

enum class UpNextFilter(val label: String) {
    FAMILIAR("Familiar"),
    PARTY("Party"),
    WORKOUT("Workout"),
    CHILL("Chill")
}

data class UpNextQueueState(
    val seedKey: String = "",
    val seedTitle: String = "",
    val seedArtist: String = "",
    val seedPageUrl: String = "",
    val seedVideoId: String = "",
    val activeFilter: UpNextFilter = UpNextFilter.FAMILIAR,
    val radioChips: List<YtMusicRadioChip> = emptyList(),
    val selectedRadioChipLabel: String? = null,
    val tracks: List<OnlineTrack> = emptyList(),
    val nextPage: Page? = null,
    val activePageUrl: String? = null,
    val isLoadingInitial: Boolean = false,
    val isLoadingMore: Boolean = false,
    val resolvingPageUrl: String? = null,
    val errorMessage: String? = null,
    val fallbackMessage: String? = null,
    val quickSearchQuery: String = "",
    val quickSearchResults: List<OnlineTrack> = emptyList(),
    val isQuickSearching: Boolean = false
) {
    val hasMore: Boolean get() = nextPage != null
    val mixTitle: String
        get() = if (seedTitle.isBlank()) "Up Next Mix" else "$seedTitle Mix"
}

enum class DiscoveryDrawerMode {
    PREFERENCE_GENRES,
    WORLD_TRENDING,
    HISTORY
}

data class OnlineMixShelf(
    val id: String,
    val title: String,
    val subtitle: String,
    val tracks: List<OnlineTrack>
)

enum class HomeFeedMode(val label: String) {
    FAMILIAR("Familiar"),
    ALL("All")
}

data class OnlineUiState(
    val onlineEnabled: Boolean = NewPipeConfig.ONLINE_ENABLED,
    val query: String = "",
    val chartKind: SoundCloudChartKind = SoundCloudChartKind.NEW_AND_HOT,
    val selectedGenre: SoundCloudGenre = SoundCloudGenre.ALL_MUSIC,
    // Search results
    val searchFilter: OnlineSearchFilter = OnlineSearchFilter.SONGS,
    val searchResults: List<OnlineTrack> = emptyList(),
    val searchPlaylists: List<OnlinePlaylist> = emptyList(),
    val isSearching: Boolean = false,
    // For You & Discovery Drawer shelves
    val trendingTracks: List<OnlineTrack> = emptyList(),
    val forYouTracks: List<OnlineTrack> = emptyList(),
    val forYouSubtitle: String = "Based on your history & familiar songs",
    val drawerMode: DiscoveryDrawerMode = DiscoveryDrawerMode.WORLD_TRENDING,
    val drawerShelves: List<OnlineMixShelf> = emptyList(),
    val isLoadingDrawer: Boolean = false,
    val selectedStarterSongs: List<String> = emptyList(),
    val quickPicks: List<OnlineTrack> = emptyList(),
    val quickPlayTracks: List<OnlineTrack> = emptyList(),
    val isLoadingMoreQuickPlay: Boolean = false,
    val madeForYouTracks: List<OnlineTrack> = emptyList(),
    val madeForYouSubtitle: String = "Fresh picks tuned to your listening",
    val becauseYouLikeTitle: String = "",
    val becauseYouLikeTracks: List<OnlineTrack> = emptyList(),
    val mixedForYouShelves: List<OnlineMixShelf> = emptyList(),
    val starterGenresSeeded: List<String> = emptyList(),
    val recommendedPlaylists: List<OnlinePlaylist> = emptyList(),
    val isLoadingHome: Boolean = false,
    val isLoadingCharts: Boolean = false,
    // Selected playlist viewer
    val selectedPlaylist: OnlinePlaylist? = null,
    val playlistTracks: List<OnlineTrack> = emptyList(),
    val isLoadingPlaylist: Boolean = false,
    // Playback resolution & diagnostics
    val isResolvingStream: Boolean = false,
    val resolvingPageUrl: String? = null,
    val errorMessage: String? = null,
    // Personalization snapshot
    val likedUrls: Set<String> = emptySet(),
    val likedTracks: List<OnlineTrack> = emptyList(),
    val recentTracks: List<OnlineTrack> = emptyList(),
    val recentQueries: List<String> = emptyList(),
    val topGenres: List<String> = emptyList(),
    val libraryRelatedTracks: List<OnlineTrack> = emptyList(),
    val libraryRelatedGenreLabel: String = "",
    val isLoadingLibraryRelated: Boolean = false,
    val librarySearchResults: List<OnlineTrack> = emptyList(),
    val isSearchingLibrary: Boolean = false,
    // Personalized preference memory, balanced feed & infinite scrolling
    val tastePrefs: TastePrefs = TastePrefs(),
    val selectedPreferenceGenres: List<String> = emptyList(),
    val activeGenreChip: String = "All Music",
    val madeForYouShelves: List<OnlineMixShelf> = emptyList(),
    val discoveryMixTracks: List<OnlineTrack> = emptyList(),
    val recentlyPlayedFromDb: List<OnlineTrack> = emptyList(),
    val feedPagination: FeedPaginationState = FeedPaginationState(),
    val homeFeedMode: HomeFeedMode = HomeFeedMode.ALL,
    val homeSeedTitle: String = "",
    val homeSeedArtist: String = "",
    val homeSeedQuery: String = "",
    val homeSeedVideoId: String = "",
    val familiarHomeTracks: List<OnlineTrack> = emptyList(),
    val allHomeTracks: List<OnlineTrack> = emptyList(),
    val historyGenreRemixTracks: List<OnlineTrack> = emptyList(),
    val isSwitchingVideoMode: Boolean = false
)

class OnlineViewModel(application: Application) : AndroidViewModel(application) {
    private val personalizationStore = OnlinePersonalizationStore(application)
    private val galaApp = application as? com.example.GalaApplication
    private val galaPreferStore = galaApp?.galaPreferStore
    private val appPrefs = galaApp?.preferences
    private val tasteHistoryRepo = galaApp?.tasteHistoryRepository
    private val feedCache = galaApp?.feedCacheManager
    private val sessionPlayedUrls = LinkedHashSet<String>()

    private var forYouPaginationJob: Job? = null
    private var forYouQueryPool: List<String> = emptyList()
    private val forYouSeenKeys = LinkedHashSet<String>()
    private val forYouSeenContentKeys = LinkedHashSet<String>()
    private var forYouConsecutiveEmptyPages = 0
    private var latestCachedPool: List<OnlineTrack> = emptyList()
    private var lastLoadedChipKey: String = ""

    private val _uiState = MutableStateFlow(OnlineUiState())
    val uiState: StateFlow<OnlineUiState> = _uiState.asStateFlow()

    private val _upNextState = MutableStateFlow(UpNextQueueState())
    val upNextState: StateFlow<UpNextQueueState> = _upNextState.asStateFlow()

    private val _activeQueueSource = MutableStateFlow(QueueSource.YT)
    val activeQueueSource: StateFlow<QueueSource> = _activeQueueSource.asStateFlow()

    private val _asQueueState = MutableStateFlow(AsQueueState())
    val asQueueState: StateFlow<AsQueueState> = _asQueueState.asStateFlow()

    private data class CachedAsPlaylist(
        val tracks: List<OnlineTrack>,
        val seedTitle: String,
        val seedArtist: String,
        val seedMatchedLabel: String
    )
    private val asPlaylistCache = object : LinkedHashMap<String, CachedAsPlaylist>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedAsPlaylist>?): Boolean = size > 30
    }
    private val resolvedYtMatchCache = java.util.concurrent.ConcurrentHashMap<String, OnlineTrack>()

    private var searchJob: Job? = null
    private var liveSearchJob: Job? = null
    private var homeJob: Job? = null
    private var quickPlayTopUpJob: Job? = null
    private var quickPlayCandidateQueries: List<String> = emptyList()
    private var quickPlayQueryIndex: Int = 0
    private var quickPlaySkippedUrls: Set<String> = emptySet()
    private var quickPlayExhausted: Boolean = false
    private var chartsJob: Job? = null
    private var playlistJob: Job? = null
    private var resolveJob: Job? = null
    private var preloadJob: Job? = null
    private var upNextJob: Job? = null
    private var loadMoreJob: Job? = null
    private var quickSearchJob: Job? = null
    private var librarySearchJob: Job? = null
    private var chosicGenerateJob: Job? = null
    private var asPreResolveJob: Job? = null
    private var asTapResolveJob: Job? = null
    private var historyRemixJob: Job? = null
    private var lastRemixGenreSignature: String = ""
    private var lastQueryUsed: String = ""
    private var activeStyleProfile: StyleProfile? = null
    private var loadMoreVariantIndex = 0
    private var homeLoadedOnce = false
    private val offlineModeActive = java.util.concurrent.atomic.AtomicBoolean(false)

    fun setOfflineMode(offline: Boolean) {
        offlineModeActive.set(offline)
        if (offline) {
            cancelUpNextForOffline()
        }
    }

    private data class PreloadedStreamEntry(
        val stream: ResolvedAudioStream,
        val cachedAtMs: Long
    )
    private val preloadedStreams = java.util.concurrent.ConcurrentHashMap<String, PreloadedStreamEntry>()
    private val preloadedAudioFallbacks = java.util.concurrent.ConcurrentHashMap<String, PreloadedStreamEntry>()
    private val preloadedVideoStreams = java.util.concurrent.ConcurrentHashMap<String, PreloadedStreamEntry>()
    private val _queuePreloadProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val queuePreloadProgress: StateFlow<Map<String, Float>> = _queuePreloadProgress.asStateFlow()
    @Volatile
    private var queuePreloadCount: Int = 0
    @Volatile
    private var lastPreloadCurrentPageUrl: String? = null
    private var preWarmVideoJob: Job? = null
    private var homeSeedJob: Job? = null
    private var homeSeedLoadedFromPrefs = false
    private val preloadTtlMs = 20L * 60_000L // 20 min TTL so signed URLs stay fresh

    fun setQueuePreloadCount(count: Int) {
        val clamped = count.coerceIn(0, com.example.share.DownloadTelemetryPolicy.MAX_PRELOAD_COUNT)
        val changed = queuePreloadCount != clamped
        queuePreloadCount = clamped
        if (changed) {
            if (clamped == 0) {
                preloadJob?.cancel()
            } else {
                schedulePreloadNextFive(lastPreloadCurrentPageUrl)
            }
        }
    }

    @Volatile
    private var activeVideoQuality: com.example.playback.VideoQualityPreference =
        com.example.playback.VideoQualityPreference.DEFAULT

    @Volatile
    private var activeAudioQuality: com.example.playback.AudioQualityPreference =
        com.example.playback.AudioQualityPreference.DEFAULT

    /**
     * Default and sticky playback mode: always starts in Audio mode (`false`).
     * Switching to Audio (manually or via player fallback) keeps Audio sticky
     * until the user explicitly taps Video.
     */
    @Volatile
    private var preferVideoMode: Boolean = false

    private fun getValidPreloadedStream(pageUrl: String): ResolvedAudioStream? {
        if (pageUrl.isBlank()) return null
        val entry = preloadedStreams[pageUrl] ?: return null
        if (System.currentTimeMillis() - entry.cachedAtMs > preloadTtlMs) {
            preloadedStreams.remove(pageUrl)
            return null
        }
        return entry.stream
    }

    private fun getValidPreloadedAudioFallback(pageUrl: String): ResolvedAudioStream? {
        if (pageUrl.isBlank()) return null
        val entry = preloadedAudioFallbacks[pageUrl] ?: return null
        if (System.currentTimeMillis() - entry.cachedAtMs > preloadTtlMs) {
            preloadedAudioFallbacks.remove(pageUrl)
            return null
        }
        return entry.stream
    }

    private fun getValidPreloadedVideoStream(pageUrl: String): ResolvedAudioStream? {
        if (pageUrl.isBlank()) return null
        val entry = preloadedVideoStreams[pageUrl] ?: return null
        if (System.currentTimeMillis() - entry.cachedAtMs > preloadTtlMs) {
            preloadedVideoStreams.remove(pageUrl)
            return null
        }
        return entry.stream
    }

    private fun preWarmVideoStreamFor(track: OnlineTrack, currentStream: ResolvedAudioStream) {
        if (currentStream.hasVideo || offlineModeActive.get()) return
        val ytId = currentStream.youtubeVideoId.ifBlank {
            SnapWcMp4Extractor.extractYouTubeVideoId(currentStream.sourcePageUrl).orEmpty()
        }.ifBlank { track.resolvedVideoId }
        if (ytId.isBlank()) return
        val pageUrl = currentStream.sourcePageUrl.ifBlank {
            track.pageUrl.ifBlank { "https://music.youtube.com/watch?v=$ytId" }
        }
        if (getValidPreloadedVideoStream(pageUrl) != null) return
        preWarmVideoJob?.cancel()
        preWarmVideoJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val probeTrack = OnlineTrack(
                title = currentStream.title.ifBlank { track.title },
                artist = currentStream.artist.ifBlank { track.artist },
                pageUrl = pageUrl,
                durationSeconds = currentStream.durationSeconds.takeIf { it > 0L } ?: track.durationSeconds,
                thumbnailUrl = currentStream.thumbnailUrl.ifBlank { track.thumbnailUrl },
                service = OnlineService.YOUTUBE_MUSIC,
                viewCount = currentStream.viewCount,
                genre = currentStream.genre,
                resolvedVideoId = ytId
            )
            val result = runCatching {
                NewPipeService.resolveWithSoundCloudFallback(
                    track = probeTrack,
                    context = getApplication(),
                    forceAudioFallback = false,
                    videoQuality = activeVideoQuality,
                    audioQuality = activeAudioQuality
                )
            }.getOrNull()
            val resolved = (result as? OnlineResult.Success)?.data ?: return@launch
            if (resolved.hasVideo && !offlineModeActive.get()) {
                preloadedVideoStreams[pageUrl] = PreloadedStreamEntry(resolved, System.currentTimeMillis())
                if (currentStream.sourcePageUrl.isNotBlank()) {
                    preloadedVideoStreams[currentStream.sourcePageUrl] = PreloadedStreamEntry(resolved, System.currentTimeMillis())
                }
            }
        }
    }

    /**
     * Preloads the upcoming songs directly below the currently playing track in the active queue.
     * - When [queuePreloadCount] is 0 ("Off"), only lightly pre-resolves the next 2 stream URLs.
     * - When [queuePreloadCount] is 1..15, resolves and caches the first **50% of audio** for the
     *   next [queuePreloadCount] upcoming songs into [com.example.playback.GalaMediaCache] so
     *   switching/auto-advancing starts immediately with zero stutter.
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun schedulePreloadNextFive(currentPageUrl: String?) {
        if (!_uiState.value.onlineEnabled || offlineModeActive.get()) return
        if (!currentPageUrl.isNullOrBlank()) {
            lastPreloadCurrentPageUrl = currentPageUrl
        }
        val effectiveCurrentUrl = currentPageUrl ?: lastPreloadCurrentPageUrl
        val targetCount = queuePreloadCount.coerceIn(0, com.example.share.DownloadTelemetryPolicy.MAX_PRELOAD_COUNT)
        val isAsActive = _activeQueueSource.value == QueueSource.AS
        val queue = if (isAsActive) _asQueueState.value.tracks else _upNextState.value.tracks
        if (queue.isEmpty()) return

        val curIdx = if (!effectiveCurrentUrl.isNullOrBlank()) {
            queue.indexOfFirst {
                it.pageUrl == effectiveCurrentUrl ||
                    (isAsActive && it.pageUrl == _asQueueState.value.activeTrackKey)
            }
        } else {
            if (isAsActive) queue.indexOfFirst { it.pageUrl == _asQueueState.value.activeTrackKey } else -1
        }
        val startIdx = (curIdx + 1).coerceAtLeast(0)
        if (startIdx >= queue.size) return

        val batchSize = if (targetCount > 0) targetCount else 2
        val upcomingBatch = queue.subList(startIdx, minOf(startIdx + batchSize, queue.size))
            .filter { it.pageUrl.isNotBlank() }
        if (upcomingBatch.isEmpty()) return

        val mediaCache = (getApplication<Application>() as? com.example.GalaApplication)?.mediaCache
        preloadJob?.cancel()
        preloadJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            for (candidate in upcomingBatch) {
                if (!_uiState.value.onlineEnabled || offlineModeActive.get()) break
                val already50Cached = _queuePreloadProgress.value[candidate.pageUrl]?.let { it >= 1f } == true
                if (targetCount > 0 && already50Cached && getValidPreloadedStream(candidate.pageUrl) != null) {
                    continue
                }

                // Step 1: ensure we have a fresh resolved audio stream URL
                var resolvedStream = getValidPreloadedStream(candidate.pageUrl)
                if (resolvedStream == null || resolvedStream.isYouTubeIframe) {
                    // For AS tracks with a resolved YT videoId, resolve that exact video URL
                    val resolveTarget = if (isAsActive && candidate.resolvedVideoId.isNotBlank()) {
                        candidate.copy(pageUrl = "https://www.youtube.com/watch?v=${candidate.resolvedVideoId}")
                    } else if (isAsActive && !candidate.pageUrl.startsWith("http")) {
                        continue // wait until AS track is resolved to a playable URL
                    } else {
                        candidate
                    }
                    if (targetCount > 0) {
                        _queuePreloadProgress.update { it + (candidate.pageUrl to 0.04f) }
                    }
                    val res = runCatching {
                        NewPipeService.resolveWithSoundCloudFallback(
                            track = resolveTarget,
                            context = getApplication(),
                            forceAudioFallback = true,
                            videoQuality = activeVideoQuality,
                            audioQuality = activeAudioQuality
                        )
                    }.getOrNull()
                    if (res is OnlineResult.Success && !res.data.isYouTubeIframe) {
                        resolvedStream = res.data
                        preloadedStreams[candidate.pageUrl] = PreloadedStreamEntry(
                            stream = res.data,
                            cachedAtMs = System.currentTimeMillis()
                        )
                        if (preloadedStreams.size > 40) {
                            val oldestKey = preloadedStreams.entries.minByOrNull { it.value.cachedAtMs }?.key
                            if (oldestKey != null) preloadedStreams.remove(oldestKey)
                        }
                    }
                }

                // Step 2: if preload slider is > 0, cache the first 50% of audio bytes into SimpleCache
                if (targetCount > 0 && resolvedStream != null && mediaCache != null) {
                    val audioUrl = resolvedStream.separateAudioUrl.ifBlank { resolvedStream.streamUrl }
                    if (audioUrl.startsWith("http://") || audioUrl.startsWith("https://")) {
                        val cachedOk = mediaCache.preloadStreamPrefix(
                            url = audioUrl,
                            fraction = com.example.share.DownloadTelemetryPolicy.PRELOAD_AUDIO_FRACTION,
                            userAgent = NewPipeConfig.DEFAULT_USER_AGENT,
                            refererUrl = resolvedStream.refererUrl,
                            onProgress = { pct ->
                                _queuePreloadProgress.update { cur ->
                                    val mapped = (0.08f + pct * 0.92f).coerceIn(0.08f, 1f)
                                    val prev = cur[candidate.pageUrl] ?: 0f
                                    if (mapped >= prev) cur + (candidate.pageUrl to mapped) else cur
                                }
                            }
                        )
                        if (cachedOk) {
                            _queuePreloadProgress.update { it + (candidate.pageUrl to 1f) }
                        } else {
                            _queuePreloadProgress.update { it - candidate.pageUrl }
                        }
                    }
                }
            }
        }
    }

    /** Silently pre-resolves the top 2 tracks on the Home feed right after startup so first play is instant. */
    private fun warmPreloadTopTracks(tracks: List<OnlineTrack>) {
        if (!_uiState.value.onlineEnabled || offlineModeActive.get()) return
        val candidates = tracks.filter { it.pageUrl.isNotBlank() && getValidPreloadedStream(it.pageUrl) == null }.take(2)
        if (candidates.isEmpty()) return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            for (candidate in candidates) {
                if (!_uiState.value.onlineEnabled || offlineModeActive.get()) break
                if (getValidPreloadedStream(candidate.pageUrl) != null) continue
                val res = runCatching {
                    NewPipeService.resolveWithSoundCloudFallback(
                        track = candidate,
                        context = getApplication(),
                        forceAudioFallback = !preferVideoMode,
                        videoQuality = activeVideoQuality,
                        audioQuality = activeAudioQuality
                    )
                }.getOrNull()
                if (res is OnlineResult.Success && !res.data.isYouTubeIframe) {
                    preloadedStreams[candidate.pageUrl] = PreloadedStreamEntry(
                        stream = res.data,
                        cachedAtMs = System.currentTimeMillis()
                    )
                }
            }
        }
    }

    private var hadListeningHistory = false
    private var lastDrawerSignature = ""
    private var drawerJob: Job? = null

    init {
        viewModelScope.launch {
            personalizationStore.state.collect { pState ->
                val genres = pState.topGenres(4)
                val hasHistoryNow = pState.recentTracks.isNotEmpty()
                val switchedToHistory = !hadListeningHistory && hasHistoryNow
                hadListeningHistory = hasHistoryNow
                val storedPrefs = galaPreferStore?.state?.value
                val preferredSongs = _uiState.value.selectedStarterSongs
                    .ifEmpty { storedPrefs?.selectedStarterSongs.orEmpty() }
                val preferredGenres = _uiState.value.tastePrefs.selectedGenres.toList()
                    .ifEmpty {
                        _uiState.value.starterGenresSeeded
                            .ifEmpty { storedPrefs?.selectedStarterGenres.orEmpty() }
                    }
                val activeMode = resolveDrawerMode(
                    hasHistory = hasHistoryNow,
                    skippedOnboarding = storedPrefs?.skippedOnboarding == true,
                    starterGenres = preferredGenres,
                    starterSongs = preferredSongs
                )
                val activeForYouSubtitle = when (activeMode) {
                    DiscoveryDrawerMode.HISTORY -> "Based on your history & familiar songs"
                    DiscoveryDrawerMode.PREFERENCE_GENRES -> "Picked from your favorite starter genres"
                    DiscoveryDrawerMode.WORLD_TRENDING -> "World picks until you listen to a song"
                }
                _uiState.update {
                    it.copy(
                        likedUrls = pState.likedUrls,
                        likedTracks = pState.likedTracks,
                        recentTracks = pState.recentTracks,
                        recentQueries = pState.recentQueries,
                        topGenres = genres,
                        drawerMode = activeMode,
                        forYouSubtitle = activeForYouSubtitle,
                        selectedStarterSongs = preferredSongs,
                        selectedPreferenceGenres = preferredGenres
                    )
                }
                rebuildLibraryRelatedFromCache(pState.recentTracks, genres)
                if (_uiState.value.onlineEnabled) {
                    refreshHistoryGenreRemixes(
                        historyTracks = pState.recentTracks + _uiState.value.recentlyPlayedFromDb,
                        recordedGenreCounts = pState.genreCounts,
                        forceRefresh = false
                    )
                }
                if (switchedToHistory && _uiState.value.onlineEnabled) {
                    refreshDiscoveryDrawer(forceRefresh = true)
                }
            }
        }
        appPrefs?.let { prefsRepo ->
            viewModelScope.launch {
                prefsRepo.preferences
                    .map { it.videoQualityPreference to it.audioQualityPreference }
                    .distinctUntilChanged()
                    .collect { (videoQ, audioQ) ->
                        val changed = videoQ != activeVideoQuality || audioQ != activeAudioQuality
                        activeVideoQuality = videoQ
                        activeAudioQuality = audioQ
                        if (changed) {
                            preloadedStreams.clear()
                            preloadedAudioFallbacks.clear()
                            preloadedVideoStreams.clear()
                        }
                    }
            }
            viewModelScope.launch {
                val initial = prefsRepo.getOnce()
                homeSeedLoadedFromPrefs = true
                if (initial.homeSeedTitle.isNotBlank() || initial.homeSeedQuery.isNotBlank()) {
                    _uiState.update { cur ->
                        cur.copy(
                            homeSeedTitle = initial.homeSeedTitle,
                            homeSeedArtist = initial.homeSeedArtist,
                            homeSeedQuery = initial.homeSeedQuery,
                            homeSeedVideoId = initial.homeSeedVideoId
                        )
                    }
                    if (_uiState.value.onlineEnabled && _uiState.value.familiarHomeTracks.isEmpty()) {
                        buildHomeFromSeed(
                            title = initial.homeSeedTitle.ifBlank { initial.homeSeedQuery },
                            artist = initial.homeSeedArtist,
                            query = initial.homeSeedQuery,
                            videoId = initial.homeSeedVideoId,
                            persist = false
                        )
                    }
                }
            }
            viewModelScope.launch {
                prefsRepo.preferences
                    .map { it.tastePrefs }
                    .distinctUntilChanged()
                    .collect { taste ->
                        val fallbackStarter = galaPreferStore?.state?.value?.selectedStarterGenres.orEmpty()
                        val effectiveGenres = taste.selectedGenres.toList()
                            .ifEmpty { fallbackStarter }
                        _uiState.update { cur ->
                            val nextChip = if (
                                cur.activeGenreChip == "All Music" ||
                                effectiveGenres.any { it.equals(cur.activeGenreChip, ignoreCase = true) }
                            ) cur.activeGenreChip else "All Music"
                            cur.copy(
                                tastePrefs = taste,
                                selectedPreferenceGenres = effectiveGenres,
                                starterGenresSeeded = effectiveGenres.ifEmpty { cur.starterGenresSeeded },
                                activeGenreChip = nextChip
                            )
                        }
                    }
            }
        }
        tasteHistoryRepo?.let { repo ->
            viewModelScope.launch {
                repo.recentPlayedTracks.collect { dbRecent ->
                    if (dbRecent.isNotEmpty()) {
                        _uiState.update { it.copy(recentlyPlayedFromDb = dbRecent) }
                    }
                }
            }
        }
    }

    private fun resolveDrawerMode(
        hasHistory: Boolean,
        skippedOnboarding: Boolean,
        starterGenres: List<String>,
        starterSongs: List<String>
    ): DiscoveryDrawerMode = when {
        hasHistory -> DiscoveryDrawerMode.HISTORY
        !skippedOnboarding && (starterGenres.isNotEmpty() || starterSongs.isNotEmpty()) ->
            DiscoveryDrawerMode.PREFERENCE_GENRES
        else -> DiscoveryDrawerMode.WORLD_TRENDING
    }

    private var libraryRelatedJob: Job? = null
    private var adaptHomeJob: Job? = null
    private var lastRelatedGenreSeed: String = ""
    private var lastAdaptedSeedKey: String = ""

    /**
     * Deletes all search history, listening history, likes, skips, and recommendation seeds,
     * resets the queue and personalized Home shelves, and reloads a fresh discovery feed.
     */
    fun resetSearchHistoryAndFresh() {
        searchJob?.cancel()
        homeJob?.cancel()
        chartsJob?.cancel()
        playlistJob?.cancel()
        resolveJob?.cancel()
        preloadJob?.cancel()
        upNextJob?.cancel()
        loadMoreJob?.cancel()
        quickSearchJob?.cancel()
        librarySearchJob?.cancel()
        libraryRelatedJob?.cancel()
        adaptHomeJob?.cancel()
        chosicGenerateJob?.cancel()
        asPreResolveJob?.cancel()
        asTapResolveJob?.cancel()

        preloadedStreams.clear()
        preloadedAudioFallbacks.clear()
        synchronized(asPlaylistCache) { asPlaylistCache.clear() }
        resolvedYtMatchCache.clear()
        sessionPlayedUrls.clear()
        lastQueryUsed = ""
        activeStyleProfile = null
        loadMoreVariantIndex = 0
        lastRelatedGenreSeed = ""
        lastAdaptedSeedKey = ""
        homeLoadedOnce = false

        drawerJob?.cancel()
        lastDrawerSignature = ""
        hadListeningHistory = false
        _upNextState.value = UpNextQueueState()
        _activeQueueSource.value = QueueSource.YT
        _asQueueState.value = AsQueueState()
        _uiState.update { state ->
            state.copy(
                query = "",
                searchResults = emptyList(),
                searchPlaylists = emptyList(),
                isSearching = false,
                trendingTracks = emptyList(),
                forYouTracks = emptyList(),
                forYouSubtitle = "Based on your history & familiar songs",
                drawerMode = DiscoveryDrawerMode.WORLD_TRENDING,
                drawerShelves = emptyList(),
                isLoadingDrawer = false,
                selectedStarterSongs = emptyList(),
                quickPicks = emptyList(),
                madeForYouTracks = emptyList(),
                madeForYouSubtitle = "Fresh picks tuned to your listening",
                becauseYouLikeTitle = "",
                becauseYouLikeTracks = emptyList(),
                mixedForYouShelves = emptyList(),
                starterGenresSeeded = emptyList(),
                recommendedPlaylists = emptyList(),
                isLoadingHome = false,
                isLoadingCharts = false,
                selectedPlaylist = null,
                playlistTracks = emptyList(),
                isLoadingPlaylist = false,
                isResolvingStream = false,
                resolvingPageUrl = null,
                errorMessage = null,
                likedUrls = emptySet(),
                likedTracks = emptyList(),
                recentTracks = emptyList(),
                recentQueries = emptyList(),
                topGenres = emptyList(),
                libraryRelatedTracks = emptyList(),
                libraryRelatedGenreLabel = "",
                isLoadingLibraryRelated = false,
                librarySearchResults = emptyList(),
                isSearchingLibrary = false
            )
        }

        viewModelScope.launch {
            personalizationStore.clearAll()
            if (_uiState.value.onlineEnabled) {
                loadHomeFeed(forceRefresh = true)
            }
        }
    }

    private fun normalizeArtistKey(artist: String): String =
        artist.trim().lowercase()
            .replace(Regex("""\s*-\s*topic$"""), "")
            .replace(Regex("""\b(official|vevo|music|records)\b"""), "")
            .trim()

    /**
     * Enforces no back-to-back identical artist ordering with graceful fallback if a pool
     * is dominated by a single artist.
     */
    private fun enforceNoBackToBackArtist(
        candidates: List<OnlineTrack>,
        initialLastArtist: String = "",
        limit: Int = 40
    ): List<OnlineTrack> {
        if (candidates.isEmpty() || limit <= 0) return emptyList()
        val remaining = candidates.distinctBy { it.pageUrl }.toMutableList()
        val result = ArrayList<OnlineTrack>(minOf(limit, remaining.size))
        var lastArtist = normalizeArtistKey(initialLastArtist)
        while (result.size < limit && remaining.isNotEmpty()) {
            val idx = remaining.indexOfFirst { tr ->
                val a = normalizeArtistKey(tr.artist)
                a.isBlank() || a != lastArtist
            }
            val picked = remaining.removeAt(if (idx >= 0) idx else 0)
            result += picked
            lastArtist = normalizeArtistKey(picked.artist)
        }
        return result
    }

    /**
     * Immediately seeds the For You feed, Discovery Drawer (trending tracks in each picked song's
     * genre), and initial Up Next queue from onboarding starter selections.
     */
    fun seedFromStarterGenres(genres: List<String>, selectedSongs: List<String> = emptyList()) {
        val cleanedSongs = selectedSongs.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val mappedGenres = if (genres.isNotEmpty()) genres else genresForStarterSongs(cleanedSongs)
        val cleaned = mappedGenres.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty() && cleanedSongs.isEmpty()) {
            _uiState.update {
                it.copy(
                    starterGenresSeeded = emptyList(),
                    selectedStarterSongs = emptyList(),
                    drawerMode = if (it.recentTracks.isNotEmpty()) DiscoveryDrawerMode.HISTORY else DiscoveryDrawerMode.WORLD_TRENDING,
                    forYouSubtitle = if (it.recentTracks.isNotEmpty()) {
                        "Based on your history & familiar songs"
                    } else {
                        "World picks until you listen to a song"
                    }
                )
            }
            refreshDiscoveryDrawer(forceRefresh = true)
            return
        }
        _uiState.update {
            it.copy(
                starterGenresSeeded = cleaned,
                selectedPreferenceGenres = cleaned,
                selectedStarterSongs = cleanedSongs,
                drawerMode = if (it.recentTracks.isNotEmpty()) DiscoveryDrawerMode.HISTORY else DiscoveryDrawerMode.PREFERENCE_GENRES,
                forYouSubtitle = if (it.recentTracks.isNotEmpty()) {
                    "Based on your history & familiar songs"
                } else {
                    "Picked from your favorite starter genres"
                }
            )
        }
        viewModelScope.launch {
            appPrefs?.setSelectedGenres(cleaned.toSet())
            cleaned.forEach { g ->
                tasteHistoryRepo?.recordGenreSelectionChange(g, selected = true)
            }
            personalizationStore.seedStarterGenres(cleaned)
            homeLoadedOnce = false
            loadHomeFeed(forceRefresh = true)
            refreshDiscoveryDrawer(forceRefresh = true)
            val seedQuery = cleanedSongs.firstOrNull() ?: cleaned.firstOrNull().orEmpty()
            if (seedQuery.isNotBlank() && NewPipeConfig.ONLINE_ENABLED && _upNextState.value.tracks.isEmpty()) {
                val res = NewPipeService.searchYouTubeMusic(seedQuery, limit = 30)
                if (res is OnlineResult.Success) {
                    val seededQueue = enforceNoBackToBackArtist(
                        NewPipeService.deduplicateTracks(res.data),
                        limit = 36
                    )
                    if (seededQueue.isNotEmpty()) {
                        _upNextState.update {
                            it.copy(
                                seedKey = "starter|$seedQuery",
                                seedTitle = seedQuery,
                                seedArtist = "",
                                tracks = seededQueue,
                                isLoadingInitial = false,
                                errorMessage = null
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Populates the smart Discovery Drawer following the 3-state rule:
     * 1. User has listening history -> form drawer from listening history genres & artists.
     * 2. User picked starter preference songs (and no history yet) -> show trending songs in
     *    the same genre as each picked song.
     * 3. User clicked "Skip for now" (and no history yet) -> show World Trending songs until
     *    they listen to any song.
     */
    fun refreshDiscoveryDrawer(forceRefresh: Boolean = false) {
        if (!_uiState.value.onlineEnabled) return
        val pState = personalizationStore.state.value
        val storedPrefs = galaPreferStore?.state?.value
        val hasHistory = pState.recentTracks.isNotEmpty()
        val pickedSongs = _uiState.value.selectedStarterSongs
            .ifEmpty { storedPrefs?.selectedStarterSongs.orEmpty() }
        val pickedGenres = (_uiState.value.starterGenresSeeded
            .ifEmpty { storedPrefs?.selectedStarterGenres.orEmpty() } +
            genresForStarterSongs(pickedSongs)).distinct()

        val mode = resolveDrawerMode(
            hasHistory = hasHistory,
            skippedOnboarding = storedPrefs?.skippedOnboarding == true,
            starterGenres = pickedGenres,
            starterSongs = pickedSongs
        )
        val signature = when (mode) {
            DiscoveryDrawerMode.HISTORY -> "H|${pState.recentTracks.take(3).joinToString(",") { it.pageUrl }}|${pState.topGenres(4).joinToString(",")}"
            DiscoveryDrawerMode.PREFERENCE_GENRES -> "P|${pickedGenres.joinToString(",")}"
            DiscoveryDrawerMode.WORLD_TRENDING -> "W"
        }
        if (!forceRefresh && signature == lastDrawerSignature && _uiState.value.drawerShelves.isNotEmpty()) {
            return
        }
        lastDrawerSignature = signature
        drawerJob?.cancel()
        drawerJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    drawerMode = mode,
                    isLoadingDrawer = true,
                    forYouSubtitle = when (mode) {
                        DiscoveryDrawerMode.HISTORY -> "Based on your history & familiar songs"
                        DiscoveryDrawerMode.PREFERENCE_GENRES -> "Picked from your favorite starter songs"
                        DiscoveryDrawerMode.WORLD_TRENDING -> "World picks until you listen to a song"
                    }
                )
            }
            val skipped = pState.skippedUrls
            val shelves: List<OnlineMixShelf> = when (mode) {
                DiscoveryDrawerMode.PREFERENCE_GENRES -> {
                    val targetGenres = pickedGenres.take(8)
                    val deferreds = targetGenres.map { genre ->
                        async {
                            val q = trendingQueryForGenre(genre)
                            val ytmRes = NewPipeService.fetchYouTubeMusicTrendingSongs(genreQuery = q, limit = 16)
                            val raw = (ytmRes as? OnlineResult.Success)?.data.orEmpty()
                                .ifEmpty {
                                    (NewPipeService.searchYouTubeMusic(q, limit = 16) as? OnlineResult.Success)
                                        ?.data.orEmpty()
                                }
                            val cleaned = NewPipeService.deduplicateTracks(raw)
                                .filterNot { it.pageUrl in skipped }
                                .take(16)
                            if (cleaned.isEmpty()) null else OnlineMixShelf(
                                id = "drawer_pref_${genre.lowercase().replace(Regex("[^a-z0-9]+"), "_")}",
                                title = genre,
                                subtitle = "Trending in $genre",
                                tracks = cleaned
                            )
                        }
                    }
                    deferreds.mapNotNull { it.await() }
                }
                DiscoveryDrawerMode.WORLD_TRENDING -> {
                    val queries = listOf(
                        "World Top Hits" to "worldwide top hits",
                        "Global Viral" to "global viral songs",
                        "Trending Worldwide" to "international chart hits"
                    )
                    queries.map { (title, q) ->
                        async {
                            val ytmRes = NewPipeService.fetchYouTubeMusicTrendingSongs(genreQuery = q, limit = 18)
                            val raw = (ytmRes as? OnlineResult.Success)?.data.orEmpty()
                                .ifEmpty {
                                    (NewPipeService.searchYouTubeMusic(q, limit = 18) as? OnlineResult.Success)
                                        ?.data.orEmpty()
                                }
                            val cleaned = NewPipeService.deduplicateTracks(raw)
                                .filterNot { it.pageUrl in skipped }
                                .take(18)
                            if (cleaned.isEmpty()) null else OnlineMixShelf(
                                id = "drawer_world_${title.lowercase().replace(Regex("[^a-z0-9]+"), "_")}",
                                title = title,
                                subtitle = "World trending now",
                                tracks = cleaned
                            )
                        }
                    }.mapNotNull { it.await() }
                }
                DiscoveryDrawerMode.HISTORY -> {
                    val topHistoryGenres = pState.topGenres(4).filter { it.isNotBlank() }
                    val topArtists = pState.topArtists(2).filter { it.isNotBlank() }
                    val seeds = buildList {
                        topHistoryGenres.forEach { g ->
                            add(Triple(g, "More $g from your history", trendingQueryForGenre(g)))
                        }
                        if (size < 4) {
                            topArtists.forEach { a ->
                                add(Triple("Like $a", "Inspired by listening to $a", "$a similar songs"))
                            }
                        }
                        if (isEmpty()) {
                            val latest = pState.recentTracks.first()
                            add(Triple("More like ${latest.title.take(22)}", "Based on your recent listen", "${latest.title} ${latest.artist} similar"))
                        }
                    }.distinctBy { it.first.lowercase() }.take(5)

                    seeds.map { (label, subtitle, query) ->
                        async {
                            val ytmRes = NewPipeService.searchYouTubeMusic(query, limit = 16)
                            val raw = (ytmRes as? OnlineResult.Success)?.data.orEmpty()
                                .ifEmpty {
                                    (NewPipeService.fetchYouTubeMusicTrendingSongs(genreQuery = query, limit = 16) as? OnlineResult.Success)
                                        ?.data.orEmpty()
                                }
                            val cleaned = NewPipeService.deduplicateTracks(raw)
                                .filterNot { it.pageUrl in skipped }
                                .take(16)
                            if (cleaned.isEmpty()) null else OnlineMixShelf(
                                id = "drawer_hist_${label.lowercase().replace(Regex("[^a-z0-9]+"), "_")}",
                                title = label,
                                subtitle = subtitle,
                                tracks = cleaned
                            )
                        }
                    }.mapNotNull { it.await() }
                }
            }

            _uiState.update {
                it.copy(
                    drawerMode = mode,
                    drawerShelves = shelves,
                    isLoadingDrawer = false
                )
            }
            if (_upNextState.value.tracks.isEmpty() && shelves.isNotEmpty()) {
                val firstShelf = shelves.first()
                _upNextState.update {
                    it.copy(
                        seedKey = "drawer|${firstShelf.id}",
                        seedTitle = firstShelf.title,
                        seedArtist = "",
                        tracks = firstShelf.tracks,
                        isLoadingInitial = false,
                        errorMessage = null
                    )
                }
            }
        }
    }

    /**
     * Dynamically adapts Home shelves around a song the user is actively listening to
     * (especially after completing >= 50% or liking/replaying).
     */
    fun adaptHomeForPlayedTrack(
        title: String,
        artist: String,
        sourcePageUrl: String = "",
        genreHint: String = "",
        force: Boolean = false
    ) {
        if (!_uiState.value.onlineEnabled) return
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return
        val key = "${cleanTitle.lowercase()}|${artist.lowercase()}|${genreHint.lowercase()}"
        if (!force && lastAdaptedSeedKey == key) return
        lastAdaptedSeedKey = key

        adaptHomeJob?.cancel()
        adaptHomeJob = viewModelScope.launch {
            val style = detectStyleProfile(cleanTitle, artist, genreHint)
            val labelTopic = style?.label
                ?: genreHint.takeIf { it.isNotBlank() && !it.equals("All Music", ignoreCase = true) }
                ?: artist.takeIf { it.isNotBlank() && !it.equals("Unknown", ignoreCase = true) }
                ?: pickHistoryGenreLabel(_uiState.value.recentTracks, _uiState.value.topGenres)
                    .ifBlank { cleanTitle.take(22) }

            val ytmRaw = mutableListOf<OnlineTrack>()
            val relatedRaw = mutableListOf<OnlineTrack>()
            val query = buildFilterQuery(cleanTitle, artist, UpNextFilter.FAMILIAR, genreHint)
            val ytmDeferred = async {
                NewPipeService.fetchYouTubeMusicRecommendations(
                    title = cleanTitle,
                    artist = artist,
                    excludeSeedTitle = cleanTitle,
                    limit = 22
                )
            }
            val searchDeferred = async { NewPipeService.search(query) }
            val extraStyleDeferred = if (style != null && style.searchQueries.size > 1) {
                async { NewPipeService.search(style.searchQueries[1]) }
            } else null

            (ytmDeferred.await() as? OnlineResult.Success)?.let { ytmRaw += it.data }
            (searchDeferred.await() as? OnlineResult.Success)?.let { relatedRaw += it.data }
            (extraStyleDeferred?.await() as? OnlineResult.Success)?.let { relatedRaw += it.data }

            val skipped = personalizationStore.state.value.skippedUrls
            val cur = _uiState.value
            val usedUrls = (cur.trendingTracks.take(10).map { it.pageUrl } + cur.recentTracks.take(5).map { it.pageUrl }).toSet()
            val scFiltered = NewPipeService.deduplicateTracks(relatedRaw, excludeSeedTitle = cleanTitle)
                .filterNot { it.pageUrl in skipped || it.pageUrl in usedUrls }
            val scRanked = if (style != null) {
                rankAndFilterByStyle(scFiltered, style, seedDurationSec = 210L, minStrictCount = 6)
            } else scFiltered
            val ytmFiltered = NewPipeService.deduplicateTracks(ytmRaw, excludeSeedTitle = cleanTitle)
                .filterNot { it.pageUrl in skipped || it.pageUrl in usedUrls }
            // Put YouTube Music recommendations first, supplemented with genre-locked SoundCloud tracks
            val adapted = enforceNoBackToBackArtist(
                NewPipeService.deduplicateTracks(ytmFiltered + scRanked, excludeSeedTitle = cleanTitle),
                initialLastArtist = artist,
                limit = 20
            )
            if (adapted.isNotEmpty()) {
                _uiState.update { state ->
                    val boostedQuickPicks = enforceNoBackToBackArtist(
                        NewPipeService.deduplicateTracks(adapted.take(6) + state.quickPicks),
                        limit = 24
                    )
                    state.copy(
                        becauseYouLikeTitle = "Because you like $labelTopic",
                        becauseYouLikeTracks = adapted,
                        quickPicks = boostedQuickPicks,
                        madeForYouSubtitle = "Tuned to $labelTopic",
                        homeSeedTitle = cleanTitle,
                        homeSeedArtist = artist,
                        homeSeedVideoId = SnapWcMp4Extractor.extractYouTubeVideoId(sourcePageUrl).orEmpty().ifBlank { state.homeSeedVideoId },
                        familiarHomeTracks = if (state.familiarHomeTracks.isEmpty()) adapted else (adapted.take(10) + state.familiarHomeTracks).distinctBy { it.pageUrl }.take(45),
                        allHomeTracks = (adapted + state.allHomeTracks).distinctBy { it.pageUrl }.take(60)
                    )
                }
                buildHomeFromSeed(
                    title = cleanTitle,
                    artist = artist,
                    query = "",
                    videoId = SnapWcMp4Extractor.extractYouTubeVideoId(sourcePageUrl).orEmpty(),
                    persist = true
                )
            }
        }
    }

    private fun pickHistoryGenreLabel(recent: List<OnlineTrack>, topGenres: List<String>): String {
        val fromStats = topGenres.firstOrNull { it.isNotBlank() }
        if (fromStats != null) return fromStats
        val recentText = recent.take(12).joinToString(" ") { "${it.title} ${it.artist}" }.lowercase()
        val buckets = listOf(
            "Lo-Fi" to listOf("lofi", "lo-fi", "chill", "beats"),
            "Hip-Hop & Rap" to listOf("hip hop", "hip-hop", "rap", "trap", "drill"),
            "Electronic" to listOf("edm", "electronic", "house", "techno", "dubstep", "dnb", "synth", "remix"),
            "Phonk" to listOf("phonk", "drift", "funk"),
            "Pop" to listOf("pop", "indie", "dance"),
            "R&B" to listOf("r&b", "rnb", "soul"),
            "Rock" to listOf("rock", "metal", "punk", "guitar")
        )
        return buckets.firstOrNull { (_, keys) -> keys.any { recentText.contains(it) } }?.first.orEmpty()
    }

    private fun rebuildLibraryRelatedFromCache(
        recent: List<OnlineTrack>,
        topGenres: List<String>,
        shuffleNow: Boolean = false
    ) {
        val cur = _uiState.value
        val genreLabel = pickHistoryGenreLabel(recent, topGenres)
        val recentUrls = recent.map { it.pageUrl }.toSet()
        val pool = NewPipeService.deduplicateTracks(
            cur.trendingTracks + cur.quickPicks + cur.madeForYouTracks
        ).filterNot { it.pageUrl in recentUrls }
        if (pool.isNotEmpty() && (cur.libraryRelatedTracks.isEmpty() || shuffleNow)) {
            _uiState.update {
                it.copy(
                    libraryRelatedTracks = pool.shuffled(),
                    libraryRelatedGenreLabel = genreLabel.ifBlank { "Your Vibe" }
                )
            }
        } else if (genreLabel.isNotBlank() && cur.libraryRelatedGenreLabel != genreLabel) {
            _uiState.update { it.copy(libraryRelatedGenreLabel = genreLabel) }
        }
    }

    fun loadLibraryGenreRelated(forceRefresh: Boolean = false) {
        val cur = _uiState.value
        if (!cur.onlineEnabled) return
        val recent = cur.recentTracks
        val genreLabel = pickHistoryGenreLabel(recent, cur.topGenres)
        val seedKey = "$genreLabel|${recent.firstOrNull()?.pageUrl.orEmpty()}"
        if (!forceRefresh && cur.libraryRelatedTracks.isNotEmpty() && lastRelatedGenreSeed == seedKey) {
            return
        }
        lastRelatedGenreSeed = seedKey
        libraryRelatedJob?.cancel()
        libraryRelatedJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingLibraryRelated = true,
                    libraryRelatedGenreLabel = genreLabel.ifBlank { "Your Vibe" }
                )
            }
            val recentUrls = recent.map { it.pageUrl }.toSet()
            val seedTrack = recent.firstOrNull()
            val style = seedTrack?.let { detectStyleProfile(it.title, it.artist, it.genre.ifBlank { genreLabel }) }
                ?: genreLabel.takeIf { it.isNotBlank() }?.let { detectStyleProfile("", "", it) }
            val effectiveLabel = style?.label ?: genreLabel.ifBlank { "Your Vibe" }
            val ytmFetched = mutableListOf<OnlineTrack>()
            val fetched = mutableListOf<OnlineTrack>()

            val query = when {
                style != null -> style.searchQueries.first()
                genreLabel.isNotBlank() -> "$genreLabel mix"
                seedTrack != null -> "${seedTrack.artist} mix"
                else -> "chill electronic hip hop mix"
            }
            val searchDeferred = async { NewPipeService.search(query) }
            val ytmDeferred = if (seedTrack != null) {
                async {
                    NewPipeService.fetchYouTubeMusicRecommendations(
                        title = seedTrack.title,
                        artist = seedTrack.artist,
                        excludeSeedTitle = seedTrack.title,
                        limit = 25
                    )
                }
            } else null

            (ytmDeferred?.await() as? OnlineResult.Success)?.let { ytmFetched += it.data }
            (searchDeferred.await() as? OnlineResult.Success)?.let { fetched += it.data }

            val cachedMatches = if (style != null) {
                (cur.trendingTracks + cur.quickPicks + cur.madeForYouTracks).filter { matchesStyle(it, style) }
            } else {
                cur.trendingTracks + cur.quickPicks + cur.madeForYouTracks
            }
            val scRanked = if (style != null) {
                rankAndFilterByStyle(
                    NewPipeService.deduplicateTracks(fetched + cachedMatches).filterNot { it.pageUrl in recentUrls },
                    style,
                    seedDurationSec = 210L,
                    minStrictCount = 10
                )
            } else {
                NewPipeService.deduplicateTracks(fetched + cachedMatches)
                    .filterNot { it.pageUrl in recentUrls }
                    .shuffled()
            }
            val ytmFiltered = ytmFetched.filterNot { it.pageUrl in recentUrls }
            val combined = NewPipeService.deduplicateTracks(ytmFiltered + scRanked).shuffled().take(70)

            _uiState.update {
                it.copy(
                    libraryRelatedTracks = combined,
                    libraryRelatedGenreLabel = effectiveLabel,
                    isLoadingLibraryRelated = false
                )
            }
        }
    }

    fun onQueryChange(newQuery: String) {
        _uiState.update { it.copy(query = newQuery, errorMessage = null) }
        val trimmed = newQuery.trim()
        liveSearchJob?.cancel()
        searchJob?.cancel()
        if (trimmed.isBlank()) {
            _uiState.update {
                it.copy(searchResults = emptyList(), searchPlaylists = emptyList(), isSearching = false)
            }
            loadHomeIfNeeded()
            return
        }
        // Real-time YouTube Music search as the user types (skip URLs & 1-char prefixes)
        if (!_uiState.value.onlineEnabled || trimmed.startsWith("http", ignoreCase = true) || trimmed.length < 2) {
            return
        }
        liveSearchJob = viewModelScope.launch {
            kotlinx.coroutines.delay(280L)
            if (_uiState.value.query.trim() != trimmed) return@launch
            _uiState.update { it.copy(isSearching = true, errorMessage = null) }
            val result = NewPipeService.searchYouTubeMusic(trimmed, limit = 25)
            // Ignore stale results if user kept typing
            if (_uiState.value.query.trim() != trimmed) return@launch
            when (result) {
                is OnlineResult.Success -> _uiState.update {
                    it.copy(searchResults = result.data, isSearching = false)
                }
                else -> _uiState.update { it.copy(isSearching = false) }
            }
        }
    }

    fun onSearchFilterSelect(filter: OnlineSearchFilter) {
        _uiState.update { it.copy(searchFilter = filter) }
    }

    fun fillAndSearch(query: String) {
        onQueryChange(query)
        search()
    }

    fun removeRecentQuery(query: String) {
        viewModelScope.launch {
            personalizationStore.removeSearchQuery(query)
        }
    }

    fun onChartKindSelect(kind: SoundCloudChartKind) {
        val prev = _uiState.value
        if (prev.chartKind == kind && prev.trendingTracks.isNotEmpty()) return
        _uiState.update { it.copy(chartKind = kind) }
        refreshCharts(kind, prev.selectedGenre)
    }

    fun onGenreSelect(genre: SoundCloudGenre) {
        val prev = _uiState.value
        if (prev.selectedGenre == genre && prev.trendingTracks.isNotEmpty()) return
        _uiState.update { it.copy(selectedGenre = genre) }
        refreshCharts(prev.chartKind, genre)
    }

    fun onSelectHomeFeedMode(mode: HomeFeedMode) {
        _uiState.update { it.copy(homeFeedMode = mode) }
    }

    fun buildHomeFromSeed(
        title: String,
        artist: String = "",
        query: String = "",
        videoId: String = "",
        persist: Boolean = true
    ) {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        val cleanQuery = query.trim().ifBlank {
            listOf(cleanTitle, cleanArtist).filter { it.isNotBlank() }.joinToString(" ")
        }
        if (cleanTitle.isBlank() && cleanQuery.isBlank()) return
        val cleanVid = videoId.trim()

        _uiState.update { cur ->
            cur.copy(
                homeSeedTitle = cleanTitle.ifBlank { cleanQuery },
                homeSeedArtist = cleanArtist,
                homeSeedQuery = cleanQuery,
                homeSeedVideoId = cleanVid.ifBlank { if (cur.homeSeedTitle.equals(cleanTitle, ignoreCase = true)) cur.homeSeedVideoId else "" },
                isLoadingHome = cur.familiarHomeTracks.isEmpty() && cur.allHomeTracks.isEmpty(),
                errorMessage = null
            )
        }
        if (persist) {
            viewModelScope.launch {
                appPrefs?.setHomeSeed(
                    title = cleanTitle.ifBlank { cleanQuery },
                    artist = cleanArtist,
                    query = cleanQuery,
                    videoId = cleanVid
                )
            }
        }

        homeSeedJob?.cancel()
        homeSeedJob = viewModelScope.launch {
            val baseSeedTitle = cleanTitle.substringBefore("(").substringBefore("[").substringBefore("|")
                .trim().lowercase()
            val inferredStyle = detectStyleProfile(cleanTitle, cleanArtist, "")
            val genreSearchQuery = when {
                inferredStyle != null -> inferredStyle.searchQueries.firstOrNull().orEmpty().ifBlank { "$cleanArtist similar genre songs" }
                cleanArtist.isNotBlank() -> "$cleanArtist radio mix songs"
                else -> "$cleanQuery mix songs"
            }

            val radioDeferred = async {
                runCatching {
                    NewPipeService.fetchYouTubeMusicRadioQueue(
                        title = cleanTitle.ifBlank { cleanQuery },
                        artist = cleanArtist,
                        seedVideoId = cleanVid,
                        excludeSeedTitle = cleanTitle.ifBlank { null },
                        limit = 55
                    )
                }.getOrNull()
            }
            val genreSearchDeferred = async {
                runCatching {
                    NewPipeService.searchYouTubeMusic(genreSearchQuery, limit = 35)
                }.getOrNull()
            }
            val similarSearchDeferred = async {
                runCatching {
                    NewPipeService.searchYouTubeMusic(
                        if (cleanArtist.isNotBlank()) "songs like $cleanTitle $cleanArtist" else cleanQuery,
                        limit = 30
                    )
                }.getOrNull()
            }

            val radioTracks = (radioDeferred.await() as? OnlineResult.Success)?.data?.tracks.orEmpty()
            val genreTracks = (genreSearchDeferred.await() as? OnlineResult.Success)?.data.orEmpty()
            val similarTracks = (similarSearchDeferred.await() as? OnlineResult.Success)?.data.orEmpty()

            fun isSameSongVariant(t: OnlineTrack): Boolean {
                if (baseSeedTitle.length < 3) return false
                val norm = t.title.substringBefore("(").substringBefore("[").substringBefore("|")
                    .trim().lowercase()
                return norm == baseSeedTitle || norm.startsWith("$baseSeedTitle ")
            }

            fun diversifyByArtist(tracks: List<OnlineTrack>, maxPerArtist: Int = 2): List<OnlineTrack> {
                val primary = mutableListOf<OnlineTrack>()
                val overflow = mutableListOf<OnlineTrack>()
                val counts = mutableMapOf<String, Int>()
                for (track in tracks) {
                    val artistKey = track.artist
                        .replace(Regex("\\s*[•-]\\s*YT Music", RegexOption.IGNORE_CASE), "")
                        .substringBefore(",")
                        .substringBefore("&")
                        .trim()
                        .lowercase()
                        .ifBlank { "__unknown__" }
                    val c = counts[artistKey] ?: 0
                    if (c < maxPerArtist) {
                        counts[artistKey] = c + 1
                        primary.add(track)
                    } else {
                        overflow.add(track)
                    }
                }
                return primary + overflow
            }

            val dedupedRadio = RecommendationEngine.deduplicateTracks(radioTracks)
            val dedupedGenre = RecommendationEngine.deduplicateTracks(genreTracks + similarTracks)

            // Same-genre home feed: exclude the exact playing song & remakes from main picks
            // and spread artists evenly across the shelf.
            val sameGenreDistinct = diversifyByArtist(
                (dedupedRadio + dedupedGenre).filterNot { isSameSongVariant(it) },
                maxPerArtist = 2
            ).ifEmpty {
                diversifyByArtist(dedupedRadio + dedupedGenre, maxPerArtist = 2)
            }

            val coversAndVariants = RecommendationEngine.deduplicateTracks(
                (dedupedRadio + dedupedGenre).filter { t ->
                    val low = t.title.lowercase()
                    isSameSongVariant(t) || low.contains("slowed") || low.contains("reverb") ||
                        low.contains("remix") || low.contains("cover") || low.contains("re-imagined") ||
                        low.contains("mashup") || low.contains("acoustic") || low.contains("lofi")
                }
            ).take(20)

            val familiar = RecommendationEngine.deduplicateTracks(
                sameGenreDistinct
            ).take(45)

            val allPool = RecommendationEngine.deduplicateTracks(
                sameGenreDistinct + coversAndVariants + _uiState.value.recentTracks
                    .filterNot { isSameSongVariant(it) }
                    .take(12)
            ).take(75)

            _uiState.update { cur ->
                cur.copy(
                    familiarHomeTracks = familiar.ifEmpty { cur.familiarHomeTracks },
                    allHomeTracks = allPool.ifEmpty { cur.allHomeTracks },
                    forYouTracks = familiar.ifEmpty { cur.forYouTracks },
                    quickPlayTracks = allPool.take(30).ifEmpty { cur.quickPlayTracks },
                    trendingTracks = allPool.drop(8).ifEmpty { allPool }.take(30).ifEmpty { cur.trendingTracks },
                    isLoadingHome = false,
                    isLoadingCharts = false,
                    errorMessage = if (familiar.isEmpty() && allPool.isEmpty()) "No related songs found yet. Try another search." else null
                )
            }
            homeLoadedOnce = true
            val pSnapshot = personalizationStore.state.value
            refreshHistoryGenreRemixes(
                historyTracks = pSnapshot.recentTracks + _uiState.value.recentlyPlayedFromDb,
                recordedGenreCounts = pSnapshot.genreCounts,
                seedRemixFallback = coversAndVariants,
                forceRefresh = false
            )
        }
    }

    /**
     * Collects EVERY distinct genre/style represented across the user's entire listening history
     * (all played tracks + recorded genre counts), not just the current playing song or 1 track.
     */
    private fun collectAllHistoryGenres(
        historyTracks: List<OnlineTrack>,
        recordedGenreCounts: Map<String, Int>,
        maxGenres: Int = 8
    ): List<String> {
        val seenLower = LinkedHashSet<String>()
        val result = mutableListOf<String>()

        fun addGenre(raw: String) {
            val clean = raw.trim()
            if (clean.length < 2) return
            val low = clean.lowercase()
            if (low == "all" || low == "all music" || low == "unknown" || low == "music") return
            if (seenLower.add(low)) {
                result.add(clean)
            }
        }

        // 1. Scan every played song in history via style profile detection + explicit genre tag
        historyTracks
            .distinctBy { it.pageUrl.ifBlank { "${it.title}|${it.artist}" } }
            .forEach { track ->
                val detected = detectStyleProfile(track.title, track.artist, track.genre)?.label
                if (!detected.isNullOrBlank()) {
                    addGenre(detected)
                } else if (track.genre.isNotBlank()) {
                    addGenre(track.genre)
                }
            }

        // 2. Include all recorded genre counts across lifetime play history (highest play count first)
        recordedGenreCounts.entries
            .sortedByDescending { it.value }
            .forEach { (genre, _) -> addGenre(genre) }

        return result.take(maxGenres)
    }

    /**
     * Fetches and round-robin interleaves remixes, covers, and slowed edits across ALL genres
     * present in the user's played listening history so "Covers and remixes" never stays locked
     * to just the currently playing song or a single history track.
     */
    private fun refreshHistoryGenreRemixes(
        historyTracks: List<OnlineTrack>,
        recordedGenreCounts: Map<String, Int>,
        seedRemixFallback: List<OnlineTrack> = emptyList(),
        forceRefresh: Boolean = false
    ) {
        if (!_uiState.value.onlineEnabled || offlineModeActive.get()) return
        val allGenres = collectAllHistoryGenres(historyTracks, recordedGenreCounts, maxGenres = 8)
        if (allGenres.isEmpty()) return

        val signature = allGenres.sortedBy { it.lowercase() }.joinToString("|") { it.lowercase() }
        if (!forceRefresh && signature == lastRemixGenreSignature &&
            (historyRemixJob?.isActive == true || _uiState.value.historyGenreRemixTracks.size >= 4)
        ) {
            return
        }
        lastRemixGenreSignature = signature

        historyRemixJob?.cancel()
        historyRemixJob = viewModelScope.launch {
            val perGenreResults = coroutineScope {
                allGenres.map { genre ->
                    async {
                        val query = "$genre remix slowed cover"
                        val fetched = fetchQueryCached(query, limit = 10, forceRefresh = forceRefresh)
                        // Prefer authentic remix/cover/slowed/edit tracks, otherwise keep top hits for that genre
                        val remixPreferred = fetched.filter { t ->
                            val low = t.title.lowercase()
                            low.contains("slowed") || low.contains("reverb") || low.contains("remix") ||
                                low.contains("cover") || low.contains("re-imagined") || low.contains("edit") ||
                                low.contains("mashup") || low.contains("lofi") || low.contains("acoustic") ||
                                low.contains("version") || low.contains("sped up") || low.contains("flip")
                        }
                        genre to (remixPreferred + fetched).distinctBy { it.pageUrl.ifBlank { "${it.title}|${it.artist}" } }
                    }
                }.map { it.await() }
            }

            // Round-robin interleave across ALL history genres so page 1 immediately spans multiple genres
            val interleaved = mutableListOf<OnlineTrack>()
            val seenKeys = HashSet<String>()
            val maxDepth = perGenreResults.maxOfOrNull { it.second.size } ?: 0
            for (depth in 0 until maxDepth) {
                for ((genreLabel, tracks) in perGenreResults) {
                    val candidate = tracks.getOrNull(depth) ?: continue
                    val key = candidate.pageUrl.ifBlank { "${candidate.title}|${candidate.artist}" }.lowercase()
                    if (seenKeys.add(key)) {
                        interleaved.add(
                            if (candidate.genre.isBlank()) candidate.copy(genre = genreLabel) else candidate
                        )
                    }
                }
            }

            // Append any remix/cover tracks already from history or current seed fallback
            val localRemixFallback = (historyTracks + seedRemixFallback).filter { t ->
                val low = t.title.lowercase()
                low.contains("slowed") || low.contains("reverb") || low.contains("remix") ||
                    low.contains("cover") || low.contains("re-imagined") || low.contains("edit") ||
                    low.contains("mashup") || low.contains("lofi") || low.contains("acoustic")
            }
            for (t in localRemixFallback) {
                val key = t.pageUrl.ifBlank { "${t.title}|${t.artist}" }.lowercase()
                if (seenKeys.add(key)) interleaved.add(t)
            }

            val deduped = RecommendationEngine.deduplicateTracks(interleaved).take(32)
            if (deduped.isNotEmpty()) {
                _uiState.update { cur ->
                    cur.copy(historyGenreRemixTracks = deduped)
                }
            }
        }
    }

    fun loadHomeIfNeeded() {
        val state = _uiState.value
        if (!state.onlineEnabled || state.isLoadingHome) return
        val hasSeed = state.homeSeedTitle.isNotBlank() || state.homeSeedQuery.isNotBlank()
        if (!hasSeed) return
        if (homeLoadedOnce && (state.familiarHomeTracks.isNotEmpty() || state.allHomeTracks.isNotEmpty())) return
        loadHomeFeed(forceRefresh = false)
    }

    fun onActiveGenreChipSelect(genreLabel: String) {
        val clean = genreLabel.trim().ifBlank { "All Music" }
        val prev = _uiState.value
        if (prev.activeGenreChip.equals(clean, ignoreCase = true) && prev.feedPagination.items.isNotEmpty()) {
            return
        }
        val mappedGenre = SoundCloudGenre.entries.firstOrNull {
            it.label.equals(clean, ignoreCase = true)
        } ?: SoundCloudGenre.ALL_MUSIC
        _uiState.update {
            it.copy(
                activeGenreChip = clean,
                selectedGenre = mappedGenre,
                feedPagination = FeedPaginationState(
                    items = emptyList(),
                    isLoadingInitial = true,
                    activeFilterLabel = clean
                )
            )
        }
        loadHomeFeed(forceRefresh = true)
    }

    fun updateSelectedGenres(genres: Set<String>) {
        val cleaned = genres.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val previous = _uiState.value.tastePrefs.selectedGenres
        viewModelScope.launch {
            appPrefs?.setSelectedGenres(cleaned)
            galaPreferStore?.updateStarterGenres(cleaned.toList())
            val added = cleaned - previous
            val removed = previous - cleaned
            added.forEach { tasteHistoryRepo?.recordGenreSelectionChange(it, selected = true) }
            removed.forEach { tasteHistoryRepo?.recordGenreSelectionChange(it, selected = false) }
            personalizationStore.seedStarterGenres(cleaned.toList())
            _uiState.update {
                it.copy(
                    selectedPreferenceGenres = cleaned.toList(),
                    starterGenresSeeded = cleaned.toList()
                )
            }
            homeLoadedOnce = false
            loadHomeFeed(forceRefresh = true)
        }
    }

    fun updatePreferredSubgenres(subgenres: Set<String>) {
        viewModelScope.launch { appPrefs?.setPreferredSubgenres(subgenres) }
    }

    fun updatePreferredMoods(moods: Set<String>) {
        viewModelScope.launch { appPrefs?.setPreferredMoods(moods) }
    }

    fun updatePreferredLanguages(languages: Set<String>) {
        viewModelScope.launch { appPrefs?.setPreferredLanguages(languages) }
    }

    fun updateExcludedGenres(excluded: Set<String>) {
        viewModelScope.launch {
            appPrefs?.setExcludedGenres(excluded)
            loadHomeFeed(forceRefresh = true)
        }
    }

    fun setPersonalizationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            appPrefs?.setTastePersonalizationEnabled(enabled)
            loadHomeFeed(forceRefresh = true)
        }
    }

    fun setHistoryPaused(paused: Boolean) {
        viewModelScope.launch { appPrefs?.setTasteHistoryPaused(paused) }
    }

    fun updateTasteRatios(selectedRatio: Float, relatedRatio: Float, discoveryRatio: Float) {
        viewModelScope.launch {
            appPrefs?.setTasteRatios(selectedRatio, relatedRatio, discoveryRatio)
        }
    }

    fun recordPlaybackThresholdReached(track: OnlineTrack, genreHint: String = "") {
        viewModelScope.launch {
            tasteHistoryRepo?.recordTrackEvent(
                track = track,
                eventType = com.example.data.repository.TasteHistoryRepository.EVENT_PLAYED_THRESHOLD,
                genreHint = genreHint,
                historyPaused = _uiState.value.tastePrefs.historyPaused
            )
        }
    }

    fun recordTrackCompleted(track: OnlineTrack, genreHint: String = "") {
        viewModelScope.launch {
            tasteHistoryRepo?.recordTrackEvent(
                track = track,
                eventType = com.example.data.repository.TasteHistoryRepository.EVENT_COMPLETED,
                genreHint = genreHint,
                historyPaused = _uiState.value.tastePrefs.historyPaused
            )
        }
    }

    fun recordTrackSkipped(track: OnlineTrack, genreHint: String = "") {
        viewModelScope.launch {
            tasteHistoryRepo?.recordTrackEvent(
                track = track,
                eventType = com.example.data.repository.TasteHistoryRepository.EVENT_SKIPPED,
                genreHint = genreHint,
                historyPaused = _uiState.value.tastePrefs.historyPaused
            )
        }
    }

    fun recordTrackAddedToPlaylist(track: OnlineTrack, genreHint: String = "") {
        viewModelScope.launch {
            tasteHistoryRepo?.recordTrackEvent(
                track = track,
                eventType = com.example.data.repository.TasteHistoryRepository.EVENT_PLAYLIST_ADD,
                genreHint = genreHint,
                historyPaused = false
            )
        }
    }

    fun dislikeTrack(track: OnlineTrack, genreHint: String = "") {
        val stableKey = RecommendationEngine.stableTrackKey(track)
        val cleanUrl = track.pageUrl.trim()
        viewModelScope.launch {
            personalizationStore.recordDislike(track, genreHint)
            tasteHistoryRepo?.excludeTrackFromRecommendations(track)
            _uiState.update { cur ->
                cur.copy(
                    forYouTracks = cur.forYouTracks.filterNot {
                        RecommendationEngine.stableTrackKey(it) == stableKey || it.pageUrl == cleanUrl
                    },
                    feedPagination = cur.feedPagination.copy(
                        items = cur.feedPagination.items.filterNot {
                            RecommendationEngine.stableTrackKey(it) == stableKey || it.pageUrl == cleanUrl
                        }
                    ),
                    recentlyPlayedFromDb = cur.recentlyPlayedFromDb.filterNot {
                        RecommendationEngine.stableTrackKey(it) == stableKey || it.pageUrl == cleanUrl
                    }
                )
            }
            _upNextState.update { q ->
                q.copy(
                    tracks = q.tracks.filterNot {
                        RecommendationEngine.stableTrackKey(it) == stableKey || it.pageUrl == cleanUrl
                    }
                )
            }
        }
    }

    fun undoDislikeTrack(track: OnlineTrack) {
        viewModelScope.launch {
            personalizationStore.undoDislike(track)
        }
    }

    fun removeTrackFromRecommendationHistory(track: OnlineTrack) {
        dislikeTrack(track)
    }

    fun clearListeningHistoryOnly() {
        viewModelScope.launch {
            tasteHistoryRepo?.clearListeningHistoryOnly()
            _uiState.update { it.copy(recentlyPlayedFromDb = emptyList()) }
        }
    }

    fun resetRecommendationLearning() {
        viewModelScope.launch {
            tasteHistoryRepo?.resetRecommendationLearning()
            feedCache?.clearAll()
            loadHomeFeed(forceRefresh = true)
        }
    }

    fun exportTastePrefsJson(): String = PreferenceBackupCodec.encode(_uiState.value.tastePrefs)

    suspend fun importTastePrefsJson(json: String): Result<Unit> {
        return PreferenceBackupCodec.decode(json).mapCatching { imported ->
            appPrefs?.importTastePrefs(imported)
            galaPreferStore?.updateStarterGenres(imported.selectedGenres.toList())
            imported.selectedGenres.forEach { g ->
                tasteHistoryRepo?.recordGenreSelectionChange(g, selected = true)
            }
            homeLoadedOnce = false
            loadHomeFeed(forceRefresh = true)
        }
    }

    private suspend fun fetchQueryCached(query: String, limit: Int = 24, forceRefresh: Boolean = false): List<OnlineTrack> {
        val cache = feedCache
        val fetcher: suspend () -> List<OnlineTrack> = {
            val yt = runCatching { NewPipeService.searchYouTubeMusic(query, limit = limit) }.getOrNull()
            val ytTracks = (yt as? OnlineResult.Success)?.data.orEmpty()
            if (ytTracks.size >= 6) {
                ytTracks
            } else {
                val trend = runCatching {
                    NewPipeService.fetchYouTubeMusicTrendingSongs(genreQuery = query, limit = limit)
                }.getOrNull()
                ytTracks + (trend as? OnlineResult.Success)?.data.orEmpty()
            }
        }
        return if (cache != null) {
            cache.getOrFetchQuery("q:$query:$limit", forceRefresh = forceRefresh, fetcher = fetcher)
        } else {
            fetcher()
        }
    }

    private fun buildForYouQueryPool(activeChip: String, selectedGenres: List<String>, topArtists: List<String>): List<String> {
        val pool = LinkedHashSet<String>()
        if (!activeChip.equals("All Music", ignoreCase = true)) {
            pool.addAll(MusicGenreCatalog.queriesForGenre(activeChip))
        } else {
            selectedGenres.forEach { g -> pool.addAll(MusicGenreCatalog.queriesForGenre(g)) }
        }
        topArtists.take(3).forEach { pool.add("$it songs") }
        if (activeChip.equals("All Music", ignoreCase = true)) {
            pool.addAll(
                listOf(
                    "new trending songs",
                    "viral hits playlist",
                    "popular music right now",
                    "global top tracks",
                    "late night chill songs",
                    "energetic workout hits",
                    "best indie electronic songs"
                )
            )
        } else {
            pool.add("$activeChip best tracks")
            pool.add("$activeChip playlist")
            pool.add("top $activeChip")
            pool.add("new $activeChip")
        }
        return pool.toList()
    }

    fun loadHomeFeed(forceRefresh: Boolean = true) {
        val state = _uiState.value
        if (!state.onlineEnabled) return
        val hasSeed = state.homeSeedTitle.isNotBlank() || state.homeSeedQuery.isNotBlank()
        if (!hasSeed) {
            // Search-first fresh homepage: stay empty until the user searches or plays a song
            _uiState.update {
                it.copy(
                    isLoadingHome = false,
                    isLoadingCharts = false,
                    errorMessage = null
                )
            }
            return
        }
        if (forceRefresh || state.familiarHomeTracks.isEmpty()) {
            if (forceRefresh) {
                val pSnap = personalizationStore.state.value
                refreshHistoryGenreRemixes(
                    historyTracks = pSnap.recentTracks + state.recentlyPlayedFromDb,
                    recordedGenreCounts = pSnap.genreCounts,
                    forceRefresh = true
                )
            }
            buildHomeFromSeed(
                title = state.homeSeedTitle.ifBlank { state.homeSeedQuery },
                artist = state.homeSeedArtist,
                query = state.homeSeedQuery,
                videoId = state.homeSeedVideoId,
                persist = false
            )
            return
        }
        val activeChip = state.activeGenreChip.ifBlank { "All Music" }
        if (!forceRefresh && homeLoadedOnce && state.feedPagination.items.isNotEmpty() && lastLoadedChipKey == activeChip) {
            return
        }
        homeLoadedOnce = true
        lastLoadedChipKey = activeChip
        homeJob?.cancel()
        forYouPaginationJob?.cancel()
        forYouConsecutiveEmptyPages = 0

        homeJob = viewModelScope.launch {
            val feedStartMs = SystemClock.elapsedRealtime()
            val pState = personalizationStore.state.value
            val tastePrefs = _uiState.value.tastePrefs
            val storedStarter = galaPreferStore?.state?.value?.selectedStarterGenres.orEmpty()
            val explicitGenres = tastePrefs.selectedGenres.toList()
                .ifEmpty { _uiState.value.selectedPreferenceGenres }
                .ifEmpty { _uiState.value.starterGenresSeeded }
                .ifEmpty { storedStarter }
            val topArtists = pState.topArtists(4)
            val cacheKey = if (activeChip.equals("All Music", ignoreCase = true)) {
                "all_${explicitGenres.sorted().joinToString("_").ifBlank { "global" }}"
            } else {
                "chip_$activeChip"
            }

            // 1. Instant startup / chip switch: display cached disk snapshot immediately while refreshing
            val cachedSnapshot = feedCache?.loadHomeSnapshot(cacheKey)
            if (cachedSnapshot != null && (_uiState.value.feedPagination.items.isEmpty() || !forceRefresh)) {
                val cachedTracks = RecommendationEngine.deduplicateTracks(cachedSnapshot.tracks)
                _uiState.update { cur ->
                    cur.copy(
                        trendingTracks = if (cur.trendingTracks.isEmpty()) cachedTracks.take(25) else cur.trendingTracks,
                        forYouTracks = cachedTracks,
                        quickPlayTracks = if (cur.quickPlayTracks.isEmpty()) cachedTracks.take(30) else cur.quickPlayTracks,
                        feedPagination = cur.feedPagination.copy(
                            items = cachedTracks,
                            isLoadingInitial = false,
                            errorMessage = null,
                            activeFilterLabel = activeChip
                        )
                    )
                }
                if (!forceRefresh && !cachedSnapshot.isExpired(FeedCacheManager.HOME_SNAPSHOT_STALE_MS)) {
                    PerformanceTracker.recordFeedLoad(SystemClock.elapsedRealtime() - feedStartMs)
                    return@launch
                }
            }

            // If offline, stay on cached content rather than endlessly retrying network requests
            if (offlineModeActive.get()) {
                _uiState.update { cur ->
                    cur.copy(
                        isLoadingHome = false,
                        feedPagination = cur.feedPagination.copy(
                            isLoadingInitial = false,
                            errorMessage = if (cur.feedPagination.items.isEmpty()) "Offline mode — showing cached music." else null
                        )
                    )
                }
                return@launch
            }

            _uiState.update { cur ->
                cur.copy(
                    isLoadingHome = cur.feedPagination.items.isEmpty(),
                    errorMessage = null,
                    feedPagination = cur.feedPagination.copy(
                        isLoadingInitial = cur.feedPagination.items.isEmpty(),
                        isLoadingMore = false,
                        errorMessage = null,
                        isEndReached = false,
                        activeFilterLabel = activeChip
                    )
                )
            }

            val queryPool = buildForYouQueryPool(activeChip, explicitGenres, topArtists)
            forYouQueryPool = queryPool
            val initialQueries = queryPool.take(3)
            val queryIndexAfterInitial = initialQueries.size

            // Fetch explicit selected genre queries + discovery query in parallel (deduped & cached)
            val primaryDeferreds = initialQueries.map { q ->
                async { fetchQueryCached(q, limit = 24, forceRefresh = forceRefresh) }
            }
            val discoveryQuery = when {
                explicitGenres.any { it.contains("phonk", ignoreCase = true) } -> "indie electronic chill hits"
                explicitGenres.isNotEmpty() -> "global viral songs"
                else -> "indie pop alternative hits"
            }
            val discoveryDeferred = async {
                fetchQueryCached(discoveryQuery, limit = 16, forceRefresh = forceRefresh)
            }
            val playlistsDeferred = async {
                val plQ = if (!activeChip.equals("All Music", ignoreCase = true)) "$activeChip mix playlist"
                else if (explicitGenres.isNotEmpty()) "${explicitGenres.first()} mix playlist"
                else "trending music playlist"
                runCatching { NewPipeService.searchSoundCloudPlaylists(plQ, limit = 10) }.getOrNull()
            }

            val primaryTracks = primaryDeferreds.flatMap { it.await() }
            val discoveryRaw = discoveryDeferred.await()
            val playlists = (playlistsDeferred.await() as? OnlineResult.Success)?.data.orEmpty()

            // 2. Score & rank using configurable 70 / 20 / 10 strategy
            val recStartMs = SystemClock.elapsedRealtime()
            val roomSignals = tasteHistoryRepo?.buildSignalsSnapshot(
                tastePrefs.copy(selectedGenres = explicitGenres.toSet())
            )
            val baseSignals = roomSignals ?: com.example.engine.taste.RecommendationSignals(
                selectedGenres = explicitGenres.toSet(),
                preferredSubgenres = tastePrefs.preferredSubgenres,
                preferredMoods = tastePrefs.preferredMoods,
                preferredLanguages = tastePrefs.preferredLanguages,
                excludedGenres = tastePrefs.excludedGenres,
                personalizationEnabled = tastePrefs.personalizationEnabled,
                favoriteArtists = topArtists.toSet(),
                weights = com.example.engine.taste.RecommendationWeights.fromPrefs(tastePrefs)
            )
            val signals = baseSignals.copy(
                excludedTrackKeys = baseSignals.excludedTrackKeys + pState.dislikedUrls.mapNotNull { url ->
                    RecommendationEngine.stableTrackKey(OnlineTrack("", "", url, 0L, "", OnlineService.YOUTUBE_MUSIC)).takeIf { it.isNotBlank() }
                },
                dislikedArtistCounts = pState.dislikedArtistCounts,
                skippedTrackUrls = pState.skippedUrls
            )
            val combinedCandidates = primaryTracks + discoveryRaw + pState.likedTracks.take(8)
            latestCachedPool = RecommendationEngine.deduplicateTracks(combinedCandidates)

            val rankedScored = RecommendationEngine.scoreAndRankBalanced(
                candidates = combinedCandidates,
                signals = signals,
                limit = 40,
                activeGenreFilter = activeChip.takeUnless { it.equals("All Music", ignoreCase = true) }
            )
            val forYouTracks = rankedScored.map { it.track }
            val discoveryTracks = rankedScored
                .filter { it.bucket == RecommendationBucket.DISCOVERY }
                .map { it.track }
                .ifEmpty { RecommendationEngine.deduplicateTracks(discoveryRaw).take(14) }

            // Track seen keys for infinite scroll deduplication (never recycles already-displayed items)
            forYouSeenKeys.clear()
            forYouSeenContentKeys.clear()
            forYouTracks.forEach { t ->
                forYouSeenKeys.add(RecommendationEngine.stableTrackKey(t))
                forYouSeenContentKeys.add(RecommendationEngine.normalizedContentKey(t))
            }

            // Cross-shelf dedup for Quick Play
            val quickPlayPool = RecommendationEngine.deduplicateTracks(
                pState.likedTracks.take(4) + forYouTracks + primaryTracks
            ).take(QUICK_PLAY_TARGET_COUNT)

            val quickPicks = enforceNoBackToBackArtist(
                RecommendationEngine.deduplicateTracks(primaryTracks).filterNot { t ->
                    RecommendationEngine.stableTrackKey(t) in forYouTracks.take(6).map { RecommendationEngine.stableTrackKey(it) }.toSet()
                },
                limit = 20
            )

            val madeForYouShelves = RecommendationEngine.buildMadeForYouMixes(
                allCandidates = latestCachedPool,
                selectedGenres = explicitGenres,
                likedTracks = pState.likedTracks,
                recentTracks = _uiState.value.recentlyPlayedFromDb.ifEmpty { pState.recentTracks },
                discoveryPool = discoveryRaw,
                excludedKeys = signals.excludedTrackKeys
            )
            val recMs = SystemClock.elapsedRealtime() - recStartMs
            PerformanceTracker.recordRecommendationGen(recMs)

            // Save disk snapshot for instant next cold launch (no stream URLs)
            if (forYouTracks.isNotEmpty()) {
                feedCache?.saveHomeSnapshot(cacheKey, forYouTracks)
            }

            val becauseLabel = explicitGenres.firstOrNull()
                ?: topArtists.firstOrNull()
                ?: "Your Vibe"

            val errorMsg = if (forYouTracks.isEmpty() && quickPlayPool.isEmpty()) {
                "Couldn't load recommendations right now. Check your connection and retry."
            } else null

            _uiState.update { cur ->
                cur.copy(
                    trendingTracks = forYouTracks.take(25),
                    forYouTracks = forYouTracks,
                    quickPicks = quickPicks,
                    quickPlayTracks = quickPlayPool,
                    madeForYouTracks = forYouTracks.take(20),
                    madeForYouSubtitle = if (explicitGenres.isNotEmpty()) {
                        "70% ${explicitGenres.take(2).joinToString(" & ")} · tuned to you"
                    } else {
                        "Fresh picks tuned to your listening"
                    },
                    becauseYouLikeTitle = "Because you like $becauseLabel",
                    becauseYouLikeTracks = quickPicks.take(18),
                    mixedForYouShelves = madeForYouShelves,
                    madeForYouShelves = madeForYouShelves,
                    discoveryMixTracks = discoveryTracks.take(16),
                    recommendedPlaylists = playlists,
                    isLoadingHome = false,
                    errorMessage = errorMsg,
                    feedPagination = FeedPaginationState(
                        items = forYouTracks,
                        pageIndex = 1,
                        queryIndex = queryIndexAfterInitial,
                        isLoadingInitial = false,
                        isLoadingMore = false,
                        errorMessage = errorMsg,
                        isEndReached = forYouTracks.isEmpty() || queryIndexAfterInitial >= queryPool.size,
                        activeFilterLabel = activeChip
                    )
                )
            }
            PerformanceTracker.recordFeedLoad(SystemClock.elapsedRealtime() - feedStartMs)
            warmPreloadTopTracks(forYouTracks)
            refreshDiscoveryDrawer(forceRefresh = forceRefresh)
            rebuildLibraryRelatedFromCache(pState.recentTracks, pState.topGenres(4))
            prepareQuickPlayPaging(
                topGenres = explicitGenres.ifEmpty { pState.topGenres(4) },
                topArtists = topArtists,
                skipped = pState.skippedUrls
            )
        }
    }

    /**
     * Real repository-level infinite scrolling pagination for the Home "For You" feed.
     * - Guards against simultaneous duplicate in-flight requests
     * - Deduplicates against already-displayed track keys (`yt:<id>` + normalized title|artist)
     * - Appends fresh tracks without rebuilding or scrolling back the existing list
     * - Reports real error + retry state and genuine end-of-results (never recycles old tracks)
     */
    fun loadMoreForYou(retry: Boolean = false) {
        val state = _uiState.value
        val page = state.feedPagination
        if (!state.onlineEnabled || offlineModeActive.get()) return
        if (page.isLoadingInitial || page.isLoadingMore || page.isEndReached) return
        if (page.errorMessage != null && !retry) return
        if (page.queryIndex >= forYouQueryPool.size) {
            _uiState.update {
                it.copy(feedPagination = it.feedPagination.copy(isEndReached = true, isLoadingMore = false))
            }
            return
        }

        val startIdx = page.queryIndex
        val endIdx = minOf(startIdx + 2, forYouQueryPool.size)
        val batchQueries = forYouQueryPool.subList(startIdx, endIdx)

        forYouPaginationJob?.cancel()
        forYouPaginationJob = viewModelScope.launch {
            val t0 = SystemClock.elapsedRealtime()
            _uiState.update {
                it.copy(
                    feedPagination = it.feedPagination.copy(
                        isLoadingMore = true,
                        errorMessage = null
                    )
                )
            }
            try {
                val fetched = batchQueries.map { q ->
                    async { fetchQueryCached(q, limit = 20, forceRefresh = false) }
                }.flatMap { it.await() }

                val prefs = _uiState.value.tastePrefs
                val explicitGenres = _uiState.value.selectedPreferenceGenres.toSet()
                val pNow = personalizationStore.state.value
                val basePageSignals = tasteHistoryRepo?.buildSignalsSnapshot(prefs.copy(selectedGenres = explicitGenres))
                    ?: com.example.engine.taste.RecommendationSignals(
                        selectedGenres = explicitGenres,
                        excludedGenres = prefs.excludedGenres,
                        personalizationEnabled = prefs.personalizationEnabled,
                        weights = com.example.engine.taste.RecommendationWeights.fromPrefs(prefs)
                    )
                val signals = basePageSignals.copy(
                    excludedTrackKeys = basePageSignals.excludedTrackKeys + pNow.dislikedUrls.mapNotNull { url ->
                        RecommendationEngine.stableTrackKey(OnlineTrack("", "", url, 0L, "", OnlineService.YOUTUBE_MUSIC)).takeIf { it.isNotBlank() }
                    },
                    dislikedArtistCounts = pNow.dislikedArtistCounts,
                    skippedTrackUrls = pNow.skippedUrls
                )

                val rankedFresh = RecommendationEngine.scoreAndRankBalanced(
                    candidates = fetched,
                    signals = signals,
                    limit = 20,
                    alreadySeenKeys = forYouSeenKeys,
                    alreadySeenContentKeys = forYouSeenContentKeys,
                    activeGenreFilter = _uiState.value.activeGenreChip.takeUnless {
                        it.equals("All Music", ignoreCase = true)
                    }
                ).map { it.track }

                rankedFresh.forEach { t ->
                    forYouSeenKeys.add(RecommendationEngine.stableTrackKey(t))
                    forYouSeenContentKeys.add(RecommendationEngine.normalizedContentKey(t))
                }

                if (rankedFresh.isEmpty()) {
                    forYouConsecutiveEmptyPages++
                } else {
                    forYouConsecutiveEmptyPages = 0
                }
                val exhausted = endIdx >= forYouQueryPool.size || forYouConsecutiveEmptyPages >= 3

                _uiState.update { cur ->
                    val appended = cur.feedPagination.items + rankedFresh
                    cur.copy(
                        forYouTracks = appended,
                        feedPagination = cur.feedPagination.copy(
                            items = appended,
                            pageIndex = cur.feedPagination.pageIndex + 1,
                            queryIndex = endIdx,
                            isLoadingMore = false,
                            errorMessage = null,
                            isEndReached = exhausted
                        )
                    )
                }
                PerformanceTracker.recordPagination(SystemClock.elapsedRealtime() - t0)
            } catch (ce: CancellationException) {
                _uiState.update {
                    it.copy(feedPagination = it.feedPagination.copy(isLoadingMore = false))
                }
                throw ce
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        feedPagination = it.feedPagination.copy(
                            isLoadingMore = false,
                            errorMessage = "Couldn't load more recommendations. Tap Retry."
                        )
                    )
                }
            }
        }
    }

    private fun deduplicateQuickPlayTracks(tracks: List<OnlineTrack>): List<OnlineTrack> {
        val seenUrls = LinkedHashSet<String>()
        val seenKeys = LinkedHashSet<String>()
        val out = ArrayList<OnlineTrack>(tracks.size)
        for (track in tracks) {
            val url = track.pageUrl.trim()
            if (url.isBlank() || url in seenUrls) continue
            val normTitle = track.title.lowercase().replace(NON_ALNUM_REGEX, " ").trim()
            val normArtist = track.artist.lowercase().replace(NON_ALNUM_REGEX, " ").trim()
            val key = "$normTitle|$normArtist"
            if (normTitle.isNotBlank() && key in seenKeys) continue
            seenUrls.add(url)
            if (normTitle.isNotBlank()) seenKeys.add(key)
            out.add(track)
        }
        return out
    }

    private fun prepareQuickPlayPaging(
        topGenres: List<String>,
        topArtists: List<String>,
        skipped: Set<String>
    ) {
        quickPlayTopUpJob?.cancel()
        val currentYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        quickPlayCandidateQueries = buildList {
            topArtists.forEach { add("$it popular songs") }
            topGenres.forEach { add("$it top hits") }
            addAll(
                listOf(
                    "top global songs $currentYear",
                    "viral pop hits playlist",
                    "indian trending songs",
                    "hip hop rap hits",
                    "electronic dance hits",
                    "rnb soul chill songs",
                    "indie rock favorites",
                    "phonk gym drive songs",
                    "lofi chill beats",
                    "latin reggaeton hits",
                    "bollywood romantic hits",
                    "punjabi viral hits",
                    "tamil telugu viral songs",
                    "kpop trending songs",
                    "classic rock anthems"
                )
            )
        }.distinct()
        quickPlayQueryIndex = 0
        quickPlaySkippedUrls = skipped
        quickPlayExhausted = _uiState.value.quickPlayTracks.size >= QUICK_PLAY_TARGET_COUNT
        _uiState.update { it.copy(isLoadingMoreQuickPlay = false) }
    }

    /**
     * Loads the next small batch of Quick Play tracks on demand when the user scrolls near
     * either edge of the carousel. When [prepend] is true, up to 5 new tracks are inserted
     * at the start so scrolling left also reveals fresh tracks seamlessly.
     */
    fun loadMoreQuickPlay(prepend: Boolean = false) {
        if (!_uiState.value.onlineEnabled || offlineModeActive.get()) return
        if (quickPlayExhausted || _uiState.value.isLoadingMoreQuickPlay) return
        if (quickPlayQueryIndex >= quickPlayCandidateQueries.size) {
            quickPlayExhausted = true
            return
        }
        val currentSize = _uiState.value.quickPlayTracks.size
        if (currentSize >= QUICK_PLAY_TARGET_COUNT) {
            quickPlayExhausted = true
            return
        }

        val endIdx = minOf(quickPlayQueryIndex + 2, quickPlayCandidateQueries.size)
        val batch = quickPlayCandidateQueries.subList(quickPlayQueryIndex, endIdx)
        quickPlayQueryIndex = endIdx

        quickPlayTopUpJob?.cancel()
        quickPlayTopUpJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMoreQuickPlay = true) }
            try {
                val fetched = batch.map { q ->
                    async {
                        val ytm = runCatching {
                            NewPipeService.fetchYouTubeMusicTrendingSongs(genreQuery = q, limit = 20)
                        }.getOrNull()
                        val ytmData = (ytm as? OnlineResult.Success)?.data.orEmpty()
                        if (ytmData.size >= 8) {
                            ytmData
                        } else {
                            val fallback = runCatching { NewPipeService.searchYouTubeMusic(q, limit = 20) }.getOrNull()
                            ytmData + (fallback as? OnlineResult.Success)?.data.orEmpty()
                        }
                    }
                }.flatMap { it.await() }

                val current = _uiState.value.quickPlayTracks
                val skipped = quickPlaySkippedUrls
                val existingUrls = current.map { it.pageUrl }.toHashSet()
                val existingKeys = current.map {
                    "${it.title.lowercase().replace(NON_ALNUM_REGEX, " ").trim()}|" +
                        it.artist.lowercase().replace(NON_ALNUM_REGEX, " ").trim()
                }.toHashSet()
                val freshOnly = deduplicateQuickPlayTracks(fetched).filter { t ->
                    if (t.pageUrl in skipped || t.pageUrl in existingUrls) return@filter false
                    val key = "${t.title.lowercase().replace(NON_ALNUM_REGEX, " ").trim()}|" +
                        t.artist.lowercase().replace(NON_ALNUM_REGEX, " ").trim()
                    key !in existingKeys
                }

                if (freshOnly.isNotEmpty()) {
                    val finalList = if (prepend) {
                        val toPrepend = freshOnly.take(QUICK_PLAY_LOAD_STEP)
                        (toPrepend + current).take(QUICK_PLAY_TARGET_COUNT)
                    } else {
                        val arrangedFresh = enforceNoBackToBackArtist(
                            freshOnly,
                            limit = (QUICK_PLAY_TARGET_COUNT - current.size).coerceAtLeast(0)
                        )
                        (current + arrangedFresh).take(QUICK_PLAY_TARGET_COUNT)
                    }
                    _uiState.update {
                        it.copy(
                            quickPlayTracks = finalList,
                            isLoadingMoreQuickPlay = false
                        )
                    }
                    if (finalList.size >= QUICK_PLAY_TARGET_COUNT) {
                        quickPlayExhausted = true
                    }
                } else {
                    _uiState.update { it.copy(isLoadingMoreQuickPlay = false) }
                    if (quickPlayQueryIndex >= quickPlayCandidateQueries.size) {
                        quickPlayExhausted = true
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                _uiState.update { it.copy(isLoadingMoreQuickPlay = false) }
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoadingMoreQuickPlay = false) }
            }
        }
    }

    private companion object {
        const val QUICK_PLAY_TARGET_COUNT = 200
        const val QUICK_PLAY_LOAD_STEP = 5
        val NON_ALNUM_REGEX = Regex("""[^a-z0-9]+""")
    }

    private fun refreshCharts(kind: SoundCloudChartKind, genre: SoundCloudGenre) {
        chartsJob?.cancel()
        chartsJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingCharts = true, errorMessage = null) }
            val skipped = personalizationStore.state.value.skippedUrls
            val currentYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
            val genreQuery = when {
                genre != SoundCloudGenre.ALL_MUSIC -> "${genre.label} trending songs"
                kind == SoundCloudChartKind.NEW_AND_HOT -> "new trending songs $currentYear"
                else -> ""
            }
            val ytmRes = NewPipeService.fetchYouTubeMusicTrendingSongs(
                genreQuery = genreQuery,
                limit = 35
            )
            if (ytmRes is OnlineResult.Success && ytmRes.data.isNotEmpty()) {
                val tracks = ytmRes.data.filterNot { it.pageUrl in skipped }
                _uiState.update {
                    it.copy(trendingTracks = tracks, isLoadingCharts = false)
                }
                return@launch
            }
            when (val res = NewPipeService.searchYouTubeMusic(genre.fallbackQuery, limit = 45)) {
                is OnlineResult.Success -> {
                    val tracks = res.data.filterNot { it.pageUrl in skipped }
                    _uiState.update {
                        it.copy(trendingTracks = tracks, isLoadingCharts = false)
                    }
                }
                is OnlineResult.Error -> {
                    AppDiagnostics.error("YTMusic", "Charts failed: ${res.message}", code = "CHARTS_ERR")
                    _uiState.update { it.copy(isLoadingCharts = false, errorMessage = res.message) }
                }
                is OnlineResult.Unavailable -> {
                    AppDiagnostics.warn("YTMusic", "Charts unavailable: ${res.message}", code = "CHARTS_UNAVAIL")
                    _uiState.update { it.copy(isLoadingCharts = false, errorMessage = res.message) }
                }
                is OnlineResult.RateLimited -> {
                    AppDiagnostics.warn("YTMusic", "Charts rate limited: ${res.message}", code = "HTTP_429")
                    _uiState.update { it.copy(isLoadingCharts = false, errorMessage = res.message) }
                }
                is OnlineResult.Disabled -> _uiState.update {
                    it.copy(isLoadingCharts = false, errorMessage = res.message)
                }
            }
        }
    }

    fun openPlaylist(playlist: OnlinePlaylist) {
        playlistJob?.cancel()
        playlistJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedPlaylist = playlist,
                    playlistTracks = emptyList(),
                    isLoadingPlaylist = true,
                    errorMessage = null
                )
            }
            when (val res = NewPipeService.fetchSoundCloudPlaylistTracks(playlist.pageUrl)) {
                is OnlineResult.Success -> _uiState.update {
                    it.copy(playlistTracks = res.data, isLoadingPlaylist = false)
                }
                is OnlineResult.Error -> {
                    AppDiagnostics.error("YTMusic", "Playlist load failed: ${res.message}", code = "PLAYLIST_ERR")
                    _uiState.update { it.copy(isLoadingPlaylist = false, errorMessage = res.message) }
                }
                is OnlineResult.Unavailable -> {
                    AppDiagnostics.warn("YTMusic", "Playlist unavailable: ${res.message}", code = "PLAYLIST_UNAVAIL")
                    _uiState.update { it.copy(isLoadingPlaylist = false, errorMessage = res.message) }
                }
                is OnlineResult.RateLimited -> {
                    AppDiagnostics.warn("YTMusic", "Playlist rate limited: ${res.message}", code = "HTTP_429")
                    _uiState.update { it.copy(isLoadingPlaylist = false, errorMessage = res.message) }
                }
                is OnlineResult.Disabled -> _uiState.update {
                    it.copy(isLoadingPlaylist = false, errorMessage = res.message)
                }
            }
        }
    }

    fun openMixShelf(shelf: OnlineMixShelf) {
        playlistJob?.cancel()
        val fakePlaylist = OnlinePlaylist(
            title = shelf.title,
            creator = "Gala Mix",
            pageUrl = shelf.id,
            thumbnailUrl = shelf.tracks.firstOrNull()?.thumbnailUrl.orEmpty(),
            trackCount = shelf.tracks.size.toLong()
        )
        _uiState.update {
            it.copy(
                selectedPlaylist = fakePlaylist,
                playlistTracks = shelf.tracks,
                isLoadingPlaylist = false,
                errorMessage = null
            )
        }
    }

    fun closePlaylist() {
        playlistJob?.cancel()
        _uiState.update {
            it.copy(selectedPlaylist = null, playlistTracks = emptyList(), isLoadingPlaylist = false)
        }
    }

    fun search() {
        val state = _uiState.value
        if (!state.onlineEnabled) return
        val q = state.query.trim()
        if (q.isBlank()) {
            _uiState.update {
                it.copy(searchResults = emptyList(), searchPlaylists = emptyList(), isSearching = false)
            }
            loadHomeIfNeeded()
            return
        }
        liveSearchJob?.cancel()
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(isSearching = true, errorMessage = null)
            }
            if (!q.startsWith("http", ignoreCase = true)) {
                personalizationStore.recordSearchQuery(q)
            }
            val isUrl = q.startsWith("http", ignoreCase = true)
            val tracksDeferred = async {
                if (isUrl) {
                    NewPipeService.search(q)
                } else {
                    val ytRes = NewPipeService.searchYouTubeMusic(q, limit = 30)
                    if (ytRes is OnlineResult.Success && ytRes.data.isNotEmpty()) {
                        ytRes
                    } else {
                        NewPipeService.search(q)
                    }
                }
            }
            val playlistsDeferred = async {
                if (isUrl) {
                    OnlineResult.Success(emptyList())
                } else {
                    NewPipeService.searchSoundCloudPlaylists(q, limit = 12)
                }
            }
            val result = tracksDeferred.await()
            val playlistResult = playlistsDeferred.await()
            val foundPlaylists = (playlistResult as? OnlineResult.Success)?.data.orEmpty()

            when (result) {
                is OnlineResult.Success -> {
                    _uiState.update {
                        it.copy(
                            searchResults = result.data,
                            searchPlaylists = foundPlaylists,
                            isSearching = false
                        )
                    }
                    if (!q.startsWith("http", ignoreCase = true)) {
                        learnGenreFromSearch(q, result.data)
                        val seedTrack = result.data.firstOrNull()
                        if (seedTrack != null) {
                            buildHomeFromSeed(
                                title = seedTrack.title,
                                artist = seedTrack.artist,
                                query = q,
                                videoId = seedTrack.resolvedVideoId.ifBlank {
                                    SnapWcMp4Extractor.extractYouTubeVideoId(seedTrack.pageUrl).orEmpty()
                                },
                                persist = true
                            )
                        }
                    }
                }
                is OnlineResult.Disabled -> _uiState.update {
                    it.copy(isSearching = false, searchPlaylists = foundPlaylists, errorMessage = result.message)
                }
                is OnlineResult.Unavailable -> _uiState.update {
                    it.copy(isSearching = false, searchPlaylists = foundPlaylists, errorMessage = result.message)
                }
                is OnlineResult.RateLimited -> _uiState.update {
                    it.copy(isSearching = false, searchPlaylists = foundPlaylists, errorMessage = result.message)
                }
                is OnlineResult.Error -> _uiState.update {
                    it.copy(isSearching = false, searchPlaylists = foundPlaylists, errorMessage = result.message)
                }
            }
        }
    }

    /**
     * Live online SoundCloud search for the Library screen (works across all Library tabs).
     * When [recordHistory] is true (user submitted the search), saves query and evolves genre history.
     */
    fun searchLibraryOnline(rawQuery: String, recordHistory: Boolean = false) {
        val q = rawQuery.trim()
        if (!_uiState.value.onlineEnabled || q.length < 2) {
            librarySearchJob?.cancel()
            _uiState.update { it.copy(librarySearchResults = emptyList(), isSearchingLibrary = false) }
            return
        }
        librarySearchJob?.cancel()
        librarySearchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearchingLibrary = true) }
            if (recordHistory && !q.startsWith("http", ignoreCase = true)) {
                personalizationStore.recordSearchQuery(q)
            }
            when (val res = NewPipeService.searchYouTubeMusic(q, limit = 30)) {
                is OnlineResult.Success -> {
                    _uiState.update {
                        it.copy(librarySearchResults = res.data.take(30), isSearchingLibrary = false)
                    }
                    if (recordHistory && !q.startsWith("http", ignoreCase = true)) {
                        learnGenreFromSearch(q, res.data)
                    }
                }
                else -> _uiState.update {
                    it.copy(librarySearchResults = emptyList(), isSearchingLibrary = false)
                }
            }
        }
    }

    private fun learnGenreFromSearch(query: String, results: List<OnlineTrack>) {
        val detectedFromQuery = detectStyleProfile(query, "")?.label
            ?: personalizationStore.inferGenreFromText(query).takeIf { it.isNotBlank() }

        val votes = LinkedHashMap<String, Int>()
        results.take(10).forEach { track ->
            val g = detectStyleProfile(track.title, track.artist, track.genre)?.label
                ?: personalizationStore.inferGenre(track).takeIf { it.isNotBlank() }
                ?: ""
            if (g.isNotBlank()) {
                votes[g] = (votes[g] ?: 0) + 1
            }
        }
        val dominant = detectedFromQuery ?: votes.maxByOrNull { it.value }?.key.orEmpty()
        if (dominant.isBlank()) return

        viewModelScope.launch {
            personalizationStore.recordSearchGenre(dominant, boost = 3)
            galaPreferStore?.recordPlayPreference(
                trackId = "search:${query.lowercase().take(120)}",
                genre = dominant,
                weightDelta = 1.5f
            )
            _uiState.update { state ->
                state.copy(
                    libraryRelatedGenreLabel = dominant,
                    madeForYouSubtitle = "Tuned to $dominant"
                )
            }
            // Develop recommendations around the newly searched genre
            val seedTrack = results.firstOrNull()
            if (seedTrack != null) {
                adaptHomeForPlayedTrack(
                    title = seedTrack.title,
                    artist = seedTrack.artist,
                    sourcePageUrl = seedTrack.pageUrl,
                    genreHint = dominant,
                    force = true
                )
            }
            loadLibraryGenreRelated(forceRefresh = true)
        }
    }

    fun toggleLike(track: OnlineTrack) {
        viewModelScope.launch {
            val nowLiked = personalizationStore.toggleLike(track)
            galaPreferStore?.setTrackLiked("sc:${track.pageUrl}", nowLiked)
            tasteHistoryRepo?.recordTrackEvent(
                track = track,
                eventType = if (nowLiked) {
                    com.example.data.repository.TasteHistoryRepository.EVENT_FAVORITED
                } else {
                    com.example.data.repository.TasteHistoryRepository.EVENT_UNFAVORITED
                },
                historyPaused = false
            )
            if (nowLiked) {
                adaptHomeForPlayedTrack(track.title, track.artist, track.pageUrl, track.genre, force = false)
            }
        }
    }

    fun toggleLikeForStream(stream: ResolvedAudioStream) {
        val track = OnlineTrack(
            title = stream.title,
            artist = stream.artist,
            pageUrl = stream.sourcePageUrl.ifBlank { stream.streamUrl },
            durationSeconds = stream.durationSeconds,
            thumbnailUrl = stream.thumbnailUrl,
            service = OnlineService.SOUNDCLOUD,
            viewCount = stream.viewCount,
            genre = stream.genre
        )
        toggleLike(track)
    }

    fun isUrlLiked(url: String?): Boolean = !url.isNullOrBlank() && url in _uiState.value.likedUrls

    /**
     * Resolves a SoundCloud track for playback.
     * When [keepExistingQueue] is true (tapping a track already in Up Next),
     * the highlight shifts immediately and the Up Next list stays completely intact!
     */
    fun resolveForPlayback(
        track: OnlineTrack,
        keepExistingQueue: Boolean = false,
        fromAsQueue: Boolean = false,
        asStableKey: String? = null,
        refreshYtQueueFromEngine: Boolean = false,
        onAutoAdvanceFailure: (() -> Unit)? = null,
        onReady: (ResolvedAudioStream) -> Unit
    ) {
        if (!_uiState.value.onlineEnabled || offlineModeActive.get()) return
        if (refreshYtQueueFromEngine) {
            requestOneTimeYtQueueRefresh(track)
        }
        // Instant playback if this track is preloaded in the currently selected mode (Audio vs Video)!
        val cachedStream = getValidPreloadedStream(track.pageUrl)?.takeIf { it.hasVideo == preferVideoMode }
        if (cachedStream != null) {
            val isYtMusicTrack = NewPipeService.isYouTubeUrl(track.pageUrl)
            val enrichedGenre = track.genre.ifBlank { cachedStream.genre }.ifBlank { _uiState.value.selectedGenre.label }
            resolveJob?.cancel()
            if (track.pageUrl.isNotBlank()) sessionPlayedUrls.add(track.pageUrl)
            viewModelScope.launch {
                personalizationStore.recordPlay(
                    track.copy(
                        thumbnailUrl = track.thumbnailUrl.ifBlank { cachedStream.thumbnailUrl },
                        viewCount = if (track.viewCount > 0L) track.viewCount else cachedStream.viewCount,
                        genre = track.genre.ifBlank { cachedStream.genre }
                    ),
                    genreHint = _uiState.value.selectedGenre.label
                )
                galaPreferStore?.recordPlayPreference(
                    trackId = "yt:${track.pageUrl.ifBlank { cachedStream.streamUrl }}",
                    genre = enrichedGenre,
                    artist = cachedStream.artist,
                    weightDelta = 1.2f
                )
                tasteHistoryRepo?.recordTrackEvent(
                    track = track.copy(
                        thumbnailUrl = track.thumbnailUrl.ifBlank { cachedStream.thumbnailUrl },
                        genre = enrichedGenre
                    ),
                    eventType = com.example.data.repository.TasteHistoryRepository.EVENT_STARTED,
                    genreHint = enrichedGenre,
                    historyPaused = _uiState.value.tastePrefs.historyPaused
                )
            }
            adaptHomeForPlayedTrack(
                title = cachedStream.title,
                artist = cachedStream.artist,
                sourcePageUrl = cachedStream.sourcePageUrl,
                genreHint = enrichedGenre
            )
            _uiState.update { it.copy(isResolvingStream = false, resolvingPageUrl = null, errorMessage = null) }
            if (fromAsQueue) {
                _asQueueState.update {
                    it.copy(
                        activeTrackKey = asStableKey ?: it.activeTrackKey,
                        resolvingTrackKey = null,
                        errorMessage = null
                    )
                }
            } else {
                _upNextState.update {
                    val inCurrentQueue = it.tracks.any { t -> t.pageUrl == track.pageUrl }
                    it.copy(
                        activePageUrl = if (keepExistingQueue || inCurrentQueue) track.pageUrl else null,
                        resolvingPageUrl = null,
                        errorMessage = null,
                        fallbackMessage = when {
                            cachedStream.isFallback && isYtMusicTrack -> "Audio mode · YT Music"
                            cachedStream.isFallback -> "Playing YT Music audio"
                            else -> null
                        }
                    )
                }
            }
            if (offlineModeActive.get()) return
            onReady(cachedStream)
            preWarmVideoStreamFor(track, cachedStream)
            if (fromAsQueue) {
                schedulePreResolveNextThreeAs()
            } else {
                schedulePreloadNextFive(track.pageUrl)
            }
            return
        }

        resolveJob?.cancel()
        resolveJob = viewModelScope.launch {
            _uiState.update {
                it.copy(isResolvingStream = true, resolvingPageUrl = track.pageUrl, errorMessage = null)
            }
            val isYtMusicTrack = NewPipeService.isYouTubeUrl(track.pageUrl)
            if (fromAsQueue) {
                _asQueueState.update {
                    it.copy(
                        activeTrackKey = asStableKey ?: it.activeTrackKey,
                        resolvingTrackKey = asStableKey ?: it.resolvingTrackKey,
                        errorMessage = null
                    )
                }
            } else {
                _upNextState.update {
                    it.copy(
                        activePageUrl = if (keepExistingQueue) track.pageUrl else it.activePageUrl,
                        resolvingPageUrl = track.pageUrl,
                        errorMessage = null,
                        fallbackMessage = if (isYtMusicTrack) "Opening YouTube player…" else null
                    )
                }
            }
            when (
                val result = NewPipeService.resolveWithSoundCloudFallback(
                    track = track,
                    context = getApplication(),
                    forceAudioFallback = !preferVideoMode,
                    videoQuality = activeVideoQuality,
                    audioQuality = activeAudioQuality
                )
            ) {
                is OnlineResult.Success -> {
                    if (offlineModeActive.get()) {
                        _uiState.update { it.copy(isResolvingStream = false, resolvingPageUrl = null) }
                        return@launch
                    }
                    val stream = result.data
                    if (track.pageUrl.isNotBlank() && !stream.isYouTubeIframe) {
                        preloadedStreams[track.pageUrl] = PreloadedStreamEntry(stream, System.currentTimeMillis())
                    }
                    val enrichedGenre = track.genre.ifBlank { stream.genre }.ifBlank { _uiState.value.selectedGenre.label }
                    personalizationStore.recordPlay(
                        track.copy(
                            thumbnailUrl = track.thumbnailUrl.ifBlank { stream.thumbnailUrl },
                            viewCount = if (track.viewCount > 0L) track.viewCount else stream.viewCount,
                            genre = track.genre.ifBlank { stream.genre }
                        ),
                        genreHint = _uiState.value.selectedGenre.label
                    )
                    if (track.pageUrl.isNotBlank()) {
                        sessionPlayedUrls.add(track.pageUrl)
                    }
                    galaPreferStore?.recordPlayPreference(
                        trackId = "yt:${track.pageUrl.ifBlank { stream.streamUrl }}",
                        genre = enrichedGenre,
                        artist = stream.artist,
                        weightDelta = 1.2f
                    )
                    tasteHistoryRepo?.recordTrackEvent(
                        track = track.copy(
                            thumbnailUrl = track.thumbnailUrl.ifBlank { stream.thumbnailUrl },
                            genre = enrichedGenre
                        ),
                        eventType = com.example.data.repository.TasteHistoryRepository.EVENT_STARTED,
                        genreHint = enrichedGenre,
                        historyPaused = _uiState.value.tastePrefs.historyPaused
                    )
                    adaptHomeForPlayedTrack(
                        title = stream.title,
                        artist = stream.artist,
                        sourcePageUrl = stream.sourcePageUrl,
                        genreHint = enrichedGenre
                    )
                    _uiState.update { it.copy(isResolvingStream = false, resolvingPageUrl = null) }
                    if (fromAsQueue) {
                        _asQueueState.update {
                            it.copy(
                                activeTrackKey = asStableKey ?: it.activeTrackKey,
                                resolvingTrackKey = null
                            )
                        }
                    } else {
                        _upNextState.update {
                            val inCurrentQueue = it.tracks.any { t -> t.pageUrl == track.pageUrl }
                            it.copy(
                                activePageUrl = if (keepExistingQueue || inCurrentQueue) track.pageUrl else null,
                                resolvingPageUrl = null,
                                fallbackMessage = when {
                                    stream.isFallback && isYtMusicTrack -> "Audio mode · YT Music"
                                    stream.isFallback -> "Playing YT Music audio"
                                    else -> null
                                }
                            )
                        }
                    }
                    if (offlineModeActive.get()) return@launch
                    onReady(stream)
                    preWarmVideoStreamFor(track, stream)
                    if (fromAsQueue) {
                        schedulePreResolveNextThreeAs()
                    } else {
                        schedulePreloadNextFive(track.pageUrl)
                    }
                }
                is OnlineResult.Disabled -> handleResolveFailure(result.message, fromAsQueue)
                is OnlineResult.Unavailable -> handleResolveFailure(result.message, fromAsQueue, onAutoAdvanceFailure)
                is OnlineResult.RateLimited -> handleResolveFailure(result.message, fromAsQueue)
                is OnlineResult.Error -> handleResolveFailure(result.message, fromAsQueue, onAutoAdvanceFailure)
            }
        }
    }

    private fun handleResolveFailure(
        message: String,
        fromAsQueue: Boolean = false,
        onAutoAdvanceFailure: (() -> Unit)? = null
    ) {
        AppDiagnostics.error("YTMusic", "Stream resolve failed: $message", code = "RESOLVE_ERR")
        _uiState.update {
            it.copy(isResolvingStream = false, resolvingPageUrl = null, errorMessage = message)
        }
        if (fromAsQueue) {
            _asQueueState.update {
                it.copy(resolvingTrackKey = null, errorMessage = message)
            }
        } else {
            _upNextState.update {
                it.copy(resolvingPageUrl = null, errorMessage = message)
            }
        }
        if (onAutoAdvanceFailure != null) {
            onAutoAdvanceFailure()
        }
    }

    /**
     * Switches a YouTube IFrame stream seamlessly to a SoundCloud audio stream (used both when the
     * user toggles **Audio** mode and when the YouTube embed fires an error such as 101/150/153).
     * Serves immediately from [preloadedAudioFallbacks] when available.
     */
    fun fallbackToSoundCloudAudio(
        stream: ResolvedAudioStream,
        positionMs: Long = 0L,
        reasonLabel: String = "Audio mode · YT Music",
        positionProvider: (() -> Long)? = null,
        onReady: (ResolvedAudioStream, Long) -> Unit
    ) {
        if (!_uiState.value.onlineEnabled || offlineModeActive.get()) {
            handleResolveFailure("Online features are disabled.")
            return
        }
        // Switching to Audio (by user or player fallback) stays sticky until user explicitly picks Video.
        preferVideoMode = false
        val cachedAudio = getValidPreloadedAudioFallback(stream.sourcePageUrl)
        if (cachedAudio != null) {
            val livePos = (positionProvider?.invoke() ?: positionMs).coerceAtLeast(0L)
            _uiState.update {
                it.copy(
                    isResolvingStream = false,
                    isSwitchingVideoMode = false,
                    resolvingPageUrl = null,
                    errorMessage = null
                )
            }
            _upNextState.update { it.copy(fallbackMessage = reasonLabel) }
            if (!offlineModeActive.get()) onReady(cachedAudio, livePos)
            return
        }
        reResolveExpiredStream(
            stream = stream,
            positionMs = positionMs,
            forceAudio = true,
            reasonLabel = reasonLabel,
            positionProvider = positionProvider,
            onReady = onReady
        )
    }

    /**
     * Re-resolves an expired signed SoundCloud stream URL (HTTP 401/403/410) or falls back from a
     * YouTube video stream to SoundCloud audio so playback resumes smoothly at [positionMs].
     */
    fun reResolveExpiredStream(
        stream: ResolvedAudioStream,
        positionMs: Long,
        forceAudio: Boolean = false,
        reasonLabel: String = "Audio mode · YT Music",
        positionProvider: (() -> Long)? = null,
        onReady: (ResolvedAudioStream, Long) -> Unit
    ) {
        if (!_uiState.value.onlineEnabled || offlineModeActive.get()) {
            handleResolveFailure("Online features are disabled.")
            return
        }
        resolveJob?.cancel()
        resolveJob = viewModelScope.launch {
            _uiState.update { it.copy(isResolvingStream = true, isSwitchingVideoMode = forceAudio, errorMessage = null) }
            val isYtBacked = NewPipeService.isYouTubeUrl(stream.sourcePageUrl) || stream.youtubeVideoId.isNotBlank()
            if (!isYtBacked) {
                NewPipeService.resetSoundCloudClientId()
            }
            val shouldForceAudio = forceAudio || stream.hasVideo || stream.isYouTubeIframe || !preferVideoMode
            if (shouldForceAudio) {
                preferVideoMode = false
            }
            if (stream.sourcePageUrl.isNotBlank()) {
                preloadedStreams.remove(stream.sourcePageUrl)
                if (!forceAudio) preloadedAudioFallbacks.remove(stream.sourcePageUrl)
            }
            val retryTrack = OnlineTrack(
                title = stream.title,
                artist = stream.artist,
                pageUrl = stream.sourcePageUrl,
                durationSeconds = stream.durationSeconds,
                thumbnailUrl = stream.thumbnailUrl,
                service = if (isYtBacked) OnlineService.YOUTUBE_MUSIC else OnlineService.SOUNDCLOUD,
                viewCount = stream.viewCount,
                genre = stream.genre,
                resolvedVideoId = stream.youtubeVideoId
            )
            when (
                val result = NewPipeService.resolveWithSoundCloudFallback(
                    track = retryTrack,
                    context = getApplication(),
                    forceAudioFallback = shouldForceAudio,
                    videoQuality = activeVideoQuality,
                    audioQuality = activeAudioQuality
                )
            ) {
                is OnlineResult.Success -> {
                    if (offlineModeActive.get()) {
                        _uiState.update { it.copy(isResolvingStream = false, isSwitchingVideoMode = false, resolvingPageUrl = null) }
                        return@launch
                    }
                    val recovered = result.data
                    val livePos = (positionProvider?.invoke() ?: positionMs).coerceAtLeast(0L)
                    if (stream.sourcePageUrl.isNotBlank()) {
                        if (shouldForceAudio && NewPipeService.isYouTubeUrl(stream.sourcePageUrl)) {
                            preloadedAudioFallbacks[stream.sourcePageUrl] = PreloadedStreamEntry(recovered, System.currentTimeMillis())
                        } else {
                            preloadedStreams[stream.sourcePageUrl] = PreloadedStreamEntry(recovered, System.currentTimeMillis())
                        }
                    }
                    AppDiagnostics.info(
                        "Player",
                        if (shouldForceAudio) {
                            "Switched to YT Music audio for '${stream.title}' (resuming at ${livePos}ms)"
                        } else {
                            "Recovered stream URL for '${stream.title}' (resuming at ${livePos}ms)"
                        },
                        code = "RECOVER_OK"
                    )
                    _uiState.update { it.copy(isResolvingStream = false, isSwitchingVideoMode = false, resolvingPageUrl = null) }
                    _upNextState.update {
                        it.copy(
                            fallbackMessage = if (shouldForceAudio) reasonLabel else it.fallbackMessage
                        )
                    }
                    if (!offlineModeActive.get()) onReady(recovered, livePos)
                }
                is OnlineResult.Disabled -> {
                    _uiState.update { it.copy(isSwitchingVideoMode = false) }
                    handleResolveFailure(result.message)
                }
                is OnlineResult.Unavailable -> {
                    _uiState.update { it.copy(isSwitchingVideoMode = false) }
                    handleResolveFailure(result.message)
                }
                is OnlineResult.RateLimited -> {
                    _uiState.update { it.copy(isSwitchingVideoMode = false) }
                    handleResolveFailure(result.message)
                }
                is OnlineResult.Error -> {
                    _uiState.update { it.copy(isSwitchingVideoMode = false) }
                    handleResolveFailure(result.message)
                }
            }
        }
    }

    /**
     * Switches a YouTube-backed stream from Audio mode back to Video mode at live position,
     * serving immediately from [preloadedVideoStreams] when pre-warmed and otherwise keeping
     * current audio playing cleanly until the resolved video stream is ready.
     */
    fun switchToVideoMode(
        stream: ResolvedAudioStream,
        positionMs: Long,
        positionProvider: (() -> Long)? = null,
        onReady: (ResolvedAudioStream, Long) -> Unit
    ) {
        if (!_uiState.value.onlineEnabled || offlineModeActive.get()) return
        val ytId = stream.youtubeVideoId.ifBlank {
            SnapWcMp4Extractor.extractYouTubeVideoId(stream.sourcePageUrl).orEmpty()
        }
        if (ytId.isBlank()) return
        preferVideoMode = true
        val pageUrl = stream.sourcePageUrl.ifBlank { "https://music.youtube.com/watch?v=$ytId" }

        // Instant switch if video stream was silently pre-warmed while Audio played!
        val cachedVideo = getValidPreloadedVideoStream(pageUrl)
            ?: getValidPreloadedVideoStream(stream.sourcePageUrl)
        if (cachedVideo != null && cachedVideo.hasVideo) {
            val livePos = (positionProvider?.invoke() ?: positionMs).coerceAtLeast(0L)
            _uiState.update {
                it.copy(
                    isResolvingStream = false,
                    isSwitchingVideoMode = false,
                    resolvingPageUrl = null,
                    errorMessage = null
                )
            }
            onReady(cachedVideo, livePos)
            return
        }

        resolveJob?.cancel()
        resolveJob = viewModelScope.launch {
            _uiState.update { it.copy(isResolvingStream = true, isSwitchingVideoMode = true, errorMessage = null) }
            val track = OnlineTrack(
                title = stream.title,
                artist = stream.artist,
                pageUrl = pageUrl,
                durationSeconds = stream.durationSeconds,
                thumbnailUrl = stream.thumbnailUrl,
                service = OnlineService.YOUTUBE_MUSIC,
                viewCount = stream.viewCount,
                genre = stream.genre,
                resolvedVideoId = ytId
            )
            when (
                val result = NewPipeService.resolveWithSoundCloudFallback(
                    track = track,
                    context = getApplication(),
                    forceAudioFallback = false,
                    videoQuality = activeVideoQuality,
                    audioQuality = activeAudioQuality
                )
            ) {
                is OnlineResult.Success -> {
                    if (offlineModeActive.get()) {
                        _uiState.update { it.copy(isResolvingStream = false, isSwitchingVideoMode = false, resolvingPageUrl = null) }
                        return@launch
                    }
                    val resolved = result.data
                    val livePos = (positionProvider?.invoke() ?: positionMs).coerceAtLeast(0L)
                    if (!resolved.hasVideo) {
                        // No YouTube video found — stay sticky in YT Music audio mode until user explicitly taps Video again
                        preferVideoMode = false
                        _upNextState.update {
                            it.copy(fallbackMessage = "No YT video found · playing YT Music audio")
                        }
                    } else {
                        preloadedVideoStreams[pageUrl] = PreloadedStreamEntry(resolved, System.currentTimeMillis())
                        if (!resolved.isYouTubeIframe) {
                            preloadedStreams[pageUrl] = PreloadedStreamEntry(resolved, System.currentTimeMillis())
                        }
                    }
                    _uiState.update { it.copy(isResolvingStream = false, isSwitchingVideoMode = false, resolvingPageUrl = null, errorMessage = null) }
                    onReady(resolved, livePos)
                }
                is OnlineResult.Disabled -> {
                    preferVideoMode = false
                    _uiState.update { it.copy(isSwitchingVideoMode = false) }
                    handleResolveFailure(result.message)
                }
                is OnlineResult.Unavailable -> {
                    preferVideoMode = false
                    _uiState.update { it.copy(isSwitchingVideoMode = false) }
                    handleResolveFailure(result.message)
                }
                is OnlineResult.RateLimited -> {
                    preferVideoMode = false
                    _uiState.update { it.copy(isSwitchingVideoMode = false) }
                    handleResolveFailure(result.message)
                }
                is OnlineResult.Error -> {
                    preferVideoMode = false
                    _uiState.update { it.copy(isSwitchingVideoMode = false) }
                    handleResolveFailure(result.message)
                }
            }
        }
    }

    /**
     * Loads SoundCloud Up Next queue for a new seed track.
     * IMPORTANT: If the song is ALREADY inside the current queue (e.g. user tapped next/prev
     * or picked another song in the drawer), the queue list stays untouched — only the active
     * highlight updates!
     */
    fun loadUpNextForSong(
        title: String,
        artist: String,
        sourcePageUrl: String = "",
        filter: UpNextFilter = _upNextState.value.activeFilter,
        forceRefresh: Boolean = false,
        genreHint: String = ""
    ) {
        if (!NewPipeConfig.ONLINE_ENABLED) return
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        if (cleanTitle.isBlank()) return

        // When navigating inside the AS (Chosic) queue, keep the YT queue completely untouched
        if (!forceRefresh && _activeQueueSource.value == QueueSource.AS && sourcePageUrl.isNotBlank()) {
            val ytId = SnapWcMp4Extractor.extractYouTubeVideoId(sourcePageUrl)
            val asMatch = if (!ytId.isNullOrBlank()) {
                _asQueueState.value.tracks.firstOrNull { it.resolvedVideoId == ytId }
            } else {
                _asQueueState.value.tracks.firstOrNull { it.pageUrl == sourcePageUrl }
            }
            if (asMatch != null) {
                if (_asQueueState.value.activeTrackKey != asMatch.pageUrl) {
                    _asQueueState.update { it.copy(activeTrackKey = asMatch.pageUrl) }
                }
                schedulePreResolveNextThreeAs()
                return
            }
        }

        val current = _upNextState.value

        // Keep queue list identical ONLY when navigating between tracks actually inside the current queue
        if (!forceRefresh && current.tracks.isNotEmpty() && current.activeFilter == filter) {
            val matchInQueue = if (sourcePageUrl.isNotBlank()) {
                current.tracks.firstOrNull { it.pageUrl == sourcePageUrl }
            } else {
                null
            }
            if (matchInQueue != null) {
                if (current.activePageUrl != matchInQueue.pageUrl) {
                    _upNextState.update { it.copy(activePageUrl = matchInQueue.pageUrl) }
                }
                return
            }
        }

        val cleanedSeedTitle = cleanTitle.substringBefore("|").trim().ifBlank { cleanTitle }
        val key = "${cleanedSeedTitle.lowercase()}|${cleanArtist.lowercase()}|${sourcePageUrl.lowercase()}"
        val seedVideoId = SnapWcMp4Extractor.extractYouTubeVideoId(sourcePageUrl).orEmpty()
        if (!forceRefresh && current.activeFilter == filter &&
            (current.tracks.isNotEmpty() || current.isLoadingInitial) &&
            (current.seedKey == key || (seedVideoId.isNotBlank() && current.seedVideoId == seedVideoId))
        ) {
            return
        }

        val matchedGenre = genreHint.ifBlank {
            _uiState.value.recentTracks.firstOrNull { it.pageUrl == sourcePageUrl && sourcePageUrl.isNotBlank() }?.genre.orEmpty()
        }
        val style = detectStyleProfile(cleanedSeedTitle, cleanArtist, matchedGenre)
        val query = buildFilterQuery(cleanedSeedTitle, cleanArtist, filter, matchedGenre)
        activeStyleProfile = style
        lastQueryUsed = query
        loadMoreVariantIndex = 0
        upNextJob?.cancel()
        loadMoreJob?.cancel()
        upNextJob = viewModelScope.launch {
            _upNextState.update {
                val resetting = forceRefresh || it.seedKey != key || it.activeFilter != filter
                it.copy(
                    seedKey = key,
                    seedTitle = cleanTitle,
                    seedArtist = cleanArtist,
                    seedPageUrl = sourcePageUrl,
                    seedVideoId = seedVideoId.ifBlank { if (it.seedKey == key) it.seedVideoId else "" },
                    activeFilter = filter,
                    radioChips = if (it.seedKey != key) emptyList() else it.radioChips,
                    selectedRadioChipLabel = if (resetting) null else it.selectedRadioChipLabel,
                    tracks = if (resetting) emptyList() else it.tracks,
                    nextPage = null,
                    isLoadingInitial = true,
                    isLoadingMore = false,
                    errorMessage = null
                )
            }
            val skipped = personalizationStore.state.value.skippedUrls
            val seedDurationSec = _uiState.value.recentTracks
                .firstOrNull { it.pageUrl == sourcePageUrl && sourcePageUrl.isNotBlank() }
                ?.durationSeconds ?: 0L

            val ytmCollected = mutableListOf<OnlineTrack>()
            var ytmChips: List<YtMusicRadioChip> = emptyList()
            var resolvedSeedVideoId = seedVideoId
            val searchCollected = mutableListOf<OnlineTrack>()
            val relatedCollected = mutableListOf<OnlineTrack>()
            var firstFailure: OnlineResult<*>? = null

            // Primary recommendation engine: pull YouTube Music's real Radio/Up Next queue directly by videoId
            val ytmDeferred = async {
                NewPipeService.fetchYouTubeMusicRadioQueue(
                    title = cleanedSeedTitle,
                    artist = cleanArtist,
                    seedVideoId = seedVideoId,
                    excludeSeedTitle = cleanedSeedTitle,
                    limit = 80
                )
            }

            if (style != null) {
                val moodSuffix = when (filter) {
                    UpNextFilter.PARTY -> " party"
                    UpNextFilter.WORKOUT -> " gym workout"
                    UpNextFilter.CHILL -> " chill"
                    UpNextFilter.FAMILIAR -> " hits"
                }
                val styleQueries = (listOf(query) + style.searchQueries.map { "$it$moodSuffix".trim() })
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .take(2)

                val searchDeferreds = styleQueries.map { q -> async { NewPipeService.search(q) } }

                (ytmDeferred.await() as? OnlineResult.Success)?.let { res ->
                    ytmCollected += res.data.tracks
                    ytmChips = res.data.chips
                    if (res.data.seedVideoId.isNotBlank()) resolvedSeedVideoId = res.data.seedVideoId
                }
                searchDeferreds.forEach { d ->
                    when (val res = d.await()) {
                        is OnlineResult.Success -> searchCollected += res.data
                        else -> if (firstFailure == null) firstFailure = res
                    }
                }
            } else {
                val scSearchDeferred = async { NewPipeService.search(query) }
                val relDeferred = if (NewPipeService.isSoundCloudUrl(sourcePageUrl) &&
                    filter == UpNextFilter.FAMILIAR
                ) {
                    async {
                        NewPipeService.fetchSoundCloudRelatedTracks(
                            trackPageUrl = sourcePageUrl,
                            excludeSeedTitle = cleanTitle,
                            limit = 30
                        )
                    }
                } else null

                (ytmDeferred.await() as? OnlineResult.Success)?.let { res ->
                    ytmCollected += res.data.tracks
                    ytmChips = res.data.chips
                    if (res.data.seedVideoId.isNotBlank()) resolvedSeedVideoId = res.data.seedVideoId
                }
                when (val res = scSearchDeferred.await()) {
                    is OnlineResult.Success -> searchCollected += res.data
                    else -> if (firstFailure == null) firstFailure = res
                }
                (relDeferred?.await() as? OnlineResult.Success)?.let { relatedCollected += it.data }
            }

            if (ytmCollected.isEmpty() && searchCollected.isEmpty() && relatedCollected.isEmpty()) {
                val fail = firstFailure
                if (fail != null) {
                    val msg = when (fail) {
                        is OnlineResult.Disabled -> fail.message
                        is OnlineResult.Unavailable -> {
                            AppDiagnostics.warn("UpNext", "Up Next unavailable: ${fail.message}", code = "UPNEXT_UNAVAIL")
                            fail.message
                        }
                        is OnlineResult.RateLimited -> {
                            AppDiagnostics.warn("UpNext", "Up Next rate limited: ${fail.message}", code = "HTTP_429")
                            _uiState.update { st -> st.copy(errorMessage = fail.message) }
                            fail.message
                        }
                        is OnlineResult.Error -> {
                            AppDiagnostics.error("UpNext", "Up Next failed: ${fail.message}", code = "UPNEXT_ERR")
                            fail.message
                        }
                        else -> "No recommendations found."
                    }
                    _upNextState.update { it.copy(isLoadingInitial = false, errorMessage = msg) }
                    return@launch
                }
            }

            val rawCached = _uiState.value.quickPicks + _uiState.value.trendingTracks
            val cachedBackup = if (style != null) {
                rawCached.filter { matchesStyle(it, style) }
            } else if (ytmCollected.size + searchCollected.size + relatedCollected.size < 25) {
                rawCached
            } else {
                emptyList()
            }

            val scPool = NewPipeService.deduplicateTracks(searchCollected + relatedCollected + cachedBackup, excludeSeedTitle = cleanTitle)
                .filterNot { it.pageUrl in skipped || (it.pageUrl != sourcePageUrl && it.pageUrl in sessionPlayedUrls) }
            val scRanked = if (style != null) {
                rankAndFilterByStyle(
                    candidates = scPool,
                    style = style,
                    seedDurationSec = seedDurationSec,
                    minStrictCount = 8
                )
            } else scPool

            val ytmFiltered = NewPipeService.deduplicateTracks(ytmCollected, excludeSeedTitle = cleanTitle)
                .filterNot { it.pageUrl in skipped || (it.pageUrl != sourcePageUrl && it.pageUrl in sessionPlayedUrls) }

            val cleaned = if (ytmFiltered.isNotEmpty()) {
                ytmFiltered.take(100)
            } else {
                enforceNoBackToBackArtist(
                    scRanked,
                    initialLastArtist = cleanArtist,
                    limit = 40
                )
            }
            _upNextState.update {
                it.copy(
                    seedVideoId = resolvedSeedVideoId.ifBlank { it.seedVideoId },
                    radioChips = if (ytmChips.isNotEmpty()) ytmChips else it.radioChips,
                    tracks = cleaned,
                    nextPage = null,
                    isLoadingInitial = false,
                    errorMessage = if (cleaned.isEmpty()) "No YouTube Music suggestions found." else null
                )
            }
            schedulePreloadNextFive(_upNextState.value.activePageUrl)
        }
    }

    fun selectYtRadioChip(chip: YtMusicRadioChip) {
        val current = _upNextState.value
        val targetVideoId = chip.videoId.ifBlank { current.seedVideoId }
        if (targetVideoId.isBlank() && current.seedTitle.isBlank()) return

        upNextJob?.cancel()
        loadMoreJob?.cancel()
        upNextJob = viewModelScope.launch {
            _upNextState.update {
                it.copy(
                    selectedRadioChipLabel = chip.label,
                    isLoadingInitial = true,
                    isLoadingMore = false,
                    errorMessage = null
                )
            }
            val res = NewPipeService.fetchYouTubeMusicRadioQueue(
                title = current.seedTitle,
                artist = current.seedArtist,
                seedVideoId = targetVideoId,
                filterParams = chip.params,
                filterPlaylistId = chip.playlistId,
                excludeSeedTitle = current.seedTitle,
                limit = 80
            )
            when (res) {
                is OnlineResult.Success -> {
                    val skipped = personalizationStore.state.value.skippedUrls
                    val filtered = NewPipeService.deduplicateTracks(
                        res.data.tracks,
                        excludeSeedTitle = current.seedTitle
                    ).filterNot {
                        it.pageUrl in skipped || (it.pageUrl != current.seedPageUrl && it.pageUrl in sessionPlayedUrls)
                    }.take(100)
                    _upNextState.update {
                        it.copy(
                            seedVideoId = res.data.seedVideoId.ifBlank { it.seedVideoId },
                            radioChips = if (res.data.chips.isNotEmpty()) res.data.chips else it.radioChips,
                            selectedRadioChipLabel = chip.label,
                            tracks = filtered,
                            nextPage = null,
                            isLoadingInitial = false,
                            errorMessage = if (filtered.isEmpty()) "No tracks found for ${chip.label}." else null
                        )
                    }
                    schedulePreloadNextFive(_upNextState.value.activePageUrl)
                }
                is OnlineResult.Error -> {
                    _upNextState.update { it.copy(isLoadingInitial = false, errorMessage = res.message) }
                }
                is OnlineResult.RateLimited -> {
                    _upNextState.update { it.copy(isLoadingInitial = false, errorMessage = res.message) }
                }
                is OnlineResult.Unavailable -> {
                    _upNextState.update { it.copy(isLoadingInitial = false, errorMessage = res.message) }
                }
                is OnlineResult.Disabled -> {
                    _upNextState.update { it.copy(isLoadingInitial = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun selectUpNextFilter(filter: UpNextFilter) {
        val current = _upNextState.value
        if (current.seedTitle.isBlank()) {
            _upNextState.update { it.copy(activeFilter = filter, selectedRadioChipLabel = null) }
            return
        }
        loadUpNextForSong(
            title = current.seedTitle,
            artist = current.seedArtist,
            sourcePageUrl = current.seedPageUrl,
            filter = filter,
            forceRefresh = true
        )
    }

    fun loadMoreUpNext() {
        val current = _upNextState.value
        if (current.isLoadingMore || current.isLoadingInitial || lastQueryUsed.isBlank()) return
        loadMoreJob?.cancel()
        loadMoreJob = viewModelScope.launch {
            _upNextState.update { it.copy(isLoadingMore = true, errorMessage = null) }
            val existingUrls = current.tracks.map { it.pageUrl }.toSet()
            val skipped = personalizationStore.state.value.skippedUrls
            val style = activeStyleProfile ?: detectStyleProfile(current.seedTitle, current.seedArtist)
            val moreQuery = if (style != null) {
                val variants = style.searchQueries + listOf(
                    "${style.searchQueries.first()} hits",
                    "${style.searchQueries.first()} best",
                    "${style.searchQueries.first()} viral"
                )
                variants[loadMoreVariantIndex % variants.size].also { loadMoreVariantIndex++ }
            } else {
                "${lastQueryUsed} mix"
            }
            when (val res = NewPipeService.search(moreQuery)) {
                is OnlineResult.Success -> {
                    val lastArtist = current.tracks.lastOrNull()?.artist.orEmpty()
                    val deduped = NewPipeService.deduplicateTracks(res.data, excludeSeedTitle = current.seedTitle)
                        .filterNot { it.pageUrl in existingUrls || it.pageUrl in skipped || it.pageUrl in sessionPlayedUrls }
                    val ranked = if (style != null) {
                        rankAndFilterByStyle(deduped, style, seedDurationSec = 210L, minStrictCount = 6)
                    } else deduped
                    val fresh = enforceNoBackToBackArtist(
                        ranked,
                        initialLastArtist = lastArtist,
                        limit = 30
                    )
                    _upNextState.update { state ->
                        state.copy(
                            tracks = state.tracks + fresh,
                            nextPage = null,
                            isLoadingMore = false
                        )
                    }
                    schedulePreloadNextFive(_upNextState.value.activePageUrl)
                }
                is OnlineResult.Disabled -> _upNextState.update { it.copy(isLoadingMore = false, errorMessage = res.message) }
                is OnlineResult.Unavailable -> {
                    AppDiagnostics.warn("YTMusic", "Load more unavailable: ${res.message}", code = "LOADMORE_UNAVAIL")
                    _upNextState.update { it.copy(isLoadingMore = false, errorMessage = res.message) }
                }
                is OnlineResult.RateLimited -> {
                    AppDiagnostics.warn("YTMusic", "Load more rate limited: ${res.message}", code = "HTTP_429")
                    _upNextState.update { it.copy(isLoadingMore = false, errorMessage = res.message) }
                }
                is OnlineResult.Error -> {
                    AppDiagnostics.error("YTMusic", "Load more failed: ${res.message}", code = "LOADMORE_ERR")
                    _upNextState.update { it.copy(isLoadingMore = false, errorMessage = res.message) }
                }
            }
        }
    }

    /** Cancels any pending online stream resolve or background preload without clearing queues. */
    fun cancelPendingPlaybackResolve() {
        resolveJob?.cancel()
        asTapResolveJob?.cancel()
        preloadJob?.cancel()
        asPreResolveJob?.cancel()
        _uiState.update {
            it.copy(isResolvingStream = false, resolvingPageUrl = null)
        }
        _upNextState.update { it.copy(resolvingPageUrl = null) }
        _asQueueState.update { it.copy(resolvingTrackKey = null, preResolvingKeys = emptySet()) }
    }

    fun cancelUpNextForOffline() {
        cancelPendingPlaybackResolve()
        upNextJob?.cancel()
        loadMoreJob?.cancel()
        quickSearchJob?.cancel()
        chosicGenerateJob?.cancel()
        adaptHomeJob?.cancel()
        libraryRelatedJob?.cancel()
        _upNextState.update {
            it.copy(isLoadingInitial = false, isLoadingMore = false, isQuickSearching = false, resolvingPageUrl = null)
        }
        _asQueueState.update {
            it.copy(isGenerating = false, resolvingTrackKey = null, preResolvingKeys = emptySet(), progressStage = "")
        }
    }

    fun onQuickSearchQueryChange(q: String) {
        _upNextState.update { it.copy(quickSearchQuery = q) }
    }

    fun runQuickSearch() {
        val q = _upNextState.value.quickSearchQuery.trim()
        if (q.isEmpty()) {
            _upNextState.update { it.copy(quickSearchResults = emptyList()) }
            return
        }
        quickSearchJob?.cancel()
        quickSearchJob = viewModelScope.launch {
            _upNextState.update { it.copy(isQuickSearching = true, errorMessage = null) }
            when (val res = NewPipeService.search(q)) {
                is OnlineResult.Success -> _upNextState.update {
                    it.copy(quickSearchResults = res.data.take(12), isQuickSearching = false)
                }
                is OnlineResult.Error -> {
                    AppDiagnostics.error("YTMusic", "Quick search failed: ${res.message}", code = "QSEARCH_ERR")
                    _upNextState.update { it.copy(isQuickSearching = false, errorMessage = res.message) }
                }
                is OnlineResult.Unavailable -> {
                    AppDiagnostics.warn("YTMusic", "Quick search unavailable: ${res.message}", code = "QSEARCH_UNAVAIL")
                    _upNextState.update { it.copy(isQuickSearching = false, errorMessage = res.message) }
                }
                is OnlineResult.RateLimited -> {
                    AppDiagnostics.warn("YTMusic", "Quick search rate limited: ${res.message}", code = "HTTP_429")
                    _upNextState.update { it.copy(isQuickSearching = false, errorMessage = res.message) }
                }
                is OnlineResult.Disabled -> _upNextState.update {
                    it.copy(isQuickSearching = false, errorMessage = res.message)
                }
            }
        }
    }

    fun addTrackToUpNext(track: OnlineTrack): Boolean {
        var added = false
        _upNextState.update { state ->
            if (state.tracks.any { it.pageUrl == track.pageUrl }) {
                state
            } else {
                added = true
                state.copy(tracks = state.tracks + track)
            }
        }
        return added
    }

    private var lastForcedYtEngineRefreshKey: String? = null

    internal fun ytSeedIdentityKey(title: String, artist: String, sourcePageUrl: String): String {
        val ytId = SnapWcMp4Extractor.extractYouTubeVideoId(sourcePageUrl).orEmpty()
        if (ytId.isNotBlank()) return "yt:$ytId"
        if (sourcePageUrl.isNotBlank()) return "url:${sourcePageUrl.trim().lowercase()}"
        val cleanedTitle = title.substringBefore("|").trim().lowercase()
        return "q:$cleanedTitle|${artist.trim().lowercase()}"
    }

    fun requestOneTimeYtQueueRefresh(track: OnlineTrack) {
        if (!NewPipeConfig.ONLINE_ENABLED || offlineModeActive.get()) return
        val seedKey = ytSeedIdentityKey(track.title, track.artist, track.pageUrl)
        if (seedKey.isBlank() || lastForcedYtEngineRefreshKey == seedKey) return
        lastForcedYtEngineRefreshKey = seedKey
        _activeQueueSource.value = QueueSource.YT
        loadUpNextForSong(
            title = track.title,
            artist = track.artist,
            sourcePageUrl = track.pageUrl,
            forceRefresh = true,
            genreHint = track.genre
        )
    }

    fun setQueueAndPlay(
        tracks: List<OnlineTrack>,
        startTrack: OnlineTrack,
        onReady: (ResolvedAudioStream) -> Unit
    ) {
        if (tracks.isEmpty()) return
        val seedVideoId = SnapWcMp4Extractor.extractYouTubeVideoId(startTrack.pageUrl).orEmpty()
        _upNextState.update {
            it.copy(
                seedKey = "queue|${startTrack.pageUrl}",
                seedTitle = startTrack.title,
                seedArtist = startTrack.artist,
                seedPageUrl = startTrack.pageUrl,
                seedVideoId = seedVideoId,
                tracks = tracks,
                activePageUrl = startTrack.pageUrl,
                nextPage = null,
                errorMessage = null
            )
        }
        resolveForPlayback(startTrack, keepExistingQueue = true, onReady = onReady)
        schedulePreloadNextFive(startTrack.pageUrl)
    }

    fun setQueueAndPlayWithYtRefresh(
        tracks: List<OnlineTrack>,
        startTrack: OnlineTrack,
        onReady: (ResolvedAudioStream) -> Unit
    ) {
        if (tracks.isEmpty()) return
        setQueueAndPlay(tracks, startTrack, onReady)
        requestOneTimeYtQueueRefresh(startTrack)
    }

    fun removeFromUpNext(pageUrl: String) {
        _upNextState.update { state ->
            state.copy(tracks = state.tracks.filterNot { it.pageUrl == pageUrl })
        }
    }

    fun moveUpNextItem(fromIndex: Int, toIndex: Int) {
        _upNextState.update { state ->
            val list = state.tracks.toMutableList()
            if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) {
                return@update state
            }
            val item = list.removeAt(fromIndex)
            list.add(toIndex, item)
            state.copy(tracks = list)
        }
    }

    fun clearActiveOnlineMarker() {
        _upNextState.update { it.copy(activePageUrl = null, fallbackMessage = null) }
        _asQueueState.update { it.copy(activeTrackKey = null) }
    }

    private var lastAutoAdvanceAtMs: Long = 0L

    fun skipInUpNext(
        forward: Boolean,
        currentTitle: String? = null,
        currentArtist: String? = null,
        userInitiatedSkip: Boolean = false,
        autoAdvanceAttempt: Int = 0,
        onReady: (ResolvedAudioStream) -> Unit
    ): Boolean {
        if (offlineModeActive.get() || !_uiState.value.onlineEnabled) return false
        if (!userInitiatedSkip && forward && autoAdvanceAttempt == 0) {
            val now = System.currentTimeMillis()
            if (now - lastAutoAdvanceAtMs < 800L) {
                return false
            }
            lastAutoAdvanceAtMs = now
        }

        if (_activeQueueSource.value == QueueSource.AS) {
            val asState = _asQueueState.value
            val asList = asState.tracks
            if (asList.isNotEmpty()) {
                val curIdx = asState.activeTrackKey?.let { key -> asList.indexOfFirst { it.pageUrl == key } } ?: -1
                val nextAsTrack = if (curIdx == -1) {
                    if (forward) asList.first() else asList.last()
                } else if (forward) {
                    asList[(curIdx + 1) % asList.size]
                } else {
                    asList[(curIdx - 1 + asList.size) % asList.size]
                }
                val retryAsOnFail: (() -> Unit)? = if (!userInitiatedSkip && forward && autoAdvanceAttempt < 3 && asList.size > 1) {
                    {
                        _asQueueState.update { it.copy(activeTrackKey = nextAsTrack.pageUrl) }
                        skipInUpNext(
                            forward = true,
                            currentTitle = nextAsTrack.title,
                            currentArtist = nextAsTrack.artist,
                            userInitiatedSkip = false,
                            autoAdvanceAttempt = autoAdvanceAttempt + 1,
                            onReady = onReady
                        )
                    }
                } else {
                    null
                }
                playAsTrack(
                    track = nextAsTrack,
                    onAutoAdvanceFailure = retryAsOnFail,
                    onReady = onReady
                )
                return true
            }
        }

        val state = _upNextState.value
        val activeUrl = state.activePageUrl
        if (forward && userInitiatedSkip && !activeUrl.isNullOrBlank()) {
            val activeTrack = state.tracks.firstOrNull { it.pageUrl == activeUrl }
            val skipArtist = activeTrack?.artist.orEmpty().ifBlank { currentArtist.orEmpty() }
            val skipTitle = activeTrack?.title.orEmpty().ifBlank { currentTitle.orEmpty() }
            val skipGenre = activeTrack?.let { personalizationStore.inferGenre(it) }.orEmpty()
            viewModelScope.launch {
                personalizationStore.recordSkip(activeUrl, artist = skipArtist, genreHint = skipGenre)
                val trackForDb = activeTrack ?: OnlineTrack(
                    title = skipTitle,
                    artist = skipArtist,
                    pageUrl = activeUrl,
                    durationSeconds = 0L,
                    thumbnailUrl = "",
                    service = OnlineService.YOUTUBE_MUSIC,
                    genre = skipGenre
                )
                tasteHistoryRepo?.recordTrackEvent(
                    track = trackForDb,
                    eventType = com.example.data.repository.TasteHistoryRepository.EVENT_SKIPPED,
                    genreHint = skipGenre,
                    historyPaused = _uiState.value.tastePrefs.historyPaused
                )
            }
        }
        val list = state.tracks
        if (list.isEmpty()) {
            if (!forward || currentTitle.isNullOrBlank() || !NewPipeConfig.ONLINE_ENABLED) {
                return false
            }
            val cleanTitle = currentTitle.trim()
            val cleanArtist = currentArtist?.trim().orEmpty()
            val query = buildFilterQuery(cleanTitle, cleanArtist, state.activeFilter)
            resolveJob?.cancel()
            resolveJob = viewModelScope.launch {
                _uiState.update { it.copy(isResolvingStream = true, errorMessage = null) }
                when (val res = NewPipeService.searchYouTubeMusic(query, limit = 30)) {
                    is OnlineResult.Success -> {
                        val cleaned = NewPipeService.deduplicateTracks(res.data, excludeSeedTitle = cleanTitle)
                        _upNextState.update {
                            it.copy(
                                tracks = cleaned,
                                isLoadingInitial = false,
                                errorMessage = if (cleaned.isEmpty()) "No related YouTube Music tracks found." else null
                            )
                        }
                        val nextTrack = pickDistinctTrack(cleaned, cleanTitle) ?: cleaned.firstOrNull()
                        if (nextTrack != null) {
                            resolveForPlayback(nextTrack, keepExistingQueue = true, onReady = onReady)
                        } else {
                            _uiState.update { it.copy(isResolvingStream = false) }
                        }
                    }
                    is OnlineResult.Disabled -> handleResolveFailure(res.message)
                    is OnlineResult.Unavailable -> handleResolveFailure(res.message)
                    is OnlineResult.RateLimited -> handleResolveFailure(res.message)
                    is OnlineResult.Error -> handleResolveFailure(res.message)
                }
            }
            return true
        }
        val currentIdx = activeUrl?.let { url -> list.indexOfFirst { it.pageUrl == url } } ?: -1
        val nextIdx = if (currentIdx == -1) {
            if (forward) {
                val picked = pickDistinctTrack(list, currentTitle)
                if (picked != null) list.indexOf(picked).coerceAtLeast(0) else 0
            } else list.lastIndex
        } else if (forward) {
            (currentIdx + 1) % list.size
        } else {
            (currentIdx - 1 + list.size) % list.size
        }
        val nextTrack = list[nextIdx]
        // Infinite radio feel: silently top up queue when near or at the end
        if (forward && (currentIdx == list.lastIndex || list.size - (nextIdx + 1) <= 6)) {
            loadMoreUpNext()
        }
        val retryOnFail: (() -> Unit)? = if (!userInitiatedSkip && forward && autoAdvanceAttempt < 3 && list.size > 1) {
            {
                _upNextState.update { it.copy(activePageUrl = nextTrack.pageUrl) }
                skipInUpNext(
                    forward = true,
                    currentTitle = nextTrack.title,
                    currentArtist = nextTrack.artist,
                    userInitiatedSkip = false,
                    autoAdvanceAttempt = autoAdvanceAttempt + 1,
                    onReady = onReady
                )
            }
        } else {
            null
        }
        resolveForPlayback(
            track = nextTrack,
            keepExistingQueue = true,
            onAutoAdvanceFailure = retryOnFail,
            onReady = onReady
        )
        return true
    }

    /**
     * Switches between "YT" (YouTube Music suggestions) and "AS" (Chosic ~100 similar songs).
     * Never interrupts the currently playing track — only switches what appears under UP NEXT
     * and what plays next.
     */
    fun selectQueueSource(
        source: QueueSource,
        seedTrackId: String,
        seedTitle: String,
        seedArtist: String
    ) {
        _activeQueueSource.value = source
        if (source == QueueSource.AS) {
            ensureAsQueueForSeed(
                seedTrackId = seedTrackId,
                seedTitle = seedTitle,
                seedArtist = seedArtist,
                forceRefresh = false
            )
        }
        schedulePreloadNextFive(
            if (source == QueueSource.AS) _asQueueState.value.activeTrackKey
            else _upNextState.value.activePageUrl
        )
    }

    /**
     * Loads the cached AS (Chosic) playlist for [seedTrackId] immediately if available,
     * otherwise kicks off the offscreen WebView automation engine without touching the YT queue.
     */
    fun ensureAsQueueForSeed(
        seedTrackId: String,
        seedTitle: String,
        seedArtist: String,
        forceRefresh: Boolean = false
    ) {
        if (!NewPipeConfig.ONLINE_ENABLED) {
            _asQueueState.update {
                it.copy(isGenerating = false, errorMessage = "Online features are disabled.")
            }
            return
        }
        val cleanTitle = seedTitle.trim()
        val cleanArtist = seedArtist.trim()
        if (cleanTitle.isBlank()) return

        val cacheKey = ChosicSeedCleaner.buildSeedCacheKey(seedTrackId, cleanTitle, cleanArtist)
        val seedQuery = ChosicSeedCleaner.buildSeedQuery(cleanTitle, cleanArtist)
        val current = _asQueueState.value

        if (!forceRefresh) {
            if (current.seedCacheKey == cacheKey && current.tracks.isNotEmpty()) {
                schedulePreResolveNextThreeAs()
                return
            }
            val cached = synchronized(asPlaylistCache) { asPlaylistCache[cacheKey] }
            if (cached != null && cached.tracks.isNotEmpty()) {
                val hydrated = cached.tracks.map { hydrateFromResolvedYtCache(it) }
                _asQueueState.update {
                    it.copy(
                        seedCacheKey = cacheKey,
                        seedTitle = cached.seedTitle,
                        seedArtist = cached.seedArtist,
                        seedQuery = seedQuery,
                        seedMatchedLabel = cached.seedMatchedLabel,
                        tracks = hydrated,
                        activeTrackKey = if (it.seedCacheKey == cacheKey) it.activeTrackKey else null,
                        isGenerating = false,
                        progressStage = "",
                        errorMessage = null,
                        isCaptchaError = false,
                        isFromCache = true,
                        failedTrackErrors = emptyMap()
                    )
                }
                schedulePreResolveNextThreeAs()
                return
            }
            if (current.seedCacheKey == cacheKey && current.isGenerating) {
                return
            }
        }

        chosicGenerateJob?.cancel()
        asPreResolveJob?.cancel()
        chosicGenerateJob = viewModelScope.launch {
            _asQueueState.update {
                it.copy(
                    seedCacheKey = cacheKey,
                    seedTitle = cleanTitle,
                    seedArtist = cleanArtist,
                    seedQuery = seedQuery,
                    seedMatchedLabel = if (forceRefresh || it.seedCacheKey != cacheKey) "" else it.seedMatchedLabel,
                    tracks = if (forceRefresh || it.seedCacheKey != cacheKey) emptyList() else it.tracks,
                    activeTrackKey = if (forceRefresh || it.seedCacheKey != cacheKey) null else it.activeTrackKey,
                    isGenerating = true,
                    progressStage = "Loading Chosic…",
                    errorMessage = null,
                    errorDebugInfo = null,
                    isCaptchaError = false,
                    isFromCache = false,
                    preResolvingKeys = emptySet(),
                    failedTrackErrors = emptyMap()
                )
            }

            var finalResult: ChosicFetchResult? = null
            for (attempt in 1..2) {
                if (attempt == 2) {
                    _asQueueState.update { st ->
                        if (st.seedCacheKey == cacheKey && st.isGenerating) {
                            st.copy(progressStage = "Retrying Chosic automatically…")
                        } else st
                    }
                    delay(800L)
                }
                val result = ChosicPlaylistGenerator.generateSimilarPlaylist(
                    context = getApplication(),
                    seedTitle = cleanTitle,
                    seedArtist = cleanArtist,
                    onProgress = { stage ->
                        _asQueueState.update { st ->
                            if (st.seedCacheKey == cacheKey && st.isGenerating) {
                                st.copy(progressStage = stage)
                            } else st
                        }
                    }
                )
                finalResult = result
                if (result is ChosicFetchResult.Success || result is ChosicFetchResult.CaptchaRequired) {
                    break
                }
            }

            when (val result = finalResult) {
                is ChosicFetchResult.Success -> {
                    val hydrated = result.tracks.map { hydrateFromResolvedYtCache(it) }
                    synchronized(asPlaylistCache) {
                        asPlaylistCache[cacheKey] = CachedAsPlaylist(
                            tracks = hydrated,
                            seedTitle = cleanTitle,
                            seedArtist = cleanArtist,
                            seedMatchedLabel = result.seedMatchedLabel
                        )
                    }
                    _asQueueState.update {
                        if (it.seedCacheKey != cacheKey) it else it.copy(
                            tracks = hydrated,
                            seedMatchedLabel = result.seedMatchedLabel,
                            isGenerating = false,
                            progressStage = "",
                            errorMessage = null,
                            errorDebugInfo = null,
                            isCaptchaError = false,
                            isFromCache = false,
                            isRadioFallback = false
                        )
                    }
                    schedulePreResolveNextThreeAs()
                }
                is ChosicFetchResult.CaptchaRequired,
                is ChosicFetchResult.Timeout,
                is ChosicFetchResult.Error,
                null -> {
                    // Automatic YouTube Music Radio fallback when Chosic fails or blocks automation
                    _asQueueState.update { st ->
                        if (st.seedCacheKey == cacheKey && st.isGenerating) {
                            st.copy(progressStage = "Loading YT Music Radio fallback…")
                        } else st
                    }
                    val ytId = SnapWcMp4Extractor.extractYouTubeVideoId(seedTrackId).orEmpty()
                    val radioRes = runCatching {
                        NewPipeService.fetchYouTubeMusicRadioQueue(
                            title = cleanTitle,
                            artist = cleanArtist,
                            seedVideoId = ytId,
                            excludeSeedTitle = cleanTitle,
                            limit = ChosicSeedCleaner.MAX_AS_TRACKS
                        )
                    }.getOrNull()
                    var fallbackTracks = (radioRes as? OnlineResult.Success)?.data?.tracks.orEmpty()
                    if (fallbackTracks.size < 25) {
                        val relQuery = listOf(cleanTitle, cleanArtist).filter { it.isNotBlank() }.joinToString(" ")
                        val relRes = runCatching {
                            NewPipeService.searchYouTubeMusic("$relQuery mix", limit = 40)
                        }.getOrNull()
                        val relTracks = (relRes as? OnlineResult.Success)?.data.orEmpty()
                        fallbackTracks = RecommendationEngine.deduplicateTracks(fallbackTracks + relTracks)
                            .take(ChosicSeedCleaner.MAX_AS_TRACKS)
                    }
                    if (fallbackTracks.isNotEmpty()) {
                        val hydratedFallback = fallbackTracks.map { hydrateFromResolvedYtCache(it) }
                        _asQueueState.update {
                            if (it.seedCacheKey != cacheKey) it else it.copy(
                                tracks = hydratedFallback,
                                seedMatchedLabel = "YT Music Radio",
                                isGenerating = false,
                                progressStage = "",
                                errorMessage = null,
                                errorDebugInfo = null,
                                isCaptchaError = false,
                                isFromCache = false,
                                isRadioFallback = true
                            )
                        }
                        schedulePreResolveNextThreeAs()
                    } else {
                        val (errMsg, errDebug, isCaptcha) = when (result) {
                            is ChosicFetchResult.CaptchaRequired -> Triple(result.message, null, true)
                            is ChosicFetchResult.Timeout -> Triple(result.message, result.debugInfo.takeIf { d -> d.isNotBlank() }, false)
                            is ChosicFetchResult.Error -> Triple(result.message, result.debugInfo.takeIf { d -> d.isNotBlank() }, false)
                            else -> Triple("Couldn't load similar songs right now.", null, false)
                        }
                        _asQueueState.update {
                            if (it.seedCacheKey != cacheKey) it else it.copy(
                                isGenerating = false,
                                progressStage = "",
                                errorMessage = errMsg,
                                errorDebugInfo = errDebug,
                                isCaptchaError = isCaptcha,
                                isRadioFallback = false
                            )
                        }
                    }
                }
            }
        }
    }

    fun openAsInteractiveFallback() {
        _asQueueState.update { it.copy(showInteractiveFallback = true) }
    }

    fun dismissAsInteractiveFallback() {
        _asQueueState.update { it.copy(showInteractiveFallback = false) }
    }

    fun applyInteractiveAsTracks(
        seedTrackId: String,
        seedTitle: String,
        seedArtist: String,
        tracksJson: String,
        seedMatchedLabel: String
    ): Boolean {
        val candidates = ChosicSeedCleaner.parseChosicCandidatesJson(tracksJson)
        val built = ChosicSeedCleaner.buildAsTracks(
            candidates = candidates,
            seedTitle = seedTitle,
            seedArtist = seedArtist,
            limit = ChosicSeedCleaner.MAX_AS_TRACKS
        )
        if (built.isEmpty()) return false

        val cacheKey = ChosicSeedCleaner.buildSeedCacheKey(seedTrackId, seedTitle, seedArtist)
        val hydrated = built.map { hydrateFromResolvedYtCache(it) }
        synchronized(asPlaylistCache) {
            asPlaylistCache[cacheKey] = CachedAsPlaylist(
                tracks = hydrated,
                seedTitle = seedTitle.trim(),
                seedArtist = seedArtist.trim(),
                seedMatchedLabel = seedMatchedLabel.trim()
            )
        }
        chosicGenerateJob?.cancel()
        _asQueueState.update {
            it.copy(
                seedCacheKey = cacheKey,
                seedTitle = seedTitle.trim(),
                seedArtist = seedArtist.trim(),
                seedQuery = ChosicSeedCleaner.buildSeedQuery(seedTitle, seedArtist),
                seedMatchedLabel = seedMatchedLabel.trim(),
                tracks = hydrated,
                activeTrackKey = null,
                isGenerating = false,
                progressStage = "",
                errorMessage = null,
                errorDebugInfo = null,
                isCaptchaError = false,
                isFromCache = false,
                showInteractiveFallback = false,
                failedTrackErrors = emptyMap()
            )
        }
        schedulePreResolveNextThreeAs()
        return true
    }

    private fun schedulePreResolveNextThreeAs() {
        if (!_uiState.value.onlineEnabled) return
        val state = _asQueueState.value
        val queue = state.tracks
        if (queue.isEmpty()) return

        val curIdx = state.activeTrackKey?.let { key ->
            queue.indexOfFirst { it.pageUrl == key }
        } ?: -1
        val startIdx = (curIdx + 1).coerceAtLeast(0)
        if (startIdx >= queue.size) return

        val nextThree = queue.subList(startIdx, minOf(startIdx + 3, queue.size))
            .filter { it.resolvedVideoId.isBlank() }
        if (nextThree.isEmpty()) return

        asPreResolveJob?.cancel()
        asPreResolveJob = viewModelScope.launch {
            val seedKeyAtStart = state.seedCacheKey
            for (candidate in nextThree) {
                if (!_uiState.value.onlineEnabled) break
                val cachedMatch = resolvedYtMatchCache[candidate.pageUrl]
                if (cachedMatch != null && cachedMatch.resolvedVideoId.isNotBlank()) {
                    applyResolvedMatchToAsTrack(seedKeyAtStart, candidate.pageUrl, cachedMatch)
                    continue
                }
                _asQueueState.update { st ->
                    if (st.seedCacheKey != seedKeyAtStart) st else st.copy(
                        preResolvingKeys = st.preResolvingKeys + candidate.pageUrl
                    )
                }
                try {
                    when (val res = NewPipeService.resolveYouTubeMusicVideoMatch(candidate.title, candidate.artist)) {
                        is OnlineResult.Success -> {
                            if (res.data.resolvedVideoId.isNotBlank()) {
                                resolvedYtMatchCache[candidate.pageUrl] = res.data
                                applyResolvedMatchToAsTrack(seedKeyAtStart, candidate.pageUrl, res.data)
                            }
                        }
                        is OnlineResult.Unavailable -> markAsTrackResolveError(seedKeyAtStart, candidate.pageUrl, res.message)
                        is OnlineResult.Error -> markAsTrackResolveError(seedKeyAtStart, candidate.pageUrl, res.message)
                        is OnlineResult.RateLimited -> markAsTrackResolveError(seedKeyAtStart, candidate.pageUrl, res.message)
                        is OnlineResult.Disabled -> break
                    }
                } finally {
                    _asQueueState.update { st ->
                        st.copy(preResolvingKeys = st.preResolvingKeys - candidate.pageUrl)
                    }
                }
            }
        }
    }

    fun playAsTrack(
        track: OnlineTrack,
        onAutoAdvanceFailure: (() -> Unit)? = null,
        onReady: (ResolvedAudioStream) -> Unit
    ) {
        if (!_uiState.value.onlineEnabled || offlineModeActive.get()) return
        val stableKey = track.pageUrl
        val cachedMatch = resolvedYtMatchCache[stableKey]
        val existingVidId = track.resolvedVideoId.ifBlank { cachedMatch?.resolvedVideoId.orEmpty() }

        if (existingVidId.isNotBlank()) {
            val resolvedTrack = track.copy(
                pageUrl = "https://music.youtube.com/watch?v=$existingVidId",
                service = OnlineService.YOUTUBE_MUSIC,
                durationSeconds = if (track.durationSeconds > 0L) track.durationSeconds else (cachedMatch?.durationSeconds ?: 0L),
                thumbnailUrl = track.thumbnailUrl.ifBlank { cachedMatch?.thumbnailUrl.orEmpty() },
                resolvedVideoId = existingVidId
            )
            _asQueueState.update {
                it.copy(
                    activeTrackKey = stableKey,
                    resolvingTrackKey = null,
                    errorMessage = null,
                    failedTrackErrors = it.failedTrackErrors - stableKey
                )
            }
            resolveForPlayback(
                track = resolvedTrack,
                keepExistingQueue = true,
                fromAsQueue = true,
                asStableKey = stableKey,
                onAutoAdvanceFailure = onAutoAdvanceFailure,
                onReady = onReady
            )
            return
        }

        asTapResolveJob?.cancel()
        asTapResolveJob = viewModelScope.launch {
            val seedKeyAtStart = _asQueueState.value.seedCacheKey
            _asQueueState.update {
                it.copy(
                    resolvingTrackKey = stableKey,
                    errorMessage = null,
                    failedTrackErrors = it.failedTrackErrors - stableKey
                )
            }
            when (val res = NewPipeService.resolveYouTubeMusicVideoMatch(track.title, track.artist)) {
                is OnlineResult.Success -> {
                    val matched = res.data
                    val vidId = matched.resolvedVideoId
                    if (vidId.isBlank()) {
                        markAsTrackResolveError(seedKeyAtStart, stableKey, "No playable YouTube Music ID found.")
                        _asQueueState.update { it.copy(resolvingTrackKey = null) }
                        onAutoAdvanceFailure?.invoke()
                        return@launch
                    }
                    resolvedYtMatchCache[stableKey] = matched
                    applyResolvedMatchToAsTrack(seedKeyAtStart, stableKey, matched)
                    val playbackTrack = track.copy(
                        pageUrl = "https://music.youtube.com/watch?v=$vidId",
                        service = OnlineService.YOUTUBE_MUSIC,
                        durationSeconds = if (track.durationSeconds > 0L) track.durationSeconds else matched.durationSeconds,
                        thumbnailUrl = track.thumbnailUrl.ifBlank { matched.thumbnailUrl },
                        resolvedVideoId = vidId
                    )
                    _asQueueState.update {
                        it.copy(
                            activeTrackKey = stableKey,
                            resolvingTrackKey = null,
                            errorMessage = null
                        )
                    }
                    resolveForPlayback(
                        track = playbackTrack,
                        keepExistingQueue = true,
                        fromAsQueue = true,
                        asStableKey = stableKey,
                        onAutoAdvanceFailure = onAutoAdvanceFailure,
                        onReady = onReady
                    )
                }
                is OnlineResult.Unavailable -> {
                    markAsTrackResolveError(seedKeyAtStart, stableKey, res.message)
                    _asQueueState.update { it.copy(resolvingTrackKey = null, errorMessage = res.message) }
                    onAutoAdvanceFailure?.invoke()
                }
                is OnlineResult.Error -> {
                    markAsTrackResolveError(seedKeyAtStart, stableKey, res.message)
                    _asQueueState.update { it.copy(resolvingTrackKey = null, errorMessage = res.message) }
                    onAutoAdvanceFailure?.invoke()
                }
                is OnlineResult.RateLimited -> {
                    markAsTrackResolveError(seedKeyAtStart, stableKey, res.message)
                    _asQueueState.update { it.copy(resolvingTrackKey = null, errorMessage = res.message) }
                    onAutoAdvanceFailure?.invoke()
                }
                is OnlineResult.Disabled -> {
                    _asQueueState.update { it.copy(resolvingTrackKey = null, errorMessage = res.message) }
                }
            }
        }
    }

    fun moveAsTrack(fromIndex: Int, toIndex: Int) {
        _asQueueState.update { state ->
            val list = state.tracks.toMutableList()
            if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) {
                return@update state
            }
            val item = list.removeAt(fromIndex)
            list.add(toIndex, item)
            synchronized(asPlaylistCache) {
                asPlaylistCache[state.seedCacheKey]?.let { cached ->
                    asPlaylistCache[state.seedCacheKey] = cached.copy(tracks = list)
                }
            }
            state.copy(tracks = list)
        }
        schedulePreResolveNextThreeAs()
    }

    fun removeAsTrack(stableKey: String) {
        _asQueueState.update { state ->
            val updated = state.tracks.filterNot { it.pageUrl == stableKey }
            synchronized(asPlaylistCache) {
                asPlaylistCache[state.seedCacheKey]?.let { cached ->
                    asPlaylistCache[state.seedCacheKey] = cached.copy(tracks = updated)
                }
            }
            state.copy(
                tracks = updated,
                activeTrackKey = if (state.activeTrackKey == stableKey) null else state.activeTrackKey,
                failedTrackErrors = state.failedTrackErrors - stableKey
            )
        }
        schedulePreResolveNextThreeAs()
    }

    private fun hydrateFromResolvedYtCache(track: OnlineTrack): OnlineTrack {
        val cached = resolvedYtMatchCache[track.pageUrl] ?: return track
        if (cached.resolvedVideoId.isBlank()) return track
        return track.copy(
            resolvedVideoId = track.resolvedVideoId.ifBlank { cached.resolvedVideoId },
            durationSeconds = if (track.durationSeconds > 0L) track.durationSeconds else cached.durationSeconds,
            thumbnailUrl = track.thumbnailUrl.ifBlank { cached.thumbnailUrl }
        )
    }

    private fun applyResolvedMatchToAsTrack(
        seedCacheKey: String,
        stableKey: String,
        matched: OnlineTrack
    ) {
        _asQueueState.update { state ->
            if (state.seedCacheKey != seedCacheKey) return@update state
            val updated = state.tracks.map { item ->
                if (item.pageUrl == stableKey) {
                    item.copy(
                        resolvedVideoId = matched.resolvedVideoId,
                        durationSeconds = if (item.durationSeconds > 0L) item.durationSeconds else matched.durationSeconds,
                        thumbnailUrl = item.thumbnailUrl.ifBlank { matched.thumbnailUrl }
                    )
                } else item
            }
            synchronized(asPlaylistCache) {
                asPlaylistCache[seedCacheKey]?.let { cached ->
                    asPlaylistCache[seedCacheKey] = cached.copy(tracks = updated)
                }
            }
            state.copy(
                tracks = updated,
                failedTrackErrors = state.failedTrackErrors - stableKey
            )
        }
    }

    private fun markAsTrackResolveError(seedCacheKey: String, stableKey: String, message: String) {
        _asQueueState.update { state ->
            if (state.seedCacheKey != seedCacheKey) state else state.copy(
                failedTrackErrors = state.failedTrackErrors + (stableKey to message)
            )
        }
    }

    private fun pickDistinctTrack(tracks: List<OnlineTrack>, currentTitle: String?): OnlineTrack? {
        if (currentTitle.isNullOrBlank()) return tracks.firstOrNull()
        val seedCore = NewPipeService.extractCoreTitle(currentTitle)
        return tracks.firstOrNull { candidate ->
            !NewPipeService.isSameOrVariantSong(seedCore, NewPipeService.extractCoreTitle(candidate.title))
        }
    }

    private data class StyleProfile(
        val label: String,
        val searchQueries: List<String>,
        val familyKeywords: List<String>,
        val scriptRegex: Regex? = null
    )

    private fun detectStyleProfile(title: String, artist: String, genreHint: String = ""): StyleProfile? {
        val hay = "$title $artist $genreHint".lowercase()
        val profiles = listOf(
            StyleProfile(
                label = "Brazilian Phonk",
                searchQueries = listOf("brazilian phonk", "montagem phonk", "brazilian funk automotivo"),
                familyKeywords = listOf(
                    "phonk", "montagem", "automotivo", "mandelao", "mandelão", "drift phonk",
                    "brazilian funk", "baile funk", "mega funk", "brega funk", "brazil", "brazill",
                    "brasil", "brasileiro", "krush", "tuca donka", "bibi fogosa", "ritmada",
                    "socadinha", "agudo", "sequencia", "kordhell", "dvrst", "dxrk", "sxmpra",
                    "interworld", "hensxn", "shadowraze", "pharmacist", "cowbell", "funk"
                )
            ),
            StyleProfile(
                label = "Phonk",
                searchQueries = listOf("drift phonk", "phonk music", "brazilian phonk"),
                familyKeywords = listOf(
                    "phonk", "drift", "montagem", "cowbell", "memphis", "automotivo",
                    "kordhell", "dvrst", "dxrk", "hensxn", "interworld", "sxmpra",
                    "shadowraze", "pharmacist", "moon deity", "ghostface playa", "krush", "funk"
                )
            ),
            StyleProfile(
                label = "Hardstyle",
                searchQueries = listOf("hardstyle", "gym hardstyle", "euphoric hardstyle"),
                familyKeywords = listOf("hardstyle", "rawstyle", "uptempo", "frenchcore", "hardcore", "zyzz", "tevvez", "hardtekk")
            ),
            StyleProfile(
                label = "Tamil",
                searchQueries = listOf("tamil songs", "tamil hits", "kollywood music"),
                familyKeywords = listOf(
                    "tamil", "kollywood", "anirudh", "ar rahman", "a.r. rahman", "yuvan",
                    "ilayaraja", "ilaiyaraaja", "harris jayaraj", "santhosh narayanan",
                    "gv prakash", "vijay antony", "kuthu", "gaana", "chennai"
                ),
                scriptRegex = Regex("[\u0B80-\u0BFF]")
            ),
            StyleProfile(
                label = "Hindi",
                searchQueries = listOf("hindi songs", "bollywood hits", "hindi lofi"),
                familyKeywords = listOf(
                    "hindi", "bollywood", "arijit", "pritam", "shreya ghoshal", "atif aslam",
                    "jubin", "kishore kumar", "mohammed rafi", "sonu nigam", "vishal shekhar",
                    "ishq", "pyaar", "mera", "tera", "tum"
                ),
                scriptRegex = Regex("[\u0900-\u097F]")
            ),
            StyleProfile(
                label = "Punjabi",
                searchQueries = listOf("punjabi songs", "punjabi hits", "punjabi bass"),
                familyKeywords = listOf("punjabi", "bhangra", "diljit", "sidhu", "moose wala", "ap dhillon", "karan aujla", "shubh", "talwinder", "jatt")
            ),
            StyleProfile(
                label = "Telugu",
                searchQueries = listOf("telugu songs", "tollywood hits", "telugu music"),
                familyKeywords = listOf("telugu", "tollywood", "devi sri prasad", "thaman", "keeravani"),
                scriptRegex = Regex("[\u0C00-\u0C7F]")
            ),
            StyleProfile(
                label = "Malayalam",
                searchQueries = listOf("malayalam songs", "mollywood hits", "malayalam melody"),
                familyKeywords = listOf("malayalam", "mollywood", "sushin shyam", "heshem"),
                scriptRegex = Regex("[\u0D00-\u0D7F]")
            ),
            StyleProfile(
                label = "K-Pop",
                searchQueries = listOf("kpop songs", "k-pop hits", "korean pop"),
                familyKeywords = listOf(
                    "k-pop", "kpop", "korean", "bts", "blackpink", "stray kids", "newjeans",
                    "twice", "enhypen", "ateez", "aespa", "le sserafim", "seventeen", "jungkook", "jimin"
                ),
                scriptRegex = Regex("[\uAC00-\uD7AF\u1100-\u11FF]")
            ),
            StyleProfile(
                label = "Japanese",
                searchQueries = listOf("japanese songs", "j-pop hits", "city pop anime"),
                familyKeywords = listOf(
                    "japanese", "j-pop", "jpop", "anime", "city pop", "vocaloid", "hatsune miku",
                    "yoasobi", "ado", "kenshi yonezu", "radwimps", "ost"
                ),
                scriptRegex = Regex("[\u3040-\u30FF\u4E00-\u9FFF]")
            ),
            StyleProfile(
                label = "Classical",
                searchQueries = listOf("classical music", "classical piano", "orchestra symphony"),
                familyKeywords = listOf("classical", "symphony", "piano", "violin", "cello", "orchestra", "mozart", "beethoven", "chopin", "bach", "vivaldi", "debussy", "tchaikovsky")
            ),
            StyleProfile(
                label = "Lo-Fi",
                searchQueries = listOf("lofi beats", "chillhop lofi", "study beats"),
                familyKeywords = listOf("lo-fi", "lofi", "chillhop", "study beats", "boom bap chill")
            ),
            StyleProfile(
                label = "Synthwave",
                searchQueries = listOf("synthwave", "retrowave", "outrun music"),
                familyKeywords = listOf("synthwave", "retrowave", "vaporwave", "outrun", "cyberpunk")
            ),
            StyleProfile(
                label = "Brazilian Funk",
                searchQueries = listOf("brazilian funk", "baile funk", "funk mandelao"),
                familyKeywords = listOf("brazilian funk", "baile funk", "funk mandelao", "mandelão", "automotivo", "montagem", "brega funk", "phonk", "funk")
            ),
            StyleProfile(
                label = "Drum & Bass",
                searchQueries = listOf("drum and bass", "dnb liquid", "jungle dnb"),
                familyKeywords = listOf("dnb", "drum and bass", "drum & bass", "liquid dnb", "jungle", "neurofunk")
            ),
            StyleProfile(
                label = "Dubstep",
                searchQueries = listOf("dubstep", "riddim bass", "melodic dubstep"),
                familyKeywords = listOf("dubstep", "riddim", "brostep", "bass music")
            ),
            StyleProfile(
                label = "Techno",
                searchQueries = listOf("techno music", "hard techno", "melodic techno"),
                familyKeywords = listOf("techno", "industrial", "rave", "acid techno")
            ),
            StyleProfile(
                label = "House",
                searchQueries = listOf("house music", "deep house", "tech house"),
                familyKeywords = listOf("house", "deep house", "tech house", "afro house", "progressive house")
            ),
            StyleProfile(
                label = "Trance",
                searchQueries = listOf("trance music", "uplifting trance", "psytrance"),
                familyKeywords = listOf("trance", "psytrance", "goa", "uplifting trance")
            ),
            StyleProfile(
                label = "Drill",
                searchQueries = listOf("uk drill", "drill rap", "ny drill"),
                familyKeywords = listOf("drill", "uk drill", "ny drill")
            ),
            StyleProfile(
                label = "Afrobeats",
                searchQueries = listOf("afrobeats", "amapiano hits", "afro fusion"),
                familyKeywords = listOf("afrobeats", "afrobeat", "amapiano", "burna boy", "wizkid", "rema", "tems", "asake")
            ),
            StyleProfile(
                label = "Reggaeton",
                searchQueries = listOf("reggaeton hits", "latin urban", "perreo"),
                familyKeywords = listOf("reggaeton", "perreo", "latin", "bachata", "dembow", "bad bunny", "feid")
            ),
            StyleProfile(
                label = "Metal",
                searchQueries = listOf("heavy metal", "metalcore", "rock metal"),
                familyKeywords = listOf("metal", "metalcore", "deathcore", "nu metal", "heavy metal", "rock")
            ),
            StyleProfile(
                label = "Jazz",
                searchQueries = listOf("jazz music", "smooth jazz", "bossa nova"),
                familyKeywords = listOf("jazz", "bossa nova", "bebop", "blues", "sax")
            ),
            StyleProfile(
                label = "Ambient",
                searchQueries = listOf("ambient music", "space ambient", "drone ambient"),
                familyKeywords = listOf("ambient", "soundscape", "drone", "meditation")
            ),
            StyleProfile(
                label = "Hip-Hop & Rap",
                searchQueries = listOf("hip hop rap", "rap hits", "trap rap"),
                familyKeywords = listOf("hip hop", "hip-hop", "rap", "trap", "freestyle", "boom bap")
            ),
            StyleProfile(
                label = "R&B",
                searchQueries = listOf("r&b soul", "contemporary rnb", "late night r&b"),
                familyKeywords = listOf("r&b", "rnb", "soul", "neo soul")
            ),
            StyleProfile(
                label = "Rock",
                searchQueries = listOf("rock music", "alt rock", "indie rock"),
                familyKeywords = listOf("rock", "punk", "grunge", "alt rock", "guitar")
            ),
            StyleProfile(
                label = "Electronic",
                searchQueries = listOf("electronic edm", "future bass", "edm hits"),
                familyKeywords = listOf("electronic", "edm", "future bass", "electro", "synth")
            ),
            StyleProfile(
                label = "Indie",
                searchQueries = listOf("indie music", "indie pop", "dream pop"),
                familyKeywords = listOf("indie", "bedroom pop", "dream pop", "acoustic")
            )
        )

        // Match primary explicit label/subgenre triggers first
        return profiles.firstOrNull { profile ->
            val triggers = when (profile.label) {
                "Brazilian Phonk" -> listOf("brazilian phonk", "brazillian phonk", "phonk brasileiro", "br phonk", "brazil phonk", "montagem phonk", "funk automotivo", "mandelao", "mandelão", "montagem")
                else -> profile.familyKeywords.take(8)
            }
            triggers.any { keywordMatches(hay, it) } ||
                (profile.scriptRegex?.containsMatchIn("$title $artist") == true)
        }
    }

    private fun keywordMatches(haystack: String, keyword: String): Boolean {
        if (keyword.length <= 4 && keyword.all { it.isLetterOrDigit() }) {
            return Regex("""\b${Regex.escape(keyword)}\b""").containsMatchIn(haystack)
        }
        return haystack.contains(keyword)
    }

    private fun matchesStyle(track: OnlineTrack, style: StyleProfile): Boolean {
        val hay = "${track.title} ${track.artist} ${track.genre}".lowercase()
        if (style.scriptRegex?.containsMatchIn("${track.title} ${track.artist}") == true) return true
        return style.familyKeywords.any { keywordMatches(hay, it) }
    }

    private fun scoreForStyle(track: OnlineTrack, style: StyleProfile, seedDurationSec: Long): Int {
        val titleLower = track.title.lowercase()
        val artistLower = track.artist.lowercase()
        val genreLower = track.genre.lowercase()
        val hay = "$titleLower $artistLower $genreLower"

        var score = 0
        if (style.scriptRegex?.containsMatchIn("${track.title} ${track.artist}") == true) {
            score += 6
        }
        for (kw in style.familyKeywords) {
            if (keywordMatches(genreLower, kw)) score += 5
            if (keywordMatches(titleLower, kw)) score += 4
            else if (keywordMatches(artistLower, kw)) score += 3
        }
        // Extra boost for Brazilian Phonk specificity so montagem/brazil phonk ranks above generic phonk
        if (style.label == "Brazilian Phonk") {
            if (hay.contains("brazil") || hay.contains("brazill") || hay.contains("brasil") || hay.contains("montagem")) {
                score += 4
            }
        }
        // Gently prefer individual playable tracks over huge 12+ min compilations
        when {
            track.durationSeconds in 35L..420L -> score += 2
            track.durationSeconds > 720L -> score -= 2
        }
        return score
    }

    private fun rankAndFilterByStyle(
        candidates: List<OnlineTrack>,
        style: StyleProfile,
        seedDurationSec: Long,
        minStrictCount: Int = 10
    ): List<OnlineTrack> {
        val strict = candidates.filter { matchesStyle(it, style) }
            .sortedByDescending { scoreForStyle(it, style, seedDurationSec) }
        return if (strict.size >= minStrictCount) {
            strict
        } else {
            // Only keep non-matching tracks if search returned virtually nothing matching
            if (strict.isNotEmpty()) strict else candidates
        }
    }

    private fun buildFilterQuery(
        title: String,
        artist: String,
        filter: UpNextFilter,
        genreHint: String = ""
    ): String {
        val coreTitle = NewPipeService.extractCoreTitle(title)
        val cleanArtist = artist
            .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\b(unknown|various artists|official|vevo)\b""", RegexOption.IGNORE_CASE), "")
            .trim()
        val style = detectStyleProfile(title, cleanArtist, genreHint)

        if (style != null) {
            val baseStyleQuery = style.searchQueries.first()
            // Never duplicate a genre-named uploader like "Brazillian phonk" onto "brazilian phonk"
            val artistLower = cleanArtist.lowercase()
            val artistDuplicatesStyle = artistLower.isBlank() ||
                artistLower.contains(style.label.lowercase()) ||
                style.familyKeywords.take(5).any { keywordMatches(artistLower, it) } ||
                artistLower.contains("top 10") || artistLower.contains("playlist") || artistLower.contains("mix")
            val seed = if (!artistDuplicatesStyle && filter == UpNextFilter.FAMILIAR) {
                "$cleanArtist ${style.label.lowercase()}"
            } else {
                baseStyleQuery
            }
            return when (filter) {
                UpNextFilter.FAMILIAR -> if (!artistDuplicatesStyle) "$cleanArtist top tracks" else "$baseStyleQuery hits"
                UpNextFilter.PARTY -> "$seed party"
                UpNextFilter.WORKOUT -> "$seed gym workout"
                UpNextFilter.CHILL -> "$seed chill"
            }
        }

        val seedContext = when {
            cleanArtist.isNotBlank() -> cleanArtist
            else -> coreTitle.ifBlank { title }
        }
        return when (filter) {
            UpNextFilter.FAMILIAR -> if (cleanArtist.isNotBlank()) "$cleanArtist top tracks" else "$seedContext hits"
            UpNextFilter.PARTY -> "$seedContext party hits"
            UpNextFilter.WORKOUT -> "$seedContext workout gym"
            UpNextFilter.CHILL -> "$seedContext chill night vibe"
        }
    }

}
