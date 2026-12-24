package com.example.browser

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.util.Locale

data class DownloadedMediaResult(
    val fileName: String,
    val mimeType: String,
    val localUri: String,
    val sizeBytes: Long
)

class YoutubeDlDownloadManager(private val context: Context) {

    private val initMutex = Mutex()

    @Volatile
    private var initialized = false

    private suspend fun ensureInitialized(): Result<Unit> = withContext(Dispatchers.IO) {
        if (initialized) return@withContext Result.success(Unit)
        initMutex.withLock {
            if (initialized) return@withLock Result.success(Unit)
            runCatching {
                // Uses strictly bundled native binaries inside the signed APK (no remote self-update)
                YoutubeDL.getInstance().init(context)
                initialized = true
            }
        }
    }

    /**
     * Extracts available video/audio formats for a supported page URL (e.g. YouTube/Instagram)
     * on Dispatchers.IO using youtubedl-android with captured browser headers.
     */
    suspend fun extractPageFormats(
        pageUrl: String,
        headers: Map<String, String>
    ): Result<List<SniffedVideo>> = withContext(Dispatchers.IO) {
        if (!BrowserSecurityHelper.isSafeHttpUrl(pageUrl)) {
            return@withContext Result.failure(IllegalArgumentException("Only http/https URLs are supported."))
        }
        val initRes = ensureInitialized()
        if (initRes.isFailure) {
            return@withContext Result.failure(
                initRes.exceptionOrNull() ?: IllegalStateException("Media extractor unavailable.")
            )
        }

        runCatching {
            val request = YoutubeDLRequest(pageUrl).apply {
                addOption("--no-playlist")
                applySanitizedHeaders(this, headers)
            }
            val info = YoutubeDL.getInstance().getInfo(request)
            val pageTitle = info.title?.take(60)?.trim().orEmpty().ifBlank { "Extracted Media" }
            val referer = headers["Referer"] ?: pageUrl
            val origin = headers["Origin"]
            val ua = headers["User-Agent"]
            val cookie = headers["Cookie"]

            val formats = info.formats.orEmpty()
                .filter { fmt ->
                    val ext = fmt.ext?.lowercase(Locale.US).orEmpty()
                    !fmt.formatId.isNullOrBlank() && ext in setOf("mp4", "webm", "m4a", "mp3", "opus")
                }
                .sortedWith(
                    compareByDescending<com.yausername.youtubedl_android.mapper.VideoFormat> {
                        val hasV = !it.vcodec.isNullOrBlank() && it.vcodec != "none"
                        val hasA = !it.acodec.isNullOrBlank() && it.acodec != "none"
                        hasV && hasA
                    }
                        .thenByDescending { it.height }
                        .thenByDescending { it.fileSize }
                )
                .distinctBy { "${it.ext}_${it.height}_${it.vcodec == "none"}_${it.acodec == "none"}" }
                .take(8)
                .map { fmt ->
                    val ext = fmt.ext?.lowercase(Locale.US) ?: "mp4"
                    val hasVideo = !fmt.vcodec.isNullOrBlank() && fmt.vcodec != "none" && ext !in setOf("m4a", "mp3", "opus")
                    val hasAudio = !fmt.acodec.isNullOrBlank() && fmt.acodec != "none"
                    val isAudio = !hasVideo || ext in setOf("m4a", "mp3", "opus")
                    val streamKind = when {
                        isAudio -> "Audio only"
                        hasVideo && hasAudio -> "Audio + Video"
                        hasVideo && !hasAudio -> "Video only"
                        else -> "Audio + Video"
                    }
                    val resLabel = if (isAudio) {
                        val abr = fmt.abr
                        if (abr > 0) "Audio · ${abr}k" else "Audio only"
                    } else {
                        if (fmt.height > 0) "${fmt.height}p" else fmt.formatNote?.take(16).orEmpty().ifBlank { "Video" }
                    }
                    val estimatedSizeBytes = computeFormatSizeBytes(fmt, info.duration.toLong())
                    val directUrl = fmt.url?.takeIf { BrowserSecurityHelper.isSafeHttpUrl(it) }
                    SniffedVideo(
                        id = "ytdl_${pageUrl.hashCode()}_${fmt.formatId}",
                        url = pageUrl,
                        title = pageTitle,
                        extension = ext,
                        mimeHint = if (isAudio) "audio/$ext" else "video/$ext",
                        source = SniffSource.EXTRACTED,
                        referer = referer,
                        origin = origin,
                        userAgent = ua,
                        cookie = cookie,
                        formatId = fmt.formatId,
                        resolution = resLabel,
                        fileSizeBytes = estimatedSizeBytes,
                        isAudioOnly = isAudio,
                        streamKindLabel = streamKind,
                        streamUrl = directUrl
                    )
                }

            if (formats.isNotEmpty()) {
                formats
            } else {
                val fallbackSize = info.fileSize.takeIf { it > 0L } ?: -1L
                val directUrl = info.url?.takeIf { BrowserSecurityHelper.isSafeHttpUrl(it) }
                // Always provide at least a best-available entry if extraction succeeded with metadata
                listOf(
                    SniffedVideo(
                        id = "ytdl_best_${pageUrl.hashCode()}",
                        url = pageUrl,
                        title = pageTitle,
                        extension = "mp4",
                        mimeHint = "video/mp4",
                        source = SniffSource.EXTRACTED,
                        referer = referer,
                        origin = origin,
                        userAgent = ua,
                        cookie = cookie,
                        formatId = "best",
                        resolution = "Best available",
                        fileSizeBytes = fallbackSize,
                        isAudioOnly = false,
                        streamKindLabel = "Audio + Video",
                        streamUrl = directUrl
                    )
                )
            }
        }
    }

    /**
     * Resolves a direct HTTP/HTTPS playable URL for online preview/streaming of an extracted item.
     */
    suspend fun resolvePlayableStreamUrl(video: SniffedVideo): Result<String> = withContext(Dispatchers.IO) {
        video.streamUrl?.takeIf { BrowserSecurityHelper.isSafeHttpUrl(it) }?.let {
            return@withContext Result.success(it)
        }
        if (video.source != SniffSource.EXTRACTED && BrowserSecurityHelper.isSafeHttpUrl(video.url)) {
            return@withContext Result.success(video.url)
        }
        val initRes = ensureInitialized()
        if (initRes.isFailure) {
            return@withContext Result.failure(
                initRes.exceptionOrNull() ?: IllegalStateException("Media extractor unavailable.")
            )
        }
        runCatching {
            val headers = buildMap {
                video.referer?.takeIf { it.isNotBlank() }?.let { put("Referer", it) }
                video.origin?.takeIf { it.isNotBlank() }?.let { put("Origin", it) }
                video.userAgent?.takeIf { it.isNotBlank() }?.let { put("User-Agent", it) }
                video.cookie?.takeIf { it.isNotBlank() }?.let { put("Cookie", it) }
            }
            val request = YoutubeDLRequest(video.url).apply {
                addOption("--no-playlist")
                if (!video.formatId.isNullOrBlank()) {
                    addOption("-f", video.formatId)
                } else if (video.isAudioOnly) {
                    addOption("-f", "bestaudio/best")
                } else {
                    addOption("-f", "best[ext=mp4]/best")
                }
                applySanitizedHeaders(this, headers)
            }
            val info = YoutubeDL.getInstance().getInfo(request)
            val resolved = info.url?.takeIf { BrowserSecurityHelper.isSafeHttpUrl(it) }
                ?: info.formats.orEmpty()
                    .firstOrNull { it.formatId == video.formatId && BrowserSecurityHelper.isSafeHttpUrl(it.url) }?.url
                ?: info.formats.orEmpty()
                    .firstOrNull { BrowserSecurityHelper.isSafeHttpUrl(it.url) }?.url
                ?: error("No playable direct stream URL returned.")
            resolved
        }
    }

    private fun computeFormatSizeBytes(
        fmt: com.yausername.youtubedl_android.mapper.VideoFormat,
        durationSeconds: Long
    ): Long {
        if (fmt.fileSize > 0L) return fmt.fileSize
        if (fmt.fileSizeApproximate > 0L) return fmt.fileSizeApproximate
        if (durationSeconds > 0L) {
            val kbps: Double = when {
                fmt.tbr.toDouble() > 0.0 -> fmt.tbr.toDouble()
                fmt.abr.toDouble() > 0.0 -> fmt.abr.toDouble()
                else -> 0.0
            }
            if (kbps > 0.0) {
                return ((kbps * 1000.0 / 8.0) * durationSeconds).toLong().coerceAtLeast(-1L)
            }
        }
        return -1L
    }

    /**
     * Downloads a sniffed or extracted item with its captured headers using YoutubeDLRequest on
     * Dispatchers.IO and publishes the output cleanly into Downloads/Gala Player.
     */
    suspend fun downloadMedia(
        video: SniffedVideo,
        processId: String,
        concurrentFragments: Int = 8,
        onProgress: (percent: Int) -> Unit
    ): Result<DownloadedMediaResult> = withContext(Dispatchers.IO) {
        if (!BrowserSecurityHelper.isSafeHttpUrl(video.url)) {
            return@withContext Result.failure(IllegalArgumentException("Only http/https URLs can be downloaded."))
        }
        val initRes = ensureInitialized()
        if (initRes.isFailure) {
            return@withContext Result.failure(
                initRes.exceptionOrNull() ?: IllegalStateException("Downloader engine unavailable.")
            )
        }

        val tempDir = File(context.cacheDir, "ytdl_tmp/${processId.replace(Regex("[^A-Za-z0-9_-]"), "_")}")
        if (tempDir.exists()) tempDir.deleteRecursively()
        tempDir.mkdirs()

        try {
            val safeBaseName = BrowserSecurityHelper.sanitizeFileName(
                rawName = video.title.substringBeforeLast('.').take(70),
                url = video.url
            ).substringBeforeLast('.')

            val headers = buildMap {
                video.referer?.let { put("Referer", it) }
                video.origin?.let { put("Origin", it) }
                video.userAgent?.let { put("User-Agent", it) }
                video.cookie?.let { put("Cookie", it) }
            }

            val safeFragments = concurrentFragments.coerceIn(1, 16)
            val request = YoutubeDLRequest(video.url).apply {
                addOption("--no-mtime")
                addOption("--no-playlist")
                addOption("--restrict-filenames")
                addOption("--concurrent-fragments", safeFragments.toString())
                if (!video.formatId.isNullOrBlank()) {
                    addOption("-f", video.formatId)
                } else if (video.isAudioOnly) {
                    addOption("-f", "bestaudio/best")
                } else {
                    addOption("-f", "best[ext=mp4]/best")
                }
                addOption("-o", File(tempDir, "${safeBaseName}_%(id)s.%(ext)s").absolutePath)
                applySanitizedHeaders(this, headers)
            }

            YoutubeDL.getInstance().execute(request, processId) { progress, _, _ ->
                if (progress >= 0f) {
                    onProgress(progress.toInt().coerceIn(0, 99))
                }
            }

            val downloadedFile = tempDir.listFiles()
                ?.filter { it.isFile && it.length() > 0L && !it.name.endsWith(".part") }
                ?.maxByOrNull { it.length() }
                ?: error("Download completed but no output file was produced.")

            val finalName = BrowserSecurityHelper.sanitizeFileName(
                rawName = downloadedFile.name,
                url = video.url,
                mimeType = video.mimeHint
            )
            val ext = finalName.substringAfterLast('.', video.extension).lowercase(Locale.US)
            val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?: video.mimeHint.ifBlank { "application/octet-stream" }

            val publishedUri = publishToGalaDownloads(downloadedFile, finalName, mimeType)
            onProgress(100)

            Result.success(
                DownloadedMediaResult(
                    fileName = finalName,
                    mimeType = mimeType,
                    localUri = publishedUri.toString(),
                    sizeBytes = downloadedFile.length()
                )
            )
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            runCatching { tempDir.deleteRecursively() }
        }
    }

    fun cancelDownload(processId: String) {
        runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
    }

    private fun applySanitizedHeaders(request: YoutubeDLRequest, headers: Map<String, String>) {
        headers.forEach { (key, value) ->
            val safeKey = key.replace(Regex("[\\r\\n:]"), "").trim()
            val safeVal = value.replace(Regex("[\\r\\n]"), " ").trim()
            if (safeKey.isNotEmpty() && safeVal.isNotEmpty()) {
                request.addOption("--add-header", "$safeKey:$safeVal")
            }
        }
    }

    private fun publishToGalaDownloads(sourceFile: File, fileName: String, mimeType: String): Uri {
        val subfolder = BrowserSecurityHelper.DOWNLOAD_SUBFOLDER
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$subfolder")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create destination file in Downloads/$subfolder")
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            } ?: error("Could not write to Downloads/$subfolder")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } else {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                subfolder
            )
            if (!dir.exists()) dir.mkdirs()
            val dest = File(dir, fileName)
            sourceFile.copyTo(dest, overwrite = true)
            Uri.fromFile(dest)
        }
    }
}
