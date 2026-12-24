package com.example.data.youtube

import android.content.Context
import com.example.browser.YoutubeDlInitializer
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.mapper.VideoFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.abs

/**
 * PRIMARY YouTube stream-extraction engine for native Media3 / ExoPlayer playback.
 *
 * Uses bundled `youtubedl-android 0.18.1` with poToken-free signed clients
 * (`web_signed,tv_signed,android,android_vr,tv`) so ExoPlayer plays directly with
 * Equalizer / BassBoost / Virtualizer and the zero-permission PCM visualizer.
 *
 * Invariants:
 * - Never passes `-f` or `--dump-json` to `YoutubeDL.getInfo()` (`getInfo` injects
 *   `--dump-json` itself and `-f` collapses `formats` down to one entry).
 * - Serialized via [extractMutex] (one subprocess at a time).
 * - Protected by [healthTracker] circuit breaker (3 consecutive timeouts -> skip for 10 min)
 *   and per-video exponential backoff (5 -> 10 -> 20 -> 30 min).
 */
internal object YoutubeDlStreamExtractor {

    private const val EXTRACT_TIMEOUT_MS = 15_000L
    private const val PLAYER_CLIENTS = "youtube:player_client=web_signed,tv_signed,android,android_vr,tv"

    private val extractMutex = Mutex()
    val healthTracker = ExtractionHealthTracker(
        timeoutThreshold = 3,
        openDurationMs = 10 * 60 * 1000L,
        baseVideoBackoffMs = 5 * 60 * 1000L,
        maxVideoBackoffMs = 30 * 60 * 1000L
    )

    fun isHealthy(): Boolean = !healthTracker.isCircuitOpen()

    fun shouldSkip(videoId: String, forceRefresh: Boolean): Boolean {
        if (healthTracker.isCircuitOpen()) return true
        return !forceRefresh && healthTracker.shouldSkipVideo(videoId)
    }

    fun resetHealth() {
        healthTracker.reset()
    }

    suspend fun extract(
        context: Context,
        track: YouTubeTrack,
        forceRefresh: Boolean = false
    ): YouTubeApiResult<NewPipeYouTubeClient.ExtractedPlayableMedia> =
        extractPlayableStreams(context, track, forceRefresh)

    suspend fun extractPlayableStreams(
        context: Context,
        track: YouTubeTrack,
        forceRefresh: Boolean = false
    ): YouTubeApiResult<NewPipeYouTubeClient.ExtractedPlayableMedia> = withContext(Dispatchers.IO) {
        if (shouldSkip(track.videoId, forceRefresh)) {
            val msg = if (healthTracker.isCircuitOpen()) {
                "Bot check — trying another engine…"
            } else {
                "Skipped recently failed yt-dlp extraction."
            }
            return@withContext YouTubeApiResult.Error(msg, isLoginRequired = false)
        }

        val initRes = YoutubeDlInitializer.ensureInitialized(context)
        if (initRes.isFailure) {
            healthTracker.recordFailure(track.videoId, isTimeoutOrUnhealthy = true)
            return@withContext YouTubeApiResult.Error(
                message = "Native extractor unavailable — trying another engine…",
                isLoginRequired = false
            )
        }

        extractMutex.withLock {
            if (shouldSkip(track.videoId, forceRefresh)) {
                return@withLock YouTubeApiResult.Error(
                    message = "Bot check — trying another engine…",
                    isLoginRequired = false
                )
            }

            try {
                val info = withTimeoutOrNull(EXTRACT_TIMEOUT_MS) {
                    val request = YoutubeDLRequest(track.watchUrl).apply {
                        addOption("--no-playlist")
                        addOption("--no-warnings")
                        addOption("--no-cache-dir")
                        addOption("--socket-timeout", "10")
                        addOption("--extractor-args", PLAYER_CLIENTS)
                        // IMPORTANT: Never pass -f or --dump-json to YoutubeDL.getInfo().
                    }
                    YoutubeDL.getInstance().getInfo(request)
                }

                if (info == null) {
                    healthTracker.recordFailure(track.videoId, isTimeoutOrUnhealthy = true)
                    return@withLock YouTubeApiResult.Error(
                        message = "Bot check — trying another engine…",
                        isLoginRequired = false
                    )
                }

                val bestSingleUrl = info.url?.takeIf { it.startsWith("http", ignoreCase = true) }
                val durationSec = info.duration.toDouble().takeIf { it > 0.0 }
                    ?: (track.durationMs / 1000.0).takeIf { it > 0.0 }
                    ?: 0.0

                val result = parseFormats(
                    formats = info.formats.orEmpty(),
                    durationSec = durationSec.toFloat(),
                    bestSingleUrl = bestSingleUrl
                )
                if (result is YouTubeApiResult.Success) {
                    healthTracker.recordSuccess(track.videoId)
                } else {
                    healthTracker.recordFailure(track.videoId, isTimeoutOrUnhealthy = false)
                }
                result
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val rawMsg = e.localizedMessage?.trim().orEmpty()
                val isAuth = YouTubeErrorMapper.isBotOrAuthError(rawMsg)
                val isTimeout = rawMsg.contains("timeout", ignoreCase = true) ||
                    rawMsg.contains("timed out", ignoreCase = true)
                healthTracker.recordFailure(track.videoId, isTimeoutOrUnhealthy = isTimeout)
                YouTubeApiResult.Error(
                    message = YouTubeErrorMapper.toFriendlyErrorMessage(rawMsg, isLoginRequired = isAuth),
                    isLoginRequired = isAuth
                )
            }
        }
    }

    private fun parseFormats(
        formats: List<VideoFormat>,
        durationSec: Float,
        bestSingleUrl: String?
    ): YouTubeApiResult<NewPipeYouTubeClient.ExtractedPlayableMedia> {
        val valid = formats.filter { it.url.orEmpty().startsWith("http", ignoreCase = true) }

        val audioOnly = valid.filter { isAudioOnly(it) }
        val aacAudio = audioOnly.filter {
            val ext = it.ext.orEmpty().lowercase(Locale.US)
            val acodec = it.acodec.orEmpty().lowercase(Locale.US)
            ext in setOf("m4a", "aac") || acodec.contains("mp4a") || acodec.contains("aac")
        }.sortedByDescending { it.abr.takeIf { b -> b > 0 } ?: 0 }
        val otherAudio = audioOnly.filterNot { it in aacAudio }
            .sortedByDescending { it.abr.takeIf { b -> b > 0 } ?: 0 }
        val orderedAudio = aacAudio + otherAudio
        val bestAudioForMerge = aacAudio.firstOrNull() ?: otherAudio.firstOrNull()

        val muxed = valid.filter { isMuxed(it) }.sortedBy { fmt ->
            val h = fmt.height.takeIf { it > 0 } ?: 720
            abs(h - 480)
        }
        val videoOnly = valid.filter { fmt ->
            isVideoOnly(fmt) && (fmt.height in 144..1080 || fmt.height <= 0)
        }.sortedWith(
            compareByDescending<VideoFormat> { fmt ->
                val ext = fmt.ext.orEmpty().lowercase(Locale.US)
                val vcodec = fmt.vcodec.orEmpty().lowercase(Locale.US)
                ext == "mp4" || vcodec.contains("avc")
            }.thenBy { fmt ->
                val h = fmt.height.takeIf { it > 0 } ?: 720
                abs(h - 480)
            }
        )

        val audioSeen = HashSet<String>()
        val audioCandidates = buildList {
            orderedAudio.forEach { fmt ->
                val url = fmt.url ?: return@forEach
                if (!audioSeen.add(url)) return@forEach
                val kbps = fmt.abr.takeIf { it > 0 } ?: 0
                add(
                    NewPipeYouTubeClient.PlayableStreamCandidate.AudioOnly(
                        url = url,
                        mimeType = mimeFor(fmt.ext),
                        bitrateKbps = kbps,
                        label = audioLabel(fmt, kbps)
                    )
                )
            }
            muxed.forEach { fmt ->
                val url = fmt.url ?: return@forEach
                if (!audioSeen.add(url)) return@forEach
                val h = fmt.height.takeIf { it > 0 } ?: 0
                add(
                    NewPipeYouTubeClient.PlayableStreamCandidate.MuxedVideo(
                        url = url,
                        height = h,
                        label = if (h > 0) "${h}p Stream" else "Progressive Stream"
                    )
                )
            }
            // Fallback for extractor builds that return only a top-level URL.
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

        val videoSeen = HashSet<String>()
        val videoCandidates = buildList {
            val mergeAudioUrl = bestAudioForMerge?.url
            if (!mergeAudioUrl.isNullOrBlank()) {
                videoOnly.take(5).forEach { v ->
                    val vUrl = v.url ?: return@forEach
                    if (!videoSeen.add("am:$vUrl|$mergeAudioUrl")) return@forEach
                    val h = v.height.takeIf { it > 0 } ?: 0
                    add(
                        NewPipeYouTubeClient.PlayableStreamCandidate.AdaptiveMerged(
                            videoUrl = vUrl,
                            audioUrl = mergeAudioUrl,
                            height = h,
                            label = if (h > 0) "${h}p · Adaptive" else "Adaptive Video"
                        )
                    )
                }
            }
            muxed.forEach { fmt ->
                val url = fmt.url ?: return@forEach
                if (!videoSeen.add("mx:$url")) return@forEach
                val h = fmt.height.takeIf { it > 0 } ?: 0
                add(
                    NewPipeYouTubeClient.PlayableStreamCandidate.MuxedVideo(
                        url = url,
                        height = h,
                        label = if (h > 0) "${h}p · Video" else "Video Stream"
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
            return YouTubeApiResult.Error("No playable stream found for this track.")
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
        val ext = f.ext.orEmpty().lowercase(Locale.US)
        val noVideo = v.isBlank() || v == "none"
        val hasAudio = a.isNotBlank() && a != "none"
        return noVideo && (hasAudio || ext in setOf("m4a", "mp3", "opus", "aac", "webm"))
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
        "m4a", "aac" -> "audio/mp4"
        "mp3" -> "audio/mpeg"
        "opus", "ogg" -> "audio/ogg"
        "webm" -> "audio/webm"
        else -> "audio/mp4"
    }

    private fun extFromUrl(url: String?): String? {
        val clean = url?.substringBefore('?') ?: return null
        return clean.substringAfterLast('.', "").takeIf { it.length in 2..4 }
    }

    private fun audioLabel(f: VideoFormat, kbps: Int): String {
        val ext = when (f.ext?.lowercase(Locale.US)) {
            "m4a", "aac" -> "AAC"
            "opus" -> "Opus"
            else -> f.ext?.uppercase(Locale.US).orEmpty().ifBlank { "Audio" }
        }
        return if (kbps > 0) "$ext · ${kbps}k" else ext
    }
}
