package com.example.browser

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.data.local.BrowserDao
import com.example.data.local.BrowserDownloadEntity
import com.example.share.DownloadTelemetryPolicy
import com.example.share.GalaNotificationRoutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicLongArray
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.coroutineContext
import kotlin.math.ceil
import kotlin.math.min

/**
 * Byte-range slice for parallel HTTP Range downloads.
 * [startOffset] and [endOffset] are both inclusive.
 */
data class ChunkState(
    val index: Int,
    val startOffset: Long,
    val endOffset: Long,
    val downloaded: Long = 0L
) {
    val length: Long get() = (endOffset - startOffset + 1L).coerceAtLeast(0L)
    val nextOffset: Long get() = startOffset + downloaded.coerceAtLeast(0L)
    val isComplete: Boolean get() = downloaded >= length
}

/**
 * Throttled live snapshot emitted by [FastDownloadEngine.liveStates] for smooth UI rendering.
 */
data class LiveDownloadState(
    val dbId: Long,
    val status: String, // queued, running, paused, completed, failed, cancelled
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val etaSeconds: Long,
    val activeThreads: Int,
    val localPath: String = "",
    val contentUri: String = "",
    val errorMessage: String = ""
)

/**
 * Multi-threaded HTTP Range download engine for Gala's built-in browser.
 *
 * Key capabilities:
 * - Shared pooled [OkHttpClient] with `maxRequestsPerHost = 16` for true parallel chunking.
 * - HEAD probe with automatic `Range: bytes=0-0` GET fallback.
 * - Thread-safe positional writes via [FileChannel.write] into a single `.part` temp file.
 * - Atomic `.gala_dl_meta.json` sidecar persistence for true pause/resume without Room schema changes.
 * - Graceful single-stream fallback with 256 KB buffered I/O when servers don't support Range.
 * - Throttled [liveStates] (~200 ms) and DB writes (~500 ms) with EMA speed & ETA calculation.
 * - Clean export into public `Downloads/Gala Player` via `MediaStore.Downloads` (API 29+) or
 *   public/app-external Downloads fallback (API 24–28), plus permission-safe notifications.
 */
class FastDownloadEngine(
    private val context: Context,
    private val browserDao: BrowserDao
) {
    private val appContext = context.applicationContext
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val workDir: File by lazy {
        File(appContext.filesDir, WORK_DIR_NAME).apply { if (!exists()) mkdirs() }
    }

    private val _liveStates = MutableStateFlow<Map<Long, LiveDownloadState>>(emptyMap())
    val liveStates: StateFlow<Map<Long, LiveDownloadState>> = _liveStates.asStateFlow()

    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val pauseRequests = ConcurrentHashMap.newKeySet<Long>()
    private val cancelRequests = ConcurrentHashMap.newKeySet<Long>()
    private val records = ConcurrentHashMap<Long, BrowserDownloadEntity>()

    private data class ProbeResult(
        val totalBytes: Long,
        val acceptRanges: Boolean,
        val contentDisposition: String?,
        val mimeType: String?
    )

    internal data class DownloadSidecar(
        val dbId: Long,
        val url: String,
        val fileName: String,
        val mimeType: String,
        val subfolder: String,
        val userAgent: String?,
        val referer: String?,
        val cookies: String?,
        val totalBytes: Long,
        val acceptRanges: Boolean,
        val threadCount: Int,
        val partPath: String,
        val chunks: List<ChunkState>
    )

    private class NonRangeFallbackException : IOException("Server did not return 206 Partial Content")

    init {
        ensureNotificationChannel()
    }

    fun enqueue(
        url: String,
        suggestedFileName: String? = null,
        contentDisposition: String? = null,
        mimeType: String? = null,
        userAgent: String? = null,
        referer: String? = null,
        cookies: String? = null,
        contentLengthHint: Long = -1L,
        threadCount: Int = 8
    ) {
        val safeUrl = url.trim()
        if (!isValidHttpUrl(safeUrl)) return
        val safeThreads = threadCount.coerceIn(1, MAX_THREADS)
        val initialName = suggestedFileName
            ?.takeIf { it.isNotBlank() }
            ?.let { sanitizeFileName(it) }
            ?: guessFileName(safeUrl, contentDisposition, mimeType)

        engineScope.launch {
            try {
                val entity = BrowserDownloadEntity(
                    downloadManagerId = -1L,
                    fileName = initialName,
                    url = safeUrl,
                    mimeType = mimeType.orEmpty().trim(),
                    subfolder = DEFAULT_SUBFOLDER,
                    status = toDbStatus(STATUS_QUEUED),
                    bytesDownloaded = 0L,
                    totalBytes = contentLengthHint.takeIf { it > 0L } ?: -1L,
                    localUri = "",
                    createdAtMs = System.currentTimeMillis()
                )
                val dbId = browserDao.insertDownload(entity)
                val persisted = entity.copy(id = dbId)
                records[dbId] = persisted

                val initialSidecar = DownloadSidecar(
                    dbId = dbId,
                    url = safeUrl,
                    fileName = initialName,
                    mimeType = mimeType.orEmpty().trim(),
                    subfolder = DEFAULT_SUBFOLDER,
                    userAgent = userAgent?.takeIf { it.isNotBlank() },
                    referer = referer?.takeIf { it.isNotBlank() },
                    cookies = cookies?.takeIf { it.isNotBlank() },
                    totalBytes = contentLengthHint.takeIf { it > 0L } ?: -1L,
                    acceptRanges = false,
                    threadCount = safeThreads,
                    partPath = partFile(dbId).absolutePath,
                    chunks = emptyList()
                )
                writeSidecarAtomically(initialSidecar)
                emitState(
                    LiveDownloadState(
                        dbId = dbId,
                        status = STATUS_QUEUED,
                        bytesDownloaded = 0L,
                        totalBytes = initialSidecar.totalBytes,
                        speedBytesPerSec = 0L,
                        etaSeconds = -1L,
                        activeThreads = 0
                    )
                )
                launchDownloadJob(dbId, initialSidecar, safeThreads, forceReprobe = true)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // Storage/DB failure during enqueue should not crash the process.
            }
        }
    }

    fun pause(dbId: Long) {
        pauseRequests.add(dbId)
        cancelRequests.remove(dbId)
        activeJobs.remove(dbId)?.cancel()
        val prev = _liveStates.value[dbId]
        val pausedState = LiveDownloadState(
            dbId = dbId,
            status = STATUS_PAUSED,
            bytesDownloaded = prev?.bytesDownloaded ?: 0L,
            totalBytes = prev?.totalBytes ?: -1L,
            speedBytesPerSec = 0L,
            etaSeconds = -1L,
            activeThreads = 0,
            localPath = prev?.localPath.orEmpty(),
            contentUri = prev?.contentUri.orEmpty()
        )
        emitState(pausedState)
        engineScope.launch {
            runCatching {
                browserDao.updateDownloadStatus(
                    id = dbId,
                    status = toDbStatus(STATUS_PAUSED),
                    bytes = pausedState.bytesDownloaded,
                    total = pausedState.totalBytes,
                    localUri = ""
                )
            }
        }
    }

    fun resume(dbId: Long, threadCount: Int = 8) {
        if (activeJobs[dbId]?.isActive == true) return
        pauseRequests.remove(dbId)
        cancelRequests.remove(dbId)
        val safeThreads = threadCount.coerceIn(1, MAX_THREADS)
        engineScope.launch {
            val sidecar = readSidecar(dbId) ?: run {
                val rec = records[dbId] ?: runCatching {
                    browserDao.observeDownloads().first().firstOrNull { it.id == dbId }
                }.getOrNull()
                if (rec == null || !isValidHttpUrl(rec.url)) return@launch
                DownloadSidecar(
                    dbId = dbId,
                    url = rec.url,
                    fileName = sanitizeFileName(rec.fileName),
                    mimeType = rec.mimeType,
                    subfolder = rec.subfolder.ifBlank { DEFAULT_SUBFOLDER },
                    userAgent = null,
                    referer = null,
                    cookies = null,
                    totalBytes = rec.totalBytes,
                    acceptRanges = false,
                    threadCount = safeThreads,
                    partPath = partFile(dbId).absolutePath,
                    chunks = emptyList()
                )
            }
            val needsProbe = sidecar.chunks.isEmpty() || sidecar.totalBytes <= 0L || !sidecar.acceptRanges
            launchDownloadJob(dbId, sidecar.copy(threadCount = safeThreads), safeThreads, forceReprobe = needsProbe)
        }
    }

    fun retry(dbId: Long, threadCount: Int = 8) {
        resume(dbId, threadCount)
    }

    fun cancel(dbId: Long, deleteFile: Boolean = true) {
        cancelRequests.add(dbId)
        pauseRequests.remove(dbId)
        activeJobs.remove(dbId)?.cancel()
        val prev = _liveStates.value[dbId]
        emitState(
            LiveDownloadState(
                dbId = dbId,
                status = STATUS_CANCELLED,
                bytesDownloaded = 0L,
                totalBytes = prev?.totalBytes ?: -1L,
                speedBytesPerSec = 0L,
                etaSeconds = -1L,
                activeThreads = 0
            )
        )
        engineScope.launch {
            if (deleteFile) {
                deleteTempFiles(dbId)
            }
            runCatching {
                browserDao.updateDownloadStatus(
                    id = dbId,
                    status = toDbStatus(STATUS_CANCELLED),
                    bytes = 0L,
                    total = prev?.totalBytes ?: -1L,
                    localUri = ""
                )
            }
            dismissNotification(dbId)
        }
    }

    fun delete(entity: BrowserDownloadEntity, deleteFile: Boolean = true) {
        val dbId = entity.id
        cancelRequests.add(dbId)
        pauseRequests.remove(dbId)
        activeJobs.remove(dbId)?.cancel()
        records.remove(dbId)
        _liveStates.update { it - dbId }
        engineScope.launch {
            deleteTempFiles(dbId)
            if (deleteFile && entity.localUri.isNotBlank()) {
                deleteExportedFile(entity.localUri)
            }
            runCatching { browserDao.deleteDownloadRecord(dbId) }
            dismissNotification(dbId)
        }
    }

    fun clearCompleted(deleteFiles: Boolean = false) {
        engineScope.launch {
            val all = runCatching { browserDao.observeDownloads().first() }.getOrDefault(emptyList())
            val removable = all.filter {
                val st = it.status.uppercase(Locale.US)
                st == "COMPLETED" || st == "CANCELLED"
            }
            for (entity in removable) {
                if (deleteFiles && entity.localUri.isNotBlank()) {
                    deleteExportedFile(entity.localUri)
                }
                deleteTempFiles(entity.id)
                records.remove(entity.id)
                _liveStates.update { it - entity.id }
                runCatching { browserDao.deleteDownloadRecord(entity.id) }
                dismissNotification(entity.id)
            }
        }
    }

    fun shutdown() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        engineScope.cancel()
    }

    private fun launchDownloadJob(
        dbId: Long,
        initialSidecar: DownloadSidecar,
        requestedThreads: Int,
        forceReprobe: Boolean
    ) {
        val job = engineScope.launch {
            val sidecarRef = AtomicReference(initialSidecar)
            var progressJob: Job? = null
            try {
                var sidecar = sidecarRef.get()
                if (!isValidHttpUrl(sidecar.url)) {
                    throw IOException("Unsupported download URL scheme")
                }

                // 1. Probe Range support & Content-Length when starting fresh or missing metadata
                if (forceReprobe) {
                    val probe = probeRemote(sidecar)
                    val resolvedMime = sidecar.mimeType.ifBlank { probe.mimeType.orEmpty() }
                    val resolvedName = if (probe.contentDisposition != null &&
                        (sidecar.fileName == "download" || sidecar.fileName.startsWith("download."))
                    ) {
                        guessFileName(sidecar.url, probe.contentDisposition, resolvedMime)
                    } else {
                        sidecar.fileName
                    }
                    val resolvedTotal = when {
                        probe.totalBytes > 0L -> probe.totalBytes
                        sidecar.totalBytes > 0L -> sidecar.totalBytes
                        else -> -1L
                    }
                    val useParallel = probe.acceptRanges &&
                        resolvedTotal >= MIN_PARALLEL_BYTES &&
                        requestedThreads > 1
                    val chunks = if (useParallel) {
                        splitIntoChunks(resolvedTotal, requestedThreads)
                    } else {
                        emptyList()
                    }
                    sidecar = sidecar.copy(
                        fileName = sanitizeFileName(resolvedName),
                        mimeType = resolvedMime,
                        totalBytes = resolvedTotal,
                        acceptRanges = useParallel,
                        threadCount = if (useParallel) chunks.size else 1,
                        chunks = chunks
                    )
                    sidecarRef.set(sidecar)
                    writeSidecarAtomically(sidecar)
                }

                val targetPart = File(sidecar.partPath).also { it.parentFile?.mkdirs() }
                val totalDownloaded = AtomicLong(
                    if (sidecar.acceptRanges && sidecar.chunks.isNotEmpty()) {
                        sidecar.chunks.sumOf { it.downloaded }
                    } else {
                        0L
                    }
                )
                val activeThreadCount = if (sidecar.acceptRanges && sidecar.chunks.isNotEmpty()) {
                    sidecar.chunks.count { !it.isComplete }.coerceAtLeast(1)
                } else {
                    1
                }
                val chunkProgress = AtomicLongArray(sidecar.chunks.size)
                sidecar.chunks.forEachIndexed { idx, chunk -> chunkProgress.set(idx, chunk.downloaded) }

                emitState(
                    LiveDownloadState(
                        dbId = dbId,
                        status = STATUS_RUNNING,
                        bytesDownloaded = totalDownloaded.get(),
                        totalBytes = sidecar.totalBytes,
                        speedBytesPerSec = 0L,
                        etaSeconds = -1L,
                        activeThreads = activeThreadCount
                    )
                )
                browserDao.updateDownloadStatus(
                    id = dbId,
                    status = toDbStatus(STATUS_RUNNING),
                    bytes = totalDownloaded.get(),
                    total = sidecar.totalBytes,
                    localUri = ""
                )

                // 2. Start throttled UI + DB + notification progress reporter (1 tick per second)
                progressJob = launch {
                    var lastBytes = totalDownloaded.get()
                    var lastTimeMs = System.currentTimeMillis()
                    var emaSpeed = 0L
                    var lastDbWriteMs = lastTimeMs
                    while (isActive) {
                        delay(UI_THROTTLE_MS)
                        try {
                            val snap = sidecarRef.get()
                            val now = System.currentTimeMillis()
                            val curBytes = totalDownloaded.get()
                            val elapsed = (now - lastTimeMs).coerceAtLeast(1L)
                            val remaining = if (snap.totalBytes > 0L) {
                                (snap.totalBytes - curBytes).coerceAtLeast(0L)
                            } else {
                                -1L
                            }
                            val (nextSpeed, nextEta) = computeSpeedEta(
                                bytesDelta = (curBytes - lastBytes).coerceAtLeast(0L),
                                elapsedMs = elapsed,
                                previousSpeedBps = emaSpeed,
                                remainingBytes = remaining
                            )
                            emaSpeed = nextSpeed
                            lastBytes = curBytes
                            lastTimeMs = now

                            val liveThreads = if (snap.acceptRanges && snap.chunks.isNotEmpty()) {
                                val count = min(snap.chunks.size, chunkProgress.length())
                                var incomplete = 0
                                for (i in 0 until count) {
                                    if (chunkProgress.get(i) < snap.chunks[i].length) incomplete++
                                }
                                incomplete
                            } else {
                                1
                            }

                            emitState(
                                LiveDownloadState(
                                    dbId = dbId,
                                    status = STATUS_RUNNING,
                                    bytesDownloaded = curBytes,
                                    totalBytes = snap.totalBytes,
                                    speedBytesPerSec = emaSpeed,
                                    etaSeconds = nextEta,
                                    activeThreads = liveThreads
                                )
                            )
                            if (now - lastDbWriteMs >= DB_THROTTLE_MS) {
                                lastDbWriteMs = now
                                val updatedSnap = sidecarRef.updateAndGet { cur ->
                                    if (cur.acceptRanges && cur.chunks.isNotEmpty()) {
                                        snapshotSidecar(cur, chunkProgress)
                                    } else {
                                        cur
                                    }
                                }
                                if (updatedSnap.acceptRanges && updatedSnap.chunks.isNotEmpty()) {
                                    writeSidecarAtomically(updatedSnap)
                                }
                                runCatching {
                                    browserDao.updateDownloadStatus(
                                        id = dbId,
                                        status = toDbStatus(STATUS_RUNNING),
                                        bytes = curBytes,
                                        total = updatedSnap.totalBytes,
                                        localUri = ""
                                    )
                                }
                                postProgressNotification(
                                    dbId = dbId,
                                    fileName = updatedSnap.fileName,
                                    downloaded = curBytes,
                                    total = updatedSnap.totalBytes,
                                    speedBytesPerSec = emaSpeed,
                                    etaSeconds = nextEta
                                )
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (_: Exception) {
                            // Keep progress reporter alive without crashing the process.
                        }
                    }
                }

                // 3. Execute parallel HTTP Range download or single-stream fallback
                val runSidecar = sidecarRef.get()
                if (runSidecar.acceptRanges && runSidecar.chunks.isNotEmpty() && runSidecar.totalBytes > 0L) {
                    try {
                        downloadParallelChunks(runSidecar, targetPart, chunkProgress, totalDownloaded)
                    } catch (_: NonRangeFallbackException) {
                        // Server promised Range in probe but returned 200 on chunk request; fall back cleanly.
                        val fallbackSidecar = sidecarRef.updateAndGet { cur ->
                            transitionToSingleStreamFallback(cur)
                        }
                        totalDownloaded.set(0L)
                        writeSidecarAtomically(fallbackSidecar)
                        downloadSingleStream(fallbackSidecar, targetPart, totalDownloaded)
                    }
                } else {
                    downloadSingleStream(runSidecar, targetPart, totalDownloaded)
                }

                progressJob.cancel()

                // 4. Export finished .part file atomically to public Downloads/Gala Player
                val doneSidecar = sidecarRef.get()
                val finalTotal = if (doneSidecar.totalBytes > 0L) doneSidecar.totalBytes else targetPart.length()
                val (finalPath, finalUri) = exportToDownloads(targetPart, doneSidecar.fileName, doneSidecar.mimeType, doneSidecar.subfolder)
                deleteTempFiles(dbId)

                browserDao.updateDownloadStatus(
                    id = dbId,
                    status = toDbStatus(STATUS_COMPLETED),
                    bytes = finalTotal,
                    total = finalTotal,
                    localUri = finalUri.ifBlank { finalPath }
                )
                emitState(
                    LiveDownloadState(
                        dbId = dbId,
                        status = STATUS_COMPLETED,
                        bytesDownloaded = finalTotal,
                        totalBytes = finalTotal,
                        speedBytesPerSec = 0L,
                        etaSeconds = 0L,
                        activeThreads = 0,
                        localPath = finalPath,
                        contentUri = finalUri
                    )
                )
                postCompletedNotification(dbId, doneSidecar.fileName, finalTotal)
            } catch (ce: CancellationException) {
                progressJob?.cancel()
                val latestSidecar = sidecarRef.get()
                if (cancelRequests.remove(dbId)) {
                    deleteTempFiles(dbId)
                } else if (pauseRequests.remove(dbId)) {
                    // Preserve .part + sidecar for exact resume
                    val pausedBytes = _liveStates.value[dbId]?.bytesDownloaded ?: 0L
                    runCatching {
                        browserDao.updateDownloadStatus(
                            id = dbId,
                            status = toDbStatus(STATUS_PAUSED),
                            bytes = pausedBytes,
                            total = latestSidecar.totalBytes,
                            localUri = ""
                        )
                    }
                }
                dismissNotification(dbId)
                throw ce
            } catch (err: Exception) {
                progressJob?.cancel()
                val latestSidecar = sidecarRef.get()
                val msg = err.message?.takeIf { it.isNotBlank() } ?: "Download failed"
                val soFar = _liveStates.value[dbId]?.bytesDownloaded ?: 0L
                emitState(
                    LiveDownloadState(
                        dbId = dbId,
                        status = STATUS_FAILED,
                        bytesDownloaded = soFar,
                        totalBytes = latestSidecar.totalBytes,
                        speedBytesPerSec = 0L,
                        etaSeconds = -1L,
                        activeThreads = 0,
                        errorMessage = msg
                    )
                )
                runCatching {
                    browserDao.updateDownloadStatus(
                        id = dbId,
                        status = toDbStatus(STATUS_FAILED),
                        bytes = soFar,
                        total = latestSidecar.totalBytes,
                        localUri = ""
                    )
                }
                postFailedNotification(dbId, latestSidecar.fileName, msg)
            } finally {
                progressJob?.cancel()
                coroutineContext[Job]?.let { activeJobs.remove(dbId, it) }
            }
        }
        activeJobs[dbId] = job
    }

    private suspend fun downloadParallelChunks(
        sidecar: DownloadSidecar,
        partFile: File,
        chunkProgress: AtomicLongArray,
        totalDownloaded: AtomicLong
    ) = coroutineScope {
        RandomAccessFile(partFile, "rw").use { raf ->
            if (raf.length() != sidecar.totalBytes) {
                raf.setLength(sidecar.totalBytes)
            }
            val channel: FileChannel = raf.channel
            try {
                val jobs = sidecar.chunks.map { chunk ->
                    async(Dispatchers.IO) {
                        downloadSingleChunk(sidecar, chunk, channel, chunkProgress, totalDownloaded)
                    }
                }
                jobs.awaitAll()
            } finally {
                // Persist exact per-chunk progress even when paused/errored mid-flight
                val updated = snapshotSidecar(sidecar, chunkProgress)
                writeSidecarAtomically(updated)
            }
        }
    }

    private suspend fun downloadSingleChunk(
        sidecar: DownloadSidecar,
        chunk: ChunkState,
        channel: FileChannel,
        chunkProgress: AtomicLongArray,
        totalDownloaded: AtomicLong
    ) {
        var attempt = 0
        while (true) {
            coroutineContext.ensureActive()
            val already = chunkProgress.get(chunk.index)
            if (already >= chunk.length) return
            val rangeStart = chunk.startOffset + already
            val rangeEnd = chunk.endOffset

            try {
                val req = baseRequestBuilder(sidecar)
                    .header("Range", "bytes=$rangeStart-$rangeEnd")
                    .build()

                sharedClient.newCall(req).execute().use { resp ->
                    if (resp.code == 200) {
                        // Server ignored Range header — trigger clean single-stream fallback
                        throw NonRangeFallbackException()
                    }
                    if (resp.code != 206) {
                        if (isRetryableHttpCode(resp.code) && attempt < MAX_RETRIES) {
                            throw RetryableHttpException(resp.code)
                        }
                        throw IOException("HTTP ${resp.code} on chunk ${chunk.index}")
                    }
                    val body = resp.body ?: throw IOException("Empty response body on chunk ${chunk.index}")
                    val input = body.byteStream()
                    val readBuf = ByteArray(IO_BUFFER_BYTES)
                    var writePos = rangeStart
                    var remaining = rangeEnd - rangeStart + 1L

                    while (remaining > 0L) {
                        coroutineContext.ensureActive()
                        val toRead = min(readBuf.size.toLong(), remaining).toInt()
                        val n = input.read(readBuf, 0, toRead)
                        if (n < 0) break
                        if (n == 0) continue

                        val byteBuf = ByteBuffer.wrap(readBuf, 0, n)
                        while (byteBuf.hasRemaining()) {
                            writePos += channel.write(byteBuf, writePos)
                        }
                        remaining -= n
                        chunkProgress.addAndGet(chunk.index, n.toLong())
                        totalDownloaded.addAndGet(n.toLong())
                    }

                    if (remaining > 0L) {
                        throw IOException("Unexpected EOF on chunk ${chunk.index} ($remaining bytes left)")
                    }
                }
                return
            } catch (ce: CancellationException) {
                throw ce
            } catch (fallback: NonRangeFallbackException) {
                throw fallback
            } catch (err: Exception) {
                if (attempt >= MAX_RETRIES || (err is IOException && err.message?.startsWith("HTTP ") == true)) {
                    throw err
                }
                val backoffMs = RETRY_BACKOFF_MS[attempt.coerceIn(0, RETRY_BACKOFF_MS.lastIndex)]
                attempt++
                delay(backoffMs)
            }
        }
    }

    private suspend fun downloadSingleStream(
        sidecar: DownloadSidecar,
        partFile: File,
        totalDownloaded: AtomicLong
    ) {
        var attempt = 0
        while (true) {
            coroutineContext.ensureActive()
            try {
                totalDownloaded.set(0L)
                val req = baseRequestBuilder(sidecar).build()
                sharedClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        if (isRetryableHttpCode(resp.code) && attempt < MAX_RETRIES) {
                            throw RetryableHttpException(resp.code)
                        }
                        throw IOException("HTTP ${resp.code}")
                    }
                    val body = resp.body ?: throw IOException("Empty response body")
                    val input = body.byteStream()
                    val buf = ByteArray(IO_BUFFER_BYTES)
                    FileOutputStream(partFile, false).use { out ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            if (n == 0) continue
                            out.write(buf, 0, n)
                            totalDownloaded.addAndGet(n.toLong())
                        }
                        out.flush()
                    }
                }
                return
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Exception) {
                if (attempt >= MAX_RETRIES || (err is IOException && err.message?.startsWith("HTTP ") == true)) {
                    throw err
                }
                val backoffMs = RETRY_BACKOFF_MS[attempt.coerceIn(0, RETRY_BACKOFF_MS.lastIndex)]
                attempt++
                delay(backoffMs)
            }
        }
    }

    private fun probeRemote(sidecar: DownloadSidecar): ProbeResult {
        // Attempt 1: lightweight HEAD request
        runCatching {
            val headReq = baseRequestBuilder(sidecar).head().build()
            sharedClient.newCall(headReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val contentLen = resp.header("Content-Length")?.trim()?.toLongOrNull() ?: -1L
                    val acceptRanges = resp.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                    val disp = resp.header("Content-Disposition")
                    val mime = resp.header("Content-Type")?.substringBefore(';')?.trim()
                    if (contentLen > 0L && acceptRanges) {
                        return ProbeResult(contentLen, true, disp, mime)
                    }
                    if (contentLen > 0L && resp.header("Accept-Ranges")?.contains("none", ignoreCase = true) == true) {
                        return ProbeResult(contentLen, false, disp, mime)
                    }
                }
            }
        }

        // Attempt 2: fallback GET with Range: bytes=0-0 (handles servers rejecting HEAD or omitting Accept-Ranges)
        return runCatching {
            val rangeReq = baseRequestBuilder(sidecar)
                .header("Range", "bytes=0-0")
                .build()
            sharedClient.newCall(rangeReq).execute().use { resp: Response ->
                val disp = resp.header("Content-Disposition")
                val mime = resp.header("Content-Type")?.substringBefore(';')?.trim()
                if (resp.code == 206) {
                    val total = parseContentRangeTotal(resp.header("Content-Range"))
                    ProbeResult(total, total > 0L, disp, mime)
                } else if (resp.isSuccessful) {
                    val len = resp.header("Content-Length")?.trim()?.toLongOrNull() ?: -1L
                    val accepts = resp.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                    ProbeResult(len, accepts && len > 0L, disp, mime)
                } else {
                    ProbeResult(-1L, false, disp, mime)
                }
            }
        }.getOrDefault(ProbeResult(-1L, false, null, null))
    }

    private fun baseRequestBuilder(sidecar: DownloadSidecar): Request.Builder {
        val builder = Request.Builder().url(sidecar.url)
        sidecar.userAgent?.takeIf { it.isNotBlank() }?.let { builder.header("User-Agent", it) }
        sidecar.referer?.takeIf { it.isNotBlank() }?.let { builder.header("Referer", it) }
        sidecar.cookies?.takeIf { it.isNotBlank() }?.let { builder.header("Cookie", it) }
        return builder
    }

    private fun exportToDownloads(
        partFile: File,
        rawFileName: String,
        mimeType: String,
        subfolder: String
    ): Pair<String, String> {
        val safeName = sanitizeFileName(rawFileName)
        val safeSubfolder = sanitizeFileName(subfolder, fallback = DEFAULT_SUBFOLDER)
        val resolvedMime = mimeType.ifBlank { "application/octet-stream" }
        val buf = ByteArray(IO_BUFFER_BYTES)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = appContext.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                put(MediaStore.Downloads.MIME_TYPE, resolvedMime)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$safeSubfolder")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val outUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create MediaStore download entry")
            try {
                FileInputStream(partFile).use { src ->
                    resolver.openOutputStream(outUri)?.use { dst ->
                        while (true) {
                            val n = src.read(buf)
                            if (n < 0) break
                            if (n > 0) dst.write(buf, 0, n)
                        }
                        dst.flush()
                    } ?: error("Could not open MediaStore output stream")
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(outUri, values, null, null)
                return "${Environment.DIRECTORY_DOWNLOADS}/$safeSubfolder/$safeName" to outUri.toString()
            } catch (e: Exception) {
                runCatching { resolver.delete(outUri, null, null) }
                throw e
            }
        } else {
            val hasLegacyWrite = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED

            val baseDir = if (hasLegacyWrite) {
                @Suppress("DEPRECATION")
                File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), safeSubfolder)
            } else {
                val appExt = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: File(appContext.filesDir, "downloads")
                File(appExt, safeSubfolder)
            }
            if (!baseDir.exists()) baseDir.mkdirs()

            val target = uniqueFileInDir(baseDir, safeName)
            try {
                if (!partFile.renameTo(target)) {
                    FileInputStream(partFile).use { src ->
                        FileOutputStream(target, false).use { dst ->
                            while (true) {
                                val n = src.read(buf)
                                if (n < 0) break
                                if (n > 0) dst.write(buf, 0, n)
                            }
                            dst.flush()
                        }
                    }
                }
                if (hasLegacyWrite) {
                    MediaScannerConnection.scanFile(
                        appContext,
                        arrayOf(target.absolutePath),
                        arrayOf(resolvedMime),
                        null
                    )
                }
                return target.absolutePath to Uri.fromFile(target).toString()
            } catch (e: Exception) {
                runCatching { target.delete() }
                throw e
            }
        }
    }

    private fun uniqueFileInDir(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val dot = fileName.lastIndexOf('.')
        val base = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        var counter = 1
        while (candidate.exists() && counter < 10_000) {
            candidate = File(dir, "$base ($counter)$ext")
            counter++
        }
        return candidate
    }

    private fun deleteExportedFile(localUriOrPath: String) {
        runCatching {
            val uri = Uri.parse(localUriOrPath)
            when (uri.scheme) {
                "content" -> appContext.contentResolver.delete(uri, null, null)
                "file" -> uri.path?.let { File(it).delete() }
                else -> File(localUriOrPath).delete()
            }
        }
    }

    private fun partFile(dbId: Long): File = File(workDir, "dl_$dbId.part")
    private fun sidecarFile(dbId: Long): File = File(workDir, "dl_$dbId$SIDECAR_SUFFIX")

    private fun deleteTempFiles(dbId: Long) {
        runCatching { partFile(dbId).delete() }
        runCatching { sidecarFile(dbId).delete() }
        runCatching { File(workDir, "dl_$dbId$SIDECAR_SUFFIX.tmp").delete() }
    }

    private fun snapshotSidecar(sidecar: DownloadSidecar, chunkProgress: AtomicLongArray): DownloadSidecar {
        val updatedChunks = sidecar.chunks.mapIndexed { idx, c ->
            c.copy(downloaded = chunkProgress.get(idx).coerceIn(0L, c.length))
        }
        return sidecar.copy(chunks = updatedChunks)
    }

    private fun writeSidecarAtomically(sidecar: DownloadSidecar) {
        runCatching {
            val chunksArr = JSONArray()
            for (c in sidecar.chunks) {
                chunksArr.put(
                    JSONObject()
                        .put("i", c.index)
                        .put("s", c.startOffset)
                        .put("e", c.endOffset)
                        .put("d", c.downloaded)
                )
            }
            val obj = JSONObject()
                .put("dbId", sidecar.dbId)
                .put("url", sidecar.url)
                .put("fileName", sidecar.fileName)
                .put("mimeType", sidecar.mimeType)
                .put("subfolder", sidecar.subfolder)
                .put("userAgent", sidecar.userAgent.orEmpty())
                .put("referer", sidecar.referer.orEmpty())
                .put("cookies", sidecar.cookies.orEmpty())
                .put("totalBytes", sidecar.totalBytes)
                .put("acceptRanges", sidecar.acceptRanges)
                .put("threadCount", sidecar.threadCount)
                .put("partPath", sidecar.partPath)
                .put("chunks", chunksArr)

            val target = sidecarFile(sidecar.dbId)
            target.parentFile?.mkdirs()
            val tmp = File(workDir, "dl_${sidecar.dbId}$SIDECAR_SUFFIX.tmp")
            FileOutputStream(tmp, false).use { out ->
                out.write(obj.toString().toByteArray(Charsets.UTF_8))
                runCatching { out.fd.sync() }
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }
    }

    private fun readSidecar(dbId: Long): DownloadSidecar? {
        val file = sidecarFile(dbId)
        if (!file.exists()) return null
        return runCatching {
            val obj = JSONObject(file.readText(Charsets.UTF_8))
            val arr = obj.optJSONArray("chunks") ?: JSONArray()
            val chunks = ArrayList<ChunkState>(arr.length())
            for (i in 0 until arr.length()) {
                val c = arr.optJSONObject(i) ?: continue
                chunks.add(
                    ChunkState(
                        index = c.optInt("i", i),
                        startOffset = c.optLong("s", 0L),
                        endOffset = c.optLong("e", 0L),
                        downloaded = c.optLong("d", 0L)
                    )
                )
            }
            DownloadSidecar(
                dbId = obj.optLong("dbId", dbId),
                url = obj.getString("url"),
                fileName = obj.optString("fileName", "download"),
                mimeType = obj.optString("mimeType", ""),
                subfolder = obj.optString("subfolder", DEFAULT_SUBFOLDER),
                userAgent = obj.optString("userAgent", "").takeIf { it.isNotBlank() },
                referer = obj.optString("referer", "").takeIf { it.isNotBlank() },
                cookies = obj.optString("cookies", "").takeIf { it.isNotBlank() },
                totalBytes = obj.optLong("totalBytes", -1L),
                acceptRanges = obj.optBoolean("acceptRanges", false),
                threadCount = obj.optInt("threadCount", 1).coerceIn(1, MAX_THREADS),
                partPath = obj.optString("partPath", partFile(dbId).absolutePath),
                chunks = chunks
            )
        }.getOrNull()
    }

    private fun emitState(state: LiveDownloadState) {
        _liveStates.update { current -> current + (state.dbId to state) }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val nm = appContext.getSystemService(NotificationManager::class.java) ?: return
                val channel = NotificationChannel(
                    NOTIFICATION_CHANNEL_ID,
                    "Browser Downloads",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Progress and completion alerts for Gala Browser downloads"
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }
        }
        return runCatching { NotificationManagerCompat.from(appContext).areNotificationsEnabled() }
            .getOrDefault(false)
    }

    private fun notificationId(dbId: Long): Int = NOTIFICATION_ID_BASE + (dbId and 0x7FFFL).toInt()

    private fun browserDownloadsPendingIntent(dbId: Long): PendingIntent {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(GalaNotificationRoutes.EXTRA_NAVIGATE_DESTINATION, GalaNotificationRoutes.DEST_BROWSER_DOWNLOADS)
        }
        return PendingIntent.getActivity(
            appContext,
            notificationId(dbId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    @SuppressLint("MissingPermission")
    private fun postProgressNotification(
        dbId: Long,
        fileName: String,
        downloaded: Long,
        total: Long,
        speedBytesPerSec: Long = 0L,
        etaSeconds: Long = -1L
    ) {
        if (!canPostNotifications()) return
        runCatching {
            val pct = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
            val telemetry = DownloadTelemetryPolicy.formatSpeedAndEta(speedBytesPerSec, etaSeconds)
            val contentText = buildString {
                if (total > 0L) append("$pct%") else append("Downloading...")
                if (telemetry.isNotBlank()) append(" · $telemetry")
            }
            val notif = NotificationCompat.Builder(appContext, NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(fileName)
                .setContentText(contentText)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setProgress(100, pct, total <= 0L)
                .setContentIntent(browserDownloadsPendingIntent(dbId))
                .build()
            NotificationManagerCompat.from(appContext).notify(notificationId(dbId), notif)
        }
    }

    @SuppressLint("MissingPermission")
    private fun postCompletedNotification(dbId: Long, fileName: String, total: Long) {
        if (!canPostNotifications()) return
        runCatching {
            val detail = if (total > 0L) "Saved to Downloads · ${formatBytes(total)}" else "Saved to Downloads"
            val notif = NotificationCompat.Builder(appContext, NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Download complete")
                .setContentText("$fileName — $detail")
                .setAutoCancel(true)
                .setContentIntent(browserDownloadsPendingIntent(dbId))
                .build()
            NotificationManagerCompat.from(appContext).notify(notificationId(dbId), notif)
        }
    }

    @SuppressLint("MissingPermission")
    private fun postFailedNotification(dbId: Long, fileName: String, message: String) {
        if (!canPostNotifications()) return
        runCatching {
            val notif = NotificationCompat.Builder(appContext, NOTIFICATION_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle("Download failed: $fileName")
                .setContentText(message)
                .setAutoCancel(true)
                .setContentIntent(browserDownloadsPendingIntent(dbId))
                .build()
            NotificationManagerCompat.from(appContext).notify(notificationId(dbId), notif)
        }
    }

    private fun dismissNotification(dbId: Long) {
        runCatching { NotificationManagerCompat.from(appContext).cancel(notificationId(dbId)) }
    }

    private class RetryableHttpException(code: Int) : IOException("Retryable HTTP $code")

    companion object {
        const val STATUS_QUEUED = "queued"
        const val STATUS_RUNNING = "running"
        const val STATUS_PAUSED = "paused"
        const val STATUS_COMPLETED = "completed"
        const val STATUS_FAILED = "failed"
        const val STATUS_CANCELLED = "cancelled"

        private const val DEFAULT_SUBFOLDER = "Gala Player"
        private const val WORK_DIR_NAME = "gala_downloads"
        private const val SIDECAR_SUFFIX = ".gala_dl_meta.json"
        private const val NOTIFICATION_CHANNEL_ID = "gala_fast_downloads"
        private const val NOTIFICATION_ID_BASE = 42_000

        private const val MAX_THREADS = 16
        private const val MIN_PARALLEL_BYTES = 256L * 1024L
        private const val MIN_CHUNK_BYTES = 128L * 1024L
        private const val IO_BUFFER_BYTES = 64 * 1024 // 65536 bytes
        private const val UI_THROTTLE_MS = 1_000L
        private const val DB_THROTTLE_MS = 1_000L
        private const val MAX_RETRIES = 3
        private val RETRY_BACKOFF_MS = longArrayOf(400L, 1_000L, 2_200L)

        private val ILLEGAL_FILE_CHARS = Regex("""[\\/:*?"<>|\u0000-\u001F]""")
        private val CD_FILENAME_STAR = Regex("""filename\*\s*=\s*(?:UTF-8''|utf-8'')?([^;]+)""", RegexOption.IGNORE_CASE)
        private val CD_FILENAME_PLAIN = Regex("""filename\s*=\s*"?([^";]+)"?""", RegexOption.IGNORE_CASE)
        private val CONTENT_RANGE_TOTAL = Regex("""bytes\s+\d+-\d+/(\d+)""", RegexOption.IGNORE_CASE)

        private val FALLBACK_MIME_EXTENSIONS = mapOf(
            "video/mp4" to "mp4",
            "video/webm" to "webm",
            "video/x-matroska" to "mkv",
            "audio/mpeg" to "mp3",
            "audio/mp4" to "m4a",
            "audio/ogg" to "ogg",
            "audio/flac" to "flac",
            "audio/wav" to "wav",
            "application/pdf" to "pdf",
            "application/zip" to "zip",
            "application/vnd.android.package-archive" to "apk",
            "image/jpeg" to "jpg",
            "image/png" to "png",
            "image/webp" to "webp",
            "text/plain" to "txt"
        )

        private val sharedClient: OkHttpClient by lazy {
            val dispatcher = Dispatcher().apply {
                maxRequests = 64
                maxRequestsPerHost = MAX_THREADS
            }
            OkHttpClient.Builder()
                .dispatcher(dispatcher)
                .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
                .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .retryOnConnectionFailure(true)
                .build()
        }

        fun isValidHttpUrl(url: String): Boolean {
            val parsed = url.trim().toHttpUrlOrNull() ?: return false
            return parsed.scheme == "http" || parsed.scheme == "https"
        }

        fun isRetryableHttpCode(code: Int): Boolean =
            code == 408 || code == 429 || code in 500..599

        fun toDbStatus(liveStatus: String): String = when (liveStatus.lowercase(Locale.US)) {
            STATUS_QUEUED -> "PENDING"
            STATUS_RUNNING -> "RUNNING"
            STATUS_PAUSED -> "PAUSED"
            STATUS_COMPLETED -> "COMPLETED"
            STATUS_FAILED -> "FAILED"
            STATUS_CANCELLED -> "CANCELLED"
            else -> liveStatus.uppercase(Locale.US)
        }

        fun parseContentRangeTotal(header: String?): Long {
            if (header.isNullOrBlank()) return -1L
            val match = CONTENT_RANGE_TOTAL.find(header) ?: return -1L
            return match.groupValues.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0L } ?: -1L
        }

        /**
         * Splits [totalBytes] into up to [threads] non-overlapping, contiguous inclusive [ChunkState] ranges.
         * Ensures each chunk is at least [MIN_CHUNK_BYTES] when possible so tiny files aren't over-fragmented.
         */
        fun splitIntoChunks(totalBytes: Long, threads: Int): List<ChunkState> {
            if (totalBytes <= 0L) return emptyList()
            val clampedThreads = threads.coerceIn(1, MAX_THREADS)
            val maxUsefulChunks = ceil(totalBytes.toDouble() / MIN_CHUNK_BYTES.toDouble()).toInt().coerceAtLeast(1)
            val chunkCount = min(clampedThreads, maxUsefulChunks)
            val baseSize = totalBytes / chunkCount
            val remainder = totalBytes % chunkCount

            val result = ArrayList<ChunkState>(chunkCount)
            var offset = 0L
            for (i in 0 until chunkCount) {
                val size = baseSize + if (i < remainder) 1L else 0L
                val end = offset + size - 1L
                result.add(ChunkState(index = i, startOffset = offset, endOffset = end, downloaded = 0L))
                offset = end + 1L
            }
            return result
        }

        fun sanitizeFileName(raw: String, fallback: String = "download"): String {
            val base = raw
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .replace(ILLEGAL_FILE_CHARS, "_")
                .trim()
                .trim('.')
            val cleaned = if (base.isBlank()) fallback else base
            return if (cleaned.length <= 180) {
                cleaned
            } else {
                val dot = cleaned.lastIndexOf('.')
                if (dot > 0 && cleaned.length - dot <= 16) {
                    val ext = cleaned.substring(dot)
                    cleaned.substring(0, 180 - ext.length) + ext
                } else {
                    cleaned.take(180)
                }
            }
        }

        fun guessFileName(
            url: String,
            contentDisposition: String? = null,
            mimeType: String? = null
        ): String {
            // 1. Prefer Content-Disposition filename* / filename
            if (!contentDisposition.isNullOrBlank()) {
                val starMatch = CD_FILENAME_STAR.find(contentDisposition)?.groupValues?.getOrNull(1)?.trim()
                if (!starMatch.isNullOrBlank()) {
                    val decoded = runCatching { URLDecoder.decode(starMatch.trim('"'), "UTF-8") }.getOrDefault(starMatch)
                    if (decoded.isNotBlank()) return sanitizeFileName(decoded)
                }
                val plainMatch = CD_FILENAME_PLAIN.find(contentDisposition)?.groupValues?.getOrNull(1)?.trim()
                if (!plainMatch.isNullOrBlank()) {
                    val decoded = runCatching { URLDecoder.decode(plainMatch, "UTF-8") }.getOrDefault(plainMatch)
                    if (decoded.isNotBlank()) return sanitizeFileName(decoded)
                }
            }

            // 2. Fallback to URL path segment
            val httpUrl = url.trim().toHttpUrlOrNull()
            val lastSeg = httpUrl?.pathSegments
                ?.lastOrNull { it.isNotBlank() }
                ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
                .orEmpty()
            var candidate = sanitizeFileName(lastSeg, fallback = "download")

            // 3. Append extension from MIME type if missing
            if (!candidate.contains('.') && !mimeType.isNullOrBlank()) {
                val cleanMime = mimeType.substringBefore(';').trim().lowercase(Locale.US)
                val ext = runCatching { MimeTypeMap.getSingleton()?.getExtensionFromMimeType(cleanMime) }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: FALLBACK_MIME_EXTENSIONS[cleanMime]
                if (!ext.isNullOrBlank()) {
                    candidate = sanitizeFileName("$candidate.$ext")
                }
            }
            return candidate
        }

        /**
         * Computes smoothed EMA download speed (bytes/sec) and remaining ETA (seconds, or -1 if unknown).
         */
        fun computeSpeedEta(
            bytesDelta: Long,
            elapsedMs: Long,
            previousSpeedBps: Long,
            remainingBytes: Long
        ): Pair<Long, Long> {
            val safeElapsed = elapsedMs.coerceAtLeast(1L)
            val instantSpeed = ((bytesDelta.coerceAtLeast(0L) * 1000.0) / safeElapsed.toDouble()).toLong()
            val emaSpeed = when {
                previousSpeedBps <= 0L -> instantSpeed
                instantSpeed <= 0L -> (previousSpeedBps * 0.65).toLong()
                else -> (instantSpeed * 0.35 + previousSpeedBps * 0.65).toLong()
            }
            val etaSeconds = if (remainingBytes >= 0L && emaSpeed > 0L) {
                ceil(remainingBytes.toDouble() / emaSpeed.toDouble()).toLong().coerceAtLeast(0L)
            } else {
                -1L
            }
            return emaSpeed to etaSeconds
        }

        fun formatEta(seconds: Long): String = when {
            seconds < 0L -> "--"
            seconds < 60L -> "${seconds}s"
            seconds < 3_600L -> "${seconds / 60L}m ${seconds % 60L}s"
            else -> "${seconds / 3_600L}h ${(seconds % 3_600L) / 60L}m"
        }

        internal fun transitionToSingleStreamFallback(current: DownloadSidecar): DownloadSidecar =
            current.copy(acceptRanges = false, threadCount = 1, chunks = emptyList())

        private fun formatBytes(bytes: Long): String = when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }
}
