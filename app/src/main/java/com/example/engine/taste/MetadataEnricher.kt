package com.example.engine.taste

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class EnrichedTrackMetadata(
    val genre: String,
    val year: Int? = null,
    val source: String // "musicbrainz" | "itunes"
)

/**
 * Optional, throttled background metadata enricher.
 * - Primary: MusicBrainz API (`User-Agent: GalaPlayer/1.0`, max 1 req/sec).
 * - Fallback: iTunes Search API (max < 20 req/min).
 * - Strictly skipped when Offline Mode is ON. Never stalls playback or throws uncaught errors.
 */
class MetadataEnricher(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()
) {
    private val throttleMutex = Mutex()
    private var lastMusicBrainzMs = 0L
    private var lastItunesMs = 0L

    suspend fun enrichTrack(
        title: String,
        artist: String,
        isOfflineMode: Boolean
    ): EnrichedTrackMetadata? = withContext(Dispatchers.IO) {
        if (isOfflineMode) return@withContext null
        val cleanTitle = GenreClassifier.cleanTitle(title)
        val cleanArtist = artist.trim().takeUnless { it.equals("Unknown Artist", ignoreCase = true) }.orEmpty()
        if (cleanTitle.length < 2) return@withContext null

        queryMusicBrainz(cleanTitle, cleanArtist)
            ?: queryItunes(cleanTitle, cleanArtist)
    }

    private suspend fun queryMusicBrainz(title: String, artist: String): EnrichedTrackMetadata? {
        return runCatching {
            throttleMutex.withLock {
                val now = System.currentTimeMillis()
                val waitMs = 1_100L - (now - lastMusicBrainzMs)
                if (waitMs > 0) delay(waitMs)
                lastMusicBrainzMs = System.currentTimeMillis()
            }
            val queryParts = buildString {
                append("recording:\"").append(title).append("\"")
                if (artist.isNotBlank()) append(" AND artist:\"").append(artist).append("\"")
            }
            val encoded = URLEncoder.encode(queryParts, "UTF-8")
            val url = "https://musicbrainz.org/ws/2/recording/?query=$encoded&fmt=json&limit=1"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "GalaPlayer/1.0 (https://github.com/aryanxas/Gala_player)")
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "MusicBrainz HTTP ${resp.code} for '$title'")
                    return@runCatching null
                }
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@runCatching null
                val recordings = JSONObject(body).optJSONArray("recordings") ?: return@runCatching null
                if (recordings.length() == 0) return@runCatching null
                val rec = recordings.getJSONObject(0)
                val tags = rec.optJSONArray("tags")
                var bestGenre: String? = null
                var bestCount = -1
                if (tags != null) {
                    for (i in 0 until tags.length()) {
                        val t = tags.optJSONObject(i) ?: continue
                        val name = t.optString("name").trim()
                        val count = t.optInt("count", 0)
                        if (name.isNotBlank() && count > bestCount) {
                            bestCount = count
                            bestGenre = name.replaceFirstChar { it.titlecase() }
                        }
                    }
                }
                val releaseDate = rec.optString("first-release-date")
                val year = releaseDate.take(4).toIntOrNull()?.takeIf { it in 1920..2035 }
                if (bestGenre.isNullOrBlank()) null
                else EnrichedTrackMetadata(genre = bestGenre, year = year, source = "musicbrainz")
            }
        }.onFailure { err ->
            Log.w(TAG, "MusicBrainz enrich failed for '$title': ${err.message}")
        }.getOrNull()
    }

    private suspend fun queryItunes(title: String, artist: String): EnrichedTrackMetadata? {
        return runCatching {
            throttleMutex.withLock {
                val now = System.currentTimeMillis()
                // Strict < 20 req/min throttle (~3.2s min gap)
                val waitMs = 3_200L - (now - lastItunesMs)
                if (waitMs > 0) delay(waitMs)
                lastItunesMs = System.currentTimeMillis()
            }
            val term = if (artist.isNotBlank()) "$title $artist" else title
            val encoded = URLEncoder.encode(term, "UTF-8")
            val url = "https://itunes.apple.com/search?term=$encoded&media=music&entity=song&limit=1"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "iTunes HTTP ${resp.code} for '$title'")
                    return@runCatching null
                }
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@runCatching null
                val results = JSONObject(body).optJSONArray("results") ?: return@runCatching null
                if (results.length() == 0) return@runCatching null
                val first = results.getJSONObject(0)
                val genre = first.optString("primaryGenreName").trim()
                val releaseDate = first.optString("releaseDate")
                val year = releaseDate.take(4).toIntOrNull()?.takeIf { it in 1920..2035 }
                if (genre.isBlank()) null
                else EnrichedTrackMetadata(genre = genre, year = year, source = "itunes")
            }
        }.onFailure { err ->
            Log.w(TAG, "iTunes enrich failed for '$title': ${err.message}")
        }.getOrNull()
    }

    companion object {
        private const val TAG = "TasteEnricher"
    }
}
