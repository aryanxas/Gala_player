package com.example.data.youtube

import androidx.core.text.HtmlCompat
import com.example.BuildConfig
import com.example.update.OtaConfigManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * YouTube Data API v3 client using BuildConfig.YOUTUBE_API_KEY (configured via
 * AI Studio Secrets / .env) with regionCode=IN, relevance sorting, video metadata
 * enrichment (duration + embeddable status), and in-memory TTL caching to conserve quota.
 */
object YouTubeMusicRepository {

    private const val BASE_URL = "https://www.googleapis.com/youtube/v3"
    private const val DEFAULT_REGION_CODE = "IN"
    private val activeRegionCode: String
        get() = OtaConfigManager.current.youtubeRegionCode.ifBlank { DEFAULT_REGION_CODE }
    private const val SEARCH_CACHE_TTL_MS = 10 * 60 * 1000L
    private const val RELATED_CACHE_TTL_MS = 15 * 60 * 1000L
    private const val MAX_CACHE_ENTRIES = 60

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private data class CacheEntry<T>(val timestampMs: Long, val value: T)

    private val searchCache = LinkedHashMap<String, CacheEntry<YouTubeSearchPage>>(32, 0.75f, true)
    private val relatedCache = LinkedHashMap<String, CacheEntry<YouTubeRelatedContent>>(20, 0.75f, true)

    private val videoIdRegex = Regex("^[a-zA-Z0-9_-]{6,20}$")
    private val isoDurationRegex = Regex("^PT(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?$")
    private val noiseSuffixRegex = Regex(
        """[\(\[\{]\s*(official\s*(music\s*)?(video|audio|lyric(s)?(\s*video)?|visualizer|mv)|lyric(s)?(\s*video)?|audio|hd|4k|hq|video|full\s*song|video\s*song)[\)\]\}]""",
        RegexOption.IGNORE_CASE
    )

    @Volatile
    private var userApiKeyOverride: String = ""

    fun setUserApiKeyOverride(rawKey: String?) {
        val cleaned = rawKey.orEmpty().trim()
        val normalized = if (cleaned.isBlank() || cleaned == "MY_YOUTUBE_API_KEY" || cleaned.contains("DEFAULT_VALUE")) {
            ""
        } else {
            cleaned
        }
        if (normalized != userApiKeyOverride) {
            userApiKeyOverride = normalized
            synchronized(searchCache) { searchCache.clear() }
            synchronized(relatedCache) { relatedCache.clear() }
        }
    }

    fun isValidVideoId(id: String): Boolean = videoIdRegex.matches(id)

    fun resolveApiKey(): String {
        val buildKey = runCatching { BuildConfig.YOUTUBE_API_KEY }.getOrDefault("").trim()
        if (buildKey.isNotBlank() && buildKey != "MY_YOUTUBE_API_KEY" && !buildKey.contains("DEFAULT_VALUE")) {
            return buildKey
        }
        return userApiKeyOverride
    }

    fun hasApiKey(): Boolean = resolveApiKey().isNotEmpty()

    suspend fun searchMusic(
        rawQuery: String,
        pageToken: String? = null,
        maxResults: Int = 15
    ): YouTubeApiResult<YouTubeSearchPage> = withContext(Dispatchers.IO) {
        val apiKey = resolveApiKey()
        if (apiKey.isEmpty()) return@withContext YouTubeApiResult.MissingApiKey

        val query = rawQuery.trim()
        if (query.isBlank()) {
            return@withContext YouTubeApiResult.Success(YouTubeSearchPage(emptyList(), null, 0))
        }

        val region = activeRegionCode
        val cacheKey = "${query.lowercase()}|$region|${pageToken.orEmpty()}|$maxResults"
        synchronized(searchCache) {
            val cached = searchCache[cacheKey]
            if (cached != null && System.currentTimeMillis() - cached.timestampMs < SEARCH_CACHE_TTL_MS) {
                return@withContext YouTubeApiResult.Success(cached.value)
            }
        }

        try {
            val urlBuilder = "$BASE_URL/search".toHttpUrl().newBuilder()
                .addQueryParameter("part", "snippet")
                .addQueryParameter("type", "video")
                .addQueryParameter("videoCategoryId", "10") // Music
                .addQueryParameter("regionCode", region)
                .addQueryParameter("order", "relevance")
                .addQueryParameter("safeSearch", "none")
                .addQueryParameter("maxResults", maxResults.coerceIn(1, 25).toString())
                .addQueryParameter("q", query)
                .addQueryParameter("key", apiKey)
            if (!pageToken.isNullOrBlank()) {
                urlBuilder.addQueryParameter("pageToken", pageToken)
            }

            val req = Request.Builder()
                .url(urlBuilder.build())
                .header("Accept", "application/json")
                .build()

            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext parseHttpError(resp.code, body)
                }

                val root = JSONObject(body)
                val itemsArr = root.optJSONArray("items")
                val nextToken = root.optString("nextPageToken").takeIf { it.isNotBlank() && it != "null" }
                val totalResults = root.optJSONObject("pageInfo")?.optInt("totalResults", 0) ?: 0

                val baseTracks = mutableListOf<YouTubeTrack>()
                if (itemsArr != null) {
                    for (i in 0 until itemsArr.length()) {
                        val item = itemsArr.optJSONObject(i) ?: continue
                        val videoId = item.optJSONObject("id")?.optString("videoId")?.trim().orEmpty()
                        if (!isValidVideoId(videoId)) continue
                        val snippet = item.optJSONObject("snippet") ?: continue
                        val title = decodeHtml(snippet.optString("title"))
                        val channel = decodeHtml(snippet.optString("channelTitle"))
                        val thumb = extractThumbnail(snippet.optJSONObject("thumbnails"))
                        val publishedAt = snippet.optString("publishedAt").take(10)
                        baseTracks.add(createClassifiedTrack(videoId, title, channel, thumb, publishedAt))
                    }
                }

                // Enrich with videos.list for durations, view counts, and embeddable status
                val enriched = if (baseTracks.isNotEmpty()) {
                    enrichVideoMetadata(baseTracks, apiKey)
                } else {
                    baseTracks
                }

                val page = YouTubeSearchPage(
                    items = enriched,
                    nextPageToken = nextToken,
                    totalResults = totalResults
                )
                synchronized(searchCache) {
                    searchCache[cacheKey] = CacheEntry(System.currentTimeMillis(), page)
                    if (searchCache.size > MAX_CACHE_ENTRIES) {
                        val firstKey = searchCache.keys.firstOrNull()
                        if (firstKey != null) searchCache.remove(firstKey)
                    }
                }
                YouTubeApiResult.Success(page)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            YouTubeApiResult.Error("Unable to reach YouTube. Check your internet connection.")
        }
    }

    suspend fun fetchRelated(track: YouTubeTrack): YouTubeApiResult<YouTubeRelatedContent> =
        withContext(Dispatchers.IO) {
            val apiKey = resolveApiKey()
            if (apiKey.isEmpty()) return@withContext YouTubeApiResult.MissingApiKey

            synchronized(relatedCache) {
                val cached = relatedCache[track.videoId]
                if (cached != null && System.currentTimeMillis() - cached.timestampMs < RELATED_CACHE_TTL_MS) {
                    return@withContext YouTubeApiResult.Success(cached.value)
                }
            }

            val cleanTitle = cleanSongTitle(track.title)
            val cleanArtist = track.channelTitle
                .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""VEVO$""", RegexOption.IGNORE_CASE), "")
                .trim()

            try {
                val content = coroutineScope {
                    val artistDeferred = async {
                        if (cleanArtist.isNotBlank()) {
                            searchTracksQuick("$cleanArtist songs", apiKey, excludeId = track.videoId, maxResults = 8)
                        } else emptyList()
                    }
                    val similarDeferred = async {
                        searchTracksQuick("$cleanTitle $cleanArtist", apiKey, excludeId = track.videoId, maxResults = 8)
                    }
                    val officialDeferred = async {
                        searchTracksQuick("$cleanTitle $cleanArtist official audio", apiKey, excludeId = track.videoId, maxResults = 6)
                    }
                    val remixDeferred = async {
                        searchTracksQuick("$cleanTitle remix OR cover", apiKey, excludeId = track.videoId, maxResults = 6)
                    }
                    val playlistsDeferred = async {
                        searchPlaylistsQuick("$cleanTitle $cleanArtist", apiKey, maxResults = 5)
                    }

                    YouTubeRelatedContent(
                        sameArtist = artistDeferred.await(),
                        similarSongs = similarDeferred.await(),
                        officialAudio = officialDeferred.await(),
                        remixesAndCovers = remixDeferred.await(),
                        playlists = playlistsDeferred.await()
                    )
                }

                synchronized(relatedCache) {
                    relatedCache[track.videoId] = CacheEntry(System.currentTimeMillis(), content)
                    if (relatedCache.size > MAX_CACHE_ENTRIES) {
                        val firstKey = relatedCache.keys.firstOrNull()
                        if (firstKey != null) relatedCache.remove(firstKey)
                    }
                }
                YouTubeApiResult.Success(content)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                YouTubeApiResult.Error("Couldn't load related songs right now.")
            }
        }

    private fun searchTracksQuick(
        query: String,
        apiKey: String,
        excludeId: String,
        maxResults: Int
    ): List<YouTubeTrack> {
        val url = "$BASE_URL/search".toHttpUrl().newBuilder()
            .addQueryParameter("part", "snippet")
            .addQueryParameter("type", "video")
            .addQueryParameter("videoCategoryId", "10")
            .addQueryParameter("regionCode", activeRegionCode)
            .addQueryParameter("order", "relevance")
            .addQueryParameter("maxResults", maxResults.toString())
            .addQueryParameter("q", query.trim())
            .addQueryParameter("key", apiKey)
            .build()

        val req = Request.Builder().url(url).header("Accept", "application/json").build()
        val base = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return emptyList()
            val arr = JSONObject(body).optJSONArray("items") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val id = item.optJSONObject("id")?.optString("videoId")?.trim().orEmpty()
                    if (!isValidVideoId(id) || id == excludeId) continue
                    val snippet = item.optJSONObject("snippet") ?: continue
                    add(
                        createClassifiedTrack(
                            videoId = id,
                            title = decodeHtml(snippet.optString("title")),
                            channel = decodeHtml(snippet.optString("channelTitle")),
                            thumb = extractThumbnail(snippet.optJSONObject("thumbnails")),
                            publishedAt = snippet.optString("publishedAt").take(10)
                        )
                    )
                }
            }
        }
        return if (base.isNotEmpty()) enrichVideoMetadata(base, apiKey) else base
    }

    private fun searchPlaylistsQuick(
        query: String,
        apiKey: String,
        maxResults: Int
    ): List<YouTubePlaylistItem> {
        val url = "$BASE_URL/search".toHttpUrl().newBuilder()
            .addQueryParameter("part", "snippet")
            .addQueryParameter("type", "playlist")
            .addQueryParameter("regionCode", activeRegionCode)
            .addQueryParameter("order", "relevance")
            .addQueryParameter("maxResults", maxResults.toString())
            .addQueryParameter("q", query.trim())
            .addQueryParameter("key", apiKey)
            .build()

        val req = Request.Builder().url(url).header("Accept", "application/json").build()
        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return emptyList()
            val arr = JSONObject(body).optJSONArray("items") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val pid = item.optJSONObject("id")?.optString("playlistId")?.trim().orEmpty()
                    if (pid.isBlank()) continue
                    val snippet = item.optJSONObject("snippet") ?: continue
                    add(
                        YouTubePlaylistItem(
                            playlistId = pid,
                            title = decodeHtml(snippet.optString("title")),
                            channelTitle = decodeHtml(snippet.optString("channelTitle")),
                            thumbnailUrl = extractThumbnail(snippet.optJSONObject("thumbnails"))
                        )
                    )
                }
            }
        }
    }

    private fun enrichVideoMetadata(
        tracks: List<YouTubeTrack>,
        apiKey: String
    ): List<YouTubeTrack> {
        return runCatching {
            val ids = tracks.take(min(tracks.size, 50)).joinToString(",") { it.videoId }
            val url = "$BASE_URL/videos".toHttpUrl().newBuilder()
                .addQueryParameter("part", "contentDetails,status,statistics")
                .addQueryParameter("id", ids)
                .addQueryParameter("key", apiKey)
                .build()

            val req = Request.Builder().url(url).header("Accept", "application/json").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return tracks
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return tracks
                val arr = JSONObject(body).optJSONArray("items") ?: return tracks
                val metaMap = HashMap<String, Triple<Long, Long, Boolean>>(arr.length())
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val id = item.optString("id")
                    val durIso = item.optJSONObject("contentDetails")?.optString("duration").orEmpty()
                    val durMs = parseIsoDurationMs(durIso)
                    val views = item.optJSONObject("statistics")?.optString("viewCount")?.toLongOrNull() ?: 0L
                    val embeddable = item.optJSONObject("status")?.optBoolean("embeddable", true) ?: true
                    metaMap[id] = Triple(durMs, views, embeddable)
                }
                tracks.map { t ->
                    val meta = metaMap[t.videoId]
                    if (meta != null) {
                        t.copy(
                            durationMs = meta.first,
                            durationFormatted = formatDuration(meta.first),
                            viewCount = meta.second,
                            embeddable = meta.third
                        )
                    } else t
                }
            }
        }.getOrDefault(tracks)
    }

    private fun createClassifiedTrack(
        videoId: String,
        title: String,
        channel: String,
        thumb: String,
        publishedAt: String
    ): YouTubeTrack {
        val lowerTitle = title.lowercase()
        val lowerChannel = channel.lowercase()
        val isOfficialAudio = lowerTitle.contains("official audio") ||
            lowerTitle.contains("lyric video") ||
            lowerTitle.contains("lyrics") ||
            lowerChannel.endsWith("- topic")
        val isMusicVideo = lowerTitle.contains("official video") ||
            lowerTitle.contains("official music video") ||
            lowerTitle.contains("music video") ||
            lowerTitle.contains("full video")
        val isRemix = lowerTitle.contains("remix") || lowerTitle.contains("flip") ||
            lowerTitle.contains("mashup") || lowerTitle.contains("slowed") || lowerTitle.contains("lofi")
        val isCover = lowerTitle.contains("cover") || lowerTitle.contains("acoustic") ||
            lowerTitle.contains("unplugged") || lowerTitle.contains("reprise")

        return YouTubeTrack(
            videoId = videoId,
            title = title,
            channelTitle = channel,
            thumbnailUrl = thumb,
            publishedAt = publishedAt,
            isOfficialAudio = isOfficialAudio,
            isMusicVideo = isMusicVideo,
            isRemix = isRemix,
            isCover = isCover
        )
    }

    private fun extractThumbnail(thumbs: JSONObject?): String {
        if (thumbs == null) return ""
        return thumbs.optJSONObject("high")?.optString("url")
            ?: thumbs.optJSONObject("medium")?.optString("url")
            ?: thumbs.optJSONObject("default")?.optString("url")
            ?: ""
    }

    private fun parseHttpError(code: Int, body: String): YouTubeApiResult.Error {
        val parsedMsg = runCatching {
            val err = JSONObject(body).optJSONObject("error")
            val reason = err?.optJSONArray("errors")?.optJSONObject(0)?.optString("reason").orEmpty()
            val message = err?.optString("message").orEmpty()
            reason to message
        }.getOrNull()

        val reason = parsedMsg?.first.orEmpty()
        return when {
            reason.equals("quotaExceeded", ignoreCase = true) || reason.equals("dailyLimitExceeded", ignoreCase = true) ->
                YouTubeApiResult.Error(
                    "Daily YouTube API quota reached. Try again later or use My Songs.",
                    isQuotaExceeded = true
                )
            reason.equals("keyInvalid", ignoreCase = true) || code == 400 && parsedMsg?.second?.contains("API key", true) == true ->
                YouTubeApiResult.Error("Invalid YouTube API key. Verify YOUTUBE_API_KEY in the Secrets panel or your saved key.")
            code == 403 ->
                YouTubeApiResult.Error(
                    parsedMsg?.second?.ifBlank { "YouTube API request denied (HTTP 403)." }
                        ?: "YouTube API request denied (HTTP 403)."
                )
            else ->
                YouTubeApiResult.Error("YouTube search failed (HTTP $code).")
        }
    }

    private fun decodeHtml(input: String): String {
        if (input.isBlank() || !input.contains('&')) return input.trim()
        return HtmlCompat.fromHtml(input, HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trim()
    }

    private fun cleanSongTitle(title: String): String {
        return title
            .replace(noiseSuffixRegex, "")
            .replace(Regex("""\s*\|\s*.*$"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '-', '·')
    }

    internal fun parseIsoDurationMs(iso: String): Long {
        val m = isoDurationRegex.matchEntire(iso.trim()) ?: return 0L
        val h = m.groupValues[1].toLongOrNull() ?: 0L
        val min = m.groupValues[2].toLongOrNull() ?: 0L
        val s = m.groupValues[3].toLongOrNull() ?: 0L
        return ((h * 3600L) + (min * 60L) + s) * 1000L
    }

    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return ""
        val totalSec = durationMs / 1000L
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    fun formatViews(views: Long): String {
        if (views <= 0L) return ""
        return when {
            views >= 1_000_000_000L -> "%.1fB views".format(views / 1_000_000_000.0)
            views >= 1_000_000L -> "%.1fM views".format(views / 1_000_000.0)
            views >= 1_000L -> "%.1fK views".format(views / 1_000.0)
            else -> "$views views"
        }
    }
}
