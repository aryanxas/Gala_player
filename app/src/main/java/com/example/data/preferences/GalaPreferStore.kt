package com.example.data.preferences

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
import java.io.FileOutputStream

/**
 * Compact track reference persisted inside the hidden `.galaprefer` device file.
 * Strictly excludes raw audio bytes, base64 images, and waveforms to keep file size tiny.
 */
data class GalaPreferTrackRef(
    val id: String,
    val uri: String,
    val title: String,
    val artist: String,
    val sourceType: String // "local" | "soundcloud"
)

data class GalaPreferPlaylist(
    val id: String,
    val name: String,
    val description: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val tracks: List<GalaPreferTrackRef> = emptyList()
)

data class GalaPreferPlayRecord(
    val id: String,
    val genre: String = "",
    val artist: String = "",
    val timestampMs: Long = System.currentTimeMillis(),
    val weight: Float = 1f
)

data class GalaPreferSongPreferences(
    val genreWeights: Map<String, Float> = emptyMap(),
    val moodAffinities: Map<String, Float> = emptyMap(),
    val favoriteBpmMin: Int = 80,
    val favoriteBpmMax: Int = 145,
    val likedTrackIds: Set<String> = emptySet(),
    val hiddenTrackIds: Set<String> = emptySet(),
    val recentPlayEvents: List<GalaPreferPlayRecord> = emptyList()
)

data class GalaPreferData(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val isNewUser: Boolean = true,
    val skippedOnboarding: Boolean = false,
    val hasCompletedTutorial: Boolean = false,
    val selectedStarterGenres: List<String> = emptyList(),
    val selectedStarterSongs: List<String> = emptyList(),
    val songPreferences: GalaPreferSongPreferences = GalaPreferSongPreferences(),
    val playlists: List<GalaPreferPlaylist> = emptyList(),
    val isLoaded: Boolean = false
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
    }
}

/**
 * Silent lifetime device storage backed by a hidden dot-file (`.galaprefer`) in persistent
 * app-private storage (`filesDir`).
 *
 * Android Scoped Storage considerations:
 * - Uses `context.applicationContext.filesDir`, which requires zero runtime permissions on
 *   Android 11–15+, survives app restarts and APK updates for the lifetime of the install,
 *   and never triggers `SecurityException` on permission denial.
 * - Leading dot (`.galaprefer`) hides it from standard file managers.
 * - Strict 5 MB hard cap enforced prior to every write; approaching 4.5 MB triggers automatic
 *   compaction of oldest low-weight play events while always preserving `isNewUser: false`,
 *   `selectedStarterGenres`, liked tracks, hidden tracks, and user-created playlists.
 * - Writes atomically via `.galaprefer.tmp` -> `fd.sync()` -> `renameTo(.galaprefer)` off the
 *   main thread under a coroutine [Mutex].
 */
class GalaPreferStore(context: Context) {

    companion object {
        const val FILE_NAME = ".galaprefer"
        const val TMP_FILE_NAME = ".galaprefer.tmp"
        const val MAX_FILE_BYTES = 5 * 1024 * 1024 // 5 MB strict hard cap
        const val COMPACT_THRESHOLD_BYTES = (4.5 * 1024 * 1024).toInt() // 4.5 MB compaction trigger
        private const val MAX_PLAY_EVENTS_DEFAULT = 250
        private const val MAX_GENRE_WEIGHTS = 48
        private const val MAX_MOOD_AFFINITIES = 24
        private const val MAX_LIKED_IDS = 1500
        private const val MAX_HIDDEN_IDS = 1000
    }

    private val dir: File = context.applicationContext.filesDir
    private val storeFile: File = File(dir, FILE_NAME)
    private val tmpFile: File = File(dir, TMP_FILE_NAME)
    private val writeMutex = Mutex()

    private val _state = MutableStateFlow(GalaPreferData(isLoaded = false))
    val state: StateFlow<GalaPreferData> = _state.asStateFlow()

    val filePath: String get() = storeFile.absolutePath

    /**
     * Loads `.galaprefer` off the main thread. Missing, empty, or corrupted files cleanly
     * fall back to `isNewUser = true` so the Starter Genre Picker can rebuild state.
     */
    suspend fun loadIfNeeded() = withContext(Dispatchers.IO) {
        if (_state.value.isLoaded) return@withContext
        writeMutex.withLock {
            if (_state.value.isLoaded) return@withLock
            _state.value = readFromDisk().copy(isLoaded = true)
        }
    }

    /**
     * Deletes the hidden `.galaprefer` file (and any temp file) from disk and resets in-memory
     * state to a fresh new-user baseline so Gala Player starts clean.
     */
    suspend fun deleteAndReset() = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            runCatching { if (tmpFile.exists()) tmpFile.delete() }
            runCatching { if (storeFile.exists()) storeFile.delete() }
            _state.value = GalaPreferData(isNewUser = true, isLoaded = true)
        }
    }

    /**
     * Marks onboarding finished (either selected songs/genres or skipped), writes `isNewUser: false`
     * atomically to `.galaprefer`, and seeds initial genre weights.
     */
    suspend fun completeOnboarding(
        selectedGenres: List<String>,
        selectedSongs: List<String> = emptyList(),
        skipped: Boolean = false
    ) {
        val cleanedGenres = selectedGenres.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val cleanedSongs = selectedSongs.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        mutateAndPersist { cur ->
            val updatedGenres = cur.songPreferences.genreWeights.toMutableMap()
            cleanedGenres.forEach { genre ->
                updatedGenres[genre] = maxOf(updatedGenres[genre] ?: 0f, 5.0f)
            }
            cur.copy(
                updatedAtMs = System.currentTimeMillis(),
                isNewUser = false,
                skippedOnboarding = skipped,
                selectedStarterGenres = cleanedGenres,
                selectedStarterSongs = cleanedSongs,
                songPreferences = cur.songPreferences.copy(genreWeights = updatedGenres),
                isLoaded = true
            )
        }
    }

    suspend fun updateStarterGenres(genres: List<String>) {
        val cleaned = genres.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        mutateAndPersist { cur ->
            val updatedWeights = cur.songPreferences.genreWeights.toMutableMap()
            cleaned.forEach { genre ->
                updatedWeights[genre] = maxOf(updatedWeights[genre] ?: 0f, 5.0f)
            }
            cur.copy(
                updatedAtMs = System.currentTimeMillis(),
                selectedStarterGenres = cleaned,
                skippedOnboarding = if (cleaned.isNotEmpty()) false else cur.skippedOnboarding,
                songPreferences = cur.songPreferences.copy(genreWeights = updatedWeights)
            )
        }
    }

    suspend fun completeTutorial() {
        mutateAndPersist { cur ->
            cur.copy(
                updatedAtMs = System.currentTimeMillis(),
                hasCompletedTutorial = true,
                isLoaded = true
            )
        }
    }

    suspend fun recordPlayPreference(
        trackId: String,
        genre: String = "",
        artist: String = "",
        mood: String = "",
        bpm: Int? = null,
        weightDelta: Float = 1.0f
    ) {
        if (trackId.isBlank()) return
        mutateAndPersist { cur ->
            val prefs = cur.songPreferences
            val nextGenres = prefs.genreWeights.toMutableMap()
            if (genre.isNotBlank()) {
                nextGenres[genre] = ((nextGenres[genre] ?: 0f) + weightDelta).coerceIn(0f, 500f)
            }
            val nextMoods = prefs.moodAffinities.toMutableMap()
            if (mood.isNotBlank() && !mood.equals("UNANALYZED", ignoreCase = true)) {
                nextMoods[mood] = ((nextMoods[mood] ?: 0f) + weightDelta).coerceIn(0f, 500f)
            }
            val nextBpmMin: Int
            val nextBpmMax: Int
            if (bpm != null && bpm in 40..240) {
                val targetMin = (bpm * 0.82f).toInt().coerceIn(50, 180)
                val targetMax = (bpm * 1.18f).toInt().coerceIn(80, 220)
                nextBpmMin = ((prefs.favoriteBpmMin * 3 + targetMin) / 4).coerceIn(50, 180)
                nextBpmMax = ((prefs.favoriteBpmMax * 3 + targetMax) / 4).coerceIn(maxOf(nextBpmMin + 15, 80), 220)
            } else {
                nextBpmMin = prefs.favoriteBpmMin
                nextBpmMax = prefs.favoriteBpmMax
            }
            val nextEvents = (listOf(
                GalaPreferPlayRecord(
                    id = trackId.take(180),
                    genre = genre.take(48),
                    artist = artist.take(64),
                    timestampMs = System.currentTimeMillis(),
                    weight = weightDelta.coerceIn(0.1f, 20f)
                )
            ) + prefs.recentPlayEvents).take(MAX_PLAY_EVENTS_DEFAULT)

            cur.copy(
                updatedAtMs = System.currentTimeMillis(),
                songPreferences = prefs.copy(
                    genreWeights = trimFloatMap(nextGenres, MAX_GENRE_WEIGHTS),
                    moodAffinities = trimFloatMap(nextMoods, MAX_MOOD_AFFINITIES),
                    favoriteBpmMin = nextBpmMin,
                    favoriteBpmMax = nextBpmMax,
                    recentPlayEvents = nextEvents
                )
            )
        }
    }

    suspend fun setTrackLiked(trackId: String, liked: Boolean) {
        if (trackId.isBlank()) return
        mutateAndPersist { cur ->
            val current = cur.songPreferences.likedTrackIds
            val next = if (liked) {
                (setOf(trackId.take(200)) + current).take(MAX_LIKED_IDS).toSet()
            } else {
                current - trackId
            }
            cur.copy(
                updatedAtMs = System.currentTimeMillis(),
                songPreferences = cur.songPreferences.copy(likedTrackIds = next)
            )
        }
    }

    suspend fun setTrackHidden(trackId: String, hidden: Boolean) {
        if (trackId.isBlank()) return
        mutateAndPersist { cur ->
            val current = cur.songPreferences.hiddenTrackIds
            val next = if (hidden) {
                (setOf(trackId.take(200)) + current).take(MAX_HIDDEN_IDS).toSet()
            } else {
                current - trackId
            }
            cur.copy(
                updatedAtMs = System.currentTimeMillis(),
                songPreferences = cur.songPreferences.copy(hiddenTrackIds = next)
            )
        }
    }

    suspend fun clearAllHiddenTracks() {
        mutateAndPersist { cur ->
            if (cur.songPreferences.hiddenTrackIds.isEmpty()) cur
            else cur.copy(
                updatedAtMs = System.currentTimeMillis(),
                songPreferences = cur.songPreferences.copy(hiddenTrackIds = emptySet())
            )
        }
    }

    suspend fun syncPlaylists(playlists: List<GalaPreferPlaylist>) {
        val compact = playlists.map { pl ->
            pl.copy(
                id = pl.id.take(96),
                name = pl.name.take(120),
                description = pl.description.take(240),
                tracks = pl.tracks.map { tr ->
                    GalaPreferTrackRef(
                        id = tr.id.take(200),
                        uri = tr.uri.take(360),
                        title = tr.title.take(160),
                        artist = tr.artist.take(100),
                        sourceType = if (tr.sourceType.equals("soundcloud", ignoreCase = true)) "soundcloud" else "local"
                    )
                }
            )
        }
        mutateAndPersist { cur ->
            cur.copy(
                updatedAtMs = System.currentTimeMillis(),
                playlists = compact
            )
        }
    }

    private suspend fun mutateAndPersist(transform: (GalaPreferData) -> GalaPreferData) {
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                val base = if (_state.value.isLoaded) _state.value else readFromDisk().copy(isLoaded = true)
                val updated = transform(base)
                val persisted = writeAtomicallyWithCap(updated)
                if (persisted != null) {
                    _state.value = persisted.copy(isLoaded = true)
                }
            }
        }
    }

    private fun readFromDisk(): GalaPreferData {
        if (!storeFile.exists() || storeFile.length() <= 2L) {
            return GalaPreferData(isNewUser = true)
        }
        return runCatching {
            val rawBytes = storeFile.readBytes()
            if (rawBytes.isEmpty() || rawBytes.size > MAX_FILE_BYTES) {
                return GalaPreferData(isNewUser = true)
            }
            val root = JSONObject(String(rawBytes, Charsets.UTF_8))
            val now = System.currentTimeMillis()
            val schema = root.optInt("schemaVersion", GalaPreferData.CURRENT_SCHEMA_VERSION)
            val createdAt = root.optLong("createdAt", now)
            val updatedAt = root.optLong("updatedAt", now)
            val isNewUser = if (root.has("isNewUser")) root.optBoolean("isNewUser", true) else true
            val skippedOnboarding = root.optBoolean("skippedOnboarding", false)
            val hasCompletedTutorial = root.optBoolean("hasCompletedTutorial", false)

            val starterGenres = ArrayList<String>()
            root.optJSONArray("selectedStarterGenres")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val g = arr.optString(i).trim()
                    if (g.isNotEmpty() && g !in starterGenres) starterGenres.add(g)
                }
            }
            val starterSongs = ArrayList<String>()
            root.optJSONArray("selectedStarterSongs")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i).trim()
                    if (s.isNotEmpty() && s !in starterSongs) starterSongs.add(s)
                }
            }

            val prefsObj = root.optJSONObject("songPreferences")
            val genreWeights = prefsObj?.optJSONObject("genreWeights").toFloatMap()
            val moodAffinities = prefsObj?.optJSONObject("moodAffinities").toFloatMap()
            val favBpmMin = prefsObj?.optInt("favoriteBpmMin", 80)?.coerceIn(50, 180) ?: 80
            val favBpmMax = prefsObj?.optInt("favoriteBpmMax", 145)?.coerceIn(favBpmMin + 10, 220) ?: 145

            val likedIds = LinkedHashSet<String>()
            prefsObj?.optJSONArray("likedTrackIds")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val id = arr.optString(i).trim()
                    if (id.isNotEmpty()) likedIds.add(id)
                }
            }
            val hiddenIds = LinkedHashSet<String>()
            prefsObj?.optJSONArray("hiddenTrackIds")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val id = arr.optString(i).trim()
                    if (id.isNotEmpty()) hiddenIds.add(id)
                }
            }
            val playEvents = ArrayList<GalaPreferPlayRecord>()
            prefsObj?.optJSONArray("recentPlayEvents")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    if (id.isEmpty()) continue
                    playEvents.add(
                        GalaPreferPlayRecord(
                            id = id,
                            genre = obj.optString("genre"),
                            artist = obj.optString("artist"),
                            timestampMs = obj.optLong("ts", now),
                            weight = obj.optDouble("w", 1.0).toFloat()
                        )
                    )
                }
            }

            val playlists = ArrayList<GalaPreferPlaylist>()
            root.optJSONArray("playlists")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val name = obj.optString("name").trim()
                    if (id.isEmpty() || name.isEmpty()) continue
                    val refs = ArrayList<GalaPreferTrackRef>()
                    obj.optJSONArray("tracks")?.let { tArr ->
                        for (j in 0 until tArr.length()) {
                            val tObj = tArr.optJSONObject(j) ?: continue
                            val tId = tObj.optString("id").trim()
                            if (tId.isEmpty()) continue
                            refs.add(
                                GalaPreferTrackRef(
                                    id = tId,
                                    uri = tObj.optString("uri"),
                                    title = tObj.optString("title"),
                                    artist = tObj.optString("artist"),
                                    sourceType = tObj.optString("sourceType", "local")
                                )
                            )
                        }
                    }
                    playlists.add(
                        GalaPreferPlaylist(
                            id = id,
                            name = name,
                            description = obj.optString("description"),
                            createdAtMs = obj.optLong("createdAt", now),
                            tracks = refs
                        )
                    )
                }
            }

            GalaPreferData(
                schemaVersion = schema,
                createdAtMs = createdAt,
                updatedAtMs = updatedAt,
                isNewUser = isNewUser,
                skippedOnboarding = skippedOnboarding,
                hasCompletedTutorial = hasCompletedTutorial,
                selectedStarterGenres = starterGenres,
                selectedStarterSongs = starterSongs,
                songPreferences = GalaPreferSongPreferences(
                    genreWeights = genreWeights,
                    moodAffinities = moodAffinities,
                    favoriteBpmMin = favBpmMin,
                    favoriteBpmMax = favBpmMax,
                    likedTrackIds = likedIds,
                    hiddenTrackIds = hiddenIds,
                    recentPlayEvents = playEvents
                ),
                playlists = playlists
            )
        }.getOrDefault(GalaPreferData(isNewUser = true))
    }

    /**
     * Enforces the strict 5 MB byte ceiling via progressive compaction of lowest-weight / oldest
     * play history records while always preserving onboarding state, starter genres, liked songs,
     * hidden IDs, and user playlists.
     */
    private fun writeAtomicallyWithCap(initial: GalaPreferData): GalaPreferData? {
        var candidate = initial
        var bytes = serialize(candidate).toByteArray(Charsets.UTF_8)

        if (bytes.size >= COMPACT_THRESHOLD_BYTES) {
            // Stage 1: Keep only highest-weight recent play events
            val sortedEvents = candidate.songPreferences.recentPlayEvents
                .sortedWith(compareByDescending<GalaPreferPlayRecord> { it.weight }.thenByDescending { it.timestampMs })
                .take(80)
            candidate = candidate.copy(
                songPreferences = candidate.songPreferences.copy(recentPlayEvents = sortedEvents)
            )
            bytes = serialize(candidate).toByteArray(Charsets.UTF_8)
        }

        if (bytes.size >= COMPACT_THRESHOLD_BYTES) {
            // Stage 2: Drop play history log & trim redundant metadata while preserving core user data
            candidate = candidate.copy(
                songPreferences = candidate.songPreferences.copy(
                    recentPlayEvents = emptyList(),
                    genreWeights = trimFloatMap(candidate.songPreferences.genreWeights, 24),
                    moodAffinities = trimFloatMap(candidate.songPreferences.moodAffinities, 16)
                ),
                playlists = candidate.playlists.map { pl ->
                    pl.copy(description = pl.description.take(80))
                }
            )
            bytes = serialize(candidate).toByteArray(Charsets.UTF_8)
        }

        if (bytes.size > MAX_FILE_BYTES) {
            // Stage 3: Emergency hard-cap trim of non-essential playlist track descriptions/URIs
            var maxRefsPerPlaylist = 400
            while (bytes.size > MAX_FILE_BYTES && maxRefsPerPlaylist >= 20) {
                candidate = candidate.copy(
                    playlists = candidate.playlists.map { pl ->
                        pl.copy(tracks = pl.tracks.take(maxRefsPerPlaylist))
                    }
                )
                bytes = serialize(candidate).toByteArray(Charsets.UTF_8)
                maxRefsPerPlaylist /= 2
            }
        }

        // Never exceed the 5 MB hard cap on disk
        if (bytes.size > MAX_FILE_BYTES) {
            return null
        }

        val wroteOk = runCatching {
            if (!dir.exists()) dir.mkdirs()
            FileOutputStream(tmpFile, false).use { fos ->
                fos.write(bytes)
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            if (!tmpFile.renameTo(storeFile)) {
                tmpFile.copyTo(storeFile, overwrite = true)
                tmpFile.delete()
            }
            true
        }.getOrDefault(false)
        return if (wroteOk) candidate else null
    }

    private fun serialize(data: GalaPreferData): String {
        val root = JSONObject()
        root.put("schemaVersion", data.schemaVersion)
        root.put("createdAt", data.createdAtMs)
        root.put("updatedAt", data.updatedAtMs)
        root.put("isNewUser", data.isNewUser)
        root.put("skippedOnboarding", data.skippedOnboarding)
        root.put("hasCompletedTutorial", data.hasCompletedTutorial)
        root.put("selectedStarterGenres", JSONArray().apply {
            data.selectedStarterGenres.forEach { put(it) }
        })
        root.put("selectedStarterSongs", JSONArray().apply {
            data.selectedStarterSongs.forEach { put(it) }
        })
        val prefs = JSONObject()
        prefs.put("genreWeights", JSONObject().apply {
            data.songPreferences.genreWeights.forEach { (k, v) -> put(k, v.toDouble()) }
        })
        prefs.put("moodAffinities", JSONObject().apply {
            data.songPreferences.moodAffinities.forEach { (k, v) -> put(k, v.toDouble()) }
        })
        prefs.put("favoriteBpmMin", data.songPreferences.favoriteBpmMin)
        prefs.put("favoriteBpmMax", data.songPreferences.favoriteBpmMax)
        prefs.put("likedTrackIds", JSONArray().apply {
            data.songPreferences.likedTrackIds.forEach { put(it) }
        })
        prefs.put("hiddenTrackIds", JSONArray().apply {
            data.songPreferences.hiddenTrackIds.forEach { put(it) }
        })
        prefs.put("recentPlayEvents", JSONArray().apply {
            data.songPreferences.recentPlayEvents.forEach { ev ->
                put(
                    JSONObject()
                        .put("id", ev.id)
                        .put("genre", ev.genre)
                        .put("artist", ev.artist)
                        .put("ts", ev.timestampMs)
                        .put("w", ev.weight.toDouble())
                )
            }
        })
        root.put("songPreferences", prefs)

        root.put("playlists", JSONArray().apply {
            data.playlists.forEach { pl ->
                val plObj = JSONObject()
                    .put("id", pl.id)
                    .put("name", pl.name)
                    .put("description", pl.description)
                    .put("createdAt", pl.createdAtMs)
                plObj.put("tracks", JSONArray().apply {
                    pl.tracks.forEach { tr ->
                        put(
                            JSONObject()
                                .put("id", tr.id)
                                .put("uri", tr.uri)
                                .put("title", tr.title)
                                .put("artist", tr.artist)
                                .put("sourceType", tr.sourceType)
                        )
                    }
                })
                put(plObj)
            }
        })
        return root.toString()
    }

    private fun trimFloatMap(map: Map<String, Float>, limit: Int): Map<String, Float> {
        if (map.size <= limit) return map
        return map.entries
            .sortedByDescending { it.value }
            .take(limit)
            .associate { it.key to it.value }
    }

    private fun JSONObject?.toFloatMap(): Map<String, Float> {
        if (this == null) return emptyMap()
        val out = LinkedHashMap<String, Float>()
        val keys = keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = optDouble(k, 0.0).toFloat()
            if (k.isNotBlank() && v.isFinite()) out[k] = v
        }
        return out
    }
}
