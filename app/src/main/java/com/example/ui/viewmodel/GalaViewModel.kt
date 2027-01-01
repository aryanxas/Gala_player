package com.example.ui.viewmodel

import android.app.Application
import android.database.ContentObserver
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import android.graphics.drawable.BitmapDrawable
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.GalaApplication
import com.example.R
import com.example.data.local.EqPresetEntity
import com.example.data.local.LyricsEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistTrackCrossRef
import com.example.data.local.TrackEntity
import com.example.data.analysis.LrcParser
import com.example.data.lyrics.LrclibResult
import com.example.data.lyrics.LyricsExtractor
import com.example.data.lyrics.LyricsFetchState
import com.example.online.SnapWcMp4Extractor
import com.example.data.preferences.GalaPreferences
import com.example.data.preferences.TrackOverrides
import com.example.data.repository.AnalysisProgress
import com.example.data.repository.SmartMixDescriptor
import com.example.model.AtmosphereMode
import com.example.model.LyricsSource
import com.example.model.MoodTag
import com.example.model.PlaybackSnapshot
import com.example.model.SmartPlaylistRule
import com.example.model.SortOption
import com.example.model.VisualizerFrame
import com.example.model.VisualizerStyle
import com.example.online.ResolvedAudioStream
import com.example.playback.EqHardwareState
import com.example.ui.theme.ExtractedArtColors
import com.example.ui.theme.LauncherIconManager
import com.example.ui.theme.LauncherIconStyle
import com.example.ui.theme.extractArtColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(UnstableApi::class)
class GalaViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as GalaApplication
    private val repo = app.repository
    private val prefsRepo = app.preferences
    private val overridesStore = app.trackOverrides
    private val playerClient = app.playbackClient
    private val effects = app.effectsController
    private val protocol69BackdropStore = com.example.ui.easteregg.Protocol69BackdropStore(app)
    val protocol69CustomSlides: StateFlow<List<com.example.ui.easteregg.Protocol69Slide>> =
        protocol69BackdropStore.customSlides
    val customFontStore = com.example.ui.theme.CustomFontStore(app)
    val customFonts: StateFlow<List<com.example.ui.theme.CustomFontEntry>> = customFontStore.fonts

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    val preferences: StateFlow<GalaPreferences> = prefsRepo.preferences.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        GalaPreferences()
    )

    private val rawAllTracks: StateFlow<List<TrackEntity>> = repo.allTracks.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val trackOverrides: StateFlow<TrackOverrides> = overridesStore.overrides

    val customAppLogoPath: StateFlow<String?> = trackOverrides
        .map { it.customAppLogoPath }
        .stateIn(viewModelScope, SharingStarted.Eagerly, trackOverrides.value.customAppLogoPath)

    val customTrackArtPaths: StateFlow<Map<String, String>> = trackOverrides
        .map { it.customArtPaths }
        .stateIn(viewModelScope, SharingStarted.Eagerly, trackOverrides.value.customArtPaths)

    val customTrackTitles: StateFlow<Map<String, String>> = trackOverrides
        .map { it.customTitles }
        .stateIn(viewModelScope, SharingStarted.Eagerly, trackOverrides.value.customTitles)

    val hiddenTracks: StateFlow<List<TrackEntity>> = combine(
        rawAllTracks,
        preferences,
        trackOverrides
    ) { tracks, prefs, overrides ->
        val hidden = prefs.hiddenTrackFingerprints
        if (hidden.isEmpty()) emptyList()
        else tracks.filter { it.fingerprint in hidden }.map { track ->
            val customTitle = overrides.customTitles[track.fingerprint]
            if (!customTitle.isNullOrBlank()) track.copy(title = customTitle) else track
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allTracks: StateFlow<List<TrackEntity>> = combine(
        rawAllTracks,
        preferences,
        trackOverrides
    ) { tracks, prefs, overrides ->
        val hidden = prefs.hiddenTrackFingerprints
        val visible = if (hidden.isEmpty()) tracks else tracks.filterNot { it.fingerprint in hidden }
        if (overrides.customTitles.isEmpty()) visible
        else visible.map { track ->
            val customTitle = overrides.customTitles[track.fingerprint]
            if (!customTitle.isNullOrBlank()) track.copy(title = customTitle) else track
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allPlaylists: StateFlow<List<PlaylistEntity>> = repo.allPlaylists.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val allPlaylistCrossRefs: StateFlow<List<PlaylistTrackCrossRef>> = repo.allPlaylistCrossRefs.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val eqPresets: StateFlow<List<EqPresetEntity>> = repo.allEqPresets.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    val galaPreferStore = app.galaPreferStore
    val galaPreferState: StateFlow<com.example.data.preferences.GalaPreferData> = galaPreferStore.state

    val analysisProgress: StateFlow<AnalysisProgress> = repo.analysisProgress
    val playbackSnapshot: StateFlow<PlaybackSnapshot> = playerClient.snapshot
    val visualizerFrame: StateFlow<VisualizerFrame> = app.visualizerProcessor.frames
    val eqHardwareState: StateFlow<EqHardwareState> = effects.hardwareState
    val builtInSmartMixes: List<SmartMixDescriptor> = repo.builtInSmartMixes

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _bpmFilterRange = MutableStateFlow<IntRange?>(null)
    val bpmFilterRange: StateFlow<IntRange?> = _bpmFilterRange.asStateFlow()

    private val _selectedHomeMood = MutableStateFlow<MoodTag?>(null)
    val selectedHomeMood: StateFlow<MoodTag?> = _selectedHomeMood.asStateFlow()

    private var mediaObserver: ContentObserver? = null
    private var lastAutoScanMs: Long = 0L

    private val _currentArtBitmap = MutableStateFlow<Bitmap?>(null)
    val currentArtBitmap: StateFlow<Bitmap?> = _currentArtBitmap.asStateFlow()

    private val _extractedArtColors = MutableStateFlow(ExtractedArtColors())
    val extractedArtColors: StateFlow<ExtractedArtColors> = _extractedArtColors.asStateFlow()

    // Live editable EQ draft synced with active preset
    private val _draftBandLevels = MutableStateFlow(listOf(0, 0, 0, 0, 0))
    val draftBandLevels: StateFlow<List<Int>> = _draftBandLevels.asStateFlow()

    private val _draftBassBoost = MutableStateFlow(0)
    val draftBassBoost: StateFlow<Int> = _draftBassBoost.asStateFlow()

    private val _draftVirtualizer = MutableStateFlow(0)
    val draftVirtualizer: StateFlow<Int> = _draftVirtualizer.asStateFlow()

    private val _draftReverb = MutableStateFlow(0)
    val draftReverb: StateFlow<Int> = _draftReverb.asStateFlow()

    private var bassFullSoundPlayer: MediaPlayer? = null
    private var effect69SoundPlayer: MediaPlayer? = null

    private val artColorsCache = object : LruCache<String, ExtractedArtColors>(32) {}
    private var prewarmJob: Job? = null

    val tasteRepository = com.example.engine.taste.TasteRepository(app, viewModelScope)
    val tasteFeed: StateFlow<com.example.engine.taste.TasteFeedSnapshot> = tasteRepository.feedSnapshot
    val isTasteEnriching: StateFlow<Boolean> = tasteRepository.isEnriching

    val activeOnlineStream: StateFlow<ResolvedAudioStream?> = playerClient.activeOnlineStream
    val isPlaybackBuffering: StateFlow<Boolean> = playerClient.isBuffering
    val videoSize: StateFlow<androidx.media3.common.VideoSize> = playerClient.videoSize
    val hasRenderedFirstFrame: StateFlow<Boolean> = playerClient.hasRenderedFirstFrame
    val activeQualityInfo: StateFlow<com.example.playback.ActivePlaybackQualityInfo> = playerClient.activeQualityInfo

    val currentTrack: StateFlow<TrackEntity?> = combine(
        playbackSnapshot.map { it.currentTrackFingerprint }.distinctUntilChanged(),
        allTracks,
        preferences.map { it.lastPlayedFingerprint }.distinctUntilChanged()
    ) { currentFp, tracks, lastFp ->
        if (currentFp != null && (currentFp.startsWith("online:") || currentFp.startsWith("yt:"))) {
            return@combine null
        }
        val fp = currentFp ?: lastFp
        tracks.firstOrNull { it.fingerprint == fp } ?: tracks.firstOrNull()
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    data class LyricsTrackTarget(
        val fingerprint: String,
        val title: String,
        val artist: String,
        val album: String,
        val durationMs: Long,
        val youtubeVideoId: String = ""
    )

    val activeLyricsTarget: StateFlow<LyricsTrackTarget?> = combine(
        currentTrack,
        activeOnlineStream
    ) { track, onlineStream ->
        if (onlineStream != null) {
            val fp = "online:${onlineStream.sourcePageUrl.ifBlank { onlineStream.streamUrl.hashCode().toString() }}"
            val ytId = onlineStream.youtubeVideoId.trim()
                .ifBlank { SnapWcMp4Extractor.extractYouTubeVideoId(onlineStream.sourcePageUrl).orEmpty() }
            LyricsTrackTarget(
                fingerprint = fp,
                title = onlineStream.title.ifBlank { "Online Track" },
                artist = onlineStream.artist.ifBlank { onlineStream.providerLabel },
                album = onlineStream.providerLabel,
                durationMs = (onlineStream.durationSeconds * 1000L).coerceAtLeast(0L),
                youtubeVideoId = ytId
            )
        } else if (track != null) {
            LyricsTrackTarget(
                fingerprint = track.fingerprint,
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationMs = track.durationMs
            )
        } else {
            null
        }
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    @kotlin.OptIn(ExperimentalCoroutinesApi::class)
    val currentLyrics: StateFlow<LyricsEntity?> = activeLyricsTarget
        .map { it?.fingerprint }
        .distinctUntilChanged()
        .flatMapLatest { fp ->
            if (fp.isNullOrBlank()) flowOf(null) else repo.observeLyrics(fp)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _lyricsFetchState = MutableStateFlow<LyricsFetchState>(LyricsFetchState.Idle)
    val lyricsFetchState: StateFlow<LyricsFetchState> = _lyricsFetchState.asStateFlow()
    private val lyricsAutoAttempted = mutableSetOf<String>()
    private var lyricsFetchJob: Job? = null
    private var lyricsFetchTargetFp: String? = null

    val filteredSortedTracks: StateFlow<List<TrackEntity>> = combine(
        allTracks,
        searchQuery,
        preferences.map { it.sortOption }.distinctUntilChanged(),
        bpmFilterRange
    ) { tracks, query, sortOption, range ->
        val searched = if (query.isBlank()) tracks else {
            val q = query.trim().lowercase()
            tracks.filter {
                it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    it.album.lowercase().contains(q) ||
                    it.formatBadge.lowercase().contains(q) ||
                    it.moodTag.displayName.lowercase().contains(q)
            }
        }
        val ranged = if (range == null) searched else {
            searched.filter { (it.bpm ?: -1) in range }
        }
        repo.sortTracks(ranged, sortOption)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val queueTracks: StateFlow<List<TrackEntity>> = combine(
        playbackSnapshot.map { it.queueFingerprints }.distinctUntilChanged(),
        allTracks
    ) { queueFps, tracks ->
        val byFp = tracks.associateBy { it.fingerprint }
        queueFps.mapNotNull { byFp[it] }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allTracksByBpm: StateFlow<List<TrackEntity>> = allTracks
        .map { tracks ->
            tracks.sortedWith(
                compareBy<TrackEntity> { it.bpm == null }
                    .thenBy { it.bpm ?: Int.MAX_VALUE }
                    .thenBy { it.title.lowercase() }
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        playerClient.connect()
        viewModelScope.launch { customFontStore.loadIfNeeded() }
        viewModelScope.launch { protocol69BackdropStore.loadIfNeeded() }
        // Sync dynamic artwork + Palette off the main thread for BOTH local tracks and online thumbnails
        viewModelScope.launch {
            var lastKey: String? = null
            val imageLoader = coil.Coil.imageLoader(app)
            combine(currentTrack, customTrackArtPaths, activeOnlineStream) { track, customArts, onlineStream ->
                Triple(track, track?.let { customArts[it.fingerprint] }, onlineStream)
            }.collectLatest { (track, customArtPath, onlineStream) ->
                val onlineThumb = onlineStream?.thumbnailUrl?.takeIf { it.isNotBlank() }
                if (onlineThumb != null) {
                    val key = "online|$onlineThumb"
                    if (key == lastKey) return@collectLatest
                    lastKey = key
                    val bitmap = withContext(Dispatchers.IO) {
                        runCatching {
                            val req = ImageRequest.Builder(app)
                                .data(onlineThumb)
                                .allowHardware(false)
                                .size(192)
                                .build()
                            val result = imageLoader.execute(req)
                            (result as? SuccessResult)?.drawable?.let { dr ->
                                (dr as? BitmapDrawable)?.bitmap
                            }
                        }.getOrNull()
                    }
                    _currentArtBitmap.value = bitmap
                    val cached = artColorsCache.get(key)
                    val colors = if (cached != null && cached.hasArt) {
                        cached
                    } else {
                        withContext(Dispatchers.Default) {
                            extractArtColors(bitmap)
                        }.also { if (it.hasArt) artColorsCache.put(key, it) }
                    }
                    _extractedArtColors.value = colors
                    return@collectLatest
                }
                if (track == null) {
                    _currentArtBitmap.value = null
                    _extractedArtColors.value = ExtractedArtColors()
                    lastKey = null
                    return@collectLatest
                }
                val key = "${track.fingerprint}|${customArtPath.orEmpty()}"
                if (key == lastKey) return@collectLatest
                lastKey = key
                val bitmap = withContext(Dispatchers.IO) {
                    repo.loadTrackArtworkBitmap(track, customArtPath = customArtPath)
                }
                _currentArtBitmap.value = bitmap
                val colors = artColorsCache.get(key) ?: withContext(Dispatchers.Default) {
                    extractArtColors(bitmap)
                }.also { if (it.hasArt) artColorsCache.put(key, it) }
                _extractedArtColors.value = colors
                prewarmAdjacentTrackArtwork(track.fingerprint)
            }
        }
        // Keep EQ draft aligned with active preset on startup/change
        viewModelScope.launch {
            combine(eqPresets, preferences) { presets, prefs ->
                presets.firstOrNull { it.id == prefs.activeEqPresetId } to prefs.eqEnabled
            }.distinctUntilChanged().collect { (preset, enabled) ->
                if (preset != null) {
                    _draftBandLevels.value = preset.parsedLevels()
                    _draftBassBoost.value = preset.bassBoostStrength
                    _draftVirtualizer.value = preset.virtualizerStrength
                    _draftReverb.value = preset.reverbPreset
                    effects.applyPreset(preset, enabled)
                }
            }
        }
        // Keep visualizer DSP parameters synced live without unnecessary Binder IPC
        viewModelScope.launch {
            preferences.collect { prefs ->
                app.visualizerProcessor.sensitivity = prefs.visualizerSensitivity
                app.visualizerProcessor.bounce = prefs.visualizerBounce
                app.visualizerProcessor.damping = prefs.visualizerDamping
            }
        }
        viewModelScope.launch {
            preferences
                .map { it.playbackSpeed }
                .distinctUntilChanged()
                .collect { speed ->
                    playerClient.setPlaybackSpeedAndPitch(speed)
                }
        }
        // Refresh cached Taste Engine snapshot only on meaningful library/preference updates
        viewModelScope.launch {
            combine(
                allTracks,
                preferences.map { it.tastePrefs }.distinctUntilChanged(),
                preferences.map { it.offlineMode }.distinctUntilChanged()
            ) { tracks, tastePrefs, offline ->
                Triple(tracks, tastePrefs, offline)
            }.collect { (tracks, tastePrefs, offline) ->
                tasteRepository.refreshForLibraryAndPrefs(tracks, tastePrefs, offline)
            }
        }
        // Silently sync playlists + compact track refs into hidden `.galaprefer` file (5 MB cap)
        viewModelScope.launch {
            galaPreferStore.loadIfNeeded()
            val saved = galaPreferStore.state.value
            if (saved.playlists.isNotEmpty() && repo.allPlaylists.firstOrNull().isNullOrEmpty()) {
                saved.playlists.forEach { pl ->
                    if (pl.name.isNotBlank()) {
                        val created = repo.createPlaylist(pl.name, pl.description)
                        val trackFps = pl.tracks.map { it.id }.filter { it.isNotBlank() }
                        if (trackFps.isNotEmpty()) {
                            repo.addTracksToPlaylist(created.id, trackFps)
                        }
                    }
                }
            }
            combine(allPlaylists, allPlaylistCrossRefs, allTracks) { playlists, refs, tracks ->
                val byFp = tracks.associateBy { it.fingerprint }
                playlists.filterNot { it.isSmart }.map { pl ->
                    val plRefs = refs
                        .filter { it.playlistId == pl.id }
                        .sortedBy { it.position }
                        .mapNotNull { ref ->
                            val tr = byFp[ref.trackFingerprint]
                            com.example.data.preferences.GalaPreferTrackRef(
                                id = ref.trackFingerprint,
                                uri = tr?.contentUri.orEmpty(),
                                title = tr?.title.orEmpty(),
                                artist = tr?.artist.orEmpty(),
                                sourceType = "local"
                            )
                        }
                    com.example.data.preferences.GalaPreferPlaylist(
                        id = pl.id,
                        name = pl.name,
                        description = pl.description,
                        createdAtMs = pl.createdAtMs,
                        tracks = plRefs
                    )
                }
            }.distinctUntilChanged().collect { compactPlaylists ->
                if (galaPreferStore.state.value.isLoaded && !galaPreferStore.state.value.isNewUser) {
                    galaPreferStore.syncPlaylists(compactPlaylists)
                }
            }
        }
        // Track playback progress for automatic >=75% completion detection (local + SoundCloud)
        viewModelScope.launch {
            playbackSnapshot.collect { snap ->
                if (snap.isPlaying && snap.durationMs > 5_000L) {
                    tasteRepository.onPlaybackProgress(
                        positionMs = snap.positionMs,
                        durationMs = snap.durationMs,
                        prefs = preferences.value.tastePrefs
                    )
                }
            }
        }
        // Auto-fetch lyrics immediately when any local or online track becomes active
        viewModelScope.launch {
            activeLyricsTarget
                .map { it?.fingerprint }
                .distinctUntilChanged()
                .collect { fp ->
                    if (lyricsFetchTargetFp != fp) {
                        lyricsFetchJob?.cancel()
                        lyricsFetchTargetFp = fp
                        _lyricsFetchState.value = LyricsFetchState.Idle
                    }
                    if (!fp.isNullOrBlank() && !preferences.value.offlineMode) {
                        fetchOnlineLyricsForCurrent(autoTriggered = true)
                    }
                }
        }
    }

    fun completeOnboarding(selectedGenres: List<String>, selectedSongs: List<String> = emptyList()) {
        viewModelScope.launch {
            galaPreferStore.completeOnboarding(
                selectedGenres = selectedGenres,
                selectedSongs = selectedSongs,
                skipped = false
            )
            if (selectedGenres.isNotEmpty()) {
                prefsRepo.setTasteColdStartSeeds(selectedGenres.toSet())
            }
        }
    }

    fun skipOnboarding() {
        viewModelScope.launch {
            galaPreferStore.completeOnboarding(
                selectedGenres = emptyList(),
                selectedSongs = emptyList(),
                skipped = true
            )
        }
    }

    fun completeTutorial() {
        viewModelScope.launch {
            galaPreferStore.completeTutorial()
        }
    }

    fun deleteHistoryAndResetFresh(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            clearOnlineStream()
            galaPreferStore.deleteAndReset()
            prefsRepo.clearTasteColdStartSeeds()
            prefsRepo.setLastPlayedFingerprint("")
            onDone()
        }
    }

    fun recordLocalTrackCompletedHalf(track: TrackEntity) {
        viewModelScope.launch {
            galaPreferStore.recordPlayPreference(
                trackId = track.fingerprint,
                genre = track.moodTag.displayName,
                artist = track.artist,
                mood = track.mood,
                bpm = track.bpm,
                weightDelta = 1.6f
            )
        }
    }

    private fun prewarmAdjacentTrackArtwork(currentFingerprint: String) {
        prewarmJob?.cancel()
        prewarmJob = viewModelScope.launch(Dispatchers.IO) {
            val queue = queueTracks.value
            val list = if (queue.size > 1) queue else allTracks.value
            if (list.size <= 1) return@launch
            val idx = list.indexOfFirst { it.fingerprint == currentFingerprint }
            if (idx < 0) return@launch
            val customArts = customTrackArtPaths.value
            val candidates = listOf(
                list[(idx + 1) % list.size],
                list[(idx - 1 + list.size) % list.size]
            ).distinctBy { it.fingerprint }
            candidates.forEach { candidate ->
                val customPath = customArts[candidate.fingerprint]
                val key = "${candidate.fingerprint}|${customPath.orEmpty()}"
                if (artColorsCache.get(key) != null) return@forEach
                val bmp = repo.loadTrackArtworkBitmap(candidate, customArtPath = customPath)
                val colors = withContext(Dispatchers.Default) { extractArtColors(bmp) }
                if (colors.hasArt) artColorsCache.put(key, colors)
            }
        }
    }

    // --- Library & Scanning ---
    fun registerMediaStoreObserver() {
        if (mediaObserver != null) return
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                val now = System.currentTimeMillis()
                if (now - lastAutoScanMs > 2_500L) {
                    syncRefreshLibrary(showToast = false)
                }
            }
        }
        runCatching {
            app.contentResolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )
            mediaObserver = observer
        }
    }

    fun selectHomeMood(mood: MoodTag?) {
        _selectedHomeMood.value = mood
    }

    fun scanDeviceMusic() = syncRefreshLibrary(showToast = true)

    fun syncRefreshLibrary(showToast: Boolean = true) {
        if (_isScanning.value) return
        lastAutoScanMs = System.currentTimeMillis()
        viewModelScope.launch {
            _isScanning.value = true
            try {
                val beforeCount = allTracks.value.size
                val count = repo.scanAndSyncDeviceLibrary(pruneRemoved = true)
                if (count > 0) {
                    if (showToast) {
                        val diff = count - beforeCount
                        val message = when {
                            beforeCount == 0 -> "Synced $count audio ${if (count == 1) "file" else "files"}"
                            diff > 0 -> "Library synced · +$diff new ($count total)"
                            diff < 0 -> "Library synced · $count tracks up to date"
                            else -> "Library synced · $count tracks up to date"
                        }
                        emitToast(message)
                    }
                    repo.startLibraryAnalysis(forceReanalyze = false)
                } else if (showToast) {
                    emitToast("No audio files found on phone storage yet")
                }
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun ensureUploadedMusicInstalled() {
        viewModelScope.launch {
            val prefs = prefsRepo.getOnce()
            if (prefs.bundledMusicSeeded) return@launch
            val added = repo.installBundledUploadedMusic()
            if (added > 0) {
                prefsRepo.setBundledMusicSeeded(true)
                emitToast("Uploaded $added tracks to Music/GalaPlayer")
                repo.startLibraryAnalysis(forceReanalyze = false)
            }
        }
    }

    fun importAudioFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isScanning.value = true
            try {
                val imported = repo.importAudioUris(uris)
                if (imported.isNotEmpty()) {
                    emitToast("Added ${imported.size} track${if (imported.size == 1) "" else "s"}")
                    repo.startLibraryAnalysis(forceReanalyze = false)
                } else {
                    emitToast("Could not read selected audio file")
                }
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun startAnalysis(forceReanalyze: Boolean = false) = repo.startLibraryAnalysis(forceReanalyze)
    fun pauseAnalysis() = repo.pauseAnalysis()

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSortOption(option: SortOption) {
        viewModelScope.launch { prefsRepo.setSortOption(option) }
    }

    fun setBpmFilterRange(range: IntRange?) {
        _bpmFilterRange.value = range
    }

    fun updateManualAnalysis(fingerprint: String, bpm: Int, energy: Float, mood: MoodTag) {
        viewModelScope.launch {
            repo.updateManualTrackAnalysis(fingerprint, bpm, energy, mood)
            emitToast("Updated track BPM & mood")
        }
    }

    // --- Playback Controls ---
    fun playTrackFromList(
        track: TrackEntity,
        list: List<TrackEntity>,
        sourceContext: com.example.engine.taste.TasteSourceContext = com.example.engine.taste.TasteSourceContext.LIBRARY
    ) {
        val idx = list.indexOfFirst { it.fingerprint == track.fingerprint }.coerceAtLeast(0)
        tasteRepository.onTrackStarted(
            trackKey = track.fingerprint,
            title = track.title,
            artist = track.artist,
            durationMs = track.durationMs,
            sourceType = "local",
            context = sourceContext,
            prefs = preferences.value.tastePrefs
        )
        viewModelScope.launch {
            galaPreferStore.recordPlayPreference(
                trackId = track.fingerprint,
                genre = track.moodTag.displayName,
                artist = track.artist,
                mood = track.mood,
                bpm = track.bpm,
                weightDelta = 1.0f
            )
        }
        playerClient.playQueue(list, idx)
    }

    fun playSmartMix(mix: SmartMixDescriptor) {
        val tracks = tracksForSmartMix(mix)
        if (tracks.isEmpty()) {
            emitToast("No matching tracks analyzed yet for ${mix.title}")
            return
        }
        tracks.firstOrNull()?.let { first ->
            tasteRepository.onTrackStarted(
                trackKey = first.fingerprint,
                title = first.title,
                artist = first.artist,
                durationMs = first.durationMs,
                sourceType = "local",
                context = com.example.engine.taste.TasteSourceContext.MIX,
                prefs = preferences.value.tastePrefs
            )
        }
        playerClient.playQueue(tracks, 0)
    }

    fun playTasteShelf(shelf: com.example.engine.taste.TasteMixShelf) {
        if (shelf.tracks.isEmpty()) return
        val first = shelf.tracks.first()
        tasteRepository.onTrackStarted(
            trackKey = first.fingerprint,
            title = first.title,
            artist = first.artist,
            durationMs = first.durationMs,
            sourceType = "local",
            context = com.example.engine.taste.TasteSourceContext.MIX,
            prefs = preferences.value.tastePrefs
        )
        playerClient.playQueue(shelf.tracks, 0)
    }

    fun playUpNextRadio(seedTrack: TrackEntity) {
        val tracks = allTracks.value
        val radioQueue = tasteRepository.buildUpNextRadio(seedTrack, tracks, preferences.value.tastePrefs)
        tasteRepository.onTrackStarted(
            trackKey = seedTrack.fingerprint,
            title = seedTrack.title,
            artist = seedTrack.artist,
            durationMs = seedTrack.durationMs,
            sourceType = "local",
            context = com.example.engine.taste.TasteSourceContext.RADIO,
            prefs = preferences.value.tastePrefs
        )
        playerClient.playQueue(radioQueue, 0)
        emitToast("Up Next Radio · ${radioQueue.size} tracks")
    }

    fun markTrackNotInterested(track: TrackEntity) {
        tasteRepository.markNotInterested(track)
        emitToast("Showing less of \"${track.title}\"")
    }

    fun tracksForSmartMix(mix: SmartMixDescriptor): List<TrackEntity> {
        val tracks = allTracks.value
        return when {
            mix.isSpecialFavorites -> tracks.filter { it.isFavorite }
            mix.isSpecialMostPlayed -> tracks.filter { it.playCount > 0 }.sortedByDescending { it.playCount }
            mix.isSpecialRecent -> tracks.sortedByDescending { it.dateAddedMs }.take(40)
            else -> repo.filterSmartTracks(tracks, mix.rule)
        }
    }

    fun tracksForPlaylist(playlist: PlaylistEntity): List<TrackEntity> {
        val tracks = allTracks.value
        return if (playlist.isSmart) {
            repo.filterSmartTracks(tracks, playlist.toRule())
        } else {
            val byFp = tracks.associateBy { it.fingerprint }
            allPlaylistCrossRefs.value
                .filter { it.playlistId == playlist.id }
                .sortedBy { it.position }
                .mapNotNull { byFp[it.trackFingerprint] }
        }
    }

    fun playOnlineStream(
        stream: ResolvedAudioStream,
        seekPositionMs: Long = 0L,
        isRetry: Boolean = false
    ) {
        if (!isRetry) {
            tasteRepository.onTrackStarted(
                trackKey = "sc:${stream.sourcePageUrl.ifBlank { stream.title }}",
                title = stream.title,
                artist = stream.artist,
                durationMs = stream.durationSeconds * 1000L,
                sourceType = "soundcloud",
                context = com.example.engine.taste.TasteSourceContext.SOUNDCLOUD,
                genreTag = stream.genre.ifBlank { null },
                prefs = preferences.value.tastePrefs
            )
        }
        playerClient.playOnlineStream(stream, seekPositionMs = seekPositionMs, isRetry = isRetry)
    }

    fun clearOnlineStream() {
        playerClient.clearOnlineStream()
    }

    fun attachVideoTextureView(textureView: android.view.TextureView?) {
        playerClient.attachVideoTextureView(textureView)
    }

    fun clearVideoTextureView(textureView: android.view.TextureView?) {
        playerClient.clearVideoTextureView(textureView)
    }

    fun setOnOnlineTrackEnded(callback: (() -> Unit)?) {
        playerClient.onOnlineTrackEnded = callback
    }

    fun resetAutoAdvanceGuard() {
        playerClient.resetAutoAdvanceGuard()
    }

    fun setOnOnlineStreamAuthExpired(callback: ((ResolvedAudioStream, Long) -> Unit)?) {
        playerClient.onOnlineStreamAuthExpired = callback
    }

    fun setOnExternalPlayPause(callback: ((Boolean) -> Unit)?) {
        playerClient.onExternalPlayPause = callback
    }

    fun setOnExternalSeekTo(callback: ((Long) -> Unit)?) {
        playerClient.onExternalSeekTo = callback
    }

    fun updateExternalPlaybackState(isPlaying: Boolean, isBuffering: Boolean) {
        playerClient.updateExternalPlaybackState(isPlaying, isBuffering)
    }

    fun updateExternalProgress(positionMs: Long) {
        playerClient.updateExternalProgress(positionMs)
    }

    fun updateExternalDuration(durationMs: Long) {
        playerClient.updateExternalDuration(durationMs)
    }

    fun pausePlayback() = playerClient.pausePlayback()

    fun resumeExternalPlayback() = playerClient.resumeExternalPlayback()

    fun togglePlayPause() {
        if (activeOnlineStream.value != null) {
            playerClient.togglePlayPause()
            return
        }
        val snap = playbackSnapshot.value
        if (snap.queueFingerprints.isEmpty()) {
            currentTrack.value?.let { track ->
                playTrackFromList(track, allTracks.value.ifEmpty { listOf(track) })
            }
        } else {
            playerClient.togglePlayPause()
        }
    }

    fun seekTo(ms: Long) = playerClient.seekTo(ms)
    fun skipNext() {
        tasteRepository.onManualSkipOrNext(preferences.value.tastePrefs)
        val snap = playbackSnapshot.value
        val tracks = allTracks.value
        if (snap.queueFingerprints.isEmpty() && tracks.isNotEmpty()) {
            val curFp = currentTrack.value?.fingerprint
            val curIdx = tracks.indexOfFirst { it.fingerprint == curFp }.coerceAtLeast(0)
            val nextIdx = if (tracks.size > 1) (curIdx + 1) % tracks.size else 0
            val nextTrack = tracks[nextIdx]
            tasteRepository.onTrackStarted(
                trackKey = nextTrack.fingerprint,
                title = nextTrack.title,
                artist = nextTrack.artist,
                durationMs = nextTrack.durationMs,
                sourceType = "local",
                context = com.example.engine.taste.TasteSourceContext.LIBRARY,
                prefs = preferences.value.tastePrefs
            )
            playerClient.playQueue(tracks, nextIdx)
            return
        }
        playerClient.skipNext()
    }

    fun skipPrevious() {
        val snap = playbackSnapshot.value
        val tracks = allTracks.value
        if (snap.queueFingerprints.isEmpty() && tracks.isNotEmpty()) {
            val curFp = currentTrack.value?.fingerprint
            val curIdx = tracks.indexOfFirst { it.fingerprint == curFp }.coerceAtLeast(0)
            val prevIdx = if (tracks.size > 1) (curIdx - 1 + tracks.size) % tracks.size else 0
            val prevTrack = tracks[prevIdx]
            tasteRepository.onTrackStarted(
                trackKey = prevTrack.fingerprint,
                title = prevTrack.title,
                artist = prevTrack.artist,
                durationMs = prevTrack.durationMs,
                sourceType = "local",
                context = com.example.engine.taste.TasteSourceContext.LIBRARY,
                prefs = preferences.value.tastePrefs
            )
            playerClient.playQueue(tracks, prevIdx)
            return
        }
        playerClient.skipPrevious()
    }

    fun toggleShuffle() = playerClient.toggleShuffle()
    fun cycleRepeat() = playerClient.cycleRepeat()
    fun jumpToQueueIndex(index: Int) = playerClient.jumpToQueueIndex(index)
    fun removeFromQueue(index: Int) = playerClient.removeFromQueue(index)
    fun moveQueueItem(from: Int, to: Int) = playerClient.moveQueueItem(from, to)
    fun addToQueueNext(track: TrackEntity) {
        val snap = playbackSnapshot.value
        if (snap.queueFingerprints.isEmpty()) {
            playerClient.playQueue(listOf(track), 0)
            emitToast("Playing: ${track.title}")
            return
        }
        playerClient.addToQueueNext(track)
        emitToast("Queued next: ${track.title}")
    }

    fun setSleepTimerMinutes(minutes: Int?) {
        playerClient.setSleepTimerMinutes(minutes)
        emitToast(if (minutes == null) "Sleep timer cleared" else "Sleep timer set for $minutes min")
    }

    fun clearPlaybackError() = playerClient.clearError()

    fun toggleFavorite(track: TrackEntity) {
        val nextFav = !track.isFavorite
        viewModelScope.launch {
            repo.setFavorite(track.fingerprint, nextFav)
            tasteRepository.recordLike(track, nextFav)
            galaPreferStore.setTrackLiked(track.fingerprint, nextFav)
        }
    }

    fun hideTrack(track: TrackEntity) {
        viewModelScope.launch {
            prefsRepo.hideTrack(track.fingerprint)
            galaPreferStore.setTrackHidden(track.fingerprint, true)
            // Remove hidden track from active queue if currently queued
            val snap = playbackSnapshot.value
            val matchingIndex = snap.queueFingerprints.indexOf(track.fingerprint)
            if (matchingIndex >= 0) {
                playerClient.removeFromQueue(matchingIndex)
            }
            if (preferences.value.lastPlayedFingerprint == track.fingerprint) {
                prefsRepo.setLastPlayedFingerprint("")
            }
        }
    }

    fun unhideTrack(fingerprint: String) {
        viewModelScope.launch {
            prefsRepo.unhideTrack(fingerprint)
            galaPreferStore.setTrackHidden(fingerprint, false)
        }
    }

    fun unhideAllTracks() {
        viewModelScope.launch {
            prefsRepo.unhideAllTracks()
            galaPreferStore.clearAllHiddenTracks()
            emitToast("All hidden songs restored")
        }
    }

    // --- Lyrics ---
    fun saveLyricsForCurrent(rawLrc: String, source: LyricsSource = LyricsSource.MANUAL) {
        val fp = activeLyricsTarget.value?.fingerprint ?: return
        viewModelScope.launch {
            val existing = repo.getLyricsOnce(fp)
            repo.saveLyrics(fp, rawLrc, source, existing?.offsetMs ?: 0L)
            emitToast("Lyrics saved")
        }
    }

    fun importLrcUriForCurrent(uri: Uri) {
        val fp = activeLyricsTarget.value?.fingerprint ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val content = runCatching {
                app.contentResolver.openInputStream(uri)?.use { it.bufferedReader(Charsets.UTF_8).readText() }
            }.getOrNull()
            if (!content.isNullOrBlank()) {
                repo.saveLyrics(fp, content, LyricsSource.IMPORTED, 0L)
                emitToast("Imported .lrc lyrics")
            } else {
                emitToast("Unable to read .lrc file")
            }
        }
    }

    fun nudgeLyricsOffset(deltaMs: Long) {
        val fp = activeLyricsTarget.value?.fingerprint ?: return
        viewModelScope.launch {
            val existing = repo.getLyricsOnce(fp)
            val next = ((existing?.offsetMs ?: 0L) + deltaMs).coerceIn(-10_000L, 10_000L)
            repo.updateLyricsOffset(fp, next)
        }
    }

    fun resetLyricsFetchState() {
        lyricsFetchJob?.cancel()
        lyricsFetchTargetFp = null
        _lyricsFetchState.value = LyricsFetchState.Idle
    }

    fun fetchOnlineLyricsForCurrent(autoTriggered: Boolean = false) {
        val target = activeLyricsTarget.value ?: return
        val fp = target.fingerprint

        if (autoTriggered && preferences.value.offlineMode) return

        // Avoid duplicate concurrent fetch for the exact same fingerprint
        if (_lyricsFetchState.value is LyricsFetchState.Searching &&
            lyricsFetchJob?.isActive == true &&
            lyricsFetchTargetFp == fp
        ) {
            return
        }

        if (autoTriggered && !lyricsAutoAttempted.add(fp)) {
            return
        }
        if (!autoTriggered) {
            lyricsAutoAttempted.add(fp)
        }

        lyricsFetchJob?.cancel()
        lyricsFetchTargetFp = fp
        lyricsFetchJob = viewModelScope.launch {
            // Check DB directly by target fingerprint to avoid stale currentLyrics races on track switch
            val existingInDb = repo.getLyricsOnce(fp)
            if (autoTriggered && existingInDb != null) {
                if (activeLyricsTarget.value?.fingerprint == fp) {
                    _lyricsFetchState.value = LyricsFetchState.Idle
                }
                return@launch
            }

            _lyricsFetchState.value = LyricsFetchState.Searching
            val result = LyricsExtractor.fetchLyrics(
                rawTitle = target.title,
                rawArtist = target.artist,
                rawAlbum = target.album,
                durationMs = target.durationMs,
                knownYouTubeVideoId = target.youtubeVideoId
            )
            // Ignore stale response if user switched tracks while loading
            if (activeLyricsTarget.value?.fingerprint != fp) return@launch

            when (result) {
                is LrclibResult.Found -> {
                    val latestInDb = repo.getLyricsOnce(fp)
                    val latestIsSynced = latestInDb?.let {
                        LrcParser.isSynced(LrcParser.parse(it.rawLrc).first)
                    } == true
                    val shouldSave = when {
                        latestInDb == null -> true
                        autoTriggered -> false
                        result.isSynced -> true // manual retry upgrades plain -> synced (or refreshes synced)
                        !latestIsSynced -> true // keep refreshing plain if no synced cached
                        else -> false // never downgrade cached synced -> plain
                    }
                    if (shouldSave) {
                        repo.saveLyrics(
                            fingerprint = fp,
                            rawLrc = result.rawLyrics,
                            source = result.source,
                            offsetMs = 0L
                        )
                        _lyricsFetchState.value = LyricsFetchState.Idle
                        if (!autoTriggered) {
                            val label = if (result.isSynced) {
                                "Synced lyrics found"
                            } else {
                                "Plain lyrics found"
                            }
                            emitToast(label)
                        }
                    } else {
                        _lyricsFetchState.value = LyricsFetchState.Idle
                        if (!autoTriggered && latestIsSynced) {
                            emitToast("Already using synced lyrics")
                        }
                    }
                }
                is LrclibResult.NotFound -> {
                    _lyricsFetchState.value = LyricsFetchState.NotFound(target.title)
                    if (!autoTriggered) emitToast("No lyrics found online for \"${target.title}\"")
                }
                is LrclibResult.Error -> {
                    _lyricsFetchState.value = LyricsFetchState.Error(result.message)
                    if (!autoTriggered) emitToast(result.message)
                }
            }
        }
    }

    // --- Playlists ---
    fun createPlaylist(name: String, description: String = "") {
        if (name.isBlank()) return
        viewModelScope.launch {
            repo.createPlaylist(name, description)
            emitToast("Created playlist \"$name\"")
        }
    }

    fun createSmartPlaylist(name: String, description: String, rule: SmartPlaylistRule) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repo.createSmartPlaylist(name, description, rule)
            emitToast("Created smart mix \"$name\"")
        }
    }

    fun renamePlaylist(playlistId: String, name: String, description: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repo.renamePlaylist(playlistId, name, description)
            emitToast("Renamed playlist to \"${name.trim()}\"")
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            repo.deletePlaylist(playlistId)
            emitToast("Playlist removed")
        }
    }

    fun addTrackToPlaylist(playlistId: String, track: TrackEntity) {
        viewModelScope.launch {
            repo.addTrackToPlaylist(playlistId, track.fingerprint)
            tasteRepository.recordPlaylistAdd(track)
            emitToast("Added to playlist")
        }
    }

    fun addTracksToPlaylist(playlistId: String, fingerprints: List<String>) {
        if (fingerprints.isEmpty()) return
        viewModelScope.launch {
            repo.addTracksToPlaylist(playlistId, fingerprints)
            emitToast("Added ${fingerprints.size} song${if (fingerprints.size == 1) "" else "s"}")
        }
    }

    fun moveTrackInPlaylist(playlistId: String, fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            repo.moveTrackInPlaylist(playlistId, fromIndex, toIndex)
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, track: TrackEntity) {
        viewModelScope.launch {
            repo.removeTrackFromPlaylist(playlistId, track.fingerprint)
        }
    }

    fun playPlaylistShuffled(tracks: List<TrackEntity>) {
        if (tracks.isEmpty()) return
        val shuffled = tracks.shuffled()
        playerClient.playQueue(shuffled, 0)
    }

    // --- Custom App Logo & Per-Track Overrides (Library 3-dot menu) ---
    fun setCustomAppLogo(uri: Uri) {
        viewModelScope.launch {
            val saved = overridesStore.saveCustomAppLogo(uri)
            emitToast(if (saved != null) "Custom in-app logo updated" else "Could not load selected image")
        }
    }

    fun resetCustomAppLogo() {
        viewModelScope.launch {
            overridesStore.removeCustomAppLogo()
            emitToast("Reset to default Gala logo")
        }
    }

    fun setLauncherIconStyle(style: LauncherIconStyle) {
        viewModelScope.launch {
            prefsRepo.setLauncherIconStyle(style.id)
            runCatching { LauncherIconManager.applyStyle(app, style) }
            emitToast("Home screen icon set to ${style.label}")
        }
    }

    fun renameTrack(fingerprint: String, newTitle: String) {
        viewModelScope.launch {
            overridesStore.setCustomTitle(fingerprint, newTitle)
            emitToast(if (newTitle.isBlank()) "Restored original song title" else "Song renamed")
        }
    }

    fun resetTrackTitle(fingerprint: String) {
        viewModelScope.launch {
            overridesStore.setCustomTitle(fingerprint, null)
            emitToast("Restored original song title")
        }
    }

    fun setCustomTrackArtwork(fingerprint: String, uri: Uri) {
        viewModelScope.launch {
            val saved = overridesStore.saveCustomArtwork(fingerprint, uri)
            emitToast(if (saved != null) "Cover image updated" else "Could not load selected image")
        }
    }

    fun removeCustomTrackArtwork(fingerprint: String) {
        viewModelScope.launch {
            overridesStore.removeCustomArtwork(fingerprint)
            emitToast("Custom cover removed")
        }
    }

    fun originalTitleFor(fingerprint: String): String? =
        rawAllTracks.value.firstOrNull { it.fingerprint == fingerprint }?.title

    // --- Equalizer ---
    fun setEqEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setEqEnabled(enabled)
            effects.updateParameters(
                enabled = enabled,
                bandLevels = _draftBandLevels.value,
                bassBoostStrength = _draftBassBoost.value,
                virtualizerStrength = _draftVirtualizer.value,
                reverbPreset = _draftReverb.value
            )
        }
    }

    fun selectEqPreset(preset: EqPresetEntity) {
        viewModelScope.launch {
            prefsRepo.setActiveEqPresetId(preset.id)
        }
    }

    fun updateDraftBand(index: Int, levelMb: Int) {
        val next = _draftBandLevels.value.toMutableList()
        if (index in next.indices) {
            next[index] = levelMb
            _draftBandLevels.value = next
            effects.updateParameters(
                enabled = preferences.value.eqEnabled,
                bandLevels = next,
                bassBoostStrength = _draftBassBoost.value,
                virtualizerStrength = _draftVirtualizer.value,
                reverbPreset = _draftReverb.value
            )
        }
    }

    fun updateDraftBass(strength: Int) {
        val previous = _draftBassBoost.value
        _draftBassBoost.value = strength
        effects.updateParameters(
            enabled = preferences.value.eqEnabled,
            bandLevels = _draftBandLevels.value,
            bassBoostStrength = strength,
            virtualizerStrength = _draftVirtualizer.value,
            reverbPreset = _draftReverb.value
        )
        if (strength >= 1000 && previous < 1000) {
            val prefs = preferences.value
            if (prefs.soundEffectsEnabled && prefs.soundOnBassFull) {
                playBassFullSound()
            }
        }
    }

    private fun playBassFullSound() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                bassFullSoundPlayer?.let { existing ->
                    runCatching {
                        if (existing.isPlaying) existing.stop()
                        existing.release()
                    }
                }
                bassFullSoundPlayer = null

                val afd = app.resources.openRawResourceFd(R.raw.bass_full_sound) ?: return@launch
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    afd.use { fd ->
                        setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                    }
                    setOnCompletionListener { mp ->
                        runCatching { mp.release() }
                        if (bassFullSoundPlayer === mp) bassFullSoundPlayer = null
                    }
                    setOnErrorListener { mp, _, _ ->
                        runCatching { mp.release() }
                        if (bassFullSoundPlayer === mp) bassFullSoundPlayer = null
                        true
                    }
                    prepare()
                    start()
                }
                bassFullSoundPlayer = player
            }
        }
    }

    fun updateDraftVirtualizer(strength: Int) {
        _draftVirtualizer.value = strength
        effects.updateParameters(
            enabled = preferences.value.eqEnabled,
            bandLevels = _draftBandLevels.value,
            bassBoostStrength = _draftBassBoost.value,
            virtualizerStrength = strength,
            reverbPreset = _draftReverb.value
        )
    }

    fun updateDraftReverb(reverbPreset: Int) {
        _draftReverb.value = reverbPreset
        effects.updateParameters(
            enabled = preferences.value.eqEnabled,
            bandLevels = _draftBandLevels.value,
            bassBoostStrength = _draftBassBoost.value,
            virtualizerStrength = _draftVirtualizer.value,
            reverbPreset = reverbPreset
        )
    }

    fun saveCurrentAsCustomPreset(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val saved = repo.saveCustomEqPreset(
                name = name,
                bandLevels = _draftBandLevels.value,
                bassBoost = _draftBassBoost.value,
                virtualizer = _draftVirtualizer.value,
                reverbPreset = _draftReverb.value
            )
            prefsRepo.setActiveEqPresetId(saved.id)
            emitToast("Saved EQ preset \"$name\"")
        }
    }

    fun deleteCustomEqPreset(preset: EqPresetEntity) {
        viewModelScope.launch {
            repo.deleteCustomEqPreset(preset.id)
            if (preferences.value.activeEqPresetId == preset.id) {
                prefsRepo.setActiveEqPresetId("builtin_flat")
            }
            emitToast("Deleted preset")
        }
    }

    // --- Theme, Visualizer, Offline Mode ---
    fun setAtmosphereMode(mode: AtmosphereMode) {
        viewModelScope.launch { prefsRepo.setAtmosphereMode(mode) }
    }

    fun cycleAtmosphereMode() {
        val all = AtmosphereMode.entries
        val next = all[(all.indexOf(preferences.value.atmosphereMode) + 1) % all.size]
        setAtmosphereMode(next)
        emitToast("Theme: ${next.displayName}")
    }

    fun setDynamicArtEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setDynamicArtEnabled(enabled) }
    }

    fun setSwipeToChangeEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setSwipeToChangeEnabled(enabled) }
    }

    fun setUiScalePreset(preset: com.example.data.preferences.UiScalePreset) {
        viewModelScope.launch { prefsRepo.setUiScalePreset(preset) }
    }

    fun setVideoQualityPreference(quality: com.example.playback.VideoQualityPreference) {
        viewModelScope.launch { prefsRepo.setVideoQualityPreference(quality) }
    }

    fun setAudioQualityPreference(quality: com.example.playback.AudioQualityPreference) {
        viewModelScope.launch { prefsRepo.setAudioQualityPreference(quality) }
    }

    fun setOfflineMediaCacheMaxMb(maxMb: Int) {
        viewModelScope.launch { prefsRepo.setOfflineMediaCacheMaxMb(maxMb) }
    }

    fun setPortraitQuickActionsCsv(csv: String) {
        viewModelScope.launch { prefsRepo.setPortraitQuickActionsCsv(csv) }
    }

    fun setEarbudSingleTapAction(action: com.example.playback.EarbudTapAction) {
        viewModelScope.launch { prefsRepo.setEarbudSingleTapAction(action) }
    }

    fun setEarbudDoubleTapAction(action: com.example.playback.EarbudTapAction) {
        viewModelScope.launch { prefsRepo.setEarbudDoubleTapAction(action) }
    }

    fun setEarbudTripleTapAction(action: com.example.playback.EarbudTapAction) {
        viewModelScope.launch { prefsRepo.setEarbudTripleTapAction(action) }
    }

    // --- Customizable Font Selector controls ---
    // (customFontStore & customFonts are declared above init to prevent Dispatchers.Main.immediate NPE)

    fun setSelectedFontId(fontId: String) {
        viewModelScope.launch { prefsRepo.setSelectedFontId(fontId) }
    }

    fun setFontScope(scope: com.example.ui.theme.FontScope) {
        viewModelScope.launch { prefsRepo.setFontScope(scope) }
    }

    fun setTextWeightLevel(level: com.example.ui.theme.TextWeightLevel) {
        viewModelScope.launch { prefsRepo.setTextWeightLevel(level) }
    }

    fun setPlaylistPreloadFullCount(count: Int) {
        viewModelScope.launch { prefsRepo.setPlaylistPreloadFullCount(count) }
    }

    fun resetFontToDefault() {
        viewModelScope.launch {
            prefsRepo.setSelectedFontId(com.example.ui.theme.BuiltInFontPreset.SYSTEM_DEFAULT.id)
            prefsRepo.setFontScope(com.example.ui.theme.FontScope.WHOLE_APP)
            prefsRepo.setTextWeightLevel(com.example.ui.theme.TextWeightLevel.REGULAR)
            _toastMessage.emit("Font reset to System Default")
        }
    }

    fun importCustomFont(
        uri: Uri,
        displayName: String,
        originalFileName: String?,
        onImported: (com.example.ui.theme.CustomFontEntry) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = customFontStore.importFont(uri, displayName, originalFileName)
            result.onSuccess { entry ->
                _toastMessage.emit("Imported \"${entry.displayName}\"")
                onImported(entry)
            }.onFailure { err ->
                _toastMessage.emit(err.message ?: "Failed to import font")
            }
        }
    }

    fun deleteCustomFont(entry: com.example.ui.theme.CustomFontEntry) {
        viewModelScope.launch {
            val wasSelected = preferences.value.selectedFontId == entry.selectionId
            customFontStore.deleteFont(entry.id)
            if (wasSelected) {
                prefsRepo.setSelectedFontId(com.example.ui.theme.BuiltInFontPreset.SYSTEM_DEFAULT.id)
            }
            _toastMessage.emit("Removed \"${entry.displayName}\"")
        }
    }

    // --- Crystal Glass Glassmorphism Studio controls ---
    fun setGlassPreset(preset: com.example.ui.theme.GlassPreset) {
        viewModelScope.launch { prefsRepo.setGlassPreset(preset) }
    }

    fun setGlassSurfaceAlpha(alpha: Float) {
        viewModelScope.launch { prefsRepo.setGlassSurfaceAlpha(alpha) }
    }

    fun setGlassBlurRadius(blurDp: Float) {
        viewModelScope.launch { prefsRepo.setGlassBlurRadius(blurDp) }
    }

    fun setGlassWallpaperDim(dimAlpha: Float) {
        viewModelScope.launch { prefsRepo.setGlassWallpaperDim(dimAlpha) }
    }

    fun setGlassRimIntensity(intensity: Float) {
        viewModelScope.launch { prefsRepo.setGlassRimIntensity(intensity) }
    }

    fun setGlassAntiBandingGrain(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setGlassAntiBandingGrain(enabled) }
    }

    fun setGlassDynamicCoverAccent(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setGlassDynamicCoverAccent(enabled) }
    }

    fun setGlassAutoReduceBlur(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setGlassAutoReduceBlur(enabled) }
    }

    // --- Gala Taste Engine Preferences ---
    fun setTasteOnlineEnrichment(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setTasteOnlineEnrichment(enabled) }
    }

    fun setTasteIncludeSoundCloud(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setTasteIncludeSoundCloud(enabled) }
    }

    fun setTasteHistoryPaused(paused: Boolean) {
        viewModelScope.launch { prefsRepo.setTasteHistoryPaused(paused) }
    }

    fun setTasteDiscoveryBalance(balance: Float) {
        viewModelScope.launch { prefsRepo.setTasteDiscoveryBalance(balance) }
    }

    fun toggleTasteColdStartSeed(vibe: String) {
        viewModelScope.launch { prefsRepo.toggleTasteColdStartSeed(vibe) }
    }

    fun enrichTasteMetadataNow() {
        val prefs = preferences.value
        if (prefs.offlineMode) {
            emitToast("Disable Offline Mode to enrich tags online")
            return
        }
        tasteRepository.enrichNow(allTracks.value, prefs.tastePrefs, isOfflineMode = false)
        emitToast("Enriching genre metadata in background...")
    }

    fun clearTasteHistory() {
        tasteRepository.clearHistory()
        emitToast("Listening history cleared")
    }

    fun resetTasteProfile() {
        viewModelScope.launch { prefsRepo.clearTasteColdStartSeeds() }
        tasteRepository.resetTasteProfile()
        emitToast("Taste profile reset")
    }

    fun importCustomWallpaper(uri: Uri) {
        viewModelScope.launch {
            com.example.ui.theme.GalaWallpaperStore.saveFromUri(app, uri)
                .onSuccess { savedPath ->
                    prefsRepo.setGlassWallpaperPath(savedPath)
                    _toastMessage.emit("Custom wallpaper applied")
                }
                .onFailure { err ->
                    _toastMessage.emit(err.message ?: "Failed to load wallpaper")
                }
        }
    }

    fun resetCustomWallpaper() {
        viewModelScope.launch {
            com.example.ui.theme.GalaWallpaperStore.clear(app)
            prefsRepo.setGlassWallpaperPath(null)
            _toastMessage.emit("Wallpaper reset to dark ambient gradient")
        }
    }

    fun resetGlassDefaults() {
        viewModelScope.launch {
            com.example.ui.theme.GalaWallpaperStore.clear(app)
            prefsRepo.resetGlassPreferences()
            _toastMessage.emit("Glassmorphism reset to Balanced Glass")
        }
    }

    // --- Sound & Haptics Studio controls ---
    fun setSoundEffectsEnabled(enabled: Boolean) {
        if (enabled) app.uiFeedback.confirmSoundMasterOn()
        viewModelScope.launch { prefsRepo.setSoundEffectsEnabled(enabled) }
    }

    fun setSoundOnButtons(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setSoundOnButtons(enabled) }
    }

    fun setSoundOnTabs(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setSoundOnTabs(enabled) }
    }

    fun setSoundOnTogglesSliders(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setSoundOnTogglesSliders(enabled) }
    }

    fun setSoundOnTrackChange(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setSoundOnTrackChange(enabled) }
    }

    fun setSoundOnBassFull(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setSoundOnBassFull(enabled) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        if (enabled) app.uiFeedback.confirmHapticsMasterOn()
        viewModelScope.launch { prefsRepo.setHapticsEnabled(enabled) }
    }

    fun setHapticOnButtons(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setHapticOnButtons(enabled) }
    }

    fun setHapticOnTabs(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setHapticOnTabs(enabled) }
    }

    fun setHapticOnTogglesSliders(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setHapticOnTogglesSliders(enabled) }
    }

    fun setHapticOnTrackChange(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setHapticOnTrackChange(enabled) }
    }

    fun activateProtocol69() {
        viewModelScope.launch { prefsRepo.setProtocol69State(unlocked = true, enabled = true) }
        playEffect69Sound()
    }

    fun setProtocol69Enabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setProtocol69Enabled(enabled) }
    }

    fun addProtocol69Backdrops(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val added = protocol69BackdropStore.addBackdrops(uris)
            emitToast(
                if (added > 0) "Added $added image${if (added == 1) "" else "s"} to THE 69 Effect"
                else "Could not load selected images"
            )
        }
    }

    fun removeProtocol69Backdrop(id: String) {
        viewModelScope.launch {
            protocol69BackdropStore.removeBackdrop(id)
        }
    }

    fun clearProtocol69Backdrops() {
        viewModelScope.launch {
            protocol69BackdropStore.clearAll()
            emitToast("Cleared custom 69 Effect images")
        }
    }

    fun playEffect69Sound() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                effect69SoundPlayer?.let { existing ->
                    runCatching {
                        if (existing.isPlaying) existing.stop()
                        existing.release()
                    }
                }
                effect69SoundPlayer = null

                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    val usedFd = runCatching {
                        app.assets.openFd("effect_69_sound.mp3").use { afd ->
                            setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                        }
                        true
                    }.getOrDefault(false)
                    if (!usedFd) {
                        val cachedFile = java.io.File(app.cacheDir, "effect_69_sound.mp3")
                        if (!cachedFile.exists() || cachedFile.length() == 0L) {
                            app.assets.open("effect_69_sound.mp3").use { input ->
                                cachedFile.outputStream().use { output -> input.copyTo(output) }
                            }
                        }
                        setDataSource(cachedFile.absolutePath)
                    }
                    setOnCompletionListener { mp ->
                        runCatching { mp.release() }
                        if (effect69SoundPlayer === mp) effect69SoundPlayer = null
                    }
                    setOnErrorListener { mp, _, _ ->
                        runCatching { mp.release() }
                        if (effect69SoundPlayer === mp) effect69SoundPlayer = null
                        true
                    }
                    prepare()
                    start()
                }
                effect69SoundPlayer = player
            }
        }
    }

    fun setOfflineMode(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setOfflineMode(enabled)
            emitToast(if (enabled) "Offline Mode on — cloud sync paused" else "Offline Mode off")
        }
    }

    fun setVisualizerStyle(style: VisualizerStyle) {
        viewModelScope.launch { prefsRepo.setVisualizerStyle(style) }
    }

    fun setEyeLayoutMode(mode: String) {
        viewModelScope.launch { prefsRepo.setEyeLayoutMode(mode) }
    }

    fun setEyeSpinIntensity(intensity: String) {
        viewModelScope.launch { prefsRepo.setEyeSpinIntensity(intensity) }
    }

    fun setVisualizerSensitivity(value: Float) {
        viewModelScope.launch { prefsRepo.setVisualizerSensitivity(value) }
    }

    fun setVisualizerBounce(value: Float) {
        viewModelScope.launch { prefsRepo.setVisualizerBounce(value) }
    }

    fun setVisualizerDamping(value: Float) {
        viewModelScope.launch { prefsRepo.setVisualizerDamping(value) }
    }

    fun setVisualizerGlow(value: Float) {
        viewModelScope.launch { prefsRepo.setVisualizerGlow(value) }
    }

    fun applyVisualizerPreset(sensitivity: Float, bounce: Float, damping: Float, glow: Float) {
        viewModelScope.launch {
            prefsRepo.applyVisualizerPreset(sensitivity, bounce, damping, glow)
        }
    }

    fun setPlaybackSpeed(rate: Float) {
        val safe = rate.coerceIn(0.60f, 1.40f)
        playerClient.setPlaybackSpeedAndPitch(safe)
        viewModelScope.launch {
            prefsRepo.setPlaybackSpeed(safe)
        }
    }

    fun resetAllStudioSettings() {
        playerClient.setPlaybackSpeedAndPitch(1.0f)
        viewModelScope.launch {
            prefsRepo.resetStudioPreferences()
            emitToast("Studio settings reset to default")
        }
    }

    private fun emitToast(message: String) {
        _toastMessage.tryEmit(message)
    }

    override fun onCleared() {
        super.onCleared()
        mediaObserver?.let {
            runCatching { app.contentResolver.unregisterContentObserver(it) }
        }
        mediaObserver = null
        bassFullSoundPlayer?.let { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        bassFullSoundPlayer = null
        effect69SoundPlayer?.let { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        effect69SoundPlayer = null
        // playerClient is owned by GalaApplication; do not release the app singleton from a ViewModel.
    }
}
