package com.example.engine.taste

import com.example.data.local.TrackEntity
import java.util.Locale
import kotlin.math.exp

/**
 * Behavioral affinity scorer for the Gala Taste Engine.
 *
 * Weights (per spec):
 * - Completion (>= 75% played): +3..+5
 * - Early skip (< 20s or < 20%): -2 + 30-min session cooldown
 * - Replay / loop within 24h: +3 bonus
 * - Like / Heart: +6
 * - Add to Playlist: +4
 * - Search-and-Play: +3
 * - Not Interested: -10 (and suppressed from recommendations)
 */
object BehavioralScorer {
    private const val DAY_MS = 24L * 60L * 60L * 1000L
    private const val SKIP_COOLDOWN_MS = 30L * 60L * 1000L

    data class ScoredTrack(
        val track: TrackEntity,
        val genre: String,
        val artistKey: String,
        val score: Float,
        val lifetimeAffinity: Float,
        val isFreshOrUnplayed: Boolean
    )

    fun scoreTracks(
        tracks: List<TrackEntity>,
        metaMap: Map<String, TrackTasteMeta>,
        events: List<TastePlayEvent>,
        feedbackMap: Map<String, TrackFeedback>,
        prefs: TastePrefs,
        nowMs: Long = System.currentTimeMillis(),
        currentBucket: TimeBucket = TimeBucket.current(),
        isWeekend: Boolean = TimeBucket.isWeekendNow()
    ): List<ScoredTrack> {
        if (tracks.isEmpty()) return emptyList()

        val filteredEvents = if (prefs.includeSoundCloudInTaste) {
            events
        } else {
            events.filter { it.sourceType != "soundcloud" }
        }

        // Pre-aggregate genre & artist affinities with recency decay (14-day half-weight)
        val genreAffinity = mutableMapOf<String, Float>()
        val artistAffinity = mutableMapOf<String, Float>()
        val bucketGenreAffinity = mutableMapOf<String, Float>()
        val trackEventScore = mutableMapOf<String, Float>()
        val trackLifetime = mutableMapOf<String, Float>()
        val recentSkipCooldownTracks = mutableSetOf<String>()
        val recentSkipCooldownGenres = mutableMapOf<String, Int>()

        filteredEvents.forEach { ev ->
            val ageDays = ((nowMs - ev.timestampMs).coerceAtLeast(0L)).toFloat() / DAY_MS.toFloat()
            val recencyWeight = exp((-ageDays / 14f).toDouble()).toFloat().coerceIn(0.18f, 1.0f)

            var delta = 0f
            if (ev.isCompletion) {
                delta += (3f + (ev.playedPercent.coerceIn(0.75f, 1.0f) - 0.75f) * 8f).coerceIn(3f, 5f)
            } else if (ev.playedPercent >= 0.45f) {
                delta += 1.5f
            }
            if (ev.isEarlySkip) {
                delta -= 2f
                if (nowMs - ev.timestampMs < SKIP_COOLDOWN_MS) {
                    recentSkipCooldownTracks += ev.trackKey
                    if (ev.genre.isNotBlank()) {
                        recentSkipCooldownGenres[ev.genre] = (recentSkipCooldownGenres[ev.genre] ?: 0) + 1
                    }
                }
            }
            if (ev.wasReplay24h) {
                delta += 3f
            }
            if (ev.sourceContext == TasteSourceContext.SEARCH.key) {
                delta += 3f
            }

            val weighted = delta * recencyWeight
            trackEventScore[ev.trackKey] = (trackEventScore[ev.trackKey] ?: 0f) + weighted
            trackLifetime[ev.trackKey] = (trackLifetime[ev.trackKey] ?: 0f) + delta

            if (ev.genre.isNotBlank()) {
                genreAffinity[ev.genre] = (genreAffinity[ev.genre] ?: 0f) + weighted * 0.45f
                if (ev.timeBucket == currentBucket.name) {
                    bucketGenreAffinity[ev.genre] = (bucketGenreAffinity[ev.genre] ?: 0f) + weighted * 0.55f
                }
                if (ev.isWeekend == isWeekend) {
                    genreAffinity[ev.genre] = (genreAffinity[ev.genre] ?: 0f) + weighted * 0.15f
                }
            }
            val aKey = normalizeArtist(ev.artist)
            if (aKey.isNotBlank()) {
                artistAffinity[aKey] = (artistAffinity[aKey] ?: 0f) + weighted * 0.35f
            }
        }

        // Fold explicit feedback into genre & artist preferences
        feedbackMap.values.forEach { fb ->
            if (fb.isLiked && fb.genre.isNotBlank()) {
                genreAffinity[fb.genre] = (genreAffinity[fb.genre] ?: 0f) + 2.2f
            }
            if (fb.playlistAddCount > 0 && fb.genre.isNotBlank()) {
                genreAffinity[fb.genre] = (genreAffinity[fb.genre] ?: 0f) + fb.playlistAddCount * 1.4f
            }
            if (fb.notInterested && fb.genre.isNotBlank()) {
                genreAffinity[fb.genre] = (genreAffinity[fb.genre] ?: 0f) - 2.5f
            }
        }

        val coldStartSeedsLower = prefs.coldStartSeeds.map { it.lowercase(Locale.ROOT) }.toSet()

        return tracks.mapNotNull { track ->
            val fb = feedbackMap[track.fingerprint]
            if (fb?.notInterested == true) return@mapNotNull null

            val meta = metaMap[track.fingerprint] ?: GenreClassifier.classifyLocalTrack(track)
            val genre = meta.primaryGenre
            val artistKey = normalizeArtist(track.artist)

            var score = trackEventScore[track.fingerprint] ?: 0f
            var lifetime = trackLifetime[track.fingerprint] ?: 0f

            // Explicit feedback weights
            if (track.isFavorite || fb?.isLiked == true) {
                score += 6f
                lifetime += 6f
            }
            if (fb != null) {
                score += fb.playlistAddCount * 4f
                score += fb.searchPlayCount * 3f
                lifetime += fb.playlistAddCount * 4f + fb.searchPlayCount * 3f
            }

            // Room playCount baseline so existing library history helps immediately
            if (track.playCount > 0) {
                val basePlay = (track.playCount.coerceAtMost(12) * 0.85f)
                score += basePlay * 0.5f
                lifetime += basePlay
            }

            // Genre + time-bucket + artist affinity
            score += (genreAffinity[genre] ?: 0f).coerceIn(-6f, 10f)
            score += (bucketGenreAffinity[genre] ?: 0f).coerceIn(-3f, 5f)
            score += (artistAffinity[artistKey] ?: 0f).coerceIn(-4f, 6f)

            // Time-of-day baseline mood fit (helps even on cold-start)
            val energy = track.energy ?: meta.energyHint
            score += when (currentBucket) {
                TimeBucket.MORNING -> if (energy in 0.40f..0.75f) 1.5f else 0f
                TimeBucket.AFTERNOON -> if (energy in 0.55f..0.90f) 1.5f else 0f
                TimeBucket.EVENING -> if (energy in 0.38f..0.80f) 1.5f else 0f
                TimeBucket.LATE_NIGHT -> if (energy <= 0.55f) 2.0f else -0.5f
            }

            // Cold-start user-picked vibe seeds
            if (coldStartSeedsLower.isNotEmpty()) {
                val matchesSeed = coldStartSeedsLower.contains(genre.lowercase(Locale.ROOT)) ||
                    meta.subGenres.any { coldStartSeedsLower.contains(it.lowercase(Locale.ROOT)) } ||
                    meta.moodTags.any { coldStartSeedsLower.contains(it.lowercase(Locale.ROOT)) }
                if (matchesSeed) score += 5.5f
            }

            // Temporary session cooldown for recently skipped tracks/genres
            if (track.fingerprint in recentSkipCooldownTracks) {
                score -= 7f
            } else {
                val gSkips = recentSkipCooldownGenres[genre] ?: 0
                if (gSkips >= 2) score -= 2.5f
            }

            val isFresh = track.playCount <= 1 && (fb?.completionCount ?: 0) == 0

            // Apply discovery balance subtly: high discovery boosts fresh/unplayed tracks
            val discoveryBoost = if (isFresh) prefs.discoveryBalance.coerceIn(0f, 1f) * 6.5f else 0f
            val familiarBoost = if (!isFresh) (1f - prefs.discoveryBalance.coerceIn(0f, 1f)) * 2.5f else 0f

            ScoredTrack(
                track = track,
                genre = genre,
                artistKey = artistKey,
                score = score + discoveryBoost + familiarBoost,
                lifetimeAffinity = lifetime,
                isFreshOrUnplayed = isFresh
            )
        }.sortedByDescending { it.score }
    }

    fun normalizeArtist(raw: String): String {
        val cleaned = raw.trim().lowercase(Locale.ROOT)
        if (cleaned.isBlank() || cleaned == "unknown artist" || cleaned == "<unknown>") return ""
        // Collapse collaborations like "Prey, SXID" to lead artist for diversity anti-clustering
        return cleaned
            .substringBefore(',')
            .substringBefore(" feat.")
            .substringBefore(" ft.")
            .substringBefore(" & ")
            .substringBefore(" x ")
            .trim()
    }
}
