package com.example.data.lyrics

import com.example.model.LyricsSource
import com.example.online.NewPipeConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Fetches lyrics via YouTube Music InnerTube (`WEB_REMIX`), supporting both timed/synced
 * lyrics (converted into standard `[mm:ss.xx]` LRC format) and plain unsynced lyrics fallback.
 */
object YtMusicLyricsClient {

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private const val CLIENT_VERSION = "1.20250101.01.00"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private fun clientContext(): JSONObject = JSONObject().put(
        "client",
        JSONObject()
            .put("clientName", "WEB_REMIX")
            .put("clientVersion", CLIENT_VERSION)
            .put("hl", "en")
            .put("gl", "US")
    )

    suspend fun fetchLyrics(
        candidates: List<LyricsQueryCandidate>,
        knownVideoId: String = ""
    ): LrclibResult = withContext(Dispatchers.IO) {
        try {
            var videoId = knownVideoId.trim()
            if (videoId.length < 6) {
                val primary = candidates.firstOrNull() ?: return@withContext LrclibResult.NotFound
                val query = listOf(primary.title, primary.artist)
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                videoId = searchFirstVideoId(query).orEmpty()
                if (videoId.length < 6 && primary.artist.isNotBlank()) {
                    videoId = searchFirstVideoId(primary.title).orEmpty()
                }
            }
            if (videoId.length < 6) return@withContext LrclibResult.NotFound

            val browseId = fetchLyricsBrowseId(videoId) ?: return@withContext LrclibResult.NotFound
            val browseJson = fetchBrowse(browseId) ?: return@withContext LrclibResult.NotFound

            val bestCandidate = candidates.firstOrNull()
            val timedLrc = extractTimedLyricsAsLrc(browseJson)
            if (!timedLrc.isNullOrBlank()) {
                return@withContext LrclibResult.Found(
                    rawLyrics = timedLrc,
                    isSynced = true,
                    matchedTitle = bestCandidate?.title.orEmpty(),
                    matchedArtist = bestCandidate?.artist.orEmpty(),
                    source = LyricsSource.ONLINE_YTMUSIC
                )
            }

            val plainText = extractPlainLyrics(browseJson)
            if (!plainText.isNullOrBlank()) {
                return@withContext LrclibResult.Found(
                    rawLyrics = plainText,
                    isSynced = false,
                    matchedTitle = bestCandidate?.title.orEmpty(),
                    matchedArtist = bestCandidate?.artist.orEmpty(),
                    source = LyricsSource.ONLINE_YTMUSIC
                )
            }

            LrclibResult.NotFound
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            LrclibResult.Error("Couldn't reach YouTube Music lyrics.")
        }
    }

    private fun postInnerTube(endpoint: String, payload: JSONObject): JSONObject? {
        val req = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/$endpoint?prettyPrint=false")
            .header("User-Agent", NewPipeConfig.DEFAULT_USER_AGENT)
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .header("Accept-Language", NewPipeConfig.DEFAULT_ACCEPT_LANGUAGE)
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return null
            return runCatching { JSONObject(body) }.getOrNull()
        }
    }

    private fun searchFirstVideoId(query: String): String? {
        if (query.isBlank()) return null
        val payload = JSONObject()
            .put("context", clientContext())
            .put("query", query)
            .put("params", "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D")
        val json = postInnerTube("search", payload) ?: return null
        return findFirstVideoId(json)
    }

    private fun findFirstVideoId(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                val vid = node.optString("videoId").trim()
                if (vid.length == 11 && node.has("playlistItemData").not()) {
                    if (node.has("navigationEndpoint") || node.has("flexColumns")) return vid
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key == "playlistItemData") continue
                    val value = node.opt(key)
                    if (key == "watchEndpoint" && value is JSONObject) {
                        val wVid = value.optString("videoId").trim()
                        if (wVid.length == 11) return wVid
                    }
                    val found = findFirstVideoId(value)
                    if (found != null) return found
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val found = findFirstVideoId(node.opt(i))
                    if (found != null) return found
                }
            }
        }
        return null
    }

    private fun fetchLyricsBrowseId(videoId: String): String? {
        val payload = JSONObject()
            .put("context", clientContext())
            .put("videoId", videoId)
        val json = postInnerTube("next", payload) ?: return null
        val tabs = json
            .optJSONObject("contents")
            ?.optJSONObject("singleColumnMusicWatchNextResultsRenderer")
            ?.optJSONObject("tabbedRenderer")
            ?.optJSONObject("watchNextTabbedResultsRenderer")
            ?.optJSONArray("tabs")
            ?: return null

        for (i in 0 until tabs.length()) {
            val tabRenderer = tabs.optJSONObject(i)?.optJSONObject("tabRenderer") ?: continue
            val title = tabRenderer.optString("title").trim().lowercase(Locale.ROOT)
            val browseEndpoint = tabRenderer.optJSONObject("endpoint")?.optJSONObject("browseEndpoint")
            val browseId = browseEndpoint?.optString("browseId").orEmpty().trim()
            if (browseId.isBlank()) continue
            val pageType = browseEndpoint
                ?.optJSONObject("browseEndpointContextSupportedConfigs")
                ?.optJSONObject("browseEndpointContextMusicConfig")
                ?.optString("pageType")
                .orEmpty()
            if (title == "lyrics" || pageType.contains("LYRICS", ignoreCase = true) || browseId.startsWith("MPLYt")) {
                return browseId
            }
        }
        return null
    }

    private fun fetchBrowse(browseId: String): JSONObject? {
        val payload = JSONObject()
            .put("context", clientContext())
            .put("browseId", browseId)
        return postInnerTube("browse", payload)
    }

    internal fun extractTimedLyricsAsLrc(browseJson: JSONObject): String? {
        val timedArray = findJsonArrayByKey(browseJson, "timedLyricsData") ?: return null
        val lines = mutableListOf<String>()
        for (i in 0 until timedArray.length()) {
            val item = timedArray.optJSONObject(i) ?: continue
            val text = item.optString("lyricLine").trim()
            val startMs = item.optJSONObject("cueRange")
                ?.optString("startTimeMilliseconds")
                ?.toLongOrNull()
                ?: continue
            if (text.isBlank()) continue
            lines.add("${formatLrcTimestamp(startMs)}$text")
        }
        return if (lines.size >= 3) lines.joinToString("\n") else null
    }

    internal fun extractPlainLyrics(browseJson: JSONObject): String? {
        val shelf = findJsonObjectByKey(browseJson, "musicDescriptionShelfRenderer") ?: return null
        val desc = shelf.optJSONObject("description") ?: return null
        val simple = desc.optString("simpleText").takeIf { it.isNotBlank() && it != "null" }
        val text = if (!simple.isNullOrBlank()) {
            simple
        } else {
            val runs = desc.optJSONArray("runs") ?: return null
            buildString {
                for (i in 0 until runs.length()) {
                    append(runs.optJSONObject(i)?.optString("text").orEmpty())
                }
            }
        }.trim()
        // Reject tiny placeholder notices (e.g. "Lyrics not available")
        if (text.length < 20) return null
        val lower = text.lowercase(Locale.ROOT)
        if (lower.startsWith("lyrics not available") || lower.startsWith("no lyrics")) return null
        return text
    }

    private fun findJsonArrayByKey(node: Any?, targetKey: String): JSONArray? {
        when (node) {
            is JSONObject -> {
                if (node.has(targetKey)) {
                    node.optJSONArray(targetKey)?.let { return it }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val found = findJsonArrayByKey(node.opt(keys.next()), targetKey)
                    if (found != null) return found
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val found = findJsonArrayByKey(node.opt(i), targetKey)
                    if (found != null) return found
                }
            }
        }
        return null
    }

    private fun findJsonObjectByKey(node: Any?, targetKey: String): JSONObject? {
        when (node) {
            is JSONObject -> {
                if (node.has(targetKey)) {
                    node.optJSONObject(targetKey)?.let { return it }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val found = findJsonObjectByKey(node.opt(keys.next()), targetKey)
                    if (found != null) return found
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val found = findJsonObjectByKey(node.opt(i), targetKey)
                    if (found != null) return found
                }
            }
        }
        return null
    }

    internal fun formatLrcTimestamp(timeMs: Long): String {
        val safe = timeMs.coerceAtLeast(0L)
        val minutes = safe / 60_000L
        val seconds = (safe % 60_000L) / 1_000L
        val centis = (safe % 1_000L) / 10L
        return String.format(Locale.US, "[%02d:%02d.%02d]", minutes, seconds, centis)
    }
}
