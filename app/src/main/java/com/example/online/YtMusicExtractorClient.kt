package com.example.online

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * Mirrors `tools/yt_music_extractor/config.py` for Gala's yt-music-extractor (v1.0.3) workflow.
 */
data class YtMusicExtractorConfig(
    val audioBitrate: String = "256k", // default; supports higher AAC selection up to "320k"
    val imageTargetSize: Int = 500,
    val imageQuality: Int = 95,
    val maxWorkers: Int = 4,
    val verboseLogging: Boolean = false,
    val bridgeEndpointUrl: String = "" // Optional companion runner HTTP endpoint
)

enum class ExtractorUrlKind { SINGLE, PLAYLIST, INVALID }

enum class ExtractorStage(val stepNumber: Int, val label: String) {
    ANALYZE(1, "Analyze URL"),
    DOWNLOAD(2, "Download best audio"),
    CONVERT_M4A(3, "Convert to M4A (AAC)"),
    PROCESS_COVER(4, "Process 500x500 cover art"),
    EMBED_METADATA(5, "Embed metadata & MP4Cover"),
    ORGANIZE_FOLDERS(6, "Save organized folders"),
    CLEANUP(7, "Clean up temp files")
}

sealed class ExtractorJobState {
    data object Idle : ExtractorJobState()
    data class Running(
        val stage: ExtractorStage,
        val percent: Int,
        val message: String
    ) : ExtractorJobState()
    data class Completed(
        val urlKind: ExtractorUrlKind,
        val outputPath: String,
        val message: String
    ) : ExtractorJobState()
    data class Error(
        val code: String,
        val message: String
    ) : ExtractorJobState()
}

/**
 * Android-side client for Gala's `yt-music-extractor` (v1.0.3) 7-stage M4A pipeline.
 *
 * Note: Android apps cannot run Python (`pip`, `yt-dlp`, `moviepy`, `mutagen`, `Pillow`)
 * or desktop `ffmpeg` directly inside the device sandbox. In-app streaming uses YouTube
 * Music's official YouTube IFrame Player API; M4A extraction jobs delegate to the companion
 * `tools/yt_music_extractor/runner.py` bridge when [YtMusicExtractorConfig.bridgeEndpointUrl]
 * is configured, never simulating fake completions.
 */
class YtMusicExtractorClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()
) {
    private val _jobState = MutableStateFlow<ExtractorJobState>(ExtractorJobState.Idle)
    val jobState: StateFlow<ExtractorJobState> = _jobState.asStateFlow()

    fun validateUrl(rawUrl: String): Pair<ExtractorUrlKind, String> {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ExtractorUrlKind.INVALID to "URL is empty."
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return ExtractorUrlKind.INVALID to "Invalid URL format."
        if (!uri.scheme.equals("http", true) && !uri.scheme.equals("https", true)) {
            return ExtractorUrlKind.INVALID to "Only HTTP/HTTPS YouTube URLs are supported."
        }
        val host = uri.host?.lowercase().orEmpty()
        val allowed = host == "youtube.com" ||
            host == "www.youtube.com" ||
            host == "m.youtube.com" ||
            host == "music.youtube.com" ||
            host == "youtu.be"
        if (!allowed) {
            return ExtractorUrlKind.INVALID to "Use a youtube.com or music.youtube.com link."
        }
        val path = uri.path.orEmpty()
        val query = uri.rawQuery.orEmpty()
        return when {
            path.contains("/playlist") || query.contains("list=") -> ExtractorUrlKind.PLAYLIST to trimmed
            query.contains("v=") || host == "youtu.be" -> ExtractorUrlKind.SINGLE to trimmed
            else -> ExtractorUrlKind.INVALID to "Link must be a track (watch?v=...) or playlist (playlist?list=...)."
        }
    }

    fun sanitizeFilename(raw: String): String =
        raw.replace(Regex("""[<>:"/\\|?*\x00-\x1f]"""), "_").trim(' ', '.').ifBlank { "Untitled" }

    fun reset() {
        _jobState.value = ExtractorJobState.Idle
    }

    suspend fun submitJob(
        url: String,
        config: YtMusicExtractorConfig = YtMusicExtractorConfig()
    ): ExtractorJobState = withContext(Dispatchers.IO) {
        val (kind, detail) = validateUrl(url)
        if (kind == ExtractorUrlKind.INVALID) {
            return@withContext ExtractorJobState.Error("INVALID_URL", detail).also { _jobState.value = it }
        }
        val endpoint = config.bridgeEndpointUrl.trim()
        if (endpoint.isEmpty()) {
            return@withContext ExtractorJobState.Error(
                "BRIDGE_NOT_CONFIGURED",
                "Run tools/yt_music_extractor/runner.py with Python >=3.7 & FFmpeg, or set the companion bridge URL."
            ).also { _jobState.value = it }
        }
        _jobState.value = ExtractorJobState.Running(
            stage = ExtractorStage.ANALYZE,
            percent = 8,
            message = "Submitting ${kind.name.lowercase()} URL to yt-music-extractor…"
        )
        runCatching {
            val payload = JSONObject()
                .put("url", detail)
                .put("audio_bitrate", config.audioBitrate)
                .put("image_target_size", config.imageTargetSize)
                .put("image_quality", config.imageQuality)
                .put("max_workers", config.maxWorkers)
                .put("verbose", config.verboseLogging)
            val req = Request.Builder()
                .url(endpoint)
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val err = ExtractorJobState.Error(
                        "HTTP_${resp.code}",
                        body.ifBlank { "Extractor bridge returned HTTP ${resp.code}." }
                    )
                    _jobState.value = err
                    return@withContext err
                }
                val json = JSONObject(body.ifBlank { "{}" })
                val stageNum = json.optInt("stage", 7).coerceIn(1, 7)
                val stage = ExtractorStage.entries.firstOrNull { it.stepNumber == stageNum }
                    ?: ExtractorStage.CLEANUP
                val errorText = json.optString("error").takeIf { it.isNotBlank() && it != "null" }
                if (errorText != null) {
                    val err = ExtractorJobState.Error(errorText, json.optString("message", errorText))
                    _jobState.value = err
                    return@withContext err
                }
                val done = ExtractorJobState.Completed(
                    urlKind = kind,
                    outputPath = json.optString("output_dir"),
                    message = json.optString("message", "Completed ${stage.label}")
                )
                _jobState.value = done
                done
            }
        }.getOrElse { exc ->
            val err = ExtractorJobState.Error(
                "NETWORK_ERROR",
                "Could not reach yt-music-extractor bridge: ${exc.message ?: exc::class.simpleName}"
            )
            _jobState.value = err
            err
        }
    }
}
