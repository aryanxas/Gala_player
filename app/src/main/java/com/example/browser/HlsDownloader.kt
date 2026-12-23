package com.example.browser

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URI
import java.nio.ByteBuffer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.coroutines.coroutineContext

data class HlsQualityOption(
    val label: String,
    val resolution: String,
    val bandwidth: Long,
    val url: String
)

data class HlsSegmentKey(
    val method: String,
    val keyUri: String?,
    val ivBytes: ByteArray?
)

sealed class HlsPlaylistParseResult {
    data class Master(val variants: List<HlsQualityOption>) : HlsPlaylistParseResult()
    data class Media(
        val segments: List<String>,
        val key: HlsSegmentKey? = null
    ) : HlsPlaylistParseResult()
    data class Error(val message: String) : HlsPlaylistParseResult()
}

/**
 * OkHttp-based HLS (.m3u8) playlist parser, sequential .ts segment downloader,
 * MediaExtractor + MediaMuxer MP4 remuxer, and download/merge progress notifier.
 */
class HlsDownloader(private val context: Context) {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val cancelFlags = ConcurrentHashMap<String, AtomicBoolean>()

    companion object {
        private const val CHANNEL_ID = "gala_hls_downloads"
        private const val CHANNEL_NAME = "HLS Video Downloads"
        private const val BUFFER_SIZE = 32 * 1024
        private const val MUX_BUFFER_BYTES = 1024 * 1024 // 1 MB sample buffer
        private const val MAX_RETRIES = 3
    }

    fun cancel(taskId: String) {
        cancelFlags[taskId]?.set(true)
    }

    suspend fun fetchAndParsePlaylist(
        playlistUrl: String,
        headers: Map<String, String>
    ): HlsPlaylistParseResult = withContext(Dispatchers.IO) {
        if (!BrowserSecurityHelper.isSafeHttpUrl(playlistUrl)) {
            return@withContext HlsPlaylistParseResult.Error("Invalid HLS playlist URL.")
        }
        try {
            val text = fetchText(playlistUrl, headers)
            parseM3u8(playlistUrl, text)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            HlsPlaylistParseResult.Error(
                t.localizedMessage?.take(120)?.takeIf { it.isNotBlank() }
                    ?: "Failed to fetch .m3u8 playlist."
            )
        }
    }

    fun parseM3u8(baseUrl: String, manifestText: String): HlsPlaylistParseResult {
        val lines = manifestText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()

        if (lines.none { it.startsWith("#EXTM3U", ignoreCase = true) }) {
            return HlsPlaylistParseResult.Error("Not a valid #EXTM3U playlist.")
        }

        // 1. Check for Master playlist (#EXT-X-STREAM-INF)
        val hasMasterVariants = lines.any { it.startsWith("#EXT-X-STREAM-INF", ignoreCase = true) }
        if (hasMasterVariants) {
            val variants = mutableListOf<HlsQualityOption>()
            var i = 0
            while (i < lines.size) {
                val line = lines[i]
                if (line.startsWith("#EXT-X-STREAM-INF", ignoreCase = true)) {
                    val attrs = line.substringAfter(':', "")
                    val resMatch = Regex("""RESOLUTION\s*=\s*(\d+x\d+)""", RegexOption.IGNORE_CASE).find(attrs)
                    val bwMatch = Regex("""BANDWIDTH\s*=\s*(\d+)""", RegexOption.IGNORE_CASE).find(attrs)
                    val nameMatch = Regex("""NAME\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE).find(attrs)

                    val rawRes = resMatch?.groupValues?.get(1).orEmpty()
                    val height = rawRes.substringAfter('x', "").toIntOrNull() ?: 0
                    val bandwidth = bwMatch?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                    val shortRes = when {
                        height > 0 -> "${height}p"
                        nameMatch != null -> nameMatch.groupValues[1]
                        bandwidth > 0L -> formatBandwidth(bandwidth)
                        else -> "Stream"
                    }
                    val detailLabel = buildString {
                        append(shortRes)
                        if (rawRes.isNotBlank() && height > 0) append(" ($rawRes)")
                        if (bandwidth > 0L) append(" · ${formatBandwidth(bandwidth)}")
                    }

                    // Next non-comment line is the variant playlist URL
                    var nextIdx = i + 1
                    while (nextIdx < lines.size && lines[nextIdx].startsWith("#")) {
                        nextIdx++
                    }
                    if (nextIdx < lines.size) {
                        val resolved = resolveUrl(baseUrl, lines[nextIdx])
                        if (resolved != null && BrowserSecurityHelper.isSafeHttpUrl(resolved)) {
                            variants.add(
                                HlsQualityOption(
                                    label = detailLabel,
                                    resolution = shortRes,
                                    bandwidth = bandwidth,
                                    url = resolved
                                )
                            )
                        }
                        i = nextIdx
                    }
                }
                i++
            }
            val sorted = variants
                .distinctBy { it.url }
                .sortedWith(compareByDescending<HlsQualityOption> { it.bandwidth }.thenByDescending { it.resolution })

            return if (sorted.isNotEmpty()) {
                HlsPlaylistParseResult.Master(sorted)
            } else {
                HlsPlaylistParseResult.Error("No playable quality streams found in master playlist.")
            }
        }

        // 2. Media playlist — collect sequential .ts segments (and optional AES-128 key info)
        var currentKey: HlsSegmentKey? = null
        val segments = mutableListOf<String>()
        for (line in lines) {
            if (line.startsWith("#EXT-X-KEY", ignoreCase = true)) {
                val attrs = line.substringAfter(':', "")
                val method = Regex("""METHOD\s*=\s*([A-Z0-9-]+)""", RegexOption.IGNORE_CASE)
                    .find(attrs)?.groupValues?.get(1)?.uppercase(Locale.US) ?: "NONE"
                val keyUriRaw = Regex("""URI\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
                    .find(attrs)?.groupValues?.get(1)
                val keyUri = keyUriRaw?.let { resolveUrl(baseUrl, it) }
                val ivRaw = Regex("""IV\s*=\s*0x([0-9a-fA-F]+)""", RegexOption.IGNORE_CASE)
                    .find(attrs)?.groupValues?.get(1)
                currentKey = HlsSegmentKey(
                    method = method,
                    keyUri = keyUri,
                    ivBytes = ivRaw?.let { parseHexIv(it) }
                )
            } else if (!line.startsWith("#")) {
                val resolved = resolveUrl(baseUrl, line)
                if (resolved != null && BrowserSecurityHelper.isSafeHttpUrl(resolved)) {
                    segments.add(resolved)
                }
            }
        }

        if (segments.isEmpty()) {
            return HlsPlaylistParseResult.Error("No video segments found in .m3u8 playlist.")
        }
        if (currentKey != null && currentKey.method != "NONE" && currentKey.method != "AES-128") {
            return HlsPlaylistParseResult.Error("Unsupported stream encryption (${currentKey.method}).")
        }

        return HlsPlaylistParseResult.Media(segments = segments, key = currentKey)
    }

    suspend fun downloadAndMergeToMp4(
        taskId: String,
        title: String,
        segments: List<String>,
        segmentKey: HlsSegmentKey?,
        headers: Map<String, String>,
        onProgress: (percent: Int, statusText: String) -> Unit
    ): Result<DownloadedMediaResult> = withContext(Dispatchers.IO) {
        if (segments.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Playlist contains no segments."))
        }

        ensureNotificationChannel()
        val notifId = taskId.hashCode() and 0x7FFFFFFF
        val cancelled = AtomicBoolean(false)
        cancelFlags[taskId] = cancelled

        val safeTaskId = taskId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val tempDir = File(context.cacheDir, "gala_hls_dl/$safeTaskId")
        if (tempDir.exists()) tempDir.deleteRecursively()
        tempDir.mkdirs()

        val baseTitle = BrowserSecurityHelper.sanitizeFileName(
            rawName = title.substringBeforeLast('.').take(70).ifBlank { "gala_video" },
            url = segments.first(),
            mimeType = "video/mp4"
        ).substringBeforeLast('.')
        val targetMp4Name = "$baseTitle.mp4"

        try {
            // Optional AES-128 key fetch
            val aesKeyBytes: ByteArray? = if (segmentKey?.method == "AES-128" && segmentKey.keyUri != null) {
                onProgress(1, "Fetching stream key…")
                postProgressNotification(notifId, targetMp4Name, "Fetching stream key…", 0, indeterminate = true)
                fetchBytes(segmentKey.keyUri, headers)
            } else null

            // 1. Download all .ts segments sequentially into temp cache folder
            val mergedTsFile = File(tempDir, "merged.ts")
            val total = segments.size
            var bytesWritten = 0L

            FileOutputStream(mergedTsFile).use { mergedOut ->
                segments.forEachIndexed { idx, segUrl ->
                    coroutineContext.ensureActive()
                    if (cancelled.get()) throw CancellationException("Download cancelled")

                    val rawBytes = fetchBytesWithRetry(segUrl, headers, cancelled)
                    val finalBytes = if (aesKeyBytes != null) {
                        val iv = segmentKey?.ivBytes ?: sequenceNumberIv(idx.toLong())
                        decryptAes128(rawBytes, aesKeyBytes, iv)
                    } else {
                        rawBytes
                    }
                    mergedOut.write(finalBytes)
                    bytesWritten += finalBytes.size

                    val pct = (((idx + 1).toFloat() / total) * 78f).toInt().coerceIn(1, 78)
                    val msg = "Downloading segment ${idx + 1} / $total"
                    onProgress(pct, msg)
                    if (idx == 0 || idx == total - 1 || (idx + 1) % 2 == 0) {
                        postProgressNotification(notifId, targetMp4Name, msg, pct, indeterminate = false)
                    }
                }
            }

            coroutineContext.ensureActive()
            if (cancelled.get()) throw CancellationException("Download cancelled")

            // 2. Merge / remux MPEG-TS into a single playable .mp4 via MediaExtractor + MediaMuxer
            onProgress(80, "Merging segments into MP4…")
            postProgressNotification(notifId, targetMp4Name, "Merging into MP4…", 82, indeterminate = false)

            val outputMp4 = File(tempDir, targetMp4Name)
            val muxedOk = runCatching {
                remuxTsToMp4(mergedTsFile, outputMp4) { muxFraction ->
                    val pct = (80 + (muxFraction * 19f).toInt()).coerceIn(80, 99)
                    onProgress(pct, "Merging into MP4… $pct%")
                    postProgressNotification(notifId, targetMp4Name, "Merging into MP4…", pct, indeterminate = false)
                }
            }.getOrDefault(false)

            val finalSource: File
            val finalFileName: String
            val finalMime: String
            if (muxedOk && outputMp4.exists() && outputMp4.length() > 0L) {
                finalSource = outputMp4
                finalFileName = targetMp4Name
                finalMime = "video/mp4"
            } else {
                // Safe fallback if the stream uses a codec MediaMuxer cannot wrap in MP4
                finalSource = mergedTsFile
                finalFileName = "$baseTitle.ts"
                finalMime = "video/mp2t"
            }

            val publishedUri = publishToGalaDownloads(finalSource, finalFileName, finalMime)
            onProgress(100, "Saved $finalFileName")
            postCompleteNotification(
                notifId = notifId,
                title = finalFileName,
                text = "Saved to Downloads/${BrowserSecurityHelper.DOWNLOAD_SUBFOLDER}"
            )

            Result.success(
                DownloadedMediaResult(
                    fileName = finalFileName,
                    mimeType = finalMime,
                    localUri = publishedUri.toString(),
                    sizeBytes = finalSource.length().coerceAtLeast(bytesWritten)
                )
            )
        } catch (ce: CancellationException) {
            cancelNotification(notifId)
            Result.failure(ce)
        } catch (t: Throwable) {
            val errMsg = t.localizedMessage?.take(100)?.takeIf { it.isNotBlank() } ?: "HLS download failed"
            postCompleteNotification(notifId, targetMp4Name, errMsg)
            Result.failure(t)
        } finally {
            cancelFlags.remove(taskId)
            runCatching { tempDir.deleteRecursively() }
        }
    }

    private fun remuxTsToMp4(
        tsFile: File,
        outputMp4: File,
        onMuxProgress: (Float) -> Unit
    ): Boolean {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            extractor.setDataSource(tsFile.absolutePath)
            val trackCount = extractor.trackCount
            if (trackCount <= 0) return false

            var videoTrackIndex = -1
            var audioTrackIndex = -1
            var maxDurationUs = 0L

            for (i in 0 until trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (format.containsKey(MediaFormat.KEY_DURATION)) {
                    maxDurationUs = maxOf(maxDurationUs, format.getLong(MediaFormat.KEY_DURATION))
                }
                if (videoTrackIndex == -1 && mime.startsWith("video/")) {
                    videoTrackIndex = i
                } else if (audioTrackIndex == -1 && mime.startsWith("audio/")) {
                    audioTrackIndex = i
                }
            }

            if (videoTrackIndex == -1 && audioTrackIndex == -1) return false

            muxer = MediaMuxer(outputMp4.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxTrackMap = mutableMapOf<Int, Int>()
            var maxBufferSize = MUX_BUFFER_BYTES

            if (videoTrackIndex != -1) {
                val fmt = extractor.getTrackFormat(videoTrackIndex)
                muxTrackMap[videoTrackIndex] = muxer.addTrack(fmt)
                extractor.selectTrack(videoTrackIndex)
                if (fmt.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    maxBufferSize = maxOf(maxBufferSize, fmt.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                }
            }
            if (audioTrackIndex != -1) {
                val fmt = extractor.getTrackFormat(audioTrackIndex)
                muxTrackMap[audioTrackIndex] = muxer.addTrack(fmt)
                extractor.selectTrack(audioTrackIndex)
                if (fmt.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    maxBufferSize = maxOf(maxBufferSize, fmt.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                }
            }

            muxer.start()

            val buffer = ByteBuffer.allocate(maxBufferSize.coerceAtMost(4 * 1024 * 1024))
            val bufferInfo = MediaCodec.BufferInfo()
            val lastPtsByTrack = mutableMapOf<Int, Long>()
            var lastProgressEmitMs = 0L
            var sampleCount = 0

            while (true) {
                val trackIdx = extractor.sampleTrackIndex
                if (trackIdx < 0) break
                val dstTrack = muxTrackMap[trackIdx]
                if (dstTrack != null) {
                    buffer.clear()
                    val sampleSize = extractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) break

                    val rawPts = extractor.sampleTime.coerceAtLeast(0L)
                    val prevPts = lastPtsByTrack[trackIdx] ?: -1L
                    val monotonicPts = if (rawPts <= prevPts) prevPts + 1L else rawPts
                    lastPtsByTrack[trackIdx] = monotonicPts

                    val extractorFlags = extractor.sampleFlags
                    var codecFlags = 0
                    if ((extractorFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        codecFlags = codecFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
                    }

                    bufferInfo.offset = 0
                    bufferInfo.size = sampleSize
                    bufferInfo.presentationTimeUs = monotonicPts
                    bufferInfo.flags = codecFlags

                    muxer.writeSampleData(dstTrack, buffer, bufferInfo)
                    sampleCount++

                    if (maxDurationUs > 0L) {
                        val now = System.currentTimeMillis()
                        if (now - lastProgressEmitMs >= 300L) {
                            lastProgressEmitMs = now
                            onMuxProgress((monotonicPts.toFloat() / maxDurationUs.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
                extractor.advance()
            }

            onMuxProgress(1f)
            sampleCount > 0
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun fetchText(url: String, headers: Map<String, String>): String {
        val req = Request.Builder().url(url).get().apply {
            addSanitizedHeaders(this, headers)
        }.build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} fetching playlist")
            return resp.body?.string() ?: error("Empty playlist response")
        }
    }

    private suspend fun fetchBytesWithRetry(
        url: String,
        headers: Map<String, String>,
        cancelled: AtomicBoolean
    ): ByteArray {
        var attempt = 0
        var lastError: Throwable? = null
        while (attempt < MAX_RETRIES) {
            coroutineContext.ensureActive()
            if (cancelled.get()) throw CancellationException("Download cancelled")
            try {
                return fetchBytes(url, headers)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                lastError = t
                attempt++
            }
        }
        throw lastError ?: IllegalStateException("Segment download failed")
    }

    private fun fetchBytes(url: String, headers: Map<String, String>): ByteArray {
        val req = Request.Builder().url(url).get().apply {
            addSanitizedHeaders(this, headers)
        }.build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} downloading segment")
            val body = resp.body ?: error("Empty segment body")
            return body.bytes()
        }
    }

    private fun addSanitizedHeaders(builder: Request.Builder, headers: Map<String, String>) {
        headers.forEach { (key, value) ->
            val safeKey = key.replace(Regex("[\\r\\n:]"), "").trim()
            val safeVal = value.replace(Regex("[\\r\\n]"), " ").trim()
            if (safeKey.isNotEmpty() && safeVal.isNotEmpty()) {
                builder.header(safeKey, safeVal)
            }
        }
    }

    private fun resolveUrl(baseUrl: String, ref: String): String? {
        return runCatching { URI(baseUrl).resolve(ref.trim()).toString() }.getOrNull()
    }

    private fun formatBandwidth(bps: Long): String {
        val mbps = bps / 1_000_000.0
        val kbps = bps / 1_000.0
        return when {
            mbps >= 1.0 -> String.format(Locale.US, "%.1f Mbps", mbps)
            else -> String.format(Locale.US, "%.0f Kbps", kbps)
        }
    }

    private fun parseHexIv(hex: String): ByteArray {
        val padded = hex.padStart(32, '0').takeLast(32)
        return ByteArray(16) { i ->
            padded.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    private fun sequenceNumberIv(seq: Long): ByteArray {
        val iv = ByteArray(16)
        var n = seq
        for (i in 15 downTo 8) {
            iv[i] = (n and 0xFFL).toByte()
            n = n ushr 8
        }
        return iv
    }

    private fun decryptAes128(data: ByteArray, key: ByteArray, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return cipher.doFinal(data)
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
                ?: error("Could not create destination in Downloads/$subfolder")
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input -> input.copyTo(out, BUFFER_SIZE) }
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

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        CHANNEL_NAME,
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Shows progress while downloading and merging HLS video streams"
                    }
                )
            }
        }
    }

    private fun canPostNotifications(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun postProgressNotification(
        notifId: Int,
        title: String,
        text: String,
        percent: Int,
        indeterminate: Boolean
    ) {
        if (!canPostNotifications()) return
        runCatching {
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(text)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setProgress(100, percent.coerceIn(0, 100), indeterminate)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
            NotificationManagerCompat.from(context).notify(notifId, notif)
        }
    }

    private fun postCompleteNotification(notifId: Int, title: String, text: String) {
        if (!canPostNotifications()) return
        runCatching {
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .setOngoing(false)
                .setProgress(0, 0, false)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
            NotificationManagerCompat.from(context).notify(notifId, notif)
        }
    }

    private fun cancelNotification(notifId: Int) {
        runCatching { NotificationManagerCompat.from(context).cancel(notifId) }
    }
}
