package com.example.online

import android.content.Context
import com.example.diagnostics.PerformanceTracker
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class CachedHomeFeedSnapshot(
    val filterKey: String,
    val savedAtMs: Long,
    val tracks: List<OnlineTrack>
) {
    fun isExpired(ttlMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean =
        (nowMs - savedAtMs) > ttlMs
}

/**
 * Two-tier smart cache for feed metadata & query results (NOT temporary stream URLs).
 * - In-memory LRU map for instant chip switches and back-navigation.
 * - Compact disk snapshot in `cacheDir/feed_cache` so cold launches paint real content immediately
 *   while refreshing in the background.
 * - In-flight request coalescing so duplicate simultaneous queries share one network call.
 */
class FeedCacheManager(context: Context) {
    private val cacheDir = File(context.applicationContext.cacheDir, "feed_cache").apply {
        if (!exists()) mkdirs()
    }

    private data class QueryEntry(
        val tracks: List<OnlineTrack>,
        val savedAtMs: Long
    )

    private val queryLruLock = Any()
    private val queryMemoryCache = object : LinkedHashMap<String, QueryEntry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, QueryEntry>?): Boolean =
            size > MAX_QUERY_CACHE_ENTRIES
    }
    private val inFlightQueries = ConcurrentHashMap<String, CompletableDeferred<List<OnlineTrack>>>()

    fun getCachedQuery(rawKey: String, ttlMs: Long = QUERY_TTL_MS): List<OnlineTrack>? {
        val key = normalizeKey(rawKey)
        val now = System.currentTimeMillis()
        val entry = synchronized(queryLruLock) { queryMemoryCache[key] } ?: return null
        if (now - entry.savedAtMs > ttlMs) {
            synchronized(queryLruLock) { queryMemoryCache.remove(key) }
            return null
        }
        PerformanceTracker.recordNetworkCacheHit()
        return entry.tracks
    }

    fun putCachedQuery(rawKey: String, tracks: List<OnlineTrack>) {
        if (tracks.isEmpty()) return
        val key = normalizeKey(rawKey)
        val safeTracks = tracks.take(MAX_TRACKS_PER_QUERY)
        synchronized(queryLruLock) {
            queryMemoryCache[key] = QueryEntry(safeTracks, System.currentTimeMillis())
        }
    }

    /**
     * Executes [fetcher] with in-memory TTL cache lookup and in-flight request deduplication.
     * Multiple callers requesting the same query simultaneously await the single network call.
     */
    suspend fun getOrFetchQuery(
        rawKey: String,
        ttlMs: Long = QUERY_TTL_MS,
        forceRefresh: Boolean = false,
        fetcher: suspend () -> List<OnlineTrack>
    ): List<OnlineTrack> {
        val key = normalizeKey(rawKey)
        if (!forceRefresh) {
            getCachedQuery(key, ttlMs)?.let { return it }
        }
        val existingDeferred = inFlightQueries[key]
        if (existingDeferred != null && !forceRefresh) {
            PerformanceTracker.recordNetworkDeduped()
            return existingDeferred.await()
        }
        val mine = CompletableDeferred<List<OnlineTrack>>()
        val race = inFlightQueries.putIfAbsent(key, mine)
        if (race != null) {
            PerformanceTracker.recordNetworkDeduped()
            return race.await()
        }
        return try {
            PerformanceTracker.recordNetworkRequest()
            val fetched = fetcher()
            if (fetched.isNotEmpty()) {
                putCachedQuery(key, fetched)
            }
            mine.complete(fetched)
            fetched
        } catch (t: Throwable) {
            PerformanceTracker.recordNetworkError()
            mine.complete(emptyList())
            throw t
        } finally {
            inFlightQueries.remove(key, mine)
        }
    }

    suspend fun saveHomeSnapshot(filterKey: String, tracks: List<OnlineTrack>) = withContext(Dispatchers.IO) {
        if (tracks.isEmpty()) return@withContext
        runCatching {
            val safeKey = fileSafeKey(filterKey)
            val file = File(cacheDir, "home_$safeKey.json")
            val root = JSONObject().apply {
                put("filterKey", filterKey)
                put("savedAtMs", System.currentTimeMillis())
                put("tracks", encodeTracks(tracks.take(MAX_HOME_SNAPSHOT_TRACKS)))
            }
            val tmp = File(cacheDir, "home_$safeKey.json.tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
            enforceDiskCap()
        }
    }

    suspend fun loadHomeSnapshot(
        filterKey: String,
        maxAgeMs: Long = HOME_SNAPSHOT_MAX_AGE_MS
    ): CachedHomeFeedSnapshot? = withContext(Dispatchers.IO) {
        val safeKey = fileSafeKey(filterKey)
        val file = File(cacheDir, "home_$safeKey.json")
        if (!file.exists()) return@withContext null
        runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val savedAt = root.optLong("savedAtMs", 0L)
            if (savedAt <= 0L || System.currentTimeMillis() - savedAt > maxAgeMs) {
                return@withContext null
            }
            val tracks = decodeTracks(root.optJSONArray("tracks"))
            if (tracks.isEmpty()) null else CachedHomeFeedSnapshot(filterKey, savedAt, tracks)
        }.getOrNull()
    }

    fun diskSizeBytes(): Long = runCatching {
        cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)

    fun memoryEntryCount(): Int = synchronized(queryLruLock) { queryMemoryCache.size }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        synchronized(queryLruLock) { queryMemoryCache.clear() }
        runCatching {
            cacheDir.listFiles()?.forEach { it.delete() }
        }
    }

    private fun enforceDiskCap() {
        runCatching {
            val files = cacheDir.listFiles()?.filter { it.isFile }?.sortedBy { it.lastModified() } ?: return
            var total = files.sumOf { it.length() }
            for (f in files) {
                if (total <= MAX_DISK_CACHE_BYTES) break
                val len = f.length()
                if (f.delete()) total -= len
            }
        }
    }

    private fun normalizeKey(raw: String): String = raw.trim().lowercase()

    private fun fileSafeKey(raw: String): String =
        raw.trim().lowercase().replace(Regex("""[^a-z0-9]+"""), "_").take(40).ifBlank { "default" }

    private fun encodeTracks(tracks: List<OnlineTrack>): JSONArray = JSONArray().apply {
        for (t in tracks) {
            put(
                JSONObject().apply {
                    put("title", t.title)
                    put("artist", t.artist)
                    put("pageUrl", t.pageUrl)
                    put("durationSeconds", t.durationSeconds)
                    put("thumbnailUrl", t.thumbnailUrl)
                    put("service", t.service.name)
                    put("viewCount", t.viewCount)
                    put("genre", t.genre)
                    put("resolvedVideoId", t.resolvedVideoId)
                }
            )
        }
    }

    private fun decodeTracks(arr: JSONArray?): List<OnlineTrack> {
        if (arr == null) return emptyList()
        val out = ArrayList<OnlineTrack>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val pageUrl = obj.optString("pageUrl").trim()
            if (pageUrl.isBlank()) continue
            val serviceName = obj.optString("service")
            val service = OnlineService.entries.firstOrNull { it.name == serviceName }
                ?: OnlineService.YOUTUBE_MUSIC
            out.add(
                OnlineTrack(
                    title = obj.optString("title"),
                    artist = obj.optString("artist"),
                    pageUrl = pageUrl,
                    durationSeconds = obj.optLong("durationSeconds", 0L),
                    thumbnailUrl = obj.optString("thumbnailUrl"),
                    service = service,
                    viewCount = obj.optLong("viewCount", -1L),
                    genre = obj.optString("genre"),
                    resolvedVideoId = obj.optString("resolvedVideoId")
                )
            )
        }
        return out
    }

    companion object {
        const val QUERY_TTL_MS = 15L * 60_000L // 15 minutes
        const val HOME_SNAPSHOT_STALE_MS = 15L * 60_000L // Refresh after 15 min
        const val HOME_SNAPSHOT_MAX_AGE_MS = 24L * 60L * 60_000L // Keep for offline / instant cold start up to 24h
        private const val MAX_QUERY_CACHE_ENTRIES = 60
        private const val MAX_TRACKS_PER_QUERY = 50
        private const val MAX_HOME_SNAPSHOT_TRACKS = 90
        private const val MAX_DISK_CACHE_BYTES = 4L * 1024L * 1024L // 4 MB cap
    }
}
