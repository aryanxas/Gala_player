package com.example.engine.taste

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Atomic, offline-first local JSON persistence for the Gala Taste Engine.
 * Avoids destructive Room schema migrations while keeping all metadata, events,
 * and feedback persisted across restarts and ready for Google Drive backup.
 */
class TasteStore(context: Context) {
    private val dir = File(context.filesDir, "taste").apply { mkdirs() }
    private val metaFile = File(dir, "taste_meta.json")
    private val eventsFile = File(dir, "taste_events.json")
    private val feedbackFile = File(dir, "taste_feedback.json")
    private val mutex = Mutex()

    suspend fun loadMeta(): Map<String, TrackTasteMeta> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                if (!metaFile.exists()) return@withLock emptyMap()
                val arr = JSONArray(metaFile.readText())
                val out = LinkedHashMap<String, TrackTasteMeta>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val key = o.optString("trackKey")
                    if (key.isBlank()) continue
                    out[key] = TrackTasteMeta(
                        trackKey = key,
                        primaryGenre = o.optString("primaryGenre", "General Mix"),
                        subGenres = o.optJSONArray("subGenres").toStringList(),
                        moodTags = o.optJSONArray("moodTags").toStringList(),
                        energyHint = o.optDouble("energyHint", 0.5).toFloat(),
                        year = if (o.has("year") && !o.isNull("year")) o.optInt("year") else null,
                        manualOverride = o.optBoolean("manualOverride", false),
                        enrichedSource = o.optString("enrichedSource", "local_heuristic"),
                        updatedAtMs = o.optLong("updatedAtMs", 0L)
                    )
                }
                out
            }.onFailure { Log.w(TAG, "Failed loading taste_meta: ${it.message}") }
                .getOrDefault(emptyMap())
        }
    }

    suspend fun saveMeta(meta: Map<String, TrackTasteMeta>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val arr = JSONArray()
                meta.values.forEach { m ->
                    arr.put(
                        JSONObject().apply {
                            put("trackKey", m.trackKey)
                            put("primaryGenre", m.primaryGenre)
                            put("subGenres", JSONArray(m.subGenres))
                            put("moodTags", JSONArray(m.moodTags))
                            put("energyHint", m.energyHint.toDouble())
                            if (m.year != null) put("year", m.year)
                            put("manualOverride", m.manualOverride)
                            put("enrichedSource", m.enrichedSource)
                            put("updatedAtMs", m.updatedAtMs)
                        }
                    )
                }
                writeAtomically(metaFile, arr.toString())
            }.onFailure { Log.w(TAG, "Failed saving taste_meta: ${it.message}") }
        }
    }

    suspend fun loadEvents(): List<TastePlayEvent> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                if (!eventsFile.exists()) return@withLock emptyList()
                val arr = JSONArray(eventsFile.readText())
                val out = ArrayList<TastePlayEvent>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    val trackKey = o.optString("trackKey")
                    if (id.isBlank() || trackKey.isBlank()) continue
                    out += TastePlayEvent(
                        id = id,
                        trackKey = trackKey,
                        artist = o.optString("artist"),
                        genre = o.optString("genre"),
                        sourceType = o.optString("sourceType", "local"),
                        timestampMs = o.optLong("timestampMs", 0L),
                        timeBucket = o.optString("timeBucket", TimeBucket.EVENING.name),
                        isWeekend = o.optBoolean("isWeekend", false),
                        playedPercent = o.optDouble("playedPercent", 0.0).toFloat(),
                        isCompletion = o.optBoolean("isCompletion", false),
                        isEarlySkip = o.optBoolean("isEarlySkip", false),
                        wasReplay24h = o.optBoolean("wasReplay24h", false),
                        sourceContext = o.optString("sourceContext", TasteSourceContext.LIBRARY.key)
                    )
                }
                out
            }.onFailure { Log.w(TAG, "Failed loading taste_events: ${it.message}") }
                .getOrDefault(emptyList())
        }
    }

    suspend fun saveEvents(events: List<TastePlayEvent>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val capped = events.takeLast(MAX_EVENTS)
                val arr = JSONArray()
                capped.forEach { e ->
                    arr.put(
                        JSONObject().apply {
                            put("id", e.id)
                            put("trackKey", e.trackKey)
                            put("artist", e.artist)
                            put("genre", e.genre)
                            put("sourceType", e.sourceType)
                            put("timestampMs", e.timestampMs)
                            put("timeBucket", e.timeBucket)
                            put("isWeekend", e.isWeekend)
                            put("playedPercent", e.playedPercent.toDouble())
                            put("isCompletion", e.isCompletion)
                            put("isEarlySkip", e.isEarlySkip)
                            put("wasReplay24h", e.wasReplay24h)
                            put("sourceContext", e.sourceContext)
                        }
                    )
                }
                writeAtomically(eventsFile, arr.toString())
            }.onFailure { Log.w(TAG, "Failed saving taste_events: ${it.message}") }
        }
    }

    suspend fun loadFeedback(): Map<String, TrackFeedback> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                if (!feedbackFile.exists()) return@withLock emptyMap()
                val arr = JSONArray(feedbackFile.readText())
                val out = LinkedHashMap<String, TrackFeedback>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val key = o.optString("trackKey")
                    if (key.isBlank()) continue
                    out[key] = TrackFeedback(
                        trackKey = key,
                        artist = o.optString("artist"),
                        genre = o.optString("genre"),
                        isLiked = o.optBoolean("isLiked", false),
                        playlistAddCount = o.optInt("playlistAddCount", 0),
                        searchPlayCount = o.optInt("searchPlayCount", 0),
                        notInterested = o.optBoolean("notInterested", false),
                        skipCount = o.optInt("skipCount", 0),
                        completionCount = o.optInt("completionCount", 0),
                        lastPlayedMs = o.optLong("lastPlayedMs", 0L),
                        lastSkippedMs = o.optLong("lastSkippedMs", 0L)
                    )
                }
                out
            }.onFailure { Log.w(TAG, "Failed loading taste_feedback: ${it.message}") }
                .getOrDefault(emptyMap())
        }
    }

    suspend fun saveFeedback(feedback: Map<String, TrackFeedback>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val arr = JSONArray()
                feedback.values.forEach { f ->
                    arr.put(
                        JSONObject().apply {
                            put("trackKey", f.trackKey)
                            put("artist", f.artist)
                            put("genre", f.genre)
                            put("isLiked", f.isLiked)
                            put("playlistAddCount", f.playlistAddCount)
                            put("searchPlayCount", f.searchPlayCount)
                            put("notInterested", f.notInterested)
                            put("skipCount", f.skipCount)
                            put("completionCount", f.completionCount)
                            put("lastPlayedMs", f.lastPlayedMs)
                            put("lastSkippedMs", f.lastSkippedMs)
                        }
                    )
                }
                writeAtomically(feedbackFile, arr.toString())
            }.onFailure { Log.w(TAG, "Failed saving taste_feedback: ${it.message}") }
        }
    }

    suspend fun clearHistoryOnly() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (eventsFile.exists()) eventsFile.delete()
        }
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (eventsFile.exists()) eventsFile.delete()
            if (feedbackFile.exists()) feedbackFile.delete()
            if (metaFile.exists()) metaFile.delete()
        }
    }

    /** Exportable JSON bundle ready for Google Drive Sync backup payloads. */
    suspend fun exportBundleJson(): JSONObject = withContext(Dispatchers.IO) {
        mutex.withLock {
            JSONObject().apply {
                put("meta", if (metaFile.exists()) JSONArray(metaFile.readText()) else JSONArray())
                put("events", if (eventsFile.exists()) JSONArray(eventsFile.readText()) else JSONArray())
                put("feedback", if (feedbackFile.exists()) JSONArray(feedbackFile.readText()) else JSONArray())
            }
        }
    }

    /** Restores a backup JSON bundle atomically, validating each section is a JSONArray. */
    suspend fun importBundleJson(bundle: JSONObject): Triple<Int, Int, Int> = withContext(Dispatchers.IO) {
        mutex.withLock {
            var metaCount = 0
            var eventsCount = 0
            var feedbackCount = 0
            bundle.optJSONArray("meta")?.let { arr ->
                writeAtomically(metaFile, arr.toString())
                metaCount = arr.length()
            }
            bundle.optJSONArray("events")?.let { arr ->
                val capped = if (arr.length() > MAX_EVENTS) {
                    val trimmed = JSONArray()
                    val start = arr.length() - MAX_EVENTS
                    for (i in start until arr.length()) {
                        trimmed.put(arr.get(i))
                    }
                    trimmed
                } else arr
                writeAtomically(eventsFile, capped.toString())
                eventsCount = capped.length()
            }
            bundle.optJSONArray("feedback")?.let { arr ->
                writeAtomically(feedbackFile, arr.toString())
                feedbackCount = arr.length()
            }
            Triple(metaCount, eventsCount, feedbackCount)
        }
    }

    private fun writeAtomically(dest: File, content: String) {
        val tmp = File(dir, "${dest.name}.tmp")
        tmp.writeText(content)
        if (dest.exists()) dest.delete()
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        val list = ArrayList<String>(length())
        for (i in 0 until length()) {
            val v = optString(i)
            if (v.isNotBlank()) list += v
        }
        return list
    }

    companion object {
        private const val TAG = "TasteStore"
        private const val MAX_EVENTS = 800
    }
}
