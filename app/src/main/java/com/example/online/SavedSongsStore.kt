package com.example.online

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.playback.AudioQualityPreference
import com.example.share.ActiveDownloadMetric
import com.example.share.DownloadTelemetryPolicy
import com.example.share.GalaNotificationRoutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

private const val TAG = "SavedSongsStore"
private const val MUSIC_DL_CHANNEL_ID = "gala_music_downloads"
private const val MUSIC_DL_NOTIF_BASE = 8400

data class SavedSongEntry(
    val trackId: String,
    val title: String,
    val artist: String,
    val pageUrl: String,
    val durationSeconds: Long,
    val thumbnailUrl: String,
    val service: OnlineService,
    val genre: String,
    val uploaderUrl: String,
    val fileName: String,
    val mimeType: String,
    val bitrateKbps: Int,
    val sizeBytes: Long,
    val savedAtMs: Long
) {
    fun toOnlineTrack(): OnlineTrack = OnlineTrack(
        title = title,
        artist = artist,
        pageUrl = pageUrl,
        durationSeconds = durationSeconds,
        thumbnailUrl = thumbnailUrl,
        service = service,
        genre = genre,
        uploaderUrl = uploaderUrl,
        resolvedVideoId = if (NewPipeService.isYouTubeUrl(pageUrl)) {
            trackId.takeIf { it.length in 6..20 } ?: ""
        } else ""
    )
}

/**
 * Pure-Kotlin helpers for normalizing song IDs/URLs and generating safe app-private filenames.
 */
object SavedSongIdPolicy {
    private val YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{6,20}$")
    private val YOUTUBE_WATCH_PARAM = Regex("[?&]v=([A-Za-z0-9_-]{6,20})")
    private val YOUTUBE_SHORT_LINK = Regex("youtu\\.be/([A-Za-z0-9_-]{6,20})")
    private val YOUTUBE_PATH_ID = Regex("/(?:shorts|embed|live)/([A-Za-z0-9_-]{6,20})")

    fun extractYouTubeId(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (YOUTUBE_ID_REGEX.matches(trimmed)) return trimmed
        YOUTUBE_WATCH_PARAM.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
        YOUTUBE_SHORT_LINK.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
        YOUTUBE_PATH_ID.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
        return null
    }

    /**
     * Converts a pasted video ID (e.g. `-YlmnPh-6rE`) or full song URL into a normalized page URL
     * and stable track ID. Returns null if the input is blank or clearly invalid.
     */
    fun normalizeInputToUrl(rawInput: String): Pair<String, String>? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        val ytId = extractYouTubeId(trimmed)
        if (ytId != null) {
            return "https://www.youtube.com/watch?v=$ytId" to ytId
        }
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            val hash = shortHash(trimmed)
            return trimmed to hash
        }
        return null
    }

    fun stableTrackId(pageUrl: String): String {
        val ytId = extractYouTubeId(pageUrl)
        if (ytId != null) return ytId
        return shortHash(pageUrl.trim())
    }

    fun shortHash(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return buildString(16) {
            for (i in 0 until 8) {
                append(String.format("%02x", bytes[i]))
            }
        }
    }

    fun extensionForMime(mimeType: String, url: String): String {
        val mime = mimeType.lowercase()
        return when {
            "mp4" in mime || "m4a" in mime || "aac" in mime -> "m4a"
            "webm" in mime || "opus" in mime -> "webm"
            "mpeg" in mime || "mp3" in mime -> "mp3"
            "ogg" in mime -> "ogg"
            url.contains(".m4a", ignoreCase = true) -> "m4a"
            url.contains(".webm", ignoreCase = true) -> "webm"
            url.contains(".mp3", ignoreCase = true) -> "mp3"
            else -> "m4a"
        }
    }
}

/**
 * App-private internal memory storage for saved/preloaded online songs.
 * Stores real downloaded audio files under `filesDir/saved_songs/` (no broad storage permissions required)
 * so songs play cleanly offline and persist across app restarts.
 */
class SavedSongsStore(private val context: Context) {
    private val appContext = context.applicationContext
    private val songsDir = File(appContext.filesDir, "saved_songs").apply { mkdirs() }
    private val indexFile = File(songsDir, "index.json")
    private val writeMutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _savedEntries = MutableStateFlow<List<SavedSongEntry>>(emptyList())
    val savedEntries: StateFlow<List<SavedSongEntry>> = _savedEntries.asStateFlow()

    private val _downloadingIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadingIds: StateFlow<Set<String>> = _downloadingIds.asStateFlow()

    private val _downloadProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val downloadProgress: StateFlow<Map<String, Float>> = _downloadProgress.asStateFlow()

    private val _downloadMetrics = MutableStateFlow<Map<String, ActiveDownloadMetric>>(emptyMap())
    val downloadMetrics: StateFlow<Map<String, ActiveDownloadMetric>> = _downloadMetrics.asStateFlow()

    private val httpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val _isPreloading = MutableStateFlow(false)
    val isPreloading: StateFlow<Boolean> = _isPreloading.asStateFlow()

    private val _preloadStatus = MutableStateFlow<String?>(null)
    val preloadStatus: StateFlow<String?> = _preloadStatus.asStateFlow()

    private val activeJobs = LinkedHashMap<String, Job>()
    private var preloadJob: Job? = null

    init {
        scope.launch {
            loadIndexFromDisk()
        }
    }

    private suspend fun loadIndexFromDisk() = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            if (!indexFile.exists()) {
                _savedEntries.value = emptyList()
                return@withLock
            }
            val loaded = runCatching {
                val arr = JSONArray(indexFile.readText(Charsets.UTF_8))
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val trackId = o.optString("trackId").trim()
                        val fileName = o.optString("fileName").trim()
                        if (trackId.isEmpty() || fileName.isEmpty()) continue
                        val file = File(songsDir, fileName)
                        if (!file.exists() || file.length() <= 0L) continue
                        val svcName = o.optString("service", OnlineService.YOUTUBE_MUSIC.name)
                        val svc = OnlineService.entries.firstOrNull { it.name == svcName } ?: OnlineService.YOUTUBE_MUSIC
                        add(
                            SavedSongEntry(
                                trackId = trackId,
                                title = o.optString("title"),
                                artist = o.optString("artist"),
                                pageUrl = o.optString("pageUrl"),
                                durationSeconds = o.optLong("durationSeconds", 0L),
                                thumbnailUrl = o.optString("thumbnailUrl"),
                                service = svc,
                                genre = o.optString("genre"),
                                uploaderUrl = o.optString("uploaderUrl"),
                                fileName = fileName,
                                mimeType = o.optString("mimeType", "audio/mp4"),
                                bitrateKbps = o.optInt("bitrateKbps", 0),
                                sizeBytes = file.length(),
                                savedAtMs = o.optLong("savedAtMs", file.lastModified())
                            )
                        )
                    }
                }.sortedByDescending { it.savedAtMs }
            }.getOrDefault(emptyList())
            _savedEntries.value = loaded
        }
    }

    private fun writeIndexToDisk(entries: List<SavedSongEntry>) {
        runCatching {
            if (!songsDir.exists()) songsDir.mkdirs()
            val arr = JSONArray()
            entries.forEach { e ->
                arr.put(
                    JSONObject().apply {
                        put("trackId", e.trackId)
                        put("title", e.title)
                        put("artist", e.artist)
                        put("pageUrl", e.pageUrl)
                        put("durationSeconds", e.durationSeconds)
                        put("thumbnailUrl", e.thumbnailUrl)
                        put("service", e.service.name)
                        put("genre", e.genre)
                        put("uploaderUrl", e.uploaderUrl)
                        put("fileName", e.fileName)
                        put("mimeType", e.mimeType)
                        put("bitrateKbps", e.bitrateKbps)
                        put("sizeBytes", e.sizeBytes)
                        put("savedAtMs", e.savedAtMs)
                    }
                )
            }
            val tmp = File(songsDir, "index.json.tmp")
            tmp.writeText(arr.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(indexFile)) {
                tmp.copyTo(indexFile, overwrite = true)
                tmp.delete()
            }
        }
    }

    fun isSaved(pageUrlOrId: String): Boolean = findEntry(pageUrlOrId) != null

    fun findEntry(pageUrlOrId: String): SavedSongEntry? {
        if (pageUrlOrId.isBlank()) return null
        val targetId = SavedSongIdPolicy.stableTrackId(pageUrlOrId)
        val entry = _savedEntries.value.firstOrNull {
            it.trackId == targetId || it.pageUrl == pageUrlOrId
        } ?: return null
        val file = File(songsDir, entry.fileName)
        return if (file.exists() && file.length() > 0L) entry else null
    }

    fun localFileFor(pageUrlOrId: String): File? {
        val entry = findEntry(pageUrlOrId) ?: return null
        val file = File(songsDir, entry.fileName)
        return if (file.exists() && file.length() > 0L) file else null
    }

    fun buildOfflineStream(pageUrlOrId: String): ResolvedAudioStream? {
        val entry = findEntry(pageUrlOrId) ?: return null
        val file = File(songsDir, entry.fileName)
        if (!file.exists() || file.length() <= 0L) return null
        return ResolvedAudioStream(
            title = entry.title.ifBlank { "Saved song" },
            artist = entry.artist.ifBlank { "Offline copy" },
            durationSeconds = entry.durationSeconds,
            thumbnailUrl = entry.thumbnailUrl,
            streamUrl = file.toURI().toString(),
            bitrateKbps = entry.bitrateKbps,
            formatName = entry.fileName.substringAfterLast('.', "m4a").uppercase(),
            mimeType = entry.mimeType,
            providerLabel = "Saved Offline",
            sourcePageUrl = entry.pageUrl,
            genre = entry.genre,
            hasVideo = false,
            youtubeVideoId = if (NewPipeService.isYouTubeUrl(entry.pageUrl)) entry.trackId else "",
            deliveryModeLabel = "Internal storage"
        )
    }

    fun totalSavedBytes(): Long = _savedEntries.value.sumOf { it.sizeBytes.coerceAtLeast(0L) }

    fun downloadTrack(
        track: OnlineTrack,
        audioQuality: AudioQualityPreference = AudioQualityPreference.DEFAULT,
        onComplete: ((Result<SavedSongEntry>) -> Unit)? = null
    ) {
        if (track.pageUrl.isBlank()) {
            onComplete?.invoke(Result.failure(IllegalArgumentException("Track has no valid URL or ID.")))
            return
        }
        val trackId = SavedSongIdPolicy.stableTrackId(track.pageUrl)
        if (isSaved(trackId)) {
            findEntry(trackId)?.let { onComplete?.invoke(Result.success(it)) }
            return
        }
        synchronized(activeJobs) {
            if (activeJobs[trackId]?.isActive == true) return
            val job = scope.launch {
                val result = downloadInternal(track, trackId, audioQuality)
                synchronized(activeJobs) { activeJobs.remove(trackId) }
                withContext(Dispatchers.Main) {
                    onComplete?.invoke(result)
                }
            }
            activeJobs[trackId] = job
        }
    }

    fun saveByIdOrUrl(
        rawInput: String,
        audioQuality: AudioQualityPreference = AudioQualityPreference.DEFAULT,
        onComplete: ((Result<SavedSongEntry>) -> Unit)? = null
    ) {
        val normalized = SavedSongIdPolicy.normalizeInputToUrl(rawInput)
        if (normalized == null) {
            onComplete?.invoke(Result.failure(IllegalArgumentException("Enter a valid YouTube ID or song URL.")))
            return
        }
        val (pageUrl, trackId) = normalized
        val stub = OnlineTrack(
            title = "Song $trackId",
            artist = "YT Music",
            pageUrl = pageUrl,
            durationSeconds = 0L,
            thumbnailUrl = "https://i.ytimg.com/vi/$trackId/hqdefault.jpg".takeIf {
                NewPipeService.isYouTubeUrl(pageUrl)
            }.orEmpty(),
            service = if (NewPipeService.isYouTubeUrl(pageUrl)) OnlineService.YOUTUBE_MUSIC else OnlineService.SOUNDCLOUD,
            resolvedVideoId = if (NewPipeService.isYouTubeUrl(pageUrl)) trackId else ""
        )
        downloadTrack(stub, audioQuality, onComplete)
    }

    fun preloadSongsFully(
        tracks: List<OnlineTrack>,
        maxCount: Int,
        audioQuality: AudioQualityPreference = AudioQualityPreference.DEFAULT,
        onFinished: ((savedCount: Int, failedCount: Int) -> Unit)? = null
    ) {
        val targetCount = maxCount.coerceIn(0, 10)
        preloadJob?.cancel()
        if (targetCount <= 0 || tracks.isEmpty()) {
            _isPreloading.value = false
            _preloadStatus.value = null
            onFinished?.invoke(0, 0)
            return
        }
        val candidates = tracks
            .distinctBy { SavedSongIdPolicy.stableTrackId(it.pageUrl) }
            .take(targetCount)
            .filterNot { isSaved(it.pageUrl) }

        if (candidates.isEmpty()) {
            _isPreloading.value = false
            _preloadStatus.value = "All $targetCount song${if (targetCount == 1) "" else "s"} already saved"
            onFinished?.invoke(0, 0)
            return
        }

        preloadJob = scope.launch {
            _isPreloading.value = true
            var saved = 0
            var failed = 0
            candidates.forEachIndexed { idx, track ->
                _preloadStatus.value = "Saving ${idx + 1}/${candidates.size}: ${track.title}"
                val id = SavedSongIdPolicy.stableTrackId(track.pageUrl)
                val res = downloadInternal(track, id, audioQuality)
                if (res.isSuccess) saved++ else failed++
            }
            _isPreloading.value = false
            _preloadStatus.value = buildString {
                append("Saved $saved")
                if (failed > 0) append(" · $failed failed")
            }
            withContext(Dispatchers.Main) {
                onFinished?.invoke(saved, failed)
            }
        }
    }

    fun removeSavedSong(pageUrlOrId: String) {
        val targetId = SavedSongIdPolicy.stableTrackId(pageUrlOrId)
        scope.launch {
            writeMutex.withLock {
                val current = _savedEntries.value
                val match = current.firstOrNull { it.trackId == targetId || it.pageUrl == pageUrlOrId }
                    ?: return@withLock
                runCatching { File(songsDir, match.fileName).delete() }
                val updated = current.filterNot { it.trackId == match.trackId }
                _savedEntries.value = updated
                writeIndexToDisk(updated)
            }
        }
    }

    private suspend fun downloadInternal(
        track: OnlineTrack,
        trackId: String,
        audioQuality: AudioQualityPreference
    ): Result<SavedSongEntry> = withContext(Dispatchers.IO) {
        ensureNotificationChannel()
        val displayTitle = track.title.ifBlank { "Song $trackId" }
        _downloadingIds.update { it + trackId }
        _downloadProgress.update { it + (trackId to 0.04f) }
        _downloadMetrics.update {
            it + (trackId to ActiveDownloadMetric(id = trackId, title = displayTitle, progress = 0.04f, label = "Resolving stream…"))
        }
        postMusicProgressNotification(trackId, displayTitle, 4, "")
        var partFile: File? = null
        try {
            val streamResult = NewPipeService.resolveAudioStream(
                pageUrl = track.pageUrl,
                isFallback = false,
                sourcePageUrl = track.pageUrl,
                audioQuality = audioQuality
            )
            val resolved = when (streamResult) {
                is OnlineResult.Success -> streamResult.data
                is OnlineResult.Error -> {
                    postMusicFailedNotification(trackId, displayTitle, streamResult.message)
                    return@withContext Result.failure(IllegalStateException(streamResult.message))
                }
                is OnlineResult.Unavailable -> {
                    postMusicFailedNotification(trackId, displayTitle, streamResult.message)
                    return@withContext Result.failure(IllegalStateException(streamResult.message))
                }
                is OnlineResult.RateLimited -> {
                    postMusicFailedNotification(trackId, displayTitle, streamResult.message)
                    return@withContext Result.failure(IllegalStateException(streamResult.message))
                }
                is OnlineResult.Disabled -> {
                    postMusicFailedNotification(trackId, displayTitle, streamResult.message)
                    return@withContext Result.failure(IllegalStateException(streamResult.message))
                }
            }
            val downloadUrl = resolved.separateAudioUrl.ifBlank { resolved.streamUrl }
            val downloadMime = if (resolved.separateAudioUrl.isNotBlank() && resolved.separateAudioMime.isNotBlank()) {
                resolved.separateAudioMime
            } else {
                resolved.mimeType.ifBlank { "audio/mp4" }
            }
            if (downloadUrl.isBlank() || resolved.isYouTubeIframe) {
                val msg = "No downloadable audio stream found for this song."
                postMusicFailedNotification(trackId, displayTitle, msg)
                return@withContext Result.failure(IllegalStateException(msg))
            }

            if (!songsDir.exists()) songsDir.mkdirs()
            val ext = SavedSongIdPolicy.extensionForMime(downloadMime, downloadUrl)
            val finalName = "song_${trackId.replace(Regex("[^A-Za-z0-9_-]"), "_")}.$ext"
            val finalFile = File(songsDir, finalName)
            val tmpFile = File(songsDir, "$finalName.part")
            partFile = tmpFile

            val resolvedTitle = resolved.title.ifBlank { displayTitle }
            val isGoogleCdn = downloadUrl.contains("googlevideo.com", ignoreCase = true)
            val safeReferer = if (isGoogleCdn) "" else resolved.refererUrl

            var lastNotifMs = 0L
            val bytesWritten = streamToFile(downloadUrl, safeReferer, tmpFile) { done, total, speed, eta ->
                val pct = if (total > 0L) (done.toFloat() / total.toFloat()).coerceIn(0.05f, 0.99f) else 0.5f
                _downloadProgress.update { it + (trackId to pct) }
                _downloadMetrics.update {
                    it + (trackId to ActiveDownloadMetric(
                        id = trackId,
                        title = resolvedTitle,
                        progress = pct,
                        bytesDownloaded = done,
                        totalBytes = total,
                        speedBytesPerSec = speed,
                        etaSeconds = eta,
                        label = DownloadTelemetryPolicy.formatSpeedAndEta(speed, eta).ifBlank { "Downloading…" }
                    ))
                }
                val now = System.currentTimeMillis()
                if (now - lastNotifMs >= 650L) {
                    lastNotifMs = now
                    postMusicProgressNotification(
                        trackId = trackId,
                        title = resolvedTitle,
                        pct = (pct * 100f).toInt(),
                        detail = DownloadTelemetryPolicy.formatSpeedAndEta(speed, eta)
                    )
                }
            }
            if (bytesWritten <= 4_096L) {
                runCatching { tmpFile.delete() }
                val msg = "Downloaded audio file was empty or blocked."
                postMusicFailedNotification(trackId, resolvedTitle, msg)
                return@withContext Result.failure(IllegalStateException(msg))
            }
            if (!tmpFile.renameTo(finalFile)) {
                tmpFile.copyTo(finalFile, overwrite = true)
                tmpFile.delete()
            }

            val entry = SavedSongEntry(
                trackId = trackId,
                title = resolvedTitle,
                artist = resolved.artist.ifBlank { track.artist }.ifBlank { "YT Music" },
                pageUrl = track.pageUrl,
                durationSeconds = if (resolved.durationSeconds > 0L) resolved.durationSeconds else track.durationSeconds,
                thumbnailUrl = resolved.thumbnailUrl.ifBlank { track.thumbnailUrl },
                service = track.service,
                genre = resolved.genre.ifBlank { track.genre },
                uploaderUrl = track.uploaderUrl,
                fileName = finalName,
                mimeType = downloadMime,
                bitrateKbps = resolved.bitrateKbps,
                sizeBytes = finalFile.length(),
                savedAtMs = System.currentTimeMillis()
            )
            writeMutex.withLock {
                val updated = listOf(entry) + _savedEntries.value.filterNot { it.trackId == entry.trackId }
                _savedEntries.value = updated
                writeIndexToDisk(updated)
            }
            postMusicCompletedNotification(trackId, entry.title, entry.sizeBytes)
            Result.success(entry)
        } catch (ce: CancellationException) {
            runCatching { partFile?.delete() }
            cancelMusicNotification(trackId)
            throw ce
        } catch (t: Throwable) {
            Log.w(TAG, "Failed saving song $trackId: ${t.message}")
            runCatching { partFile?.delete() }
            postMusicFailedNotification(trackId, displayTitle, t.message ?: "Download failed")
            Result.failure(t)
        } finally {
            _downloadingIds.update { it - trackId }
            _downloadProgress.update { it - trackId }
            _downloadMetrics.update { it - trackId }
        }
    }

    private fun streamToFile(
        url: String,
        refererUrl: String,
        destFile: File,
        onTelemetry: (downloaded: Long, total: Long, speedBps: Long, etaSeconds: Long) -> Unit
    ): Long {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", NewPipeConfig.DEFAULT_USER_AGENT)
            .header("Accept", "*/*")
            .apply {
                if (refererUrl.isNotBlank()) header("Referer", refererUrl)
            }
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code} while saving song")
            }
            val body = resp.body ?: throw IllegalStateException("Empty audio response body")
            val contentLength = body.contentLength()
            var total = 0L
            val buf = ByteArray(64 * 1024)
            var lastSampleMs = System.currentTimeMillis()
            var lastSampleBytes = 0L
            var emaSpeed = 0L
            body.byteStream().use { input ->
                FileOutputStream(destFile, false).use { out ->
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        total += read
                        val now = System.currentTimeMillis()
                        val dt = now - lastSampleMs
                        if (dt >= 220L) {
                            val instSpeed = ((total - lastSampleBytes) * 1000L) / dt.coerceAtLeast(1L)
                            emaSpeed = if (emaSpeed <= 0L) instSpeed else ((emaSpeed * 6L + instSpeed * 4L) / 10L)
                            lastSampleMs = now
                            lastSampleBytes = total
                            val eta = DownloadTelemetryPolicy.estimateEtaSeconds(total, contentLength, emaSpeed)
                            onTelemetry(total, contentLength, emaSpeed, eta)
                        }
                    }
                    out.flush()
                }
            }
            onTelemetry(total, if (contentLength > 0L) contentLength else total, emaSpeed, 0L)
            return total
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(MUSIC_DL_CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        MUSIC_DL_CHANNEL_ID,
                        "Saved Song Downloads",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply { description = "Shows progress for songs saved to internal memory" }
                )
            }
        }
    }

    private fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return false
            }
        }
        return runCatching { NotificationManagerCompat.from(appContext).areNotificationsEnabled() }.getOrDefault(false)
    }

    private fun playlistPendingIntent(trackId: String): PendingIntent {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(GalaNotificationRoutes.EXTRA_NAVIGATE_DESTINATION, GalaNotificationRoutes.DEST_PLAYLISTS)
        }
        return PendingIntent.getActivity(
            appContext,
            trackId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun notifId(trackId: String): Int = MUSIC_DL_NOTIF_BASE + (trackId.hashCode() and 0x0FFF)

    @SuppressLint("MissingPermission")
    private fun postMusicProgressNotification(trackId: String, title: String, pct: Int, detail: String) {
        if (!canPostNotifications()) return
        runCatching {
            val text = if (detail.isNotBlank()) "$pct% · $detail" else "$pct% saved"
            val notif = NotificationCompat.Builder(appContext, MUSIC_DL_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setProgress(100, pct.coerceIn(0, 100), pct <= 0)
                .setContentIntent(playlistPendingIntent(trackId))
                .build()
            NotificationManagerCompat.from(appContext).notify(notifId(trackId), notif)
        }
    }

    @SuppressLint("MissingPermission")
    private fun postMusicCompletedNotification(trackId: String, title: String, sizeBytes: Long) {
        if (!canPostNotifications()) return
        runCatching {
            val sizeStr = String.format(java.util.Locale.US, "%.1f MB", sizeBytes / (1024f * 1024f))
            val notif = NotificationCompat.Builder(appContext, MUSIC_DL_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Saved to Playlists")
                .setContentText("$title · $sizeStr")
                .setAutoCancel(true)
                .setContentIntent(playlistPendingIntent(trackId))
                .build()
            NotificationManagerCompat.from(appContext).notify(notifId(trackId), notif)
        }
    }

    @SuppressLint("MissingPermission")
    private fun postMusicFailedNotification(trackId: String, title: String, reason: String) {
        if (!canPostNotifications()) return
        runCatching {
            val notif = NotificationCompat.Builder(appContext, MUSIC_DL_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle("Save failed: $title")
                .setContentText(reason)
                .setAutoCancel(true)
                .setContentIntent(playlistPendingIntent(trackId))
                .build()
            NotificationManagerCompat.from(appContext).notify(notifId(trackId), notif)
        }
    }

    private fun cancelMusicNotification(trackId: String) {
        runCatching { NotificationManagerCompat.from(appContext).cancel(notifId(trackId)) }
    }
}
