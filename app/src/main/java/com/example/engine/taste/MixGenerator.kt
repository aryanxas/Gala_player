package com.example.engine.taste

import com.example.data.local.TrackEntity
import kotlin.math.ceil

/**
 * Generates diverse Taste shelves, Forgotten Favorites, Auto-Mixes, and Up Next Radio queues.
 * Enforces:
 * - No back-to-back same artist (graceful fallback on tiny libraries)
 * - Dominant genre capped at ~55-60% of discovery shelves
 * - Familiar/discovery ratio steered by [TastePrefs.discoveryBalance]
 */
object MixGenerator {
    private const val FORGOTTEN_MIN_AGE_MS = 14L * 24L * 60L * 60L * 1000L

    fun buildFeedSnapshot(
        tracks: List<TrackEntity>,
        metaMap: Map<String, TrackTasteMeta>,
        events: List<TastePlayEvent>,
        feedbackMap: Map<String, TrackFeedback>,
        prefs: TastePrefs,
        nowMs: Long = System.currentTimeMillis(),
        currentBucket: TimeBucket = TimeBucket.current()
    ): TasteFeedSnapshot {
        val completedPlays = events.count { it.isCompletion }
        val isColdStart = completedPlays < 5

        if (tracks.isEmpty()) {
            return TasteFeedSnapshot(
                timeBucket = currentBucket,
                isColdStart = true,
                totalCompletedPlays = completedPlays,
                totalEvents = events.size,
                computedAtMs = nowMs
            )
        }

        val scored = BehavioralScorer.scoreTracks(
            tracks = tracks,
            metaMap = metaMap,
            events = events,
            feedbackMap = feedbackMap,
            prefs = prefs,
            nowMs = nowMs,
            currentBucket = currentBucket
        )

        val genreCounts = mutableMapOf<String, Int>()
        scored.forEach { st ->
            genreCounts[st.genre] = (genreCounts[st.genre] ?: 0) + 1
        }
        val detectedGenres = genreCounts.entries
            .sortedByDescending { it.value }
            .map { it.key }

        val quickPicks = diversifyWithRules(
            candidates = scored,
            limit = 24,
            discoveryRatio = prefs.discoveryBalance.coerceIn(0f, 1f),
            maxDominantGenreFraction = 0.60f
        )

        val freshDiscovery = diversifyWithRules(
            candidates = scored.filter { it.isFreshOrUnplayed }.ifEmpty { scored },
            limit = 24,
            discoveryRatio = 0.80f,
            maxDominantGenreFraction = 0.55f
        )

        val forgottenCandidates = scored.filter { st ->
            val lastPlayed = maxOf(st.track.lastPlayedMs, feedbackMap[st.track.fingerprint]?.lastPlayedMs ?: 0L)
            st.lifetimeAffinity >= 3.0f && lastPlayed > 0L && (nowMs - lastPlayed) >= FORGOTTEN_MIN_AGE_MS
        }.sortedByDescending { it.lifetimeAffinity }

        val forgottenFavorites = diversifyNoBackToBackArtist(
            forgottenCandidates.map { it.track to it.artistKey },
            limit = 20
        )

        // Build 5–6 rich auto-mix shelves (each populated with 20–30 tracks when available)
        val mixes = mutableListOf<TasteMixShelf>()

        if (quickPicks.size >= 2) {
            mixes += TasteMixShelf(
                id = "taste_time_bucket_${currentBucket.name.lowercase()}",
                title = "${currentBucket.displayName} Mix",
                subtitle = "${currentBucket.subtitle} · Adapted for now",
                tracks = diversifyWithRules(scored, limit = 28, discoveryRatio = 0.40f, maxDominantGenreFraction = 0.60f)
            )
        }

        detectedGenres.take(4).forEach { genre ->
            val gTracks = diversifyNoBackToBackArtist(
                scored.filter { it.genre == genre }.map { it.track to it.artistKey },
                limit = 28
            )
            if (gTracks.size >= 2) {
                mixes += TasteMixShelf(
                    id = "taste_genre_${genre.lowercase().replace(Regex("[^a-z0-9]+"), "_")}",
                    title = "$genre Mix",
                    subtitle = "${gTracks.size} tracks · Smart blend",
                    tracks = gTracks
                )
            }
        }

        if (forgottenFavorites.isNotEmpty() && mixes.size < 6) {
            mixes += TasteMixShelf(
                id = "taste_forgotten_favorites",
                title = "Forgotten favorites",
                subtitle = "Loved tracks unplayed for 14+ days",
                tracks = forgottenFavorites
            )
        }

        if (freshDiscovery.size >= 2 && mixes.size < 6) {
            mixes += TasteMixShelf(
                id = "taste_fresh_discovery",
                title = "Fresh & unplayed",
                subtitle = "Balanced discovery for your taste",
                tracks = freshDiscovery
            )
        }

        return TasteFeedSnapshot(
            timeBucket = currentBucket,
            isColdStart = isColdStart,
            totalCompletedPlays = completedPlays,
            totalEvents = events.size,
            detectedGenres = detectedGenres,
            topGenreCounts = genreCounts,
            quickPicks = quickPicks,
            forgottenFavorites = forgottenFavorites,
            freshDiscovery = freshDiscovery,
            autoMixes = mixes.take(6),
            computedAtMs = nowMs
        )
    }

    /**
     * Builds an **Up Next Radio** queue anchored around [seedTrack], keeping the seed first,
     * matching genre/sub-genre/energy/mood and BPM (±15–20%), avoiding not-interested tracks,
     * and never placing the same artist back-to-back.
     */
    fun buildUpNextRadio(
        seedTrack: TrackEntity,
        allTracks: List<TrackEntity>,
        metaMap: Map<String, TrackTasteMeta>,
        events: List<TastePlayEvent>,
        feedbackMap: Map<String, TrackFeedback>,
        prefs: TastePrefs,
        limit: Int = 36
    ): List<TrackEntity> {
        if (allTracks.isEmpty()) return listOf(seedTrack)
        val seedMeta = metaMap[seedTrack.fingerprint] ?: GenreClassifier.classifyLocalTrack(seedTrack)
        val seedEnergy = seedTrack.energy ?: seedMeta.energyHint
        val seedBpm = seedTrack.bpm

        val scored = BehavioralScorer.scoreTracks(
            tracks = allTracks.filter { it.fingerprint != seedTrack.fingerprint },
            metaMap = metaMap,
            events = events,
            feedbackMap = feedbackMap,
            prefs = prefs
        ).map { st ->
            val meta = metaMap[st.track.fingerprint] ?: GenreClassifier.classifyLocalTrack(st.track)
            var radioBoost = 0f
            if (meta.primaryGenre == seedMeta.primaryGenre) radioBoost += 7.5f
            else if (meta.subGenres.any { it == seedMeta.primaryGenre || it in seedMeta.subGenres }) radioBoost += 4.5f
            if (meta.moodTags.any { it in seedMeta.moodTags }) radioBoost += 2.0f
            if (seedBpm != null && seedBpm > 0 && st.track.bpm != null) {
                val bpmDiff = kotlin.math.abs(seedBpm - st.track.bpm)
                val tolerance20 = seedBpm * 0.20f
                radioBoost += when {
                    bpmDiff <= seedBpm * 0.15f -> 6.0f
                    bpmDiff <= tolerance20 -> 4.0f
                    else -> (1f - (bpmDiff / 60f)).coerceIn(0f, 1f) * 2.5f
                }
            }
            val energyDiff = kotlin.math.abs(seedEnergy - (st.track.energy ?: meta.energyHint))
            radioBoost += (1f - energyDiff).coerceIn(0f, 1f) * 3f
            st.copy(score = st.score + radioBoost)
        }.sortedByDescending { it.score }

        val seedArtist = BehavioralScorer.normalizeArtist(seedTrack.artist)
        val orderedTail = diversifyWithRules(
            candidates = scored,
            limit = (limit - 1).coerceAtLeast(1),
            discoveryRatio = prefs.discoveryBalance.coerceIn(0f, 1f),
            maxDominantGenreFraction = 0.65f,
            initialLastArtist = seedArtist
        )
        return listOf(seedTrack) + orderedTail
    }

    private fun diversifyWithRules(
        candidates: List<BehavioralScorer.ScoredTrack>,
        limit: Int,
        discoveryRatio: Float,
        maxDominantGenreFraction: Float,
        initialLastArtist: String = ""
    ): List<TrackEntity> {
        if (candidates.isEmpty() || limit <= 0) return emptyList()
        val targetCount = minOf(limit, candidates.size)
        val maxPerGenre = maxOf(2, ceil(targetCount * maxDominantGenreFraction).toInt())

        val familiar = candidates.filter { !it.isFreshOrUnplayed }.toMutableList()
        val fresh = candidates.filter { it.isFreshOrUnplayed }.toMutableList()
        val result = ArrayList<TrackEntity>(targetCount)
        val usedGenreCount = mutableMapOf<String, Int>()
        var lastArtist = initialLastArtist

        fun pickFrom(pool: MutableList<BehavioralScorer.ScoredTrack>, enforceArtist: Boolean, enforceGenreCap: Boolean): BehavioralScorer.ScoredTrack? {
            val idx = pool.indexOfFirst { cand ->
                val artistOk = !enforceArtist || cand.artistKey.isBlank() || cand.artistKey != lastArtist
                val genreOk = !enforceGenreCap || (usedGenreCount[cand.genre] ?: 0) < maxPerGenre
                artistOk && genreOk
            }
            return if (idx >= 0) pool.removeAt(idx) else null
        }

        val freshTarget = (targetCount * discoveryRatio).toInt()
        var freshPicked = 0
        var safety = 0
        val maxSteps = targetCount * 6

        while (result.size < targetCount && safety < maxSteps && (familiar.isNotEmpty() || fresh.isNotEmpty())) {
            safety++
            val wantFresh = fresh.isNotEmpty() && (
                familiar.isEmpty() || (freshPicked < freshTarget && (result.size % 3 == 2))
            )
            val primaryPool = if (wantFresh) fresh else familiar
            val secondaryPool = if (wantFresh) familiar else fresh

            val picked = pickFrom(primaryPool, enforceArtist = true, enforceGenreCap = true)
                ?: pickFrom(secondaryPool, enforceArtist = true, enforceGenreCap = true)
                ?: pickFrom(primaryPool, enforceArtist = true, enforceGenreCap = false)
                ?: pickFrom(secondaryPool, enforceArtist = true, enforceGenreCap = false)
                ?: pickFrom(primaryPool, enforceArtist = false, enforceGenreCap = false)
                ?: pickFrom(secondaryPool, enforceArtist = false, enforceGenreCap = false)
                ?: break

            result += picked.track
            lastArtist = picked.artistKey
            usedGenreCount[picked.genre] = (usedGenreCount[picked.genre] ?: 0) + 1
            if (picked.isFreshOrUnplayed) freshPicked++
        }

        return result
    }

    private fun diversifyNoBackToBackArtist(
        candidates: List<Pair<TrackEntity, String>>,
        limit: Int
    ): List<TrackEntity> {
        if (candidates.isEmpty() || limit <= 0) return emptyList()
        val remaining = candidates.toMutableList()
        val result = ArrayList<TrackEntity>(minOf(limit, candidates.size))
        var lastArtist = ""
        while (result.size < limit && remaining.isNotEmpty()) {
            val idx = remaining.indexOfFirst { (_, a) -> a.isBlank() || a != lastArtist }
            val picked = remaining.removeAt(if (idx >= 0) idx else 0)
            result += picked.first
            lastArtist = picked.second
        }
        return result
    }
}
