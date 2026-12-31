package com.example.online

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class OnlinePersonalizationState(
    val recentTracks: List<OnlineTrack> = emptyList(),
    val likedTracks: List<OnlineTrack> = emptyList(),
    val skippedUrls: Set<String> = emptySet(),
    val dislikedUrls: Set<String> = emptySet(),
    val skipCounts: Map<String, Int> = emptyMap(),
    val dislikedArtistCounts: Map<String, Int> = emptyMap(),
    val artistCounts: Map<String, Int> = emptyMap(),
    val genreCounts: Map<String, Int> = emptyMap(),
    val recentQueries: List<String> = emptyList()
) {
    val likedUrls: Set<String> get() = likedTracks.map { it.pageUrl }.toSet()

    fun topArtists(limit: Int = 5): List<String> =
        artistCounts.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .filter { it.isNotBlank() }
            .take(limit)

    fun topGenres(limit: Int = 5): List<String> =
        genreCounts.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .filter { it.isNotBlank() }
            .take(limit)
}

/**
 * Local device-only personalization store (app-private JSON + StateFlow, matching TrackOverridesStore)
 * tracking listening history, liked SoundCloud/online tracks, skipped tracks, and top artists/genres.
 */
class OnlinePersonalizationStore(context: Context) {
    private val storeFile = File(context.applicationContext.filesDir, "online_personalization.json")
    private val writeMutex = Mutex()
    private val _state = MutableStateFlow(readFromDisk())
    val state: StateFlow<OnlinePersonalizationState> = _state.asStateFlow()

    private fun readFromDisk(): OnlinePersonalizationState {
        if (!storeFile.exists()) return OnlinePersonalizationState()
        return runCatching {
            val root = JSONObject(storeFile.readText(Charsets.UTF_8))
            val recent = root.optJSONArray("recent").toTrackList().distinctBy { it.pageUrl }
            val liked = root.optJSONArray("liked").toTrackList().distinctBy { it.pageUrl }
            val skipped = HashSet<String>()
            root.optJSONArray("skipped")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val url = arr.optString(i).trim()
                    if (url.isNotEmpty()) skipped.add(url)
                }
            }
            val disliked = HashSet<String>()
            root.optJSONArray("disliked")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val url = arr.optString(i).trim()
                    if (url.isNotEmpty()) disliked.add(url)
                }
            }
            val skipCounts = root.optJSONObject("skipCounts").toIntMap()
            val dislikedArtists = root.optJSONObject("dislikedArtists").toIntMap()
            val artists = root.optJSONObject("artists").toIntMap()
            val genres = root.optJSONObject("genres").toIntMap()
            val queries = ArrayList<String>()
            root.optJSONArray("queries")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val q = arr.optString(i).trim()
                    if (q.isNotEmpty() && q !in queries) queries.add(q)
                }
            }
            OnlinePersonalizationState(
                recentTracks = recent,
                likedTracks = liked,
                skippedUrls = skipped,
                dislikedUrls = disliked,
                skipCounts = skipCounts,
                dislikedArtistCounts = dislikedArtists,
                artistCounts = artists,
                genreCounts = genres,
                recentQueries = queries.take(15)
            )
        }.getOrDefault(OnlinePersonalizationState())
    }

    private fun writeToDisk(snapshot: OnlinePersonalizationState) {
        runCatching {
            val root = JSONObject()
            root.put("recent", snapshot.recentTracks.toJsonArray())
            root.put("liked", snapshot.likedTracks.toJsonArray())
            root.put("skipped", JSONArray().apply {
                snapshot.skippedUrls.take(120).forEach { put(it) }
            })
            root.put("disliked", JSONArray().apply {
                snapshot.dislikedUrls.take(200).forEach { put(it) }
            })
            root.put("skipCounts", JSONObject().apply {
                snapshot.skipCounts.forEach { (k, v) -> put(k, v) }
            })
            root.put("dislikedArtists", JSONObject().apply {
                snapshot.dislikedArtistCounts.forEach { (k, v) -> put(k, v) }
            })
            root.put("artists", JSONObject().apply {
                snapshot.artistCounts.forEach { (k, v) -> put(k, v) }
            })
            root.put("genres", JSONObject().apply {
                snapshot.genreCounts.forEach { (k, v) -> put(k, v) }
            })
            root.put("queries", JSONArray().apply {
                snapshot.recentQueries.take(15).forEach { put(it) }
            })
            val tmpFile = File(storeFile.parentFile, "${storeFile.name}.tmp")
            tmpFile.writeText(root.toString(), Charsets.UTF_8)
            if (!tmpFile.renameTo(storeFile)) {
                tmpFile.copyTo(storeFile, overwrite = true)
                tmpFile.delete()
            }
        }
    }

    suspend fun recordSearchQuery(rawQuery: String) = withContext(Dispatchers.IO) {
        val q = rawQuery.trim()
        if (q.length < 2) return@withContext
        writeMutex.withLock {
            val current = _state.value
            val next = (listOf(q) + current.recentQueries.filterNot { it.equals(q, ignoreCase = true) }).take(15)
            val updated = current.copy(recentQueries = next)
            _state.value = updated
            writeToDisk(updated)
        }
    }

    suspend fun removeSearchQuery(rawQuery: String) = withContext(Dispatchers.IO) {
        val q = rawQuery.trim()
        if (q.isEmpty()) return@withContext
        writeMutex.withLock {
            val current = _state.value
            val next = current.recentQueries.filterNot { it.equals(q, ignoreCase = true) }
            val updated = current.copy(recentQueries = next)
            _state.value = updated
            writeToDisk(updated)
        }
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            runCatching { if (storeFile.exists()) storeFile.delete() }
            _state.value = OnlinePersonalizationState()
        }
    }

    suspend fun seedStarterGenres(genres: List<String>) = withContext(Dispatchers.IO) {
        val cleaned = genres.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty()) return@withContext
        writeMutex.withLock {
            val current = _state.value
            val newGenres = current.genreCounts.toMutableMap()
            cleaned.forEach { g ->
                newGenres[g] = maxOf(newGenres[g] ?: 0, 5)
            }
            val updated = current.copy(genreCounts = newGenres)
            _state.value = updated
            writeToDisk(updated)
        }
    }

    suspend fun recordSearchGenre(genre: String, boost: Int = 3) = withContext(Dispatchers.IO) {
        val clean = genre.trim()
        if (clean.isEmpty() || clean.equals("All Music", ignoreCase = true)) return@withContext
        writeMutex.withLock {
            val current = _state.value
            val newGenres = current.genreCounts.toMutableMap()
            newGenres[clean] = (newGenres[clean] ?: 0) + boost.coerceIn(1, 10)
            val updated = current.copy(genreCounts = trimTopEntries(newGenres, 24))
            _state.value = updated
            writeToDisk(updated)
        }
    }

    suspend fun recordPlay(track: OnlineTrack, genreHint: String = "") = withContext(Dispatchers.IO) {
        if (track.pageUrl.isBlank()) return@withContext
        writeMutex.withLock {
            val current = _state.value
            val inferredGenre = inferGenre(track, genreHint)
            val enriched = if (inferredGenre.isNotBlank() && track.genre.isBlank()) {
                track.copy(genre = inferredGenre)
            } else track

            val newRecent = (listOf(enriched) + current.recentTracks.filterNot { it.pageUrl == track.pageUrl })
                .take(150)
            val newSkipped = current.skippedUrls - track.pageUrl

            val newArtists = current.artistCounts.toMutableMap()
            val cleanArtist = track.artist.trim()
            if (cleanArtist.isNotBlank() && !cleanArtist.equals("Unknown", ignoreCase = true)) {
                newArtists[cleanArtist] = (newArtists[cleanArtist] ?: 0) + 1
            }
            val newGenres = current.genreCounts.toMutableMap()
            if (inferredGenre.isNotBlank()) {
                newGenres[inferredGenre] = (newGenres[inferredGenre] ?: 0) + 1
            }

            val updated = current.copy(
                recentTracks = newRecent,
                skippedUrls = newSkipped,
                artistCounts = trimTopEntries(newArtists, 40),
                genreCounts = trimTopEntries(newGenres, 24)
            )
            _state.value = updated
            writeToDisk(updated)
        }
    }

    suspend fun toggleLike(track: OnlineTrack): Boolean = withContext(Dispatchers.IO) {
        if (track.pageUrl.isBlank()) return@withContext false
        writeMutex.withLock {
            val current = _state.value
            val alreadyLiked = current.likedTracks.any { it.pageUrl == track.pageUrl }
            val newLiked = if (alreadyLiked) {
                current.likedTracks.filterNot { it.pageUrl == track.pageUrl }
            } else {
                (listOf(track) + current.likedTracks.filterNot { it.pageUrl == track.pageUrl }).take(120)
            }
            val newGenres = current.genreCounts.toMutableMap()
            val newArtists = current.artistCounts.toMutableMap()
            if (!alreadyLiked) {
                val inferredGenre = inferGenre(track, track.genre)
                if (inferredGenre.isNotBlank()) {
                    newGenres[inferredGenre] = (newGenres[inferredGenre] ?: 0) + 2
                }
                val cleanArtist = track.artist.trim()
                if (cleanArtist.isNotBlank() && !cleanArtist.equals("Unknown", ignoreCase = true)) {
                    newArtists[cleanArtist] = (newArtists[cleanArtist] ?: 0) + 2
                }
            }
            val updated = current.copy(
                likedTracks = newLiked,
                artistCounts = trimTopEntries(newArtists, 40),
                genreCounts = trimTopEntries(newGenres, 24)
            )
            _state.value = updated
            writeToDisk(updated)
            !alreadyLiked
        }
    }

    suspend fun recordSkip(
        pageUrl: String,
        artist: String = "",
        genreHint: String = ""
    ) = withContext(Dispatchers.IO) {
        val clean = pageUrl.trim()
        if (clean.isEmpty()) return@withContext
        writeMutex.withLock {
            val current = _state.value
            val nextSkipped = (current.skippedUrls + clean).toList().takeLast(120).toSet()
            val nextSkipCounts = current.skipCounts.toMutableMap()
            val newCount = (nextSkipCounts[clean] ?: 0) + 1
            nextSkipCounts[clean] = newCount

            // Gradual learning: repeated skips gently reduce artist & genre counts without destroying taste
            val newArtists = current.artistCounts.toMutableMap()
            val cleanArtist = artist.trim()
            if (cleanArtist.isNotBlank() && newCount >= 2) {
                val updated = ((newArtists[cleanArtist] ?: 0) - 1).coerceAtLeast(0)
                if (updated == 0) newArtists.remove(cleanArtist) else newArtists[cleanArtist] = updated
            }
            val newGenres = current.genreCounts.toMutableMap()
            val cleanGenre = genreHint.trim()
            if (cleanGenre.isNotBlank() && newCount >= 2) {
                val updated = ((newGenres[cleanGenre] ?: 0) - 1).coerceAtLeast(0)
                if (updated == 0) newGenres.remove(cleanGenre) else newGenres[cleanGenre] = updated
            }

            val updated = current.copy(
                skippedUrls = nextSkipped,
                skipCounts = trimTopEntries(nextSkipCounts, 160),
                artistCounts = newArtists,
                genreCounts = newGenres
            )
            _state.value = updated
            writeToDisk(updated)
        }
    }

    suspend fun recordDislike(track: OnlineTrack, genreHint: String = "") = withContext(Dispatchers.IO) {
        val cleanUrl = track.pageUrl.trim()
        if (cleanUrl.isEmpty()) return@withContext
        writeMutex.withLock {
            val current = _state.value
            val nextDisliked = (current.dislikedUrls + cleanUrl).toList().takeLast(200).toSet()
            val nextLiked = current.likedTracks.filterNot { it.pageUrl == cleanUrl }
            val nextRecent = current.recentTracks.filterNot { it.pageUrl == cleanUrl }
            val nextDislikedArtists = current.dislikedArtistCounts.toMutableMap()
            val cleanArtist = track.artist.trim().lowercase()
            if (cleanArtist.isNotBlank() && cleanArtist != "unknown") {
                nextDislikedArtists[cleanArtist] = (nextDislikedArtists[cleanArtist] ?: 0) + 1
            }
            val newArtists = current.artistCounts.toMutableMap()
            if (track.artist.isNotBlank()) {
                val prevA = newArtists[track.artist.trim()] ?: 0
                if (prevA <= 2) newArtists.remove(track.artist.trim()) else newArtists[track.artist.trim()] = prevA - 2
            }
            val inferredGenre = inferGenre(track, genreHint)
            val newGenres = current.genreCounts.toMutableMap()
            if (inferredGenre.isNotBlank()) {
                val prevG = newGenres[inferredGenre] ?: 0
                if (prevG <= 2) newGenres.remove(inferredGenre) else newGenres[inferredGenre] = prevG - 2
            }
            val updated = current.copy(
                recentTracks = nextRecent,
                likedTracks = nextLiked,
                dislikedUrls = nextDisliked,
                dislikedArtistCounts = trimTopEntries(nextDislikedArtists, 60),
                artistCounts = newArtists,
                genreCounts = newGenres
            )
            _state.value = updated
            writeToDisk(updated)
        }
    }

    suspend fun undoDislike(track: OnlineTrack) = withContext(Dispatchers.IO) {
        val cleanUrl = track.pageUrl.trim()
        if (cleanUrl.isEmpty()) return@withContext
        writeMutex.withLock {
            val current = _state.value
            val nextDisliked = current.dislikedUrls - cleanUrl
            val nextDislikedArtists = current.dislikedArtistCounts.toMutableMap()
            val cleanArtist = track.artist.trim().lowercase()
            if (cleanArtist.isNotBlank()) {
                val prev = (nextDislikedArtists[cleanArtist] ?: 0) - 1
                if (prev <= 0) nextDislikedArtists.remove(cleanArtist) else nextDislikedArtists[cleanArtist] = prev
            }
            val updated = current.copy(
                dislikedUrls = nextDisliked,
                dislikedArtistCounts = nextDislikedArtists
            )
            _state.value = updated
            writeToDisk(updated)
        }
    }

    fun inferGenre(track: OnlineTrack, explicitHint: String = ""): String {
        val explicit = explicitHint.trim().ifBlank { track.genre.trim() }
        if (explicit.isNotBlank() && !explicit.equals("All Music", ignoreCase = true)) {
            return explicit
        }
        return inferGenreFromText("${track.title} ${track.artist}")
    }

    fun inferGenreFromText(raw: String): String {
        val hay = raw.lowercase()
        return when {
            hay.contains("brazilian phonk") || hay.contains("brazillian phonk") ||
                hay.contains("montagem") || hay.contains("funk automotivo") ||
                hay.contains("mandelao") || hay.contains("mandelão") -> "Brazilian Phonk"
            hay.contains("phonk") || hay.contains("drift") || hay.contains("cowbell") -> "Phonk"
            hay.contains("hardstyle") || hay.contains("rawstyle") -> "Hardstyle"
            hay.contains("tamil") || hay.contains("kollywood") || hay.contains("anirudh") ||
                TAMIL_REGEX.containsMatchIn(raw) -> "Tamil"
            hay.contains("hindi") || hay.contains("bollywood") || hay.contains("arijit") ||
                HINDI_REGEX.containsMatchIn(raw) -> "Hindi"
            hay.contains("punjabi") || hay.contains("bhangra") || hay.contains("diljit") ||
                hay.contains("sidhu") || hay.contains("karan aujla") -> "Punjabi"
            hay.contains("telugu") || hay.contains("tollywood") ||
                TELUGU_REGEX.containsMatchIn(raw) -> "Telugu"
            hay.contains("malayalam") || hay.contains("mollywood") ||
                MALAYALAM_REGEX.containsMatchIn(raw) -> "Malayalam"
            hay.contains("k-pop") || hay.contains("kpop") || hay.contains("korean") ||
                hay.contains("bts") || hay.contains("blackpink") ||
                KOREAN_REGEX.containsMatchIn(raw) -> "K-Pop"
            hay.contains("japanese") || hay.contains("j-pop") || hay.contains("jpop") ||
                hay.contains("anime") || hay.contains("city pop") ||
                JAPANESE_REGEX.containsMatchIn(raw) -> "Japanese"
            hay.contains("classical") || hay.contains("symphony") || hay.contains("orchestra") ||
                hay.contains("mozart") || hay.contains("beethoven") || hay.contains("chopin") -> "Classical"
            hay.contains("lo-fi") || hay.contains("lofi") || hay.contains("chillhop") -> "Lo-Fi"
            hay.contains("synthwave") || hay.contains("retrowave") || hay.contains("vaporwave") -> "Synthwave"
            hay.contains("afrobeats") || hay.contains("amapiano") -> "Afrobeats"
            hay.contains("reggaeton") || hay.contains("bachata") -> "Reggaeton"
            hay.contains("dnb") || hay.contains("drum and bass") || hay.contains("drum & bass") -> "Drum & Bass"
            hay.contains("dubstep") || hay.contains("riddim") -> "Dubstep"
            hay.contains("techno") -> "Techno"
            hay.contains("house") -> "House"
            hay.contains("trance") -> "Trance"
            hay.contains("drill") -> "Drill"
            hay.contains("hip-hop") || hay.contains("hip hop") || hay.contains("rap") -> "Hip-Hop & Rap"
            hay.contains("trap") -> "Trap"
            hay.contains("edm") || hay.contains("electronic") -> "Electronic"
            hay.contains("indie") || hay.contains("alt ") -> "Indie"
            hay.contains("r&b") || hay.contains("rnb") || hay.contains("soul") -> "R&B"
            hay.contains("rock") || hay.contains("metal") -> "Rock"
            hay.contains("pop") -> "Pop"
            hay.contains("jazz") -> "Jazz"
            hay.contains("ambient") -> "Ambient"
            else -> ""
        }
    }

    private fun trimTopEntries(map: Map<String, Int>, maxEntries: Int): Map<String, Int> {
        if (map.size <= maxEntries) return map
        return map.entries.sortedByDescending { it.value }.take(maxEntries).associate { it.key to it.value }
    }

    private fun List<OnlineTrack>.toJsonArray(): JSONArray {
        val arr = JSONArray()
        forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("title", t.title)
                    put("artist", t.artist)
                    put("pageUrl", t.pageUrl)
                    put("durationSeconds", t.durationSeconds)
                    put("thumbnailUrl", t.thumbnailUrl)
                    put("service", t.service.name)
                    put("viewCount", t.viewCount)
                    put("genre", t.genre)
                    put("uploaderUrl", t.uploaderUrl)
                    put("resolvedVideoId", t.resolvedVideoId)
                }
            )
        }
        return arr
    }

    private fun JSONArray?.toTrackList(): List<OnlineTrack> {
        if (this == null) return emptyList()
        val list = ArrayList<OnlineTrack>(length())
        for (i in 0 until length()) {
            val obj = optJSONObject(i) ?: continue
            val url = obj.optString("pageUrl").trim()
            if (url.isEmpty()) continue
            val svcName = obj.optString("service", OnlineService.SOUNDCLOUD.name)
            val svc = OnlineService.entries.firstOrNull { it.name == svcName } ?: OnlineService.SOUNDCLOUD
            list.add(
                OnlineTrack(
                    title = obj.optString("title"),
                    artist = obj.optString("artist"),
                    pageUrl = url,
                    durationSeconds = obj.optLong("durationSeconds", 0L),
                    thumbnailUrl = NewPipeService.upscaleSoundCloudArtwork(obj.optString("thumbnailUrl")),
                    service = svc,
                    viewCount = obj.optLong("viewCount", -1L),
                    genre = obj.optString("genre"),
                    uploaderUrl = obj.optString("uploaderUrl"),
                    resolvedVideoId = obj.optString("resolvedVideoId")
                )
            )
        }
        return list
    }

    private fun JSONObject?.toIntMap(): Map<String, Int> {
        if (this == null) return emptyMap()
        val map = LinkedHashMap<String, Int>()
        keys().forEach { k ->
            val v = optInt(k, 0)
            if (v > 0) map[k] = v
        }
        return map
    }

    private companion object {
        val TAMIL_REGEX = Regex("[\u0B80-\u0BFF]")
        val HINDI_REGEX = Regex("[\u0900-\u097F]")
        val TELUGU_REGEX = Regex("[\u0C00-\u0C7F]")
        val MALAYALAM_REGEX = Regex("[\u0D00-\u0D7F]")
        val KOREAN_REGEX = Regex("[\uAC00-\uD7AF\u1100-\u11FF]")
        val JAPANESE_REGEX = Regex("[\u3040-\u30FF\u4E00-\u9FFF]")
    }
}
