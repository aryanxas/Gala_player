package com.example.data.lyrics

import com.example.BuildConfig
import com.example.model.LyricsSource
import com.example.update.OtaConfigManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.abs

sealed interface LrclibResult {
    data class Found(
        val rawLyrics: String,
        val isSynced: Boolean,
        val matchedTitle: String,
        val matchedArtist: String,
        val source: LyricsSource = LyricsSource.ONLINE_LRCLIB
    ) : LrclibResult

    data object NotFound : LrclibResult
    data class Error(val message: String) : LrclibResult
}

sealed interface LyricsFetchState {
    data object Idle : LyricsFetchState
    data object Searching : LyricsFetchState
    data class NotFound(val trackTitle: String) : LyricsFetchState
    data class Error(val message: String) : LyricsFetchState
}

/**
 * Queries the public LRCLIB API (no API key required) for synchronized .lrc lyrics,
 * falling back to plain lyrics when timestamped lines are unavailable.
 */
object LrclibClient {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val userAgent: String
        get() = "GalaPlayer v${BuildConfig.VERSION_NAME} (https://github.com/aryanxas/Gala_player)"

    private val noiseTagRegex = Regex(
        """[\(\[\{]\s*(official\s*(music\s*)?(video|audio|lyric(s)?(\s*video)?|visualizer|mv)|lyric(s)?(\s*video)?|audio|hd|4k|hq|320\s*kbps|128\s*kbps|explicit|clean|remaster(ed)?(\s*\d{4})?|feat\.?[^\)\]\}]*|ft\.?[^\)\]\}]*|prod\.?[^\)\]\}]*)[\)\]\}]""",
        RegexOption.IGNORE_CASE
    )
    private val fileExtRegex = Regex("""\.(mp3|m4a|flac|wav|ogg|opus|aac|wma)$""", RegexOption.IGNORE_CASE)
    private val multiSpaceRegex = Regex("""\s+""")

    suspend fun fetchLyrics(
        rawTitle: String,
        rawArtist: String,
        rawAlbum: String,
        durationMs: Long
    ): LrclibResult {
        val cleaned = LyricsQueryCleaner.buildCandidates(rawTitle, rawArtist)
            .ifEmpty {
                val t = cleanTitle(rawTitle)
                if (t.isBlank()) emptyList() else listOf(LyricsQueryCandidate(t, cleanArtist(rawArtist)))
            }
        return fetchLyricsForCandidates(cleaned, rawAlbum, durationMs)
    }

    suspend fun fetchLyricsForCandidates(
        candidates: List<LyricsQueryCandidate>,
        rawAlbum: String = "",
        durationMs: Long = 0L
    ): LrclibResult = withContext(Dispatchers.IO) {
        if (!OtaConfigManager.current.lrclibEnabled) return@withContext LrclibResult.NotFound
        if (candidates.isEmpty()) return@withContext LrclibResult.NotFound

        val album = cleanAlbum(rawAlbum)
        val durationSec = if (durationMs > 1000L) (durationMs / 1000L).toInt() else 0

        try {
            var plainFallback: LrclibResult.Found? = null
            var sawNetworkError = false

            for (cand in candidates) {
                val title = cand.title.trim()
                if (title.isBlank()) continue
                val artist = cand.artist.trim()

                try {
                    // 1. Try exact lookup when both title and artist are meaningful
                    if (artist.isNotBlank()) {
                        val exact = tryExactGet(title, artist, album, durationSec)
                        if (exact != null) {
                            if (exact.isSynced) return@withContext exact
                            if (plainFallback == null) plainFallback = exact
                        }
                    }

                    // 2. Fallback to free-text search (title + artist)
                    val query = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" ")
                    val searchMatch = trySearch(query, title, artist, durationSec)
                    if (searchMatch != null) {
                        if (searchMatch.isSynced) return@withContext searchMatch
                        if (plainFallback == null) plainFallback = searchMatch
                    }

                    // 3. Final fallback: title-only search if artist tag might have been noisy
                    if (artist.isNotBlank()) {
                        val titleOnlyMatch = trySearch(title, title, "", durationSec)
                        if (titleOnlyMatch != null) {
                            if (titleOnlyMatch.isSynced) return@withContext titleOnlyMatch
                            if (plainFallback == null) plainFallback = titleOnlyMatch
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    sawNetworkError = true
                }
            }

            plainFallback
                ?: if (sawNetworkError) {
                    LrclibResult.Error("Couldn't reach lyrics service. Check your connection.")
                } else {
                    LrclibResult.NotFound
                }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            LrclibResult.Error("Couldn't reach lyrics service. Check your connection.")
        }
    }

    private fun tryExactGet(
        title: String,
        artist: String,
        album: String,
        durationSec: Int
    ): LrclibResult.Found? {
        val urlBuilder = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", title)
            .addQueryParameter("artist_name", artist)
        if (album.isNotBlank()) {
            urlBuilder.addQueryParameter("album_name", album)
        }
        if (durationSec > 0) {
            urlBuilder.addQueryParameter("duration", durationSec.toString())
        }

        val req = Request.Builder()
            .url(urlBuilder.build())
            .header("Accept", "application/json")
            .header("User-Agent", userAgent)
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return null
            val obj = JSONObject(body)
            return parseCandidate(obj)
        }
    }

    private fun trySearch(
        query: String,
        targetTitle: String,
        targetArtist: String,
        durationSec: Int
    ): LrclibResult.Found? {
        val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .build()

        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", userAgent)
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return null
            val arr = JSONArray(body)
            if (arr.length() == 0) return null

            val normTitle = targetTitle.lowercase()
            val normArtist = targetArtist.lowercase()

            var best: LrclibResult.Found? = null
            var bestScore = Int.MIN_VALUE

            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optBoolean("instrumental", false)) continue
                val candidate = parseCandidate(obj) ?: continue

                var score = 0
                if (candidate.isSynced) score += 100

                val candTitle = candidate.matchedTitle.lowercase()
                val candArtist = candidate.matchedArtist.lowercase()
                if (candTitle == normTitle) score += 45
                else if (candTitle.contains(normTitle) || normTitle.contains(candTitle)) score += 25

                if (normArtist.isNotBlank()) {
                    if (candArtist == normArtist) score += 35
                    else if (candArtist.contains(normArtist) || normArtist.contains(candArtist)) score += 20
                }

                val candDuration = obj.optDouble("duration", 0.0).toInt()
                if (durationSec > 0 && candDuration > 0) {
                    val diff = abs(candDuration - durationSec)
                    score += when {
                        diff <= 3 -> 40
                        diff <= 8 -> 20
                        diff <= 15 -> 5
                        else -> -15
                    }
                }

                if (score > bestScore) {
                    bestScore = score
                    best = candidate
                }
            }
            return best
        }
    }

    private fun parseCandidate(obj: JSONObject): LrclibResult.Found? {
        val synced = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
        val plain = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
        val chosen = synced ?: plain ?: return null
        return LrclibResult.Found(
            rawLyrics = chosen.trim(),
            isSynced = synced != null,
            matchedTitle = obj.optString("trackName").ifBlank { obj.optString("name") }.trim(),
            matchedArtist = obj.optString("artistName").trim()
        )
    }

    internal fun cleanTitle(raw: String): String {
        return raw
            .replace(fileExtRegex, "")
            .replace('_', ' ')
            .replace(noiseTagRegex, "")
            .replace(multiSpaceRegex, " ")
            .trim(' ', '-', '·', '_')
    }

    internal fun cleanArtist(raw: String): String {
        val trimmed = raw.trim()
        val lower = trimmed.lowercase()
        if (lower.isBlank() || lower == "unknown" || lower == "<unknown>" ||
            lower == "unknown artist" || lower == "various artists"
        ) {
            return ""
        }
        return trimmed
            .replace(noiseTagRegex, "")
            .split(',', ';')
            .firstOrNull()
            ?.trim()
            .orEmpty()
    }

    internal fun cleanAlbum(raw: String): String {
        val trimmed = raw.trim()
        val lower = trimmed.lowercase()
        if (lower.isBlank() || lower == "unknown" || lower == "<unknown>" ||
            lower == "unknown album" || lower == "music" || lower == "download"
        ) {
            return ""
        }
        return trimmed
    }
}
