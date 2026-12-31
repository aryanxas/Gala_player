package com.example.engine.taste

import com.example.online.OnlineMixShelf
import com.example.online.OnlineService
import com.example.online.OnlineTrack
import org.json.JSONArray
import org.json.JSONObject

/**
 * Canonical genre, subgenre, mood, and language catalog with parent-child alias matching
 * so selecting e.g. "Phonk" matches "Drift Phonk", "Brazilian Phonk", "Dark Phonk", "Montagem", etc.
 */
object MusicGenreCatalog {
    val ALL_GENRES: List<String> = listOf(
        "Phonk",
        "Brazilian Phonk",
        "Drift Phonk",
        "Hip-Hop",
        "Rap",
        "Electronic",
        "EDM",
        "Pop",
        "Rock",
        "Lo-fi",
        "Bollywood",
        "Punjabi",
        "Classical",
        "Instrumental",
        "R&B / Soul",
        "Indie",
        "Synthwave",
        "K-Pop",
        "Latin",
        "Ambient",
        "Tamil / Telugu"
    )

    val SUBGENRES: List<String> = listOf(
        "Drift Phonk",
        "Brazilian Phonk",
        "Dark Phonk",
        "Hard Phonk",
        "Montagem",
        "Trap",
        "Drill",
        "House",
        "Techno",
        "Drum & Bass",
        "Dubstep",
        "Synthwave Pop",
        "Slowed & Reverb",
        "Acoustic",
        "Indie Hindi",
        "Desi Hip-Hop",
        "Hardstyle"
    )

    val MOODS: List<String> = listOf(
        "Hype / Workout",
        "Night Drive",
        "Chill & Study",
        "Energetic",
        "Dark & Aggressive",
        "Romantic",
        "Focus",
        "Feel Good"
    )

    val LANGUAGES: List<String> = listOf(
        "English",
        "Hindi",
        "Punjabi",
        "Portuguese",
        "Tamil",
        "Telugu",
        "Korean",
        "Japanese",
        "Spanish",
        "Instrumental"
    )

    /** Maps a canonical parent genre to closely related child genres/tokens. */
    private val GENRE_ALIASES: Map<String, List<String>> = mapOf(
        "phonk" to listOf(
            "phonk", "drift phonk", "brazilian phonk", "dark phonk", "hard phonk",
            "montagem", "funk automotivo", "automotivo", "mandelao", "cowbell",
            "phonk house", "sigma", "kordhell", "interworld", "dvrst", "playaphonk", "krush"
        ),
        "brazilian phonk" to listOf(
            "brazilian phonk", "montagem", "funk automotivo", "automotivo", "mandelao",
            "funk brasil", "baile funk", "phonk brasil", "br phonk"
        ),
        "drift phonk" to listOf(
            "drift phonk", "drift", "cowbell", "dvrst", "kordhell", "phonk drift", "jdm phonk"
        ),
        "hip-hop" to listOf(
            "hip hop", "hip-hop", "hiphop", "trap", "drill", "boom bap", "desi hip-hop", "dhh"
        ),
        "rap" to listOf(
            "rap", "trap", "drill", "freestyle", "cypher", "hip hop", "hip-hop", "bars"
        ),
        "electronic" to listOf(
            "electronic", "edm", "house", "techno", "trance", "dubstep", "dnb", "drum and bass",
            "synthwave", "electro", "future bass", "hardstyle"
        ),
        "edm" to listOf(
            "edm", "electronic", "festival", "house", "big room", "progressive house", "hardstyle", "dubstep"
        ),
        "pop" to listOf("pop", "synthwave pop", "electropop", "dance pop", "indie pop"),
        "rock" to listOf("rock", "alt rock", "alternative", "metal", "punk", "grunge", "guitar"),
        "lo-fi" to listOf("lofi", "lo-fi", "lo fi", "chillhop", "chill beats", "study beats"),
        "bollywood" to listOf("bollywood", "hindi", "arijit", "pritam", "filmi", "indie hindi"),
        "punjabi" to listOf("punjabi", "sidhu", "moose wala", "diljit", "ap dhillon", "karan aujla", "bhangra"),
        "classical" to listOf("classical", "orchestra", "symphony", "piano", "violin", "carnatic", "hindustani", "raga"),
        "instrumental" to listOf("instrumental", "ost", "soundtrack", "piano", "guitar cover", "beats", "no vocals", "slowed"),
        "r&b / soul" to listOf("r&b", "rnb", "soul", "neo soul", "smooth"),
        "indie" to listOf("indie", "bedroom pop", "indie hindi", "indie rock", "acoustic"),
        "synthwave" to listOf("synthwave", "retrowave", "outrun", "cyberpunk", "synthwave pop"),
        "k-pop" to listOf("kpop", "k-pop", "korean", "bts", "blackpink", "newjeans", "stray kids"),
        "latin" to listOf("latin", "reggaeton", "spanish", "bachata", "salsa", "corridos"),
        "ambient" to listOf("ambient", "atmospheric", "space", "drone", "sleep", "meditation"),
        "tamil / telugu" to listOf("tamil", "telugu", "kollywood", "tollywood", "anirudh", "malayalam")
    )

    fun normalizeGenre(raw: String): String = raw.trim().lowercase()

    fun tokensForGenre(genre: String): List<String> {
        val norm = normalizeGenre(genre)
        if (norm.isBlank()) return emptyList()
        return GENRE_ALIASES[norm] ?: listOf(norm)
    }

    /** Returns true if [candidateGenreOrText] matches any genre in [targetGenres] via exact or parent-child alias matching. */
    fun matchesAnyGenre(candidateGenreOrText: String, targetGenres: Set<String>): Boolean {
        if (targetGenres.isEmpty() || candidateGenreOrText.isBlank()) return false
        val hay = candidateGenreOrText.lowercase()
        for (target in targetGenres) {
            val tokens = tokensForGenre(target)
            if (tokens.any { hay.contains(it) }) return true
        }
        return false
    }

    /** Builds focused search queries for a selected genre so pagination returns deep, fresh results. */
    fun queriesForGenre(genre: String): List<String> {
        val g = genre.trim()
        return when (g.lowercase()) {
            "phonk" -> listOf(
                "phonk music",
                "drift phonk hits",
                "dark phonk gym",
                "hard phonk beats",
                "brazilian phonk montagem",
                "underground phonk",
                "night drive phonk",
                "aggressive phonk mix"
            )
            "brazilian phonk" -> listOf(
                "brazilian phonk",
                "montagem phonk",
                "funk automotivo",
                "phonk brasil viral",
                "mandelao funk",
                "ultra slowed brazilian phonk"
            )
            "drift phonk" -> listOf(
                "drift phonk",
                "jdm drift phonk",
                "cowbell phonk",
                "night drive drift phonk",
                "aggressive drift phonk"
            )
            "hip-hop" -> listOf("hip hop hits", "best hip hop songs", "trap hip hop", "underground hip hop", "desi hip hop")
            "rap" -> listOf("rap songs hits", "hard rap bangers", "drill rap", "melodic rap", "new rap tracks")
            "electronic" -> listOf("electronic music hits", "electro house", "melodic techno", "future bass", "electronic mix")
            "edm" -> listOf("edm festival hits", "edm bangers", "progressive house edm", "hardstyle edm", "dubstep hits")
            "lo-fi" -> listOf("lofi hip hop beats", "lofi chill study", "late night lofi", "indian lofi beats")
            "bollywood" -> listOf("bollywood hits", "trending hindi songs", "romantic bollywood", "latest hindi music")
            "punjabi" -> listOf("punjabi hits", "trending punjabi songs", "punjabi hip hop", "new punjabi tracks")
            "classical" -> listOf("classical music masterpieces", "piano classical", "orchestral classical", "indian classical raga")
            "instrumental" -> listOf("instrumental music", "epic instrumental", "acoustic instrumental", "cinematic soundtrack")
            else -> listOf("$g songs", "$g hits", "$g popular", "$g viral", "$g mix")
        }
    }
}

/**
 * Configurable weights and 70/20/10 feed balance ratios for Gala Player's recommendation engine.
 */
data class RecommendationWeights(
    val selectedGenreWeight: Float = 1.00f,
    val subgenreWeight: Float = 0.85f,
    val favoriteArtistWeight: Float = 0.78f,
    val favoriteTrackWeight: Float = 0.82f,
    val repeatListenWeight: Float = 0.72f,
    val relatedTrackWeight: Float = 0.45f,
    val discoveryWeight: Float = 0.20f,
    val skipPenaltyPerSkip: Float = 0.14f,
    val maxSkipPenalty: Float = 0.70f,
    val selectedGenreRatio: Float = 0.70f,
    val relatedBehaviorRatio: Float = 0.20f,
    val discoveryRatio: Float = 0.10f
) {
    companion object {
        fun fromPrefs(prefs: TastePrefs): RecommendationWeights {
            val sum = (prefs.selectedGenreRatio + prefs.relatedBehaviorRatio + prefs.discoveryRatio)
                .takeIf { it > 0.01f } ?: 1f
            return RecommendationWeights(
                selectedGenreRatio = prefs.selectedGenreRatio / sum,
                relatedBehaviorRatio = prefs.relatedBehaviorRatio / sum,
                discoveryRatio = prefs.discoveryRatio / sum
            )
        }
    }
}

enum class RecommendationBucket {
    SELECTED_GENRE,
    RELATED_BEHAVIOR,
    DISCOVERY
}

data class ScoredTrack(
    val track: OnlineTrack,
    val score: Float,
    val bucket: RecommendationBucket,
    val inferredGenre: String
)

data class TrackSignalSnapshot(
    val trackKey: String,
    val playCount: Int = 0,
    val completionCount: Int = 0,
    val skipCount: Int = 0,
    val playlistAddCount: Int = 0,
    val isFavorite: Boolean = false,
    val isExcluded: Boolean = false,
    val lastPlayedMs: Long = 0L
)

data class RecommendationSignals(
    val selectedGenres: Set<String> = emptySet(),
    val preferredSubgenres: Set<String> = emptySet(),
    val preferredMoods: Set<String> = emptySet(),
    val preferredLanguages: Set<String> = emptySet(),
    val excludedGenres: Set<String> = emptySet(),
    val personalizationEnabled: Boolean = true,
    val favoriteArtists: Set<String> = emptySet(),
    val learnedGenreScores: Map<String, Float> = emptyMap(),
    val trackSignals: Map<String, TrackSignalSnapshot> = emptyMap(),
    val excludedTrackKeys: Set<String> = emptySet(),
    val dislikedArtistCounts: Map<String, Int> = emptyMap(),
    val skippedTrackUrls: Set<String> = emptySet(),
    val weights: RecommendationWeights = RecommendationWeights()
)

data class FeedPaginationState(
    val items: List<OnlineTrack> = emptyList(),
    val pageIndex: Int = 0,
    val queryIndex: Int = 0,
    val isLoadingInitial: Boolean = false,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
    val isEndReached: Boolean = false,
    val activeFilterLabel: String = "All Music"
)

/**
 * Pure, unit-testable personalized recommendation engine implementing:
 * - Explicit genre priority (always outranks inferred interests)
 * - 70% selected genres & subgenres / 20% related behavior / 10% discovery (configurable, never forced)
 * - Gradual skip-count decay (1 skip never permanently bans a track or genre)
 * - Stable cross-request deduplication via YouTube video ID or normalized title|artist
 * - Real Made-For-You mix generation from actual track metadata
 */
object RecommendationEngine {
    private val NON_ALNUM = Regex("""[^a-z0-9]+""")
    private val YT_ID_REGEX = Regex("""(?:v=|youtu\.be/|shorts/|embed/)([A-Za-z0-9_-]{11})""")
    private val NOISE_TITLE_REGEX = Regex("""\([^)]*(official|video|audio|lyrics|hd|4k|visualizer)[^)]*\)|\[[^\]]*]""", RegexOption.IGNORE_CASE)

    fun extractVideoId(track: OnlineTrack): String {
        if (track.resolvedVideoId.length >= 6) return track.resolvedVideoId.trim()
        return YT_ID_REGEX.find(track.pageUrl)?.groupValues?.getOrNull(1).orEmpty()
    }

    /** Stable ID independent of expiring signed streaming URLs. */
    fun stableTrackKey(track: OnlineTrack): String {
        val vid = extractVideoId(track)
        if (vid.isNotBlank()) return "yt:$vid"
        val cleanUrl = track.pageUrl.substringBefore("?").trim().lowercase()
        if (cleanUrl.isNotBlank()) return "url:$cleanUrl"
        return "meta:${normalizedContentKey(track)}"
    }

    fun normalizedContentKey(track: OnlineTrack): String {
        val cleanTitle = NOISE_TITLE_REGEX.replace(track.title, " ")
            .lowercase()
            .replace(NON_ALNUM, " ")
            .trim()
        val cleanArtist = track.artist
            .replace(Regex("""\s*-\s*topic$""", RegexOption.IGNORE_CASE), "")
            .lowercase()
            .replace(NON_ALNUM, " ")
            .trim()
        return "$cleanTitle|$cleanArtist"
    }

    /**
     * Deduplicates [tracks] against both stable track keys (`yt:<id>` / URL) and normalized
     * title+artist signatures, optionally excluding already-seen items in [alreadySeenKeys].
     */
    fun deduplicateTracks(
        tracks: List<OnlineTrack>,
        alreadySeenKeys: Set<String> = emptySet(),
        alreadySeenContentKeys: Set<String> = emptySet()
    ): List<OnlineTrack> {
        val seenIds = HashSet<String>(alreadySeenKeys)
        val seenMeta = HashSet<String>(alreadySeenContentKeys)
        val out = ArrayList<OnlineTrack>(tracks.size)
        for (track in tracks) {
            if (track.pageUrl.isBlank() && track.title.isBlank()) continue
            val stable = stableTrackKey(track)
            val meta = normalizedContentKey(track)
            if (stable in seenIds) continue
            if (meta != "|" && meta in seenMeta) continue
            seenIds.add(stable)
            if (meta != "|") seenMeta.add(meta)
            out.add(track)
        }
        return out
    }

    /** Infers the best matching canonical genre for a track from metadata, title, and artist. */
    fun inferGenre(track: OnlineTrack): String {
        val combined = "${track.genre} ${track.title} ${track.artist}".lowercase()
        return when {
            combined.contains("montagem") || combined.contains("funk automotivo") ||
                combined.contains("mandelao") || combined.contains("brazilian phonk") -> "Brazilian Phonk"
            combined.contains("drift phonk") || combined.contains("cowbell") ||
                combined.contains("jdm phonk") -> "Drift Phonk"
            combined.contains("phonk") || combined.contains("kordhell") ||
                combined.contains("dvrst") || combined.contains("playaphonk") ||
                combined.contains("interworld") -> "Phonk"
            combined.contains("punjabi") || combined.contains("moose wala") ||
                combined.contains("diljit") || combined.contains("ap dhillon") ||
                combined.contains("karan aujla") -> "Punjabi"
            combined.contains("bollywood") || combined.contains("hindi") ||
                combined.contains("arijit") || combined.contains("pritam") -> "Bollywood"
            combined.contains("tamil") || combined.contains("telugu") ||
                combined.contains("kollywood") || combined.contains("tollywood") -> "Tamil / Telugu"
            combined.contains("lo-fi") || combined.contains("lofi") ||
                combined.contains("chillhop") -> "Lo-fi"
            combined.contains("synthwave") || combined.contains("retrowave") -> "Synthwave"
            combined.contains("hardstyle") || combined.contains("dubstep") ||
                combined.contains("edm") || combined.contains("big room") -> "EDM"
            combined.contains("electronic") || combined.contains("house") ||
                combined.contains("techno") || combined.contains("dnb") -> "Electronic"
            combined.contains("k-pop") || combined.contains("kpop") -> "K-Pop"
            combined.contains("reggaeton") || combined.contains("latin") -> "Latin"
            combined.contains("hip-hop") || combined.contains("hip hop") -> "Hip-Hop"
            combined.contains("rap") || combined.contains("trap") || combined.contains("drill") -> "Rap"
            combined.contains("r&b") || combined.contains("rnb") || combined.contains("soul") -> "R&B / Soul"
            combined.contains("rock") || combined.contains("metal") || combined.contains("punk") -> "Rock"
            combined.contains("classical") || combined.contains("symphony") || combined.contains("orchestra") -> "Classical"
            combined.contains("instrumental") || combined.contains("soundtrack") -> "Instrumental"
            combined.contains("ambient") -> "Ambient"
            combined.contains("indie") -> "Indie"
            combined.contains("pop") -> "Pop"
            track.genre.isNotBlank() -> track.genre.trim()
            else -> ""
        }
    }

    /**
     * Scores and orders candidates according to Gala Player's configurable **70 / 20 / 10** strategy:
     * - ~70% selected genres & preferred subgenres (highest priority)
     * - ~20% related tracks based on listening behavior (favorites, repeat plays, learned genres)
     * - ~10% discovery outside usual preferences
     *
     * Never forces the ratio if one bucket has insufficient real tracks — remaining slots fill
     * gracefully with the highest-scoring remaining candidates (selected genres first).
     */
    fun scoreAndRankBalanced(
        candidates: List<OnlineTrack>,
        signals: RecommendationSignals,
        limit: Int = candidates.size,
        alreadySeenKeys: Set<String> = emptySet(),
        alreadySeenContentKeys: Set<String> = emptySet(),
        activeGenreFilter: String? = null
    ): List<ScoredTrack> {
        if (candidates.isEmpty() || limit <= 0) return emptyList()
        val deduped = deduplicateTracks(candidates, alreadySeenKeys, alreadySeenContentKeys)
        if (deduped.isEmpty()) return emptyList()

        val w = signals.weights
        val normalizedFavArtists = signals.favoriteArtists.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        val hasExplicitGenres = signals.selectedGenres.isNotEmpty() || signals.preferredSubgenres.isNotEmpty()
        val activeFilter = activeGenreFilter?.trim()?.takeIf {
            it.isNotBlank() && !it.equals("All Music", ignoreCase = true)
        }

        val scored = ArrayList<ScoredTrack>(deduped.size)
        for (track in deduped) {
            val key = stableTrackKey(track)
            if (key in signals.excludedTrackKeys) continue
            val sig = signals.trackSignals[key]
            if (sig?.isExcluded == true) continue

            val inferred = inferGenre(track)
            val hay = "${track.genre} $inferred ${track.title} ${track.artist}".lowercase()

            // Respect explicitly excluded genres
            if (signals.excludedGenres.isNotEmpty() && MusicGenreCatalog.matchesAnyGenre(hay, signals.excludedGenres)) {
                continue
            }

            // If user selected a specific genre chip, prioritize strict matches
            val matchesActiveChip = activeFilter == null || MusicGenreCatalog.matchesAnyGenre(hay, setOf(activeFilter))

            val matchesSelected = MusicGenreCatalog.matchesAnyGenre(hay, signals.selectedGenres)
            val matchesSubgenre = MusicGenreCatalog.matchesAnyGenre(hay, signals.preferredSubgenres)
            val matchesFavArtist = normalizedFavArtists.isNotEmpty() &&
                normalizedFavArtists.any { track.artist.lowercase().contains(it) }
            val matchesLearnedGenre = signals.learnedGenreScores.entries.any { (g, s) ->
                s > 0.5f && MusicGenreCatalog.matchesAnyGenre(hay, setOf(g))
            }
            val isFavorite = sig?.isFavorite == true
            val repeatCount = (sig?.playCount ?: 0) + (sig?.completionCount ?: 0)
            val playlistAdds = sig?.playlistAddCount ?: 0

            var score = 0f
            if (matchesActiveChip && activeFilter != null) score += 1.50f
            if (signals.personalizationEnabled) {
                if (matchesSelected) score += w.selectedGenreWeight
                if (matchesSubgenre) score += w.subgenreWeight
                if (matchesFavArtist) score += w.favoriteArtistWeight
                if (isFavorite) score += w.favoriteTrackWeight
                if (repeatCount >= 2) score += w.repeatListenWeight * (repeatCount.coerceAtMost(6) / 6f)
                if (playlistAdds > 0) score += 0.35f
                if (matchesLearnedGenre) score += w.relatedTrackWeight
            }

            // Gentle popularity tie-breaker (real view count when available)
            if (track.viewCount > 0L) {
                score += (kotlin.math.log10(track.viewCount.toDouble()).toFloat() * 0.02f).coerceAtMost(0.18f)
            }

            // Gradual skip penalty — a single skip reduces score mildly rather than hiding permanently
            val skips = (sig?.skipCount ?: 0) + if (track.pageUrl in signals.skippedTrackUrls) 1 else 0
            if (skips > 0) {
                val penalty = (skips * w.skipPenaltyPerSkip).coerceAtMost(w.maxSkipPenalty)
                score -= penalty
            }

            // Dislike learning: suppress artists disliked >= 3 times, penalize 1–2 dislikes strongly
            val normArtist = track.artist.trim().lowercase()
            val artistDislikes = if (normArtist.isNotBlank()) signals.dislikedArtistCounts[normArtist] ?: 0 else 0
            if (artistDislikes >= 3) {
                continue
            } else if (artistDislikes > 0) {
                score -= artistDislikes * 0.45f
            }

            // Mood & language light boost
            if (signals.preferredMoods.isNotEmpty() &&
                signals.preferredMoods.any { mood -> hay.contains(mood.substringBefore(" ").lowercase()) }
            ) {
                score += 0.20f
            }
            if (signals.preferredLanguages.isNotEmpty() &&
                signals.preferredLanguages.any { lang -> hay.contains(lang.lowercase()) }
            ) {
                score += 0.18f
            }

            val bucket = when {
                !signals.personalizationEnabled -> RecommendationBucket.DISCOVERY
                matchesSelected || matchesSubgenre -> RecommendationBucket.SELECTED_GENRE
                matchesFavArtist || isFavorite || repeatCount >= 1 || matchesLearnedGenre || playlistAdds > 0 ->
                    RecommendationBucket.RELATED_BEHAVIOR
                else -> RecommendationBucket.DISCOVERY
            }
            scored.add(ScoredTrack(track = track, score = score, bucket = bucket, inferredGenre = inferred))
        }

        // If personalization is off, no explicit genres, or a specific chip is active, sort directly by score
        if (!signals.personalizationEnabled || !hasExplicitGenres || activeFilter != null) {
            return scored.sortedByDescending { it.score }.take(limit)
        }

        val selectedBucket = scored.filter { it.bucket == RecommendationBucket.SELECTED_GENRE }
            .sortedByDescending { it.score }.toMutableList()
        val relatedBucket = scored.filter { it.bucket == RecommendationBucket.RELATED_BEHAVIOR }
            .sortedByDescending { it.score }.toMutableList()
        val discoveryBucket = scored.filter { it.bucket == RecommendationBucket.DISCOVERY }
            .sortedByDescending { it.score }.toMutableList()

        val targetSelected = kotlin.math.round(limit * w.selectedGenreRatio).toInt()
        val targetRelated = kotlin.math.round(limit * w.relatedBehaviorRatio).toInt()
        val targetDiscovery = (limit - targetSelected - targetRelated).coerceAtLeast(0)

        val picked = ArrayList<ScoredTrack>(minOf(limit, scored.size))
        fun takeFrom(list: MutableList<ScoredTrack>, count: Int) {
            repeat(count) {
                if (list.isNotEmpty() && picked.size < limit) {
                    picked.add(list.removeAt(0))
                }
            }
        }

        // Fill targets first
        takeFrom(selectedBucket, targetSelected)
        takeFrom(relatedBucket, targetRelated)
        takeFrom(discoveryBucket, targetDiscovery)

        // Gracefully backfill remaining slots without forcing ratios (selected -> related -> discovery)
        while (picked.size < limit && (selectedBucket.isNotEmpty() || relatedBucket.isNotEmpty() || discoveryBucket.isNotEmpty())) {
            val next = when {
                selectedBucket.isNotEmpty() -> selectedBucket.removeAt(0)
                relatedBucket.isNotEmpty() -> relatedBucket.removeAt(0)
                else -> discoveryBucket.removeAt(0)
            }
            picked.add(next)
        }

        return avoidBackToBackArtist(picked)
    }

    private fun avoidBackToBackArtist(items: List<ScoredTrack>): List<ScoredTrack> {
        if (items.size <= 2) return items
        val remaining = items.toMutableList()
        val result = ArrayList<ScoredTrack>(items.size)
        var lastArtist = ""
        while (remaining.isNotEmpty()) {
            val idx = remaining.indexOfFirst {
                val a = it.track.artist.trim().lowercase()
                a.isBlank() || a != lastArtist
            }
            val next = remaining.removeAt(if (idx >= 0) idx else 0)
            result.add(next)
            lastArtist = next.track.artist.trim().lowercase()
        }
        return result
    }

    /** Generates real "Made for You" mix shelves strictly from actual tracks (no fake playlists). */
    fun buildMadeForYouMixes(
        allCandidates: List<OnlineTrack>,
        selectedGenres: List<String>,
        likedTracks: List<OnlineTrack>,
        recentTracks: List<OnlineTrack>,
        discoveryPool: List<OnlineTrack>,
        excludedKeys: Set<String> = emptySet()
    ): List<OnlineMixShelf> {
        val cleanAll = deduplicateTracks(allCandidates, alreadySeenKeys = excludedKeys)
        val mixes = ArrayList<OnlineMixShelf>()

        for (genre in selectedGenres.take(3)) {
            val matches = cleanAll.filter { t ->
                val inferred = inferGenre(t)
                MusicGenreCatalog.matchesAnyGenre("${t.genre} $inferred ${t.title} ${t.artist}", setOf(genre))
            }.take(24)
            if (matches.size >= 4) {
                mixes.add(
                    OnlineMixShelf(
                        id = "mfy_genre_${genre.lowercase().replace(NON_ALNUM, "_")}",
                        title = "Your $genre Mix",
                        subtitle = "${matches.size} tracks · Selected genre",
                        tracks = matches
                    )
                )
            }
        }

        val favTracks = deduplicateTracks(likedTracks, alreadySeenKeys = excludedKeys).take(24)
        if (favTracks.size >= 3) {
            mixes.add(
                OnlineMixShelf(
                    id = "mfy_favorites",
                    title = "Based on Your Favorites",
                    subtitle = "${favTracks.size} tracks · Your saved likes",
                    tracks = favTracks
                )
            )
        }

        val recentDedup = deduplicateTracks(recentTracks, alreadySeenKeys = excludedKeys).take(20)
        if (recentDedup.size >= 3) {
            mixes.add(
                OnlineMixShelf(
                    id = "mfy_recent",
                    title = "Similar to Recently Played",
                    subtitle = "${recentDedup.size} tracks · Listening history",
                    tracks = recentDedup
                )
            )
        }

        val selSet = selectedGenres.toSet()
        val discoveryTracks = deduplicateTracks(discoveryPool, alreadySeenKeys = excludedKeys)
            .filter { t ->
                if (selSet.isEmpty()) true
                else !MusicGenreCatalog.matchesAnyGenre("${t.genre} ${inferGenre(t)} ${t.title}", selSet)
            }
            .take(20)
        if (discoveryTracks.size >= 4) {
            mixes.add(
                OnlineMixShelf(
                    id = "mfy_discovery",
                    title = "Your Discovery Mix",
                    subtitle = "${discoveryTracks.size} tracks · Outside your usual vibe",
                    tracks = discoveryTracks
                )
            )
        }

        return mixes
    }
}

/**
 * Local JSON export/import codec for user-controlled Music Taste backup & restore
 * (no cloud backend or Google Drive sync).
 */
object PreferenceBackupCodec {
    private const val SCHEMA_VERSION = 1

    fun encode(prefs: TastePrefs): String {
        val root = JSONObject().apply {
            put("schemaVersion", SCHEMA_VERSION)
            put("exportedAtMs", System.currentTimeMillis())
            put("selectedGenres", JSONArray(prefs.selectedGenres.sorted()))
            put("preferredSubgenres", JSONArray(prefs.preferredSubgenres.sorted()))
            put("preferredMoods", JSONArray(prefs.preferredMoods.sorted()))
            put("preferredLanguages", JSONArray(prefs.preferredLanguages.sorted()))
            put("excludedGenres", JSONArray(prefs.excludedGenres.sorted()))
            put("personalizationEnabled", prefs.personalizationEnabled)
            put("historyPaused", prefs.historyPaused)
            put("selectedGenreRatio", prefs.selectedGenreRatio.toDouble())
            put("relatedBehaviorRatio", prefs.relatedBehaviorRatio.toDouble())
            put("discoveryRatio", prefs.discoveryRatio.toDouble())
            put("tasteCreatedAtMs", prefs.tasteCreatedAtMs)
            put("tasteUpdatedAtMs", prefs.tasteUpdatedAtMs)
        }
        return root.toString(2)
    }

    fun decode(json: String): Result<TastePrefs> = runCatching {
        val root = JSONObject(json)
        fun readSet(key: String): Set<String> {
            val arr = root.optJSONArray(key) ?: return emptySet()
            val out = LinkedHashSet<String>()
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotEmpty()) out.add(item)
            }
            return out
        }
        val selRatio = root.optDouble("selectedGenreRatio", 0.70).toFloat().coerceIn(0f, 1f)
        val relRatio = root.optDouble("relatedBehaviorRatio", 0.20).toFloat().coerceIn(0f, 1f)
        val disRatio = root.optDouble("discoveryRatio", 0.10).toFloat().coerceIn(0f, 1f)
        val total = (selRatio + relRatio + disRatio).takeIf { it > 0.01f } ?: 1f

        TastePrefs(
            selectedGenres = readSet("selectedGenres"),
            preferredSubgenres = readSet("preferredSubgenres"),
            preferredMoods = readSet("preferredMoods"),
            preferredLanguages = readSet("preferredLanguages"),
            excludedGenres = readSet("excludedGenres"),
            personalizationEnabled = root.optBoolean("personalizationEnabled", true),
            historyPaused = root.optBoolean("historyPaused", false),
            selectedGenreRatio = selRatio / total,
            relatedBehaviorRatio = relRatio / total,
            discoveryRatio = disRatio / total,
            tasteCreatedAtMs = root.optLong("tasteCreatedAtMs", 0L),
            tasteUpdatedAtMs = root.optLong("tasteUpdatedAtMs", System.currentTimeMillis())
        )
    }
}
