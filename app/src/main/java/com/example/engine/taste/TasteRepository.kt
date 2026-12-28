package com.example.engine.taste

import android.content.Context
import android.util.Log
import com.example.data.local.TrackEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * Orchestrates Gala's offline-first Taste Engine:
 * - Classifies local & SoundCloud tracks off the main thread
 * - Optional throttled background MusicBrainz/iTunes enrichment (strictly gated on Offline Mode)
 * - Records completion / early-skip / replay24h / like / playlist / search / not-interested events
 * - Publishes cached [TasteFeedSnapshot] updated only on meaningful events (never per render frame)
 */
class TasteRepository(
    context: Context,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
    private val store = TasteStore(context)
    private val enricher = MetadataEnricher()
    private val stateMutex = Mutex()
    private val sessionLock = Any()

    private var metaMap: MutableMap<String, TrackTasteMeta> = LinkedHashMap()
    private var events: MutableList<TastePlayEvent> = ArrayList()
    private var feedbackMap: MutableMap<String, TrackFeedback> = LinkedHashMap()
    @Volatile
    private var eventsSnapshot: List<TastePlayEvent> = emptyList()
    @Volatile
    private var feedbackSnapshot: Map<String, TrackFeedback> = emptyMap()
    private val lastClassifiedBpm: MutableMap<String, Int?> = HashMap()
    private var loaded = false

    private val _trackMeta = MutableStateFlow<Map<String, TrackTasteMeta>>(emptyMap())
    val trackMeta: StateFlow<Map<String, TrackTasteMeta>> = _trackMeta.asStateFlow()

    private val _feedSnapshot = MutableStateFlow(TasteFeedSnapshot())
    val feedSnapshot: StateFlow<TasteFeedSnapshot> = _feedSnapshot.asStateFlow()

    private val _isEnriching = MutableStateFlow(false)
    val isEnriching: StateFlow<Boolean> = _isEnriching.asStateFlow()

    private var enrichJob: Job? = null
    private var lastTracksCache: List<TrackEntity> = emptyList()
    private var lastPrefsCache: TastePrefs = TastePrefs()

    // Active playback session tracking for automatic completion vs. early-skip detection (guarded by sessionLock)
    private var activeSessionTrackKey: String? = null
    private var activeSessionArtist: String = ""
    private var activeSessionGenre: String = ""
    private var activeSessionSourceType: String = "local"
    private var activeSessionContext: TasteSourceContext = TasteSourceContext.LIBRARY
    private var activeSessionDurationMs: Long = 0L
    private var activeSessionMaxPosMs: Long = 0L
    private var activeSessionRecorded: Boolean = false

    init {
        scope.launch {
            ensureLoaded()
        }
    }

    private suspend fun ensureLoaded() {
        stateMutex.withLock {
            if (loaded) return
            metaMap = store.loadMeta().toMutableMap()
            events = store.loadEvents().toMutableList()
            feedbackMap = store.loadFeedback().toMutableMap()
            eventsSnapshot = events.toList()
            feedbackSnapshot = feedbackMap.toMap()
            _trackMeta.value = metaMap.toMap()
            loaded = true
        }
    }

    fun refreshForLibraryAndPrefs(
        tracks: List<TrackEntity>,
        prefs: TastePrefs,
        isOfflineMode: Boolean
    ) {
        scope.launch(Dispatchers.Default) {
            ensureLoaded()
            var metaChanged = false
            val snapshot = stateMutex.withLock {
                lastTracksCache = tracks
                lastPrefsCache = prefs
                tracks.forEach { t ->
                    val existing = metaMap[t.fingerprint]
                    val bpmChanged = t.bpm != null && lastClassifiedBpm[t.fingerprint] != t.bpm
                    val shouldClassify = existing == null ||
                        (!existing.manualOverride && existing.enrichedSource == "local_heuristic" && bpmChanged)
                    if (shouldClassify) {
                        val classified = GenreClassifier.classifyLocalTrack(t, existing)
                        if (t.bpm != null) lastClassifiedBpm[t.fingerprint] = t.bpm
                        if (classified != existing) {
                            metaMap[t.fingerprint] = classified
                            metaChanged = true
                        }
                    }
                }
                if (metaChanged) _trackMeta.value = metaMap.toMap()
                MixGenerator.buildFeedSnapshot(
                    tracks = tracks,
                    metaMap = metaMap,
                    events = events,
                    feedbackMap = feedbackMap,
                    prefs = prefs
                )
            }
            _feedSnapshot.value = snapshot
            if (metaChanged) {
                store.saveMeta(stateMutex.withLock { metaMap.toMap() })
            }
            // Gently kick off background enrichment only when online & enabled
            if (!isOfflineMode && prefs.onlineEnrichmentEnabled && tracks.isNotEmpty() && enrichJob?.isActive != true) {
                val needEnrich = tracks.any { t ->
                    val m = metaMap[t.fingerprint]
                    m != null && !m.manualOverride && m.enrichedSource == "local_heuristic" &&
                        m.primaryGenre == "General Mix"
                }
                if (needEnrich) {
                    enrichMissingMetadataInBackground(tracks, prefs, isOfflineMode = false, maxPerRun = 8)
                }
            }
        }
    }

    fun enrichNow(tracks: List<TrackEntity>, prefs: TastePrefs, isOfflineMode: Boolean) {
        if (isOfflineMode) return
        enrichMissingMetadataInBackground(tracks, prefs, isOfflineMode = false, maxPerRun = 20)
    }

    private fun enrichMissingMetadataInBackground(
        tracks: List<TrackEntity>,
        prefs: TastePrefs,
        isOfflineMode: Boolean,
        maxPerRun: Int
    ) {
        if (isOfflineMode || !prefs.onlineEnrichmentEnabled) return
        enrichJob?.cancel()
        enrichJob = scope.launch(Dispatchers.IO) {
            ensureLoaded()
            _isEnriching.value = true
            var updatedCount = 0
            try {
                val candidates = stateMutex.withLock {
                    tracks.filter { t ->
                        val m = metaMap[t.fingerprint]
                        m == null || (!m.manualOverride && m.enrichedSource == "local_heuristic")
                    }.take(maxPerRun)
                }
                for (track in candidates) {
                    val enriched = enricher.enrichTrack(track.title, track.artist, isOfflineMode)
                    if (enriched != null) {
                        stateMutex.withLock {
                            val current = metaMap[track.fingerprint]
                            if (current?.manualOverride == true) return@withLock
                            val next = (current ?: GenreClassifier.classifyLocalTrack(track)).copy(
                                primaryGenre = enriched.genre,
                                year = enriched.year ?: current?.year,
                                enrichedSource = enriched.source,
                                updatedAtMs = System.currentTimeMillis()
                            )
                            metaMap[track.fingerprint] = next
                            updatedCount++
                        }
                    }
                }
                if (updatedCount > 0) {
                    val metaCopy = stateMutex.withLock {
                        metaMap.toMap().also { _trackMeta.value = it }
                    }
                    store.saveMeta(metaCopy)
                    recomputeSnapshotInternal()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w(TAG, "Background enrichment stopped: ${e.message}")
            } finally {
                _isEnriching.value = false
            }
        }
    }

    // --- Automatic Session Tracking (Local & SoundCloud) ---

    fun onTrackStarted(
        trackKey: String,
        title: String,
        artist: String,
        durationMs: Long,
        sourceType: String,
        context: TasteSourceContext,
        genreTag: String? = null,
        tagList: String? = null,
        prefs: TastePrefs
    ) {
        // Flush previous session if user moved on without explicit skip hook
        flushActiveSession(prefs, forceEarlySkipIfShort = false)

        // Reserve active session slot immediately under sessionLock so rapid skips stay ordered
        synchronized(sessionLock) {
            activeSessionTrackKey = trackKey
            activeSessionArtist = artist
            activeSessionGenre = genreTag.orEmpty()
            activeSessionSourceType = sourceType
            activeSessionContext = context
            activeSessionDurationMs = durationMs.coerceAtLeast(0L)
            activeSessionMaxPosMs = 0L
            activeSessionRecorded = false
        }

        scope.launch(Dispatchers.Default) {
            ensureLoaded()
            val genre = stateMutex.withLock {
                val existing = metaMap[trackKey]
                val meta = if (sourceType == "soundcloud") {
                    GenreClassifier.classifySoundCloudTrack(trackKey, title, artist, genreTag, tagList, existing)
                } else {
                    existing ?: TrackTasteMeta(trackKey = trackKey, primaryGenre = "General Mix")
                }
                if (sourceType == "soundcloud" && existing == null) {
                    metaMap[trackKey] = meta
                    _trackMeta.value = metaMap.toMap()
                }
                meta.primaryGenre
            }

            synchronized(sessionLock) {
                if (activeSessionTrackKey == trackKey) {
                    activeSessionGenre = genre
                }
            }

            if (!prefs.historyPaused && context == TasteSourceContext.SEARCH) {
                recordSearchPlaySignal(trackKey, artist, genre, sourceType, prefs)
            }
        }
    }

    fun onPlaybackProgress(positionMs: Long, durationMs: Long, prefs: TastePrefs) {
        val pendingCompletion = synchronized(sessionLock) {
            val key = activeSessionTrackKey ?: return
            if (durationMs > activeSessionDurationMs) activeSessionDurationMs = durationMs
            if (positionMs > activeSessionMaxPosMs) activeSessionMaxPosMs = positionMs
            val dur = activeSessionDurationMs
            if (!activeSessionRecorded && dur > 5_000L) {
                val pct = (activeSessionMaxPosMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                if (pct >= 0.75f) {
                    activeSessionRecorded = true
                    arrayOf<Any>(key, activeSessionArtist, activeSessionGenre, activeSessionSourceType, activeSessionContext, pct)
                } else null
            } else null
        } ?: return

        recordSessionEvent(
            trackKey = pendingCompletion[0] as String,
            artist = pendingCompletion[1] as String,
            genre = pendingCompletion[2] as String,
            sourceType = pendingCompletion[3] as String,
            context = pendingCompletion[4] as TasteSourceContext,
            playedPercent = pendingCompletion[5] as Float,
            isCompletion = true,
            isEarlySkip = false,
            prefs = prefs
        )
    }

    fun onManualSkipOrNext(prefs: TastePrefs) {
        flushActiveSession(prefs, forceEarlySkipIfShort = true)
    }

    private fun flushActiveSession(prefs: TastePrefs, forceEarlySkipIfShort: Boolean) {
        val pendingEvent = synchronized(sessionLock) {
            val key = activeSessionTrackKey ?: return
            activeSessionTrackKey = null
            if (activeSessionRecorded) return
            val maxPos = activeSessionMaxPosMs
            val dur = activeSessionDurationMs
            val pct = if (dur > 0L) (maxPos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
            val isCompletion = pct >= 0.75f
            val isEarlySkip = forceEarlySkipIfShort && !isCompletion && (maxPos < 20_000L || pct < 0.20f)
            if (isCompletion || isEarlySkip) {
                activeSessionRecorded = true
                arrayOf<Any>(key, activeSessionArtist, activeSessionGenre, activeSessionSourceType, activeSessionContext, pct, isCompletion, isEarlySkip)
            } else null
        } ?: return

        recordSessionEvent(
            trackKey = pendingEvent[0] as String,
            artist = pendingEvent[1] as String,
            genre = pendingEvent[2] as String,
            sourceType = pendingEvent[3] as String,
            context = pendingEvent[4] as TasteSourceContext,
            playedPercent = pendingEvent[5] as Float,
            isCompletion = pendingEvent[6] as Boolean,
            isEarlySkip = pendingEvent[7] as Boolean,
            prefs = prefs
        )
    }

    private fun recordSessionEvent(
        trackKey: String,
        artist: String,
        genre: String,
        sourceType: String,
        context: TasteSourceContext,
        playedPercent: Float,
        isCompletion: Boolean,
        isEarlySkip: Boolean,
        prefs: TastePrefs
    ) {
        if (prefs.historyPaused) return
        if (sourceType == "soundcloud" && !prefs.includeSoundCloudInTaste) return

        scope.launch(Dispatchers.Default) {
            ensureLoaded()
            val now = System.currentTimeMillis()
            val dayMs = 24L * 60L * 60L * 1000L
            val (eventsCopy, feedbackCopy) = stateMutex.withLock {
                val prevFb = feedbackMap[trackKey]
                val wasReplay24h = isCompletion && prevFb != null && prevFb.lastPlayedMs > 0L && (now - prevFb.lastPlayedMs) <= dayMs
                val event = TastePlayEvent(
                    id = UUID.randomUUID().toString(),
                    trackKey = trackKey,
                    artist = artist,
                    genre = genre,
                    sourceType = sourceType,
                    timestampMs = now,
                    timeBucket = TimeBucket.current().name,
                    isWeekend = TimeBucket.isWeekendNow(),
                    playedPercent = playedPercent,
                    isCompletion = isCompletion,
                    isEarlySkip = isEarlySkip,
                    wasReplay24h = wasReplay24h,
                    sourceContext = context.key
                )
                events += event
                if (events.size > 800) {
                    events = events.takeLast(800).toMutableList()
                }
                val updatedFb = (prevFb ?: TrackFeedback(trackKey = trackKey)).copy(
                    artist = artist.ifBlank { prevFb?.artist.orEmpty() },
                    genre = genre.ifBlank { prevFb?.genre.orEmpty() },
                    completionCount = (prevFb?.completionCount ?: 0) + if (isCompletion) 1 else 0,
                    skipCount = (prevFb?.skipCount ?: 0) + if (isEarlySkip) 1 else 0,
                    lastPlayedMs = if (isCompletion || playedPercent >= 0.4f) now else (prevFb?.lastPlayedMs ?: 0L),
                    lastSkippedMs = if (isEarlySkip) now else (prevFb?.lastSkippedMs ?: 0L)
                )
                feedbackMap[trackKey] = updatedFb
                val evSnap = events.toList()
                val fbSnap = feedbackMap.toMap()
                eventsSnapshot = evSnap
                feedbackSnapshot = fbSnap
                evSnap to fbSnap
            }
            store.saveEvents(eventsCopy)
            store.saveFeedback(feedbackCopy)
            recomputeSnapshotInternal()
        }
    }

    private fun recordSearchPlaySignal(
        trackKey: String,
        artist: String,
        genre: String,
        sourceType: String,
        prefs: TastePrefs
    ) {
        if (sourceType == "soundcloud" && !prefs.includeSoundCloudInTaste) return
        scope.launch(Dispatchers.Default) {
            ensureLoaded()
            val feedbackCopy = stateMutex.withLock {
                val prev = feedbackMap[trackKey] ?: TrackFeedback(trackKey = trackKey)
                feedbackMap[trackKey] = prev.copy(
                    artist = artist.ifBlank { prev.artist },
                    genre = genre.ifBlank { prev.genre },
                    searchPlayCount = prev.searchPlayCount + 1
                )
                feedbackMap.toMap().also { feedbackSnapshot = it }
            }
            store.saveFeedback(feedbackCopy)
            recomputeSnapshotInternal()
        }
    }

    // --- Explicit User Feedback ---

    fun recordLike(track: TrackEntity, isLiked: Boolean) {
        scope.launch(Dispatchers.Default) {
            ensureLoaded()
            val feedbackCopy = stateMutex.withLock {
                val prev = feedbackMap[track.fingerprint] ?: TrackFeedback(trackKey = track.fingerprint)
                val genre = metaMap[track.fingerprint]?.primaryGenre ?: GenreClassifier.classifyLocalTrack(track).primaryGenre
                feedbackMap[track.fingerprint] = prev.copy(
                    artist = track.artist,
                    genre = genre,
                    isLiked = isLiked,
                    notInterested = if (isLiked) false else prev.notInterested
                )
                feedbackMap.toMap().also { feedbackSnapshot = it }
            }
            store.saveFeedback(feedbackCopy)
            recomputeSnapshotInternal()
        }
    }

    fun recordPlaylistAdd(track: TrackEntity) {
        scope.launch(Dispatchers.Default) {
            ensureLoaded()
            val feedbackCopy = stateMutex.withLock {
                val prev = feedbackMap[track.fingerprint] ?: TrackFeedback(trackKey = track.fingerprint)
                val genre = metaMap[track.fingerprint]?.primaryGenre ?: GenreClassifier.classifyLocalTrack(track).primaryGenre
                feedbackMap[track.fingerprint] = prev.copy(
                    artist = track.artist,
                    genre = genre,
                    playlistAddCount = prev.playlistAddCount + 1
                )
                feedbackMap.toMap().also { feedbackSnapshot = it }
            }
            store.saveFeedback(feedbackCopy)
            recomputeSnapshotInternal()
        }
    }

    fun markNotInterested(track: TrackEntity) {
        scope.launch(Dispatchers.Default) {
            ensureLoaded()
            val feedbackCopy = stateMutex.withLock {
                val prev = feedbackMap[track.fingerprint] ?: TrackFeedback(trackKey = track.fingerprint)
                val genre = metaMap[track.fingerprint]?.primaryGenre ?: GenreClassifier.classifyLocalTrack(track).primaryGenre
                feedbackMap[track.fingerprint] = prev.copy(
                    artist = track.artist,
                    genre = genre,
                    notInterested = true
                )
                feedbackMap.toMap().also { feedbackSnapshot = it }
            }
            store.saveFeedback(feedbackCopy)
            recomputeSnapshotInternal()
        }
    }

    fun buildUpNextRadio(seedTrack: TrackEntity, allTracks: List<TrackEntity>, prefs: TastePrefs): List<TrackEntity> {
        return MixGenerator.buildUpNextRadio(
            seedTrack = seedTrack,
            allTracks = allTracks,
            metaMap = _trackMeta.value,
            events = eventsSnapshot,
            feedbackMap = feedbackSnapshot,
            prefs = prefs
        )
    }

    fun clearHistory() {
        scope.launch(Dispatchers.Default) {
            ensureLoaded()
            stateMutex.withLock {
                events.clear()
                eventsSnapshot = emptyList()
            }
            store.clearHistoryOnly()
            recomputeSnapshotInternal()
        }
    }

    fun resetTasteProfile() {
        scope.launch(Dispatchers.Default) {
            ensureLoaded()
            stateMutex.withLock {
                events.clear()
                feedbackMap.clear()
                metaMap.clear()
                lastClassifiedBpm.clear()
                eventsSnapshot = emptyList()
                feedbackSnapshot = emptyMap()
                _trackMeta.value = emptyMap()
            }
            store.clearAll()
            recomputeSnapshotInternal()
        }
    }

    suspend fun exportBackupJson() = store.exportBundleJson()

    suspend fun importBackupJson(tasteObj: org.json.JSONObject): Result<String> = runCatching {
        val (metaCount, eventsCount, feedbackCount) = store.importBundleJson(tasteObj)
        val newMeta = store.loadMeta()
        val newEvents = store.loadEvents()
        val newFeedback = store.loadFeedback()
        stateMutex.withLock {
            metaMap = newMeta.toMutableMap()
            events = newEvents.toMutableList()
            feedbackMap = newFeedback.toMutableMap()
            lastClassifiedBpm.clear()
            eventsSnapshot = events.toList()
            feedbackSnapshot = feedbackMap.toMap()
            _trackMeta.value = metaMap.toMap()
            loaded = true
        }
        recomputeSnapshotInternal()
        "$metaCount tags, $eventsCount plays, $feedbackCount likes"
    }.onFailure { err ->
        Log.w(TAG, "Failed importing Taste backup: ${err.message}")
    }

    private suspend fun recomputeSnapshotInternal() {
        val snapshot = stateMutex.withLock {
            MixGenerator.buildFeedSnapshot(
                tracks = lastTracksCache,
                metaMap = metaMap,
                events = events,
                feedbackMap = feedbackMap,
                prefs = lastPrefsCache
            )
        }
        _feedSnapshot.value = snapshot
    }

    companion object {
        private const val TAG = "TasteRepository"
    }
}
