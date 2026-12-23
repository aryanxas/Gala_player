package com.example.ui.viewmodel

import android.app.Application
import android.content.IntentSender
import android.database.ContentObserver
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.example.GalaApplication
import com.example.R
import com.example.data.local.EqPresetEntity
import com.example.data.local.LyricsEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistTrackCrossRef
import com.example.data.local.TrackEntity
import com.example.data.lyrics.LrclibClient
import com.example.data.lyrics.LrclibResult
import com.example.data.lyrics.LyricsFetchState
import com.example.data.preferences.GalaPreferences
import com.example.data.preferences.TrackOverrides
import com.example.data.repository.AnalysisProgress
import com.example.data.repository.SmartMixDescriptor
import com.example.data.sync.BackupPreview
import com.example.data.sync.DriveAuthOutcome
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.example.model.AtmosphereMode
import com.example.model.LyricsSource
import com.example.model.MoodTag
import com.example.model.PlaybackSnapshot
import com.example.model.SmartPlaylistRule
import com.example.model.SortOption
import com.example.model.VisualizerFrame
import com.example.model.VisualizerStyle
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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class PendingDriveAction {
    NONE,
    BACKUP,
    RESTORE_PREVIEW
}

data class DriveSyncUiState(
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val pendingPreview: BackupPreview? = null,
    val pendingAction: PendingDriveAction = PendingDriveAction.NONE
)

@OptIn(UnstableApi::class)
class GalaViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as GalaApplication
    private val repo = app.repository
    private val prefsRepo = app.preferences
    private val overridesStore = app.trackOverrides
    private val playerClient = app.playbackClient
    private val effects = app.effectsController
    private val driveManager = app.driveBackupManager
    private val protocol69BackdropStore = com.example.ui.easteregg.Protocol69BackdropStore(app)
    val protocol69CustomSlides: StateFlow<List<com.example.ui.easteregg.Protocol69Slide>> =
        protocol69BackdropStore.customSlides

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    private val _driveIntentSender = MutableSharedFlow<IntentSender>(extraBufferCapacity = 2)
    val driveIntentSender: SharedFlow<IntentSender> = _driveIntentSender.asSharedFlow()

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

    private val _driveSyncState = MutableStateFlow(DriveSyncUiState())
    val driveSyncState: StateFlow<DriveSyncUiState> = _driveSyncState.asStateFlow()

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

    val currentTrack: StateFlow<TrackEntity?> = combine(
        playbackSnapshot.map { it.currentTrackFingerprint }.distinctUntilChanged(),
        allTracks,
        preferences.map { it.lastPlayedFingerprint }.distinctUntilChanged()
    ) { currentFp, tracks, lastFp ->
        val fp = currentFp ?: lastFp
        tracks.firstOrNull { it.fingerprint == fp } ?: tracks.firstOrNull()
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    @kotlin.OptIn(ExperimentalCoroutinesApi::class)
    val currentLyrics: StateFlow<LyricsEntity?> = currentTrack
        .map { it?.fingerprint }
        .flatMapLatest { fp ->
            if (fp.isNullOrBlank()) flowOf(null) else repo.observeLyrics(fp)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _lyricsFetchState = MutableStateFlow<LyricsFetchState>(LyricsFetchState.Idle)
    val lyricsFetchState: StateFlow<LyricsFetchState> = _lyricsFetchState.asStateFlow()
    private val lyricsAutoAttempted = mutableSetOf<String>()
    private var lyricsFetchJob: Job? = null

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
        // Sync dynamic artwork + Palette off the main thread with caching and next-track pre-warming
        viewModelScope.launch {
            var lastKey: String? = null
            combine(currentTrack, customTrackArtPaths) { track, customArts ->
                track to track?.let { customArts[it.fingerprint] }
            }.collectLatest { (track, customArtPath) ->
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
                }.also { artColorsCache.put(key, it) }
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
                artColorsCache.put(key, colors)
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
            val beforeCount = allTracks.value.size
            val count = repo.scanAndSyncDeviceLibrary(pruneRemoved = true)
            _isScanning.value = false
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
            val imported = repo.importAudioUris(uris)
            _isScanning.value = false
            if (imported.isNotEmpty()) {
                emitToast("Added ${imported.size} track${if (imported.size == 1) "" else "s"}")
                repo.startLibraryAnalysis(forceReanalyze = false)
            } else {
                emitToast("Could not read selected audio file")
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
    fun playTrackFromList(track: TrackEntity, list: List<TrackEntity>) {
        val idx = list.indexOfFirst { it.fingerprint == track.fingerprint }.coerceAtLeast(0)
        playerClient.playQueue(list, idx)
    }

    fun playSmartMix(mix: SmartMixDescriptor) {
        val tracks = tracksForSmartMix(mix)
        if (tracks.isEmpty()) {
            emitToast("No matching tracks analyzed yet for ${mix.title}")
            return
        }
        playerClient.playQueue(tracks, 0)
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

    fun togglePlayPause() {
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
        val snap = playbackSnapshot.value
        val tracks = allTracks.value
        if (snap.queueFingerprints.isEmpty() && tracks.isNotEmpty()) {
            val curFp = currentTrack.value?.fingerprint
            val curIdx = tracks.indexOfFirst { it.fingerprint == curFp }.coerceAtLeast(0)
            val nextIdx = if (tracks.size > 1) (curIdx + 1) % tracks.size else 0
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
        viewModelScope.launch {
            repo.setFavorite(track.fingerprint, !track.isFavorite)
        }
    }

    fun hideTrack(track: TrackEntity) {
        viewModelScope.launch {
            prefsRepo.hideTrack(track.fingerprint)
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
        }
    }

    fun unhideAllTracks() {
        viewModelScope.launch {
            prefsRepo.unhideAllTracks()
            emitToast("All hidden songs restored")
        }
    }

    // --- Lyrics ---
    fun saveLyricsForCurrent(rawLrc: String, source: LyricsSource = LyricsSource.MANUAL) {
        val fp = currentTrack.value?.fingerprint ?: return
        viewModelScope.launch {
            repo.saveLyrics(fp, rawLrc, source, currentLyrics.value?.offsetMs ?: 0L)
            emitToast("Lyrics saved")
        }
    }

    fun importLrcUriForCurrent(uri: Uri) {
        val fp = currentTrack.value?.fingerprint ?: return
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
        val fp = currentTrack.value?.fingerprint ?: return
        val next = ((currentLyrics.value?.offsetMs ?: 0L) + deltaMs).coerceIn(-10_000L, 10_000L)
        viewModelScope.launch { repo.updateLyricsOffset(fp, next) }
    }

    fun resetLyricsFetchState() {
        lyricsFetchJob?.cancel()
        _lyricsFetchState.value = LyricsFetchState.Idle
    }

    fun fetchOnlineLyricsForCurrent(autoTriggered: Boolean = false) {
        val track = currentTrack.value ?: return
        val fp = track.fingerprint
        val existing = currentLyrics.value

        if (autoTriggered) {
            if (existing != null) return
            if (!lyricsAutoAttempted.add(fp)) return
        } else {
            lyricsAutoAttempted.add(fp)
        }

        if (_lyricsFetchState.value is LyricsFetchState.Searching && lyricsFetchJob?.isActive == true) {
            return
        }

        lyricsFetchJob?.cancel()
        _lyricsFetchState.value = LyricsFetchState.Searching
        lyricsFetchJob = viewModelScope.launch {
            val result = LrclibClient.fetchLyrics(
                rawTitle = track.title,
                rawArtist = track.artist,
                rawAlbum = track.album,
                durationMs = track.durationMs
            )
            // Ignore stale response if user switched tracks while loading
            if (currentTrack.value?.fingerprint != fp) return@launch

            when (result) {
                is LrclibResult.Found -> {
                    val existingNow = currentLyrics.value
                    val canOverwrite = !autoTriggered || existingNow == null
                    if (canOverwrite) {
                        repo.saveLyrics(
                            fingerprint = fp,
                            rawLrc = result.rawLyrics,
                            source = LyricsSource.ONLINE,
                            offsetMs = 0L
                        )
                        _lyricsFetchState.value = LyricsFetchState.Idle
                        if (!autoTriggered) {
                            val label = if (result.isSynced) "Synced lyrics found" else "Plain lyrics found"
                            emitToast(label)
                        }
                    } else {
                        _lyricsFetchState.value = LyricsFetchState.Idle
                    }
                }
                is LrclibResult.NotFound -> {
                    _lyricsFetchState.value = LyricsFetchState.NotFound(track.title)
                    if (!autoTriggered) emitToast("No lyrics found online for \"${track.title}\"")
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
        runCatching {
            bassFullSoundPlayer?.let { existing ->
                runCatching {
                    if (existing.isPlaying) existing.stop()
                    existing.release()
                }
            }
            bassFullSoundPlayer = null

            val afd = app.resources.openRawResourceFd(R.raw.bass_full_sound) ?: return
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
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

    fun setHapticOnBassBeat(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setHapticOnBassBeat(enabled) }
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

    fun setBassVibrationIntensity(intensity: Float) {
        val clamped = intensity.coerceIn(0.15f, 1.0f)
        app.uiFeedback.previewBassPulse(clamped)
        viewModelScope.launch { prefsRepo.setBassVibrationIntensity(clamped) }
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

    fun setOfflineMode(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setOfflineMode(enabled)
            emitToast(if (enabled) "Offline Mode on — cloud sync paused" else "Offline Mode off")
        }
    }

    fun setVisualizerStyle(style: VisualizerStyle) {
        viewModelScope.launch { prefsRepo.setVisualizerStyle(style) }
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
            prefsRepo.setVisualizerSensitivity(sensitivity)
            prefsRepo.setVisualizerBounce(bounce)
            prefsRepo.setVisualizerDamping(damping)
            prefsRepo.setVisualizerGlow(glow)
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

    fun setAutoBackupEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoBackupEnabled(enabled) }
    }

    fun saveYouTubeApiKey(apiKey: String) {
        val cleaned = apiKey.trim()
        com.example.data.youtube.YouTubeMusicRepository.setUserApiKeyOverride(cleaned)
        viewModelScope.launch {
            prefsRepo.setYoutubeApiKey(cleaned)
            emitToast(if (cleaned.isNotEmpty()) "YouTube API key saved" else "YouTube API key cleared")
        }
    }

    // --- Google Drive Cloud Sync & Local JSON Backup ---
    private var driveReconsentAttempted = false

    fun startDriveBackup() {
        driveReconsentAttempted = false
        beginDriveAuthorization(PendingDriveAction.BACKUP, statusLabel = "Requesting Google Drive access…", forceConsentRetry = false)
    }

    fun startDriveRestorePreview() {
        driveReconsentAttempted = false
        beginDriveAuthorization(PendingDriveAction.RESTORE_PREVIEW, statusLabel = "Checking Google Drive access…", forceConsentRetry = false)
    }

    private fun beginDriveAuthorization(
        action: PendingDriveAction,
        statusLabel: String,
        forceConsentRetry: Boolean
    ) {
        viewModelScope.launch {
            if (preferences.value.offlineMode) {
                _driveSyncState.update { it.copy(errorMessage = "Disable Offline Mode to sync with Google Drive.") }
                return@launch
            }
            _driveSyncState.update {
                it.copy(
                    isBusy = true,
                    errorMessage = null,
                    statusMessage = statusLabel,
                    pendingAction = action
                )
            }
            handleDriveAuthOutcome(
                outcome = driveManager.requestDriveAuthorization(forceConsentRetry = forceConsentRetry),
                action = action
            )
        }
    }

    private suspend fun handleDriveAuthOutcome(
        outcome: DriveAuthOutcome,
        action: PendingDriveAction
    ) {
        when (outcome) {
            is DriveAuthOutcome.Authorized -> {
                driveReconsentAttempted = false
                when (action) {
                    PendingDriveAction.BACKUP -> executeDriveUpload(outcome.accessToken)
                    PendingDriveAction.RESTORE_PREVIEW -> executeDrivePreview(outcome.accessToken)
                    PendingDriveAction.NONE -> {
                        _driveSyncState.update { it.copy(isBusy = false, statusMessage = null) }
                    }
                }
            }
            is DriveAuthOutcome.NeedsResolution -> {
                _driveSyncState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "Waiting for Google Drive permission…"
                    )
                }
                _driveIntentSender.tryEmit(outcome.intentSender)
            }
            is DriveAuthOutcome.MissingDriveScope -> {
                if (!driveReconsentAttempted) {
                    driveReconsentAttempted = true
                    _driveSyncState.update {
                        it.copy(
                            isBusy = true,
                            statusMessage = "Refreshing permissions to request Drive access…",
                            errorMessage = null,
                            pendingAction = action
                        )
                    }
                    driveManager.clearAndRevokeToken(outcome.staleToken)
                    handleDriveAuthOutcome(
                        outcome = driveManager.requestDriveAuthorization(forceConsentRetry = true),
                        action = action
                    )
                } else {
                    driveReconsentAttempted = false
                    _driveSyncState.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = null,
                            errorMessage = "Google Drive permission was not granted. Returned scopes: ${
                                outcome.grantedScopes.ifEmpty { listOf("none") }.joinToString(", ")
                            }.",
                            pendingAction = PendingDriveAction.NONE
                        )
                    }
                }
            }
            is DriveAuthOutcome.Failed -> {
                driveReconsentAttempted = false
                _driveSyncState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = null,
                        errorMessage = outcome.message,
                        pendingAction = PendingDriveAction.NONE
                    )
                }
            }
        }
    }

    fun onDriveAuthorizationIntentResult(authResult: AuthorizationResult) {
        val action = _driveSyncState.value.pendingAction
        viewModelScope.launch {
            _driveSyncState.update { it.copy(isBusy = true, statusMessage = "Verifying Google Drive scope…", errorMessage = null) }
            val outcome = driveManager.evaluateAuthorizationResult(
                result = authResult,
                allowRevokeRetry = !driveReconsentAttempted
            )
            handleDriveAuthOutcome(outcome = outcome, action = action)
        }
    }

    val drivePackageName: String get() = app.packageName
    val driveSha1Fingerprint: String by lazy { driveManager.getSigningSha1Fingerprint() ?: "Unavailable" }

    fun onDriveAuthorizationError(errorMessage: String, isUserCanceled: Boolean = false) {
        driveReconsentAttempted = false
        if (isUserCanceled) {
            Log.i("DriveBackupManager", "Drive authorization canceled by user: $errorMessage")
            _driveSyncState.update {
                it.copy(
                    isBusy = false,
                    statusMessage = "Google Drive sign-in canceled. Tap Backup anytime to retry.",
                    errorMessage = null,
                    pendingAction = PendingDriveAction.NONE
                )
            }
        } else {
            Log.e("DriveBackupManager", "Drive authorization intent failed: $errorMessage")
            _driveSyncState.update {
                it.copy(
                    isBusy = false,
                    statusMessage = null,
                    errorMessage = errorMessage,
                    pendingAction = PendingDriveAction.NONE
                )
            }
        }
    }

    private suspend fun executeDriveUpload(accessToken: String) {
        _driveSyncState.update { it.copy(isBusy = true, statusMessage = "Uploading metadata snapshot…", errorMessage = null) }
        driveManager.backupToDrive(accessToken)
            .onSuccess {
                _driveSyncState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "Backed up to Google Drive (gala_player_backup.json)",
                        errorMessage = null,
                        pendingAction = PendingDriveAction.NONE
                    )
                }
                emitToast("Drive backup complete")
            }
            .onFailure { err ->
                val detail = err.message?.takeIf { it.isNotBlank() } ?: "Drive upload failed (${err.javaClass.simpleName})"
                Log.e("DriveBackupManager", "executeDriveUpload failed: $detail", err)
                _driveSyncState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = null,
                        errorMessage = detail,
                        pendingAction = PendingDriveAction.NONE
                    )
                }
            }
    }

    private suspend fun executeDrivePreview(accessToken: String) {
        _driveSyncState.update { it.copy(isBusy = true, statusMessage = "Downloading backup preview…", errorMessage = null) }
        driveManager.fetchDriveBackupPreview(accessToken)
            .onSuccess { preview ->
                _driveSyncState.update { it.copy(isBusy = false, statusMessage = null, pendingPreview = preview, pendingAction = PendingDriveAction.NONE) }
            }
            .onFailure { err ->
                val detail = err.message?.takeIf { it.isNotBlank() } ?: "Drive restore failed (${err.javaClass.simpleName})"
                Log.e("DriveBackupManager", "executeDrivePreview failed: $detail", err)
                _driveSyncState.update { it.copy(isBusy = false, statusMessage = null, errorMessage = detail, pendingAction = PendingDriveAction.NONE) }
            }
    }

    fun exportBackupLocally(uri: Uri) {
        viewModelScope.launch {
            _driveSyncState.update { it.copy(isBusy = true, errorMessage = null) }
            driveManager.exportToUri(uri)
                .onSuccess {
                    _driveSyncState.update { it.copy(isBusy = false, statusMessage = "Exported offline backup JSON") }
                    emitToast("Offline backup exported")
                }
                .onFailure { err ->
                    _driveSyncState.update { it.copy(isBusy = false, errorMessage = err.message ?: "Export failed") }
                }
        }
    }

    fun inspectLocalBackupUri(uri: Uri) {
        viewModelScope.launch {
            driveManager.inspectBackupUri(uri)
                .onSuccess { preview ->
                    _driveSyncState.update { it.copy(pendingPreview = preview, errorMessage = null) }
                }
                .onFailure { err ->
                    _driveSyncState.update { it.copy(errorMessage = err.message ?: "Invalid backup JSON") }
                }
        }
    }

    fun confirmPendingRestore() {
        val preview = _driveSyncState.value.pendingPreview ?: return
        viewModelScope.launch {
            _driveSyncState.update { it.copy(isBusy = true, pendingPreview = null, statusMessage = "Merging metadata…") }
            driveManager.applyBackupJson(preview.rawJson)
                .onSuccess { count ->
                    _driveSyncState.update { it.copy(isBusy = false, statusMessage = "Restored $count items cleanly") }
                    emitToast("Restore complete ($count items merged)")
                }
                .onFailure { err ->
                    _driveSyncState.update { it.copy(isBusy = false, errorMessage = err.message ?: "Restore failed") }
                }
        }
    }

    fun dismissPendingRestore() {
        _driveSyncState.update { it.copy(pendingPreview = null) }
    }

    fun disconnectDrive() {
        viewModelScope.launch {
            driveManager.clearAndRevokeToken(null)
            prefsRepo.clearDriveAccount()
            driveReconsentAttempted = false
            _driveSyncState.update { DriveSyncUiState(statusMessage = "Disconnected Google Drive") }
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
        playerClient.release()
    }
}
