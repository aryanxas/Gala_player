package com.example.data.lyrics

import com.example.BuildConfig
import com.example.model.LyricsSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Free public fallback lyrics provider (`https://api.lyrics.ovh/v1/{artist}/{title}`).
 * Returns unsynced plain lyrics when synced-capable sources have no match.
 */
object LyricsOvhClient {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val userAgent: String
        get() = "GalaPlayer v${BuildConfig.VERSION_NAME}"

    suspend fun fetchLyrics(candidates: List<LyricsQueryCandidate>): LrclibResult =
        withContext(Dispatchers.IO) {
            val usable = candidates.filter { it.artist.isNotBlank() && it.title.isNotBlank() }.take(3)
            if (usable.isEmpty()) return@withContext LrclibResult.NotFound

            var sawNetworkError = false
            try {
                for (cand in usable) {
                    val url = "https://api.lyrics.ovh/v1".toHttpUrl().newBuilder()
                        .addPathSegment(cand.artist)
                        .addPathSegment(cand.title)
                        .build()
                    val req = Request.Builder()
                        .url(url)
                        .header("Accept", "application/json")
                        .header("User-Agent", userAgent)
                        .build()

                    val found = try {
                        client.newCall(req).execute().use { resp ->
                            if (resp.code == 404) return@use null
                            if (!resp.isSuccessful) {
                                sawNetworkError = true
                                return@use null
                            }
                            val body = resp.body?.string().orEmpty()
                            if (body.isBlank()) return@use null
                            val lyrics = JSONObject(body).optString("lyrics")
                                .replace("\r\n", "\n")
                                .replace("\r", "\n")
                                .trim()
                            if (lyrics.length < 20) null else lyrics
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        sawNetworkError = true
                        null
                    }

                    if (!found.isNullOrBlank()) {
                        return@withContext LrclibResult.Found(
                            rawLyrics = found,
                            isSynced = false,
                            matchedTitle = cand.title,
                            matchedArtist = cand.artist,
                            source = LyricsSource.ONLINE_LYRICSOVH
                        )
                    }
                }
                if (sawNetworkError) {
                    LrclibResult.Error("Couldn't reach lyrics.ovh.")
                } else {
                    LrclibResult.NotFound
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                LrclibResult.Error("Couldn't reach lyrics.ovh.")
            }
        }
}
