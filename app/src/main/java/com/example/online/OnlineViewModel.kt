package com.example.online

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.diagnostics.AppDiagnostics
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.Page

enum class OnlineSearchFilter(val label: String) {
    SONGS("Songs"),
    PLAYLISTS("Playlists")
}

enum class UpNextFilter(val label: String) {
    DISCOVER("Discover"),
    FAMILIAR("Familiar"),
    PARTY("Party"),
    PUMP_UP("Pump-up"),
    WORKOUT("Workout"),
    CHILL("Chill")
}

data class UpNextQueueState(
    val seedKey: String = "",
    val seedTitle: String = "",
    val seedArtist: String = "",
    val seedPageUrl: String = "",
    val activeFilter: UpNextFilter = UpNextFilter.DISCOVER,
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

data class OnlineMixShelf(
    val id: String,
    val title: String,
    val subtitle: String,
    val tracks: List<OnlineTrack>
)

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
    // SoundCloud Home / Explore shelves
    val trendingTracks: List<OnlineTrack> = emptyList(),
    val quickPicks: List<OnlineTrack> = emptyList(),
    val madeForYouTracks: List<OnlineTrack> = emptyList(),
    val madeForYouSubtitle: String = "Fresh picks tuned to your listening",
    val becauseYouLikeTitle: String = "",
    val becauseYouLikeTracks: List<OnlineTrack> = emptyList(),
    val mixedForYouShelves: List<OnlineMixShelf> = emptyList(),
    val starterGenresSeeded: List<String> = emptyList(),
    val recommendedPlaylists: List<OnlinePlaylist> = emptyList(),
    val isLoadingHome: Boolean = false,
    val isLoadingCharts: Boolean = false,
    // Selected SoundCloud playlist viewer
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
    val isSearchingLibrary: Boolean = false
)

class OnlineViewModel(application: Application) : AndroidViewModel(application) {
    private val personalizationStore = OnlinePersonalizationStore(application)
    private val galaPreferStore = (application as? com.example.GalaApplication)?.galaPreferStore
    private val sessionPlayedUrls = LinkedHashSet<String>()

    private val _uiState = MutableStateFlow(OnlineUiState())
    val uiState: StateFlow<OnlineUiState> = _uiState.asStateFlow()

    private val _upNextState = MutableStateFlow(UpNextQueueState())
    val upNextState: StateFlow<UpNextQueueState> = _upNextState.asStateFlow()

    private var searchJob: Job? = null
    private var liveSearchJob: Job? = null
    private var homeJob: Job? = null
    private var chartsJob: Job? = null
    private var playlistJob: Job? = null
    private var resolveJob: Job? = null
    private var preloadJob: Job? = null
    private var upNextJob: Job? = null
    private var loadMoreJob: Job? = null
    private var quickSearchJob: Job? = null
    private var librarySearchJob: Job? = null
    private var lastQueryUsed: String = ""
    private var activeStyleProfile: StyleProfile? = null
    private var loadMoreVariantIndex = 0
    private var homeLoadedOnce = false

    private data class PreloadedStreamEntry(
        val stream: ResolvedAudioStream,
        val cachedAtMs: Long
    )
    private val preloadedStreams = java.util.concurrent.ConcurrentHashMap<String, PreloadedStreamEntry>()
    private val preloadedAudioFallbacks = java.util.concurrent.ConcurrentHashMap<String, PreloadedStreamEntry>()
    private val preloadTtlMs = 20L * 60_000L // 20 min TTL so signed URLs stay fresh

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

    /**
     * Preloads (pre-resolves) the next 5 tracks in the Up Next queue sequentially in the
     * background so skipping/advancing starts immediately. For YouTube Music tracks (which play
     * instantly via YouTube IFrame Player), preloads their SoundCloud audio fallback so switching
     * to Audio mode or recovering from an embed-blocked video is also instant.
     */
    private fun schedulePreloadNextFive(currentPageUrl: String?) {
        if (!_uiState.value.onlineEnabled) return
        val queue = _upNextState.value.tracks
        if (queue.isEmpty()) return
        val curIdx = if (!currentPageUrl.isNullOrBlank()) {
            queue.indexOfFirst { it.pageUrl == currentPageUrl }
        } else -1
        val startIdx = (curIdx + 1).coerceAtLeast(0)
        if (startIdx >= queue.size) return
        val nextFive = queue.subList(startIdx, minOf(startIdx + 5, queue.size))
            .filter { candidate ->
                if (candidate.pageUrl.isBlank()) return@filter false
                if (NewPipeService.isYouTubeUrl(candidate.pageUrl)) {
                    getValidPreloadedAudioFallback(candidate.pageUrl) == null
                } else {
                    getValidPreloadedStream(candidate.pageUrl) == null
                }
            }
        if (nextFive.isEmpty()) return

        preloadJob?.cancel()
        preloadJob = viewModelScope.launch {
            for (candidate in nextFive) {
                if (!_uiState.value.onlineEnabled) break
                val isYt = NewPipeService.isYouTubeUrl(candidate.pageUrl)
                if (isYt) {
                    if (getValidPreloadedAudioFallback(candidate.pageUrl) != null) continue
                } else {
                    if (getValidPreloadedStream(candidate.pageUrl) != null) continue
                }
                val res = runCatching {
                    NewPipeService.resolveWithSoundCloudFallback(
                        track = candidate,
                        context = getApplication(),
                        forceAudioFallback = isYt
                    )
                }.getOrNull()
                if (res is OnlineResult.Success) {
                    val targetMap = if (isYt) preloadedAudioFallbacks else preloadedStreams
                    targetMap[candidate.pageUrl] = PreloadedStreamEntry(
                        stream = res.data,
                        cachedAtMs = System.currentTimeMillis()
                    )
                    if (targetMap.size > 30) {
                        val oldestKey = targetMap.entries.minByOrNull { it.value.cachedAtMs }?.key
                        if (oldestKey != null) targetMap.remove(oldestKey)
                    }
                }
            }
        }
    }

    init {
        viewModelScope.launch {
            personalizationStore.state.collect { pState ->
                val genres = pState.topGenres(4)
                _uiState.update {
                    it.copy(
                        likedUrls = pState.likedUrls,
                        likedTracks = pState.likedTracks,
                        recentTracks = pState.recentTracks,
                        recentQueries = pState.recentQueries,
                        topGenres = genres
                    )
                }
                rebuildLibraryRelatedFromCache(pState.recentTracks, genres)
            }
        }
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

        preloadedStreams.clear()
        preloadedAudioFallbacks.clear()
        sessionPlayedUrls.clear()
        lastQueryUsed = ""
        activeStyleProfile = null
        loadMoreVariantIndex = 0
        lastRelatedGenreSeed = ""
        lastAdaptedSeedKey = ""
        homeLoadedOnce = false

        _upNextState.value = UpNextQueueState()
        _uiState.update { state ->
            state.copy(
                query = "",
                searchResults = emptyList(),
                searchPlaylists = emptyList(),
                isSearching = false,
                trendingTracks = emptyList(),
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
     * Immediately seeds the Home feed and initial Up Next queue from onboarding starter genres.
     */
    fun seedFromStarterGenres(genres: List<String>) {
        val cleaned = genres.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty()) return
        _uiState.update { it.copy(starterGenresSeeded = cleaned) }
        viewModelScope.launch {
            personalizationStore.seedStarterGenres(cleaned)
            homeLoadedOnce = false
            loadHomeFeed(forceRefresh = true)
            val seedQuery = cleaned.first()
            if (NewPipeConfig.ONLINE_ENABLED && _upNextState.value.tracks.isEmpty()) {
                val res = NewPipeService.search(seedQuery)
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
            val query = buildFilterQuery(cleanTitle, artist, UpNextFilter.DISCOVER, genreHint)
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
                        madeForYouSubtitle = "Tuned to $labelTopic"
                    )
                }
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
            val combined = NewPipeService.deduplicateTracks(ytmFiltered + scRanked).take(70)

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
        if (trimmed.isBlank()) {
            searchJob?.cancel()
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

    fun loadHomeIfNeeded() {
        val state = _uiState.value
        if (!state.onlineEnabled || state.isLoadingHome) return
        if (homeLoadedOnce && state.trendingTracks.isNotEmpty()) return
        loadHomeFeed(forceRefresh = false)
    }

    fun loadHomeFeed(forceRefresh: Boolean = true) {
        val state = _uiState.value
        if (!state.onlineEnabled) return
        if (!forceRefresh && homeLoadedOnce && state.trendingTracks.isNotEmpty()) return
        homeLoadedOnce = true
        homeJob?.cancel()
        homeJob = viewModelScope.launch {
            _uiState.update {
                it.copy(isLoadingHome = true, errorMessage = null)
            }
            val pState = personalizationStore.state.value
            val skipped = pState.skippedUrls
            val topArtists = pState.topArtists(4)
            val starterSeed = _uiState.value.starterGenresSeeded.ifEmpty {
                galaPreferStore?.state?.value?.selectedStarterGenres.orEmpty()
            }
            val topGenres = (pState.topGenres(4) + starterSeed).distinct().take(6)
            val latestSc = pState.recentTracks.firstOrNull() ?: pState.likedTracks.firstOrNull()

            val ytmTrendingGenreQuery = when {
                _uiState.value.selectedGenre != SoundCloudGenre.ALL_MUSIC -> "${_uiState.value.selectedGenre.label} trending songs"
                _uiState.value.chartKind == SoundCloudChartKind.NEW_AND_HOT -> "new trending songs 2025"
                else -> ""
            }
            val ytmTrendingDeferred = async {
                NewPipeService.fetchYouTubeMusicTrendingSongs(
                    genreQuery = ytmTrendingGenreQuery,
                    limit = 35
                )
            }

            val chartsDeferred = async {
                NewPipeService.getSoundCloudCharts(
                    chartKind = _uiState.value.chartKind,
                    genre = _uiState.value.selectedGenre,
                    limit = 75
                )
            }

            val playlistQuery = when {
                topGenres.isNotEmpty() -> "${topGenres.first()} mix playlist"
                _uiState.value.selectedGenre != SoundCloudGenre.ALL_MUSIC -> "${_uiState.value.selectedGenre.label} mix"
                else -> "chill hits mix playlist"
            }
            val playlistsDeferred = async {
                NewPipeService.searchSoundCloudPlaylists(playlistQuery, limit = 12)
            }

            val quickPicksQuery = when {
                topArtists.isNotEmpty() -> "${topArtists.first()} ${topGenres.firstOrNull().orEmpty()}".trim()
                topGenres.isNotEmpty() -> "${topGenres.first()} popular"
                else -> "popular electronic hip hop"
            }
            val quickPicksDeferred = async {
                NewPipeService.search(quickPicksQuery)
            }

            val becauseLabel = when {
                topGenres.isNotEmpty() -> topGenres.first()
                topArtists.isNotEmpty() -> topArtists.first()
                latestSc != null -> latestSc.artist.ifBlank { latestSc.title.take(18) }
                else -> "Discovery"
            }
            val madeForYouDeferred = async {
                if (latestSc != null) {
                    val rel = NewPipeService.fetchSoundCloudRelatedTracks(
                        trackPageUrl = latestSc.pageUrl,
                        excludeSeedTitle = latestSc.title,
                        limit = 40
                    )
                    if (rel is OnlineResult.Success && rel.data.isNotEmpty()) {
                        Pair("Based on ${latestSc.title.take(28)}", rel.data)
                    } else {
                        val fallbackQ = "${topArtists.firstOrNull() ?: topGenres.firstOrNull() ?: "viral"} mix"
                        val searchRes = NewPipeService.search(fallbackQ)
                        Pair(
                            if (topArtists.isNotEmpty()) "Because you play ${topArtists.first()}"
                            else "Made for your vibe",
                            (searchRes as? OnlineResult.Success)?.data.orEmpty()
                        )
                    }
                } else {
                    val seedQ = topGenres.firstOrNull()?.let { "$it hits mix" } ?: "indie lofi electronic hits"
                    val searchRes = NewPipeService.search(seedQ)
                    Pair("Made for discovery", (searchRes as? OnlineResult.Success)?.data.orEmpty())
                }
            }

            // Build 5–6 diverse mix themes in parallel (20–30 tracks per mix)
            val mixTopics = (topGenres + listOf("Chill Lo-Fi", "Night Drive Phonk", "Workout Energy", "Indie Feel Good", "Late Night Electronic", "Global Hits"))
                .distinct()
                .take(6)
            val mixDeferreds = mixTopics.map { topic ->
                async {
                    val res = NewPipeService.search("$topic mix")
                    topic to (res as? OnlineResult.Success)?.data.orEmpty()
                }
            }

            val ytmTrendingRes = ytmTrendingDeferred.await()
            val chartsRes = chartsDeferred.await()
            val playlistsRes = playlistsDeferred.await()
            val quickPicksRes = quickPicksDeferred.await()
            val (madeSubtitle, madeRaw) = madeForYouDeferred.await()
            val mixResults = mixDeferreds.map { it.await() }

            val ytmTrending = (ytmTrendingRes as? OnlineResult.Success)?.data
                .orEmpty()
                .filterNot { it.pageUrl in skipped }
                .take(35)
            val scChartsBackup = when (chartsRes) {
                is OnlineResult.Success -> enforceNoBackToBackArtist(
                    chartsRes.data.filterNot { it.pageUrl in skipped },
                    limit = 45
                )
                else -> emptyList()
            }
            val trending = ytmTrending.ifEmpty { scChartsBackup }

            // Cross-shelf deduplication so the same 3–4 songs don't repeat everywhere
            val usedUrls = LinkedHashSet<String>()
            trending.take(15).forEach { usedUrls.add(it.pageUrl) }

            val qpPool = NewPipeService.deduplicateTracks(
                (quickPicksRes as? OnlineResult.Success)?.data.orEmpty() +
                    pState.likedTracks.take(4) +
                    scChartsBackup.drop(10) +
                    mixResults.flatMap { it.second }.take(30)
            ).filterNot { it.pageUrl in skipped || it.pageUrl in usedUrls }

            val quickPicks = enforceNoBackToBackArtist(
                qpPool.ifEmpty { scChartsBackup.ifEmpty { trending } },
                limit = 24
            )
            quickPicks.forEach { usedUrls.add(it.pageUrl) }

            val becausePool = NewPipeService.deduplicateTracks(
                madeRaw + mixResults.firstOrNull()?.second.orEmpty()
            ).filterNot { it.pageUrl in skipped || it.pageUrl in usedUrls }
            val becauseTracks = enforceNoBackToBackArtist(
                becausePool.ifEmpty { qpPool },
                limit = 20
            )
            becauseTracks.forEach { usedUrls.add(it.pageUrl) }

            val madeForYou = enforceNoBackToBackArtist(
                NewPipeService.deduplicateTracks(madeRaw + trending.take(20))
                    .filterNot { it.pageUrl in skipped },
                limit = 30
            )

            val allBackupPool = NewPipeService.deduplicateTracks(
                trending + quickPicks + madeForYou + mixResults.flatMap { it.second }
            ).filterNot { it.pageUrl in skipped }

            val mixedShelves = mixResults.mapIndexedNotNull { idx, (topic, rawTracks) ->
                val mixStyle = detectStyleProfile(topic, "")
                val topicTracks = if (mixStyle != null) {
                    val matchingRaw = rawTracks.filter { matchesStyle(it, mixStyle) }
                    val matchingBackup = allBackupPool.filter { matchesStyle(it, mixStyle) }
                    val pool = if (matchingRaw.size >= 6) matchingRaw + matchingBackup else rawTracks
                    rankAndFilterByStyle(
                        NewPipeService.deduplicateTracks(pool).filterNot { it.pageUrl in skipped },
                        mixStyle,
                        seedDurationSec = 210L,
                        minStrictCount = 6
                    )
                } else {
                    NewPipeService.deduplicateTracks(rawTracks.ifEmpty { allBackupPool.drop(idx * 5) })
                        .filterNot { it.pageUrl in skipped }
                }
                val dedup = enforceNoBackToBackArtist(topicTracks, limit = 28)
                if (dedup.size < 4) null
                else OnlineMixShelf(
                    id = "sc_mix_${idx}_${topic.lowercase().replace(Regex("[^a-z0-9]+"), "_")}",
                    title = "$topic Mix",
                    subtitle = "${dedup.size} tracks · Curated for you",
                    tracks = dedup
                )
            }.take(6)

            val playlists = (playlistsRes as? OnlineResult.Success)?.data.orEmpty()

            val firstError = if (trending.isEmpty() && quickPicks.isEmpty()) {
                when (chartsRes) {
                    is OnlineResult.Error -> chartsRes.message
                    is OnlineResult.Unavailable -> chartsRes.message
                    is OnlineResult.RateLimited -> chartsRes.message
                    is OnlineResult.Disabled -> chartsRes.message
                    else -> null
                }
            } else null

            _uiState.update {
                it.copy(
                    trendingTracks = trending,
                    quickPicks = quickPicks,
                    madeForYouTracks = madeForYou,
                    madeForYouSubtitle = madeSubtitle,
                    becauseYouLikeTitle = "Because you like $becauseLabel",
                    becauseYouLikeTracks = becauseTracks,
                    mixedForYouShelves = mixedShelves,
                    recommendedPlaylists = playlists,
                    isLoadingHome = false,
                    errorMessage = firstError
                )
            }
            rebuildLibraryRelatedFromCache(pState.recentTracks, pState.topGenres(4))
        }
    }

    private fun refreshCharts(kind: SoundCloudChartKind, genre: SoundCloudGenre) {
        chartsJob?.cancel()
        chartsJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingCharts = true, errorMessage = null) }
            val skipped = personalizationStore.state.value.skippedUrls
            val genreQuery = when {
                genre != SoundCloudGenre.ALL_MUSIC -> "${genre.label} trending songs"
                kind == SoundCloudChartKind.NEW_AND_HOT -> "new trending songs 2025"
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
            when (val res = NewPipeService.getSoundCloudCharts(kind, genre, limit = 75)) {
                is OnlineResult.Success -> {
                    val tracks = res.data.filterNot { it.pageUrl in skipped }
                    _uiState.update {
                        it.copy(trendingTracks = tracks, isLoadingCharts = false)
                    }
                }
                is OnlineResult.Error -> {
                    AppDiagnostics.error("SoundCloud", "Charts failed: ${res.message}", code = "CHARTS_ERR")
                    _uiState.update { it.copy(isLoadingCharts = false, errorMessage = res.message) }
                }
                is OnlineResult.Unavailable -> {
                    AppDiagnostics.warn("SoundCloud", "Charts unavailable: ${res.message}", code = "CHARTS_UNAVAIL")
                    _uiState.update { it.copy(isLoadingCharts = false, errorMessage = res.message) }
                }
                is OnlineResult.RateLimited -> {
                    AppDiagnostics.warn("SoundCloud", "Charts rate limited: ${res.message}", code = "HTTP_429")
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
                    AppDiagnostics.error("SoundCloud", "Playlist load failed: ${res.message}", code = "PLAYLIST_ERR")
                    _uiState.update { it.copy(isLoadingPlaylist = false, errorMessage = res.message) }
                }
                is OnlineResult.Unavailable -> {
                    AppDiagnostics.warn("SoundCloud", "Playlist unavailable: ${res.message}", code = "PLAYLIST_UNAVAIL")
                    _uiState.update { it.copy(isLoadingPlaylist = false, errorMessage = res.message) }
                }
                is OnlineResult.RateLimited -> {
                    AppDiagnostics.warn("SoundCloud", "Playlist rate limited: ${res.message}", code = "HTTP_429")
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
            when (val res = NewPipeService.search(q)) {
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
            personalizationStore.toggleLike(track)
            val nowLiked = track.pageUrl !in _uiState.value.likedUrls
            galaPreferStore?.setTrackLiked("sc:${track.pageUrl}", nowLiked)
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
        onReady: (ResolvedAudioStream) -> Unit
    ) {
        if (!_uiState.value.onlineEnabled) return
        // Instant playback if this track is one of the preloaded next 5 songs!
        val cachedStream = getValidPreloadedStream(track.pageUrl)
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
                    trackId = "sc:${track.pageUrl.ifBlank { cachedStream.streamUrl }}",
                    genre = enrichedGenre,
                    artist = cachedStream.artist,
                    weightDelta = 1.2f
                )
            }
            adaptHomeForPlayedTrack(
                title = cachedStream.title,
                artist = cachedStream.artist,
                sourcePageUrl = cachedStream.sourcePageUrl,
                genreHint = enrichedGenre
            )
            _uiState.update { it.copy(isResolvingStream = false, resolvingPageUrl = null, errorMessage = null) }
            _upNextState.update {
                it.copy(
                    activePageUrl = track.pageUrl,
                    resolvingPageUrl = null,
                    errorMessage = null,
                    fallbackMessage = when {
                        cachedStream.isFallback && isYtMusicTrack -> "Audio fallback · SoundCloud"
                        cachedStream.isFallback -> "Playing alternate SoundCloud upload"
                        else -> null
                    }
                )
            }
            onReady(cachedStream)
            schedulePreloadNextFive(track.pageUrl)
            return
        }

        resolveJob?.cancel()
        resolveJob = viewModelScope.launch {
            _uiState.update {
                it.copy(isResolvingStream = true, resolvingPageUrl = track.pageUrl, errorMessage = null)
            }
            val isYtMusicTrack = NewPipeService.isYouTubeUrl(track.pageUrl)
            _upNextState.update {
                it.copy(
                    activePageUrl = if (keepExistingQueue) track.pageUrl else it.activePageUrl,
                    resolvingPageUrl = track.pageUrl,
                    errorMessage = null,
                    fallbackMessage = if (isYtMusicTrack) "Opening YouTube player…" else null
                )
            }
            when (val result = NewPipeService.resolveWithSoundCloudFallback(track, getApplication())) {
                is OnlineResult.Success -> {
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
                        trackId = "sc:${track.pageUrl.ifBlank { stream.streamUrl }}",
                        genre = enrichedGenre,
                        artist = stream.artist,
                        weightDelta = 1.2f
                    )
                    adaptHomeForPlayedTrack(
                        title = stream.title,
                        artist = stream.artist,
                        sourcePageUrl = stream.sourcePageUrl,
                        genreHint = enrichedGenre
                    )
                    _uiState.update { it.copy(isResolvingStream = false, resolvingPageUrl = null) }
                    _upNextState.update {
                        it.copy(
                            activePageUrl = track.pageUrl,
                            resolvingPageUrl = null,
                            fallbackMessage = when {
                                stream.isFallback && isYtMusicTrack -> "Audio fallback · SoundCloud"
                                stream.isFallback -> "Playing alternate SoundCloud upload"
                                else -> null
                            }
                        )
                    }
                    onReady(stream)
                    schedulePreloadNextFive(track.pageUrl)
                }
                is OnlineResult.Disabled -> handleResolveFailure(result.message)
                is OnlineResult.Unavailable -> handleResolveFailure(result.message)
                is OnlineResult.RateLimited -> handleResolveFailure(result.message)
                is OnlineResult.Error -> handleResolveFailure(result.message)
            }
        }
    }

    private fun handleResolveFailure(message: String) {
        AppDiagnostics.error("SoundCloud", "Stream resolve failed: $message", code = "RESOLVE_ERR")
        _uiState.update {
            it.copy(isResolvingStream = false, resolvingPageUrl = null, errorMessage = message)
        }
        _upNextState.update {
            it.copy(resolvingPageUrl = null, errorMessage = message)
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
        reasonLabel: String = "Audio mode · SoundCloud",
        onReady: (ResolvedAudioStream, Long) -> Unit
    ) {
        if (!_uiState.value.onlineEnabled) {
            handleResolveFailure("Online features are disabled.")
            return
        }
        val cachedAudio = getValidPreloadedAudioFallback(stream.sourcePageUrl)
        if (cachedAudio != null) {
            _uiState.update { it.copy(isResolvingStream = false, resolvingPageUrl = null, errorMessage = null) }
            _upNextState.update { it.copy(fallbackMessage = reasonLabel) }
            onReady(cachedAudio, positionMs)
            return
        }
        reResolveExpiredStream(
            stream = stream,
            positionMs = positionMs,
            forceAudio = true,
            reasonLabel = reasonLabel,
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
        reasonLabel: String = "Audio fallback · SoundCloud",
        onReady: (ResolvedAudioStream, Long) -> Unit
    ) {
        if (!_uiState.value.onlineEnabled) {
            handleResolveFailure("Online features are disabled.")
            return
        }
        resolveJob?.cancel()
        resolveJob = viewModelScope.launch {
            _uiState.update { it.copy(isResolvingStream = true, errorMessage = null) }
            NewPipeService.resetSoundCloudClientId()
            val shouldForceAudio = forceAudio || stream.hasVideo || stream.isYouTubeIframe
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
                service = if (NewPipeService.isYouTubeUrl(stream.sourcePageUrl)) OnlineService.YOUTUBE_MUSIC else OnlineService.SOUNDCLOUD,
                viewCount = stream.viewCount,
                genre = stream.genre
            )
            when (
                val result = NewPipeService.resolveWithSoundCloudFallback(
                    track = retryTrack,
                    context = getApplication(),
                    forceAudioFallback = shouldForceAudio
                )
            ) {
                is OnlineResult.Success -> {
                    val recovered = result.data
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
                            "Switched to SoundCloud audio for '${stream.title}' (resuming at ${positionMs}ms)"
                        } else {
                            "Recovered stream URL for '${stream.title}' (resuming at ${positionMs}ms)"
                        },
                        code = "RECOVER_OK"
                    )
                    _uiState.update { it.copy(isResolvingStream = false, resolvingPageUrl = null) }
                    _upNextState.update {
                        it.copy(
                            fallbackMessage = if (shouldForceAudio) reasonLabel else it.fallbackMessage
                        )
                    }
                    onReady(recovered, positionMs)
                }
                is OnlineResult.Disabled -> handleResolveFailure(result.message)
                is OnlineResult.Unavailable -> handleResolveFailure(result.message)
                is OnlineResult.RateLimited -> handleResolveFailure(result.message)
                is OnlineResult.Error -> handleResolveFailure(result.message)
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

        val current = _upNextState.value

        // Keep queue list identical when navigating between tracks already in the queue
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
            if (sourcePageUrl.isNotBlank() && current.activePageUrl == sourcePageUrl) {
                return
            }
        }

        val key = "${cleanTitle.lowercase()}|${cleanArtist.lowercase()}|${sourcePageUrl.lowercase()}"
        if (!forceRefresh && current.seedKey == key && current.activeFilter == filter &&
            (current.tracks.isNotEmpty() || current.isLoadingInitial)
        ) {
            return
        }

        val matchedGenre = genreHint.ifBlank {
            _uiState.value.recentTracks.firstOrNull { it.pageUrl == sourcePageUrl && sourcePageUrl.isNotBlank() }?.genre.orEmpty()
        }
        val style = detectStyleProfile(cleanTitle, cleanArtist, matchedGenre)
        val query = buildFilterQuery(cleanTitle, cleanArtist, filter, matchedGenre)
        activeStyleProfile = style
        lastQueryUsed = query
        loadMoreVariantIndex = 0
        upNextJob?.cancel()
        loadMoreJob?.cancel()
        upNextJob = viewModelScope.launch {
            _upNextState.update {
                it.copy(
                    seedKey = key,
                    seedTitle = cleanTitle,
                    seedArtist = cleanArtist,
                    seedPageUrl = sourcePageUrl,
                    activeFilter = filter,
                    tracks = if (forceRefresh || it.seedKey != key || it.activeFilter != filter) emptyList() else it.tracks,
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
            val searchCollected = mutableListOf<OnlineTrack>()
            val relatedCollected = mutableListOf<OnlineTrack>()
            var firstFailure: OnlineResult<*>? = null

            // Primary recommendation engine: search the exact song on YouTube Music and pull its Radio/Up Next
            val ytmDeferred = async {
                NewPipeService.fetchYouTubeMusicRecommendations(
                    title = cleanTitle,
                    artist = cleanArtist,
                    excludeSeedTitle = cleanTitle,
                    limit = 30
                )
            }

            if (style != null) {
                // Genre-locked SoundCloud supplement in parallel (so queue always hits 25-40 tracks)
                val moodSuffix = when (filter) {
                    UpNextFilter.PARTY -> " party"
                    UpNextFilter.PUMP_UP -> " aggressive energy"
                    UpNextFilter.WORKOUT -> " gym workout"
                    UpNextFilter.CHILL -> " chill"
                    UpNextFilter.FAMILIAR -> " hits"
                    UpNextFilter.DISCOVER -> ""
                }
                val styleQueries = (listOf(query) + style.searchQueries.map { "$it$moodSuffix".trim() })
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .take(2)

                val searchDeferreds = styleQueries.map { q -> async { NewPipeService.search(q) } }

                (ytmDeferred.await() as? OnlineResult.Success)?.let { ytmCollected += it.data }
                searchDeferreds.forEach { d ->
                    when (val res = d.await()) {
                        is OnlineResult.Success -> searchCollected += res.data
                        else -> if (firstFailure == null) firstFailure = res
                    }
                }
            } else {
                val scSearchDeferred = async { NewPipeService.search(query) }
                val relDeferred = if (NewPipeService.isSoundCloudUrl(sourcePageUrl) &&
                    (filter == UpNextFilter.DISCOVER || filter == UpNextFilter.FAMILIAR)
                ) {
                    async {
                        NewPipeService.fetchSoundCloudRelatedTracks(
                            trackPageUrl = sourcePageUrl,
                            excludeSeedTitle = cleanTitle,
                            limit = 30
                        )
                    }
                } else null

                (ytmDeferred.await() as? OnlineResult.Success)?.let { ytmCollected += it.data }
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
                            AppDiagnostics.warn("SoundCloud", "Up Next unavailable: ${fail.message}", code = "UPNEXT_UNAVAIL")
                            fail.message
                        }
                        is OnlineResult.RateLimited -> {
                            AppDiagnostics.warn("SoundCloud", "Up Next rate limited: ${fail.message}", code = "HTTP_429")
                            _uiState.update { st -> st.copy(errorMessage = fail.message) }
                            fail.message
                        }
                        is OnlineResult.Error -> {
                            AppDiagnostics.error("SoundCloud", "Up Next failed: ${fail.message}", code = "UPNEXT_ERR")
                            fail.message
                        }
                        else -> "No recommendations found."
                    }
                    _upNextState.update { it.copy(isLoadingInitial = false, errorMessage = msg) }
                    return@launch
                }
            }

            // Cached Home backup: ONLY include matching tracks when genre-locked
            val rawCached = _uiState.value.quickPicks + _uiState.value.trendingTracks
            val cachedBackup = if (style != null) {
                rawCached.filter { matchesStyle(it, style) }
            } else if (ytmCollected.size + searchCollected.size + relatedCollected.size < 25) {
                rawCached
            } else {
                emptyList()
            }

            // Filter SoundCloud supplement strictly by genre when detected; keep YT Music recommendations primary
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

            // Pure YouTube Music radio queue in EXACT order when available; only fall back to
            // genre-locked SoundCloud tracks if YouTube Music returns empty.
            val cleaned = if (ytmFiltered.isNotEmpty()) {
                ytmFiltered.take(40)
            } else {
                enforceNoBackToBackArtist(
                    scRanked,
                    initialLastArtist = cleanArtist,
                    limit = 40
                )
            }
            _upNextState.update {
                it.copy(
                    tracks = cleaned,
                    nextPage = null,
                    isLoadingInitial = false,
                    errorMessage = if (cleaned.isEmpty()) "No SoundCloud suggestions found." else null
                )
            }
            schedulePreloadNextFive(_upNextState.value.activePageUrl)
        }
    }

    fun selectUpNextFilter(filter: UpNextFilter) {
        val current = _upNextState.value
        if (current.seedTitle.isBlank()) {
            _upNextState.update { it.copy(activeFilter = filter) }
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
                    AppDiagnostics.warn("SoundCloud", "Load more unavailable: ${res.message}", code = "LOADMORE_UNAVAIL")
                    _upNextState.update { it.copy(isLoadingMore = false, errorMessage = res.message) }
                }
                is OnlineResult.RateLimited -> {
                    AppDiagnostics.warn("SoundCloud", "Load more rate limited: ${res.message}", code = "HTTP_429")
                    _upNextState.update { it.copy(isLoadingMore = false, errorMessage = res.message) }
                }
                is OnlineResult.Error -> {
                    AppDiagnostics.error("SoundCloud", "Load more failed: ${res.message}", code = "LOADMORE_ERR")
                    _upNextState.update { it.copy(isLoadingMore = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun cancelUpNextForOffline() {
        upNextJob?.cancel()
        loadMoreJob?.cancel()
        quickSearchJob?.cancel()
        _upNextState.update {
            it.copy(isLoadingInitial = false, isLoadingMore = false, isQuickSearching = false)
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
                    AppDiagnostics.error("SoundCloud", "Quick search failed: ${res.message}", code = "QSEARCH_ERR")
                    _upNextState.update { it.copy(isQuickSearching = false, errorMessage = res.message) }
                }
                is OnlineResult.Unavailable -> {
                    AppDiagnostics.warn("SoundCloud", "Quick search unavailable: ${res.message}", code = "QSEARCH_UNAVAIL")
                    _upNextState.update { it.copy(isQuickSearching = false, errorMessage = res.message) }
                }
                is OnlineResult.RateLimited -> {
                    AppDiagnostics.warn("SoundCloud", "Quick search rate limited: ${res.message}", code = "HTTP_429")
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

    fun setQueueAndPlay(tracks: List<OnlineTrack>, startTrack: OnlineTrack, onReady: (ResolvedAudioStream) -> Unit) {
        if (tracks.isEmpty()) return
        _upNextState.update {
            it.copy(
                seedKey = "queue|${startTrack.pageUrl}",
                seedTitle = startTrack.title,
                seedArtist = startTrack.artist,
                seedPageUrl = startTrack.pageUrl,
                tracks = tracks,
                activePageUrl = startTrack.pageUrl,
                nextPage = null,
                errorMessage = null
            )
        }
        resolveForPlayback(startTrack, keepExistingQueue = true, onReady = onReady)
        schedulePreloadNextFive(startTrack.pageUrl)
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
    }

    fun skipInUpNext(
        forward: Boolean,
        currentTitle: String? = null,
        currentArtist: String? = null,
        userInitiatedSkip: Boolean = false,
        onReady: (ResolvedAudioStream) -> Unit
    ): Boolean {
        val state = _upNextState.value
        val activeUrl = state.activePageUrl
        if (forward && userInitiatedSkip && !activeUrl.isNullOrBlank()) {
            viewModelScope.launch { personalizationStore.recordSkip(activeUrl) }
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
                when (val res = NewPipeService.search(query)) {
                    is OnlineResult.Success -> {
                        val cleaned = NewPipeService.deduplicateTracks(res.data, excludeSeedTitle = cleanTitle)
                        _upNextState.update {
                            it.copy(
                                tracks = cleaned,
                                isLoadingInitial = false,
                                errorMessage = if (cleaned.isEmpty()) "No related SoundCloud tracks found." else null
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
        val nextTrack = if (currentIdx == -1) {
            if (forward) pickDistinctTrack(list, currentTitle) ?: list.first() else list.last()
        } else if (forward) {
            list[(currentIdx + 1) % list.size]
        } else {
            list[(currentIdx - 1 + list.size) % list.size]
        }
        // Infinite radio feel: silently top up queue when within 6 tracks of the end
        if (forward && list.size - (currentIdx + 1) <= 6) {
            loadMoreUpNext()
        }
        resolveForPlayback(nextTrack, keepExistingQueue = true, onReady = onReady)
        return true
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
                UpNextFilter.DISCOVER -> baseStyleQuery
                UpNextFilter.FAMILIAR -> if (!artistDuplicatesStyle) "$cleanArtist top tracks" else "$baseStyleQuery hits"
                UpNextFilter.PARTY -> "$seed party"
                UpNextFilter.PUMP_UP -> "$seed aggressive"
                UpNextFilter.WORKOUT -> "$seed gym workout"
                UpNextFilter.CHILL -> "$seed chill"
            }
        }

        val seedContext = when {
            cleanArtist.isNotBlank() -> cleanArtist
            else -> coreTitle.ifBlank { title }
        }
        return when (filter) {
            UpNextFilter.DISCOVER -> if (cleanArtist.isNotBlank()) "$cleanArtist similar artists" else "$coreTitle mix"
            UpNextFilter.FAMILIAR -> if (cleanArtist.isNotBlank()) "$cleanArtist top tracks" else "$seedContext hits"
            UpNextFilter.PARTY -> "$seedContext party hits"
            UpNextFilter.PUMP_UP -> "$seedContext energy hype"
            UpNextFilter.WORKOUT -> "$seedContext workout gym"
            UpNextFilter.CHILL -> "$seedContext chill night vibe"
        }
    }

}
