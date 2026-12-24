package com.example.browser

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext

data class DownloadSpeedMetrics(
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val speedBytesPerSec: Long = 0L,
    val activeThreads: Int = 1,
    val percent: Int = 0
) {
    fun formattedSpeed(): String {
        val mb = speedBytesPerSec / (1024.0 * 1024.0)
        val kb = speedBytesPerSec / 1024.0
        return when {
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB/s", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB/s", kb)
            else -> "Starting…"
        }
    }
}

/**
 * 1DM-style segmented multi-threaded HTTP/HTTPS downloader built on OkHttp.
 * Splits range-capable files across configurable concurrent byte-range workers (4/8/16),
 * reports live aggregate throughput & thread count, retries failed segments,
 * and publishes the merged output safely into Downloads/Gala Player.
 */
class MultiThreadDownloader(private val context: Context) {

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
        private const val MIN_SEGMENT_TOTAL_BYTES = 512L * 1024L // 512 KB threshold for multi-threading
        private const val BUFFER_SIZE = 32 * 1024
        private const val MAX_SEGMENT_RETRIES = 3
        private const val PROGRESS_EMIT_INTERVAL_MS = 220L
    }

    fun cancel(taskId: String) {
        cancelFlags[taskId]?.set(true)
    }

    suspend fun probeContentLength(url: String, headers: Map<String, String>): Long = withContext(Dispatchers.IO) {
        if (!BrowserSecurityHelper.isSafeHttpUrl(url)) return@withContext -1L
        probeServer(url, headers).contentLength
    }

    suspend fun download(
        taskId: String,
        url: String,
        fileName: String,
        mimeType: String,
        headers: Map<String, String>,
        threadCount: Int,
        onProgress: (DownloadSpeedMetrics) -> Unit
    ): Result<DownloadedMediaResult> = withContext(Dispatchers.IO) {
        if (!BrowserSecurityHelper.isSafeHttpUrl(url)) {
            return@withContext Result.failure(IllegalArgumentException("Only http/https links can be downloaded."))
        }

        val clampedThreads = threadCount.coerceIn(1, 16)
        val cancelled = AtomicBoolean(false)
        cancelFlags[taskId] = cancelled

        val safeTaskId = taskId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val tempDir = File(context.cacheDir, "gala_mt_dl/$safeTaskId")
        if (tempDir.exists()) tempDir.deleteRecursively()
        tempDir.mkdirs()

        try {
            val safeName = BrowserSecurityHelper.sanitizeFileName(fileName, url, mimeType = mimeType)
            val probe = probeServer(url, headers)
            val totalBytes = probe.contentLength
            val useMultiThread = probe.supportsRanges && totalBytes >= MIN_SEGMENT_TOTAL_BYTES && clampedThreads > 1
            val effectiveThreads = if (useMultiThread) {
                clampedThreads.coerceAtMost((totalBytes / (256L * 1024L)).toInt().coerceAtLeast(2))
            } else {
                1
            }

            val totalDownloaded = AtomicLong(0L)
            val lastEmitTime = AtomicLong(System.currentTimeMillis())
            val lastEmitBytes = AtomicLong(0L)

            fun emitIfDue(force: Boolean = false) {
                val now = System.currentTimeMillis()
                val prevTime = lastEmitTime.get()
                if (!force && now - prevTime < PROGRESS_EMIT_INTERVAL_MS) return
                if (!force && !lastEmitTime.compareAndSet(prevTime, now)) return
                val curBytes = totalDownloaded.get()
                val dtSec = ((now - prevTime).coerceAtLeast(1L)) / 1000.0
                val deltaBytes = (curBytes - lastEmitBytes.getAndSet(curBytes)).coerceAtLeast(0L)
                val speed = if (force && dtSec < 0.05) 0L else (deltaBytes / dtSec).toLong()
                val pct = if (totalBytes > 0L) ((curBytes * 100L) / totalBytes).toInt().coerceIn(0, 100) else 0
                onProgress(
                    DownloadSpeedMetrics(
                        bytesDownloaded = curBytes,
                        totalBytes = totalBytes,
                        speedBytesPerSec = speed,
                        activeThreads = effectiveThreads,
                        percent = pct
                    )
                )
            }

            val finalTempFile = File(tempDir, "merged_$safeName")

            if (useMultiThread) {
                val chunkSize = totalBytes / effectiveThreads
                val partFiles = List(effectiveThreads) { idx ->
                    val start = idx * chunkSize
                    val end = if (idx == effectiveThreads - 1) totalBytes - 1 else (start + chunkSize - 1)
                    Triple(idx, start..end, File(tempDir, "part_$idx.tmp"))
                }

                coroutineScope {
                    partFiles.map { (_, range, partFile) ->
                        async(Dispatchers.IO) {
                            downloadSegmentWithRetry(
                                url = url,
                                headers = headers,
                                range = range,
                                targetFile = partFile,
                                cancelled = cancelled,
                                onBytes = { delta ->
                                    totalDownloaded.addAndGet(delta)
                                    emitIfDue(false)
                                }
                            )
                        }
                    }.awaitAll()
                }

                if (cancelled.get()) throw CancellationException("Download cancelled")

                // Merge segments sequentially into single output file
                FileOutputStream(finalTempFile).use { out ->
                    val buf = ByteArray(BUFFER_SIZE)
                    for ((_, _, partFile) in partFiles) {
                        FileInputStream(partFile).use { input ->
                            while (true) {
                                if (cancelled.get()) throw CancellationException("Download cancelled")
                                val read = input.read(buf)
                                if (read <= 0) break
                                out.write(buf, 0, read)
                            }
                        }
                    }
                }
            } else {
                downloadSingleStream(
                    url = url,
                    headers = headers,
                    targetFile = finalTempFile,
                    cancelled = cancelled,
                    onBytes = { delta ->
                        totalDownloaded.addAndGet(delta)
                        emitIfDue(false)
                    }
                )
            }

            if (cancelled.get()) throw CancellationException("Download cancelled")

            val resolvedMime = mimeType.ifBlank { probe.mimeType.ifBlank { "application/octet-stream" } }
            val publishedUri = publishToGalaDownloads(finalTempFile, safeName, resolvedMime)
            val finalSize = finalTempFile.length().coerceAtLeast(totalDownloaded.get())

            onProgress(
                DownloadSpeedMetrics(
                    bytesDownloaded = finalSize,
                    totalBytes = finalSize,
                    speedBytesPerSec = 0L,
                    activeThreads = effectiveThreads,
                    percent = 100
                )
            )

            Result.success(
                DownloadedMediaResult(
                    fileName = safeName,
                    mimeType = resolvedMime,
                    localUri = publishedUri.toString(),
                    sizeBytes = finalSize
                )
            )
        } catch (ce: CancellationException) {
            Result.failure(ce)
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            cancelFlags.remove(taskId)
            runCatching { tempDir.deleteRecursively() }
        }
    }

    private data class ProbeResult(
        val contentLength: Long,
        val supportsRanges: Boolean,
        val mimeType: String
    )

    private fun probeServer(url: String, headers: Map<String, String>): ProbeResult {
        // First try HEAD
        runCatching {
            val headReq = Request.Builder().url(url).head().apply {
                addSanitizedHeaders(this, headers)
            }.build()
            client.newCall(headReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    val acceptRanges = resp.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
                    val mime = resp.header("Content-Type")?.substringBefore(';')?.trim().orEmpty()
                    if (len > 0L) {
                        return ProbeResult(len, acceptRanges, mime)
                    }
                }
            }
        }
        // Fallback: tiny 1-byte Range GET probe
        return runCatching {
            val rangeReq = Request.Builder().url(url).get().apply {
                addSanitizedHeaders(this, headers)
                header("Range", "bytes=0-0")
            }.build()
            client.newCall(rangeReq).execute().use { resp ->
                val mime = resp.header("Content-Type")?.substringBefore(';')?.trim().orEmpty()
                if (resp.code == 206) {
                    val contentRange = resp.header("Content-Range").orEmpty() // bytes 0-0/12345
                    val total = contentRange.substringAfterLast('/', "").toLongOrNull() ?: -1L
                    ProbeResult(total, total > 0L, mime)
                } else {
                    val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    ProbeResult(len, false, mime)
                }
            }
        }.getOrDefault(ProbeResult(-1L, false, ""))
    }

    private suspend fun downloadSegmentWithRetry(
        url: String,
        headers: Map<String, String>,
        range: LongRange,
        targetFile: File,
        cancelled: AtomicBoolean,
        onBytes: (Long) -> Unit
    ) {
        var attempt = 0
        var lastError: Throwable? = null
        while (attempt < MAX_SEGMENT_RETRIES) {
            coroutineContext.ensureActive()
            if (cancelled.get()) throw CancellationException("Cancelled")
            val existing = if (targetFile.exists()) targetFile.length() else 0L
            val currentStart = range.first + existing
            if (currentStart > range.last) return

            try {
                val req = Request.Builder().url(url).get().apply {
                    addSanitizedHeaders(this, headers)
                    header("Range", "bytes=$currentStart-${range.last}")
                }.build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 206) {
                        error("HTTP ${resp.code}")
                    }
                    val body = resp.body ?: error("Empty segment body")
                    FileOutputStream(targetFile, existing > 0L).use { out ->
                        body.byteStream().use { input ->
                            val buf = ByteArray(BUFFER_SIZE)
                            while (true) {
                                if (cancelled.get()) throw CancellationException("Cancelled")
                                val read = input.read(buf)
                                if (read <= 0) break
                                out.write(buf, 0, read)
                                onBytes(read.toLong())
                            }
                        }
                    }
                }
                return
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                lastError = t
                attempt++
            }
        }
        throw lastError ?: IllegalStateException("Segment download failed")
    }

    private suspend fun downloadSingleStream(
        url: String,
        headers: Map<String, String>,
        targetFile: File,
        cancelled: AtomicBoolean,
        onBytes: (Long) -> Unit
    ) {
        coroutineContext.ensureActive()
        val req = Request.Builder().url(url).get().apply {
            addSanitizedHeaders(this, headers)
        }.build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val body = resp.body ?: error("Empty body")
            FileOutputStream(targetFile).use { out ->
                body.byteStream().use { input ->
                    val buf = ByteArray(BUFFER_SIZE)
                    while (true) {
                        if (cancelled.get()) throw CancellationException("Cancelled")
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        onBytes(read.toLong())
                    }
                }
            }
        }
    }

    private fun addSanitizedHeaders(builder: Request.Builder, headers: Map<String, String>) {
        headers.forEach { (key, value) ->
            val safeKey = key.replace(Regex("[\\r\\n:]"), "").trim()
            val safeVal = value.replace(Regex("[\\r\\n]"), " ").trim()
            if (safeKey.isNotEmpty() && safeVal.isNotEmpty() && !safeKey.equals("Range", ignoreCase = true)) {
                builder.header(safeKey, safeVal)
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
                ?: error("Could not create destination in Downloads/$subfolder")
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input -> input.copyTo(out) }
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
