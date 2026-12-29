package com.example.data.repository

import android.os.SystemClock
import com.example.data.local.GenreAffinityEntity
import com.example.data.local.ListeningHistoryEntity
import com.example.data.local.TasteHistoryDao
import com.example.data.local.TrackSignalEntity
import com.example.diagnostics.PerformanceTracker
import com.example.engine.taste.RecommendationEngine
import com.example.engine.taste.RecommendationSignals
import com.example.engine.taste.RecommendationWeights
import com.example.engine.taste.TastePrefs
import com.example.engine.taste.TrackSignalSnapshot
import com.example.online.OnlineService
import com.example.online.OnlineTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Room-backed listening history & recommendation signal repository.
 * - Executes all DB reads/writes on [Dispatchers.IO].
 * - Never persists temporary/expired streaming CDN URLs (stores stable track IDs & metadata).
 * - Measures real DB query timings into [PerformanceTracker].
 * - Throttles non-essential event writes and prunes old history rows automatically.
 */
class TasteHistoryRepository(
    private val dao: TasteHistoryDao
) {
    @Volatile
    private var lastPruneMs: Long = 0L

    @Volatile
    private var lastStartedKey: String = ""

    @Volatile
    private var lastStartedAtMs: Long = 0L

    val recentPlayedTracks: Flow<List<OnlineTrack>> = dao.observeRecentPlayed(limit = 60).map { rows ->
        val seen = HashSet<String>(rows.size)
        val out = ArrayList<OnlineTrack>(rows.size)
        for (row in rows) {
            if (!seen.add(row.trackKey)) continue
            out.add(row.toOnlineTrack())
        }
        out
    }

    val topTrackSignals: Flow<List<TrackSignalEntity>> = dao.observeTrackSignals(limit = 150)
    val genreAffinities: Flow<List<GenreAffinityEntity>> = dao.observeGenreAffinities()

    suspend fun recordTrackEvent(
        track: OnlineTrack,
        eventType: String,
        genreHint: String = "",
        historyPaused: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (historyPaused && eventType in HISTORY_EVENT_TYPES) return@withContext
        val key = RecommendationEngine.stableTrackKey(track)
        val now = System.currentTimeMillis()

        // Throttle duplicate STARTED events for the same track within 12 seconds
        if (eventType == EVENT_STARTED && key == lastStartedKey && (now - lastStartedAtMs) < 12_000L) {
            return@withContext
        }
        if (eventType == EVENT_STARTED) {
            lastStartedKey = key
            lastStartedAtMs = now
        }

        val resolvedGenre = genreHint.ifBlank { RecommendationEngine.inferGenre(track) }.trim()
        val videoId = RecommendationEngine.extractVideoId(track)
        val safePageUrl = sanitizeStablePageUrl(track.pageUrl, videoId)

        val t0 = SystemClock.elapsedRealtime()
        try {
            dao.insertEvent(
                ListeningHistoryEntity(
                    trackKey = key,
                    pageUrl = safePageUrl,
                    videoId = videoId,
                    title = track.title.take(200),
                    artist = track.artist.take(160),
                    artworkUrl = track.thumbnailUrl.take(400),
                    genre = resolvedGenre.take(80),
                    durationSeconds = track.durationSeconds.coerceAtLeast(0L),
                    eventType = eventType,
                    timestampMs = now
                )
            )

            val prev = dao.getSignal(key)
            val next = TrackSignalEntity(
                trackKey = key,
                pageUrl = safePageUrl,
                videoId = videoId.ifBlank { prev?.videoId.orEmpty() },
                title = track.title.ifBlank { prev?.title.orEmpty() }.take(200),
                artist = track.artist.ifBlank { prev?.artist.orEmpty() }.take(160),
                artworkUrl = track.thumbnailUrl.ifBlank { prev?.artworkUrl.orEmpty() }.take(400),
                genre = resolvedGenre.ifBlank { prev?.genre.orEmpty() }.take(80),
                durationSeconds = maxOf(track.durationSeconds, prev?.durationSeconds ?: 0L),
                playCount = (prev?.playCount ?: 0) + if (eventType == EVENT_STARTED || eventType == EVENT_PLAYED_THRESHOLD) 1 else 0,
                completionCount = (prev?.completionCount ?: 0) + if (eventType == EVENT_COMPLETED) 1 else 0,
                skipCount = (prev?.skipCount ?: 0) + if (eventType == EVENT_SKIPPED) 1 else 0,
                playlistAddCount = (prev?.playlistAddCount ?: 0) + if (eventType == EVENT_PLAYLIST_ADD) 1 else 0,
                isFavorite = when (eventType) {
                    EVENT_FAVORITED -> true
                    EVENT_UNFAVORITED -> false
                    else -> prev?.isFavorite ?: false
                },
                isExcluded = prev?.isExcluded ?: false,
                lastPlayedMs = if (eventType in PLAY_EVENT_TYPES) now else (prev?.lastPlayedMs ?: 0L),
                lastSkippedMs = if (eventType == EVENT_SKIPPED) now else (prev?.lastSkippedMs ?: 0L)
            )
            dao.upsertSignal(next)

            if (resolvedGenre.isNotBlank() && !resolvedGenre.equals("All Music", ignoreCase = true)) {
                val prevGenre = dao.getGenreAffinity(resolvedGenre)
                val delta = when (eventType) {
                    EVENT_STARTED -> 0.4f
                    EVENT_PLAYED_THRESHOLD -> 1.0f
                    EVENT_COMPLETED -> 1.5f
                    EVENT_FAVORITED -> 2.0f
                    EVENT_PLAYLIST_ADD -> 1.6f
                    EVENT_SKIPPED -> -0.5f // Gradual penalty; never destroys affinity on 1 skip
                    else -> 0f
                }
                if (delta != 0f) {
                    dao.upsertGenreAffinity(
                        GenreAffinityEntity(
                            genre = resolvedGenre,
                            playCount = (prevGenre?.playCount ?: 0) + if (eventType == EVENT_STARTED) 1 else 0,
                            skipCount = (prevGenre?.skipCount ?: 0) + if (eventType == EVENT_SKIPPED) 1 else 0,
                            isExplicitlySelected = prevGenre?.isExplicitlySelected ?: false,
                            score = ((prevGenre?.score ?: 0f) + delta).coerceIn(-5f, 100f),
                            lastUpdatedMs = now
                        )
                    )
                }
            }

            if (now - lastPruneMs > 10L * 60_000L) {
                lastPruneMs = now
                dao.pruneOldEvents(keepCount = 600)
            }
        } finally {
            PerformanceTracker.recordDbQuery(SystemClock.elapsedRealtime() - t0)
        }
    }

    suspend fun recordGenreSelectionChange(genre: String, selected: Boolean) = withContext(Dispatchers.IO) {
        val clean = genre.trim()
        if (clean.isBlank()) return@withContext
        val now = System.currentTimeMillis()
        val t0 = SystemClock.elapsedRealtime()
        try {
            dao.insertEvent(
                ListeningHistoryEntity(
                    trackKey = "genre:$clean",
                    pageUrl = "",
                    title = clean,
                    artist = "",
                    genre = clean,
                    eventType = if (selected) EVENT_GENRE_SELECTED else EVENT_GENRE_REMOVED,
                    timestampMs = now
                )
            )
            val prev = dao.getGenreAffinity(clean)
            dao.upsertGenreAffinity(
                GenreAffinityEntity(
                    genre = clean,
                    playCount = prev?.playCount ?: 0,
                    skipCount = prev?.skipCount ?: 0,
                    isExplicitlySelected = selected,
                    score = prev?.score ?: if (selected) 5f else 0f,
                    lastUpdatedMs = now
                )
            )
        } finally {
            PerformanceTracker.recordDbQuery(SystemClock.elapsedRealtime() - t0)
        }
    }

    suspend fun buildSignalsSnapshot(prefs: TastePrefs): RecommendationSignals = withContext(Dispatchers.IO) {
        val t0 = SystemClock.elapsedRealtime()
        try {
            val topSignals = dao.getTopSignalsOnce(limit = 250)
            val topGenres = dao.getTopGenresOnce(limit = 30)
            val signalMap = HashMap<String, TrackSignalSnapshot>(topSignals.size)
            val favArtists = LinkedHashSet<String>()
            val excludedKeys = LinkedHashSet<String>()
            for (row in topSignals) {
                signalMap[row.trackKey] = TrackSignalSnapshot(
                    trackKey = row.trackKey,
                    playCount = row.playCount,
                    completionCount = row.completionCount,
                    skipCount = row.skipCount,
                    playlistAddCount = row.playlistAddCount,
                    isFavorite = row.isFavorite,
                    isExcluded = row.isExcluded,
                    lastPlayedMs = row.lastPlayedMs
                )
                if (row.isFavorite && row.artist.isNotBlank()) favArtists.add(row.artist)
                if (row.isExcluded) excludedKeys.add(row.trackKey)
            }
            val learnedGenres = topGenres.associate { it.genre to it.score }
            RecommendationSignals(
                selectedGenres = prefs.selectedGenres,
                preferredSubgenres = prefs.preferredSubgenres,
                preferredMoods = prefs.preferredMoods,
                preferredLanguages = prefs.preferredLanguages,
                excludedGenres = prefs.excludedGenres,
                personalizationEnabled = prefs.personalizationEnabled,
                favoriteArtists = favArtists,
                learnedGenreScores = learnedGenres,
                trackSignals = signalMap,
                excludedTrackKeys = excludedKeys,
                weights = RecommendationWeights.fromPrefs(prefs)
            )
        } finally {
            PerformanceTracker.recordDbQuery(SystemClock.elapsedRealtime() - t0)
        }
    }

    suspend fun excludeTrackFromRecommendations(track: OnlineTrack) = withContext(Dispatchers.IO) {
        val key = RecommendationEngine.stableTrackKey(track)
        val existing = dao.getSignal(key)
        if (existing != null) {
            dao.setTrackExcluded(key, true)
        } else {
            dao.upsertSignal(
                TrackSignalEntity(
                    trackKey = key,
                    pageUrl = sanitizeStablePageUrl(track.pageUrl, RecommendationEngine.extractVideoId(track)),
                    videoId = RecommendationEngine.extractVideoId(track),
                    title = track.title,
                    artist = track.artist,
                    artworkUrl = track.thumbnailUrl,
                    genre = RecommendationEngine.inferGenre(track),
                    durationSeconds = track.durationSeconds,
                    isExcluded = true
                )
            )
        }
        dao.deleteEventsForTrack(key)
    }

    suspend fun removeTrackFromHistory(trackKey: String) = withContext(Dispatchers.IO) {
        dao.deleteEventsForTrack(trackKey)
        dao.deleteSignal(trackKey)
    }

    suspend fun clearListeningHistoryOnly() = withContext(Dispatchers.IO) {
        dao.clearAllHistory()
    }

    suspend fun resetRecommendationLearning() = withContext(Dispatchers.IO) {
        dao.clearAllSignals()
        dao.clearLearnedGenresOnly()
    }

    suspend fun clearEverything() = withContext(Dispatchers.IO) {
        dao.clearAllHistory()
        dao.clearAllSignals()
        dao.clearAllGenreAffinities()
    }

    private fun ListeningHistoryEntity.toOnlineTrack(): OnlineTrack {
        val resolvedPage = when {
            videoId.length >= 6 -> "https://music.youtube.com/watch?v=$videoId"
            pageUrl.isNotBlank() -> pageUrl
            else -> ""
        }
        return OnlineTrack(
            title = title,
            artist = artist,
            pageUrl = resolvedPage,
            durationSeconds = durationSeconds,
            thumbnailUrl = artworkUrl,
            service = if (videoId.length >= 6 || resolvedPage.contains("youtube")) {
                OnlineService.YOUTUBE_MUSIC
            } else {
                OnlineService.SOUNDCLOUD
            },
            genre = genre,
            resolvedVideoId = videoId
        )
    }

    /** Strips signed googlevideo/CDN URLs so expiring links are never persisted in history. */
    private fun sanitizeStablePageUrl(pageUrl: String, videoId: String): String {
        if (videoId.length >= 6) return "https://music.youtube.com/watch?v=$videoId"
        val lower = pageUrl.lowercase()
        if ("googlevideo.com" in lower || "cf-media.sndcdn.com" in lower || "expires=" in lower || "signature=" in lower) {
            return ""
        }
        return pageUrl.take(300)
    }

    companion object {
        const val EVENT_STARTED = "STARTED"
        const val EVENT_PLAYED_THRESHOLD = "PLAYED_THRESHOLD"
        const val EVENT_COMPLETED = "COMPLETED"
        const val EVENT_SKIPPED = "SKIPPED"
        const val EVENT_FAVORITED = "FAVORITED"
        const val EVENT_UNFAVORITED = "UNFAVORITED"
        const val EVENT_PLAYLIST_ADD = "PLAYLIST_ADD"
        const val EVENT_GENRE_SELECTED = "GENRE_SELECTED"
        const val EVENT_GENRE_REMOVED = "GENRE_REMOVED"

        private val PLAY_EVENT_TYPES = setOf(EVENT_STARTED, EVENT_PLAYED_THRESHOLD, EVENT_COMPLETED)
        private val HISTORY_EVENT_TYPES = setOf(EVENT_STARTED, EVENT_PLAYED_THRESHOLD, EVENT_COMPLETED, EVENT_SKIPPED)
    }
}
