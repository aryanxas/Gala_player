package com.example.data.youtube

import android.content.Context
import com.example.browser.YoutubeDlInitializer
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.mapper.VideoFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.Locale

/**
 * PRIMARY YouTube stream-extraction engine for native Media3 / ExoPlayer playback.
 *
 * Why this exists: NewPipeExtractor v0.27.1's WEB InnerTube client requires a genuine
 * BotGuard `poToken` for many tracks (especially official music videos). Generating that
 * poToken inside an Android WebView is unreliable, and without it YouTube returns
 * `LOGIN_REQUIRED` ("Sign in to confirm you're not a bot").
 *
 * yt-dlp (already bundled via youtubedl-android 0.18.1) sidesteps the entire problem: the
 * `android` / `android_vr` / `tv` player clients are the same ones the official YouTube
 * app and Android TV use, and the newer `web_signed` / `tv_signed` clients return
 * **pre-signed, poToken-free** stream URLs. That means:
 *   - No WebView / BotGuard dance is needed for the common case.
 *   - ExoPlayer plays the returned googlevideo URL directly, so Equalizer / BassBoost /
 *     the PCM Visualizer all work.
 *   - It degrades gracefully: NewPipeExtractor remains the automatic fallback in
 *     [YouTubeMusicRepository.extractPlayableStreams].
 *
 * Performance caveats:
 *   - yt-dlp spawns a short-lived native subprocess; cold extraction is ~1-4s.
 *   - Extractions are serialized with a Mutex to avoid memory pressure on emulators.
 *   - A video that just failed is short-circuited for 5 minutes so playback falls back
 *     to NewPipeExtractor quickly instead of paying the subprocess cost every retry.
 *   - youtubedl-android's getInfo() adds --dump-json itself; do NOT pass `-f` here or the
 *     parsed `formats` list collapses to a single entry.
 */
internal object YoutubeDlStreamExtractor {

    private val extractMutex = Mutex()
    private const val EXTRACT_TIMEOUT_MS = 15_000L
    private const val YTDL_FAILURE_TTL_MS = 5 * 60_000L

    @Volatile
    private var lastFailureByVideoId = LinkedHashMap<String, Long>(16, 0.75f, true)

    private fun markFailed(videoId: String) {
        synchronized(lastFailureByVideoId) {
            lastFailureByVideoId[videoId] = System.currentTimeMillis()
        }
    }

    private fun recentlyFailed(videoId: String): Boolean = synchronized(lastFailureByVideoId) {
        val ts = lastFailureByVideoId[videoId] ?: return false
        (System.currentTimeMillis() - ts) < YTDL_FAILURE_TTL_MS
    }

    /**
     * Extracts direct, playable stream candidates for [track] using the bundled yt-dlp.
     */
    suspend fun extract(
        context: Context,
        track: YouTubeTrack
    ): YouTubeApiResult<NewPipeYouTubeClient.ExtractedPlayableMedia> = withContext(Dispatchers.IO) {
        if (recentlyFailed(track.videoId)) {
            return@withContext YouTubeApiResult.Error("Stream extractor skipped after a recent failure.")
        }
        // Only one yt-dlp subprocess at a time to keep memory pressure low on emulators.
        extractMutex.withLock {
            val initRes = YoutubeDlInitializer.ensureInitialized(context)
            if (initRes.isFailure) {
                markFailed(track.videoId)
                return@withContext YouTubeApiResult.Error(
                    "Stream extractor engine unavailable: ${initRes.exceptionOrNull()?.message.orEmpty()}"
                )
            }
            try {
                withTimeout(EXTRACT_TIMEOUT_MS) {
                    val watchUrl = "https://www.youtube.com/watch?v=${track.videoId}"
                    val request = YoutubeDLRequest(watchUrl).apply {
                        addOption("--no-playlist")
                        addOption("--no-warnings")
                        addOption("--no-cache-dir")
                        // web_signed / tv_signed are the poToken-free signed clients in newer
                        // yt-dlp builds; android / android_vr / tv are the classic app clients.
                        // Unsupported clients (on older bundled builds) are skipped by yt-dlp
                        // with a warning, so this list is safe for either vintage.
                        addOption(
                            "--extractor-args",
                            "youtube:player_client=web_signed,tv_signed,android,android_vr,tv"
                        )
                    }
                    val info = YoutubeDL.getInstance().getInfo(request)
                    val bestSingleUrl = info.url?.takeIf { it.startsWith("http") }
                    val durationSec = info.duration.toDouble().takeIf { it > 0.0 }
                        ?: (track.durationMs / 1000.0).takeIf { it > 0.0 }
                        ?: 0.0
                    parse(info.formats.orEmpty(), durationSec.toFloat(), bestSingleUrl)
                }
            } catch (e: Exception) {
                markFailed(track.videoId)
                YouTubeApiResult.Error(
                    "Stream extraction failed: ${e.message?.take(160).orEmpty()}".trim()
                )
            }
        }
    }

    private fun parse(
        formats: List<VideoFormat>,
        durationSec: Float,
        bestSingleUrl: String?
    ): YouTubeApiResult<NewPipeYouTubeClient.ExtractedPlayableMedia> {
        val audioOnly = formats.filter { isAudioOnly(it) }.sortedByDescending { it.abr }
        val muxed = formats.filter { isMuxed(it) }.sortedByDescending { it.height }
        val videoOnly = formats.filter { isVideoOnly(it) }.sortedByDescending { it.height }

        val audioSeen = HashSet<String>()
        val audioCandidates = buildList {
            audioOnly.forEach { fmt ->
                val url = fmt.url ?: return@forEach
                if (!audioSeen.add(url)) return@forEach
                add(
                    NewPipeYouTubeClient.PlayableStreamCandidate.AudioOnly(
                        url = url,
                        mimeType = mimeFor(fmt.ext),
                        bitrateKbps = fmt.abr.toInt(),
                        label = audioLabel(fmt)
                    )
                )
            }
            // Some extractor versions resolve only the single best format; use its url.
            if (isEmpty() && bestSingleUrl != null) {
                add(
                    NewPipeYouTubeClient.PlayableStreamCandidate.AudioOnly(
                        url = bestSingleUrl,
                        mimeType = mimeFor(extFromUrl(bestSingleUrl)),
                        bitrateKbps = 0,
                        label = "Audio"
                    )
                )
            }
        }

        val bestAudioUrl = audioOnly.firstOrNull()?.url

        val videoSeen = HashSet<String>()
        val videoCandidates = buildList {
            // Adaptive: pair each video-only stream with the best audio stream
            // (Media3 MergingMediaSource joins them; sync happens in the player layer).
            if (bestAudioUrl != null) {
                videoOnly.take(5).forEach { v ->
                    val vUrl = v.url ?: return@forEach
                    if (!videoSeen.add("am:$vUrl|$bestAudioUrl")) return@forEach
                    add(
                        NewPipeYouTubeClient.PlayableStreamCandidate.AdaptiveMerged(
                            videoUrl = vUrl,
                            audioUrl = bestAudioUrl,
                            height = v.height,
                            label = if (v.height > 0) "${v.height}p · Adaptive" else "Adaptive Video"
                        )
                    )
                }
            }
            // Muxed progressive streams (universal fallback).
            muxed.forEach { fmt ->
                val url = fmt.url ?: return@forEach
                if (!videoSeen.add("mx:$url")) return@forEach
                add(
                    NewPipeYouTubeClient.PlayableStreamCandidate.MuxedVideo(
                        url = url,
                        height = fmt.height,
                        label = if (fmt.height > 0) "${fmt.height}p Stream" else "Video"
                    )
                )
            }
            if (isEmpty() && bestSingleUrl != null) {
                add(
                    NewPipeYouTubeClient.PlayableStreamCandidate.MuxedVideo(
                        url = bestSingleUrl,
                        height = 0,
                        label = "Stream"
                    )
                )
            }
        }

        if (audioCandidates.isEmpty() && videoCandidates.isEmpty()) {
            return YouTubeApiResult.Error("Stream extractor returned no playable formats.")
        }

        return YouTubeApiResult.Success(
            NewPipeYouTubeClient.ExtractedPlayableMedia(
                audioCandidates = audioCandidates,
                videoCandidates = videoCandidates.ifEmpty { audioCandidates },
                durationSec = durationSec
            )
        )
    }

    private fun isAudioOnly(f: VideoFormat): Boolean {
        val v = f.vcodec.orEmpty()
        val a = f.acodec.orEmpty()
        return (v.isBlank() || v == "none") && a.isNotBlank() && a != "none"
    }

    private fun isMuxed(f: VideoFormat): Boolean {
        val v = f.vcodec.orEmpty()
        val a = f.acodec.orEmpty()
        return v.isNotBlank() && v != "none" && a.isNotBlank() && a != "none"
    }

    private fun isVideoOnly(f: VideoFormat): Boolean {
        val v = f.vcodec.orEmpty()
        val a = f.acodec.orEmpty()
        return v.isNotBlank() && v != "none" && (a.isBlank() || a == "none")
    }

    private fun mimeFor(ext: String?): String = when (ext?.lowercase(Locale.US)) {
        "m4a" -> "audio/mp4"
        "aac" -> "audio/aac"
        "mp3" -> "audio/mpeg"
        "opus" -> "audio/ogg"
        "ogg" -> "audio/ogg"
        "webm" -> "audio/webm"
        else -> "audio/mp4"
    }

    private fun extFromUrl(url: String?): String? {
        val clean = url?.substringBefore('?') ?: return null
        return clean.substringAfterLast('.', "").takeIf { it.length in 2..4 }
    }

    private fun audioLabel(f: VideoFormat): String {
        val ext = f.ext?.uppercase(Locale.US).orEmpty().ifBlank { "AUDIO" }
        return if (f.abr > 0) "$ext · ${f.abr.toInt()}k" else ext
    }
}
