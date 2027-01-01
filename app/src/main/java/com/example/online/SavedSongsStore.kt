package com.example.online

import android.content.Context
import android.util.Log
import com.example.playback.AudioQualityPreference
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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

private const val TAG = "SavedSongsStore"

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
        _downloadingIds.update { it + trackId }
        _downloadProgress.update { it + (trackId to 0.04f) }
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
                is OnlineResult.Error -> return@withContext Result.failure(IllegalStateException(streamResult.message))
                is OnlineResult.Unavailable -> return@withContext Result.failure(IllegalStateException(streamResult.message))
                is OnlineResult.RateLimited -> return@withContext Result.failure(IllegalStateException(streamResult.message))
                is OnlineResult.Disabled -> return@withContext Result.failure(IllegalStateException(streamResult.message))
            }
            val downloadUrl = resolved.separateAudioUrl.ifBlank { resolved.streamUrl }
            val downloadMime = if (resolved.separateAudioUrl.isNotBlank() && resolved.separateAudioMime.isNotBlank()) {
                resolved.separateAudioMime
            } else {
                resolved.mimeType.ifBlank { "audio/mp4" }
            }
            if (downloadUrl.isBlank() || resolved.isYouTubeIframe) {
                return@withContext Result.failure(IllegalStateException("No downloadable audio stream found for this song."))
            }

            if (!songsDir.exists()) songsDir.mkdirs()
            val ext = SavedSongIdPolicy.extensionForMime(downloadMime, downloadUrl)
            val finalName = "song_${trackId.replace(Regex("[^A-Za-z0-9_-]"), "_")}.$ext"
            val finalFile = File(songsDir, finalName)
            val tmpFile = File(songsDir, "$finalName.part")
            partFile = tmpFile

            val bytesWritten = streamToFile(downloadUrl, resolved.refererUrl, tmpFile) { pct ->
                _downloadProgress.update { it + (trackId to pct.coerceIn(0.05f, 0.99f)) }
            }
            if (bytesWritten <= 4_096L) {
                runCatching { tmpFile.delete() }
                return@withContext Result.failure(IllegalStateException("Downloaded audio file was empty or blocked."))
            }
            if (!tmpFile.renameTo(finalFile)) {
                tmpFile.copyTo(finalFile, overwrite = true)
                tmpFile.delete()
            }

            val entry = SavedSongEntry(
                trackId = trackId,
                title = resolved.title.ifBlank { track.title }.ifBlank { "Song $trackId" },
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
            Result.success(entry)
        } catch (ce: CancellationException) {
            runCatching { partFile?.delete() }
            throw ce
        } catch (t: Throwable) {
            Log.w(TAG, "Failed saving song $trackId: ${t.message}")
            runCatching { partFile?.delete() }
            Result.failure(t)
        } finally {
            _downloadingIds.update { it - trackId }
            _downloadProgress.update { it - trackId }
        }
    }

    private fun streamToFile(
        initialUrl: String,
        refererUrl: String,
        destFile: File,
        onProgress: (Float) -> Unit
    ): Long {
        var currentUrl = initialUrl
        var redirects = 0
        while (redirects < 6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 12_000
                readTimeout = 20_000
                requestMethod = "GET"
                setRequestProperty("User-Agent", NewPipeConfig.DEFAULT_USER_AGENT)
                setRequestProperty("Accept", "*/*")
                if (refererUrl.isNotBlank()) {
                    setRequestProperty("Referer", refererUrl)
                }
            }
            try {
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val loc = conn.getHeaderField("Location").orEmpty()
                    if (loc.isBlank()) throw IllegalStateException("Empty redirect location ($code)")
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code while saving song")
                }
                val contentLength = conn.contentLengthLong
                var total = 0L
                val buf = ByteArray(16 * 1024)
                var lastReport = 0L
                conn.inputStream.use { input ->
                    FileOutputStream(destFile, false).use { out ->
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            total += read
                            if (contentLength > 0L && total - lastReport >= 32 * 1024) {
                                lastReport = total
                                onProgress(total.toFloat() / contentLength.toFloat())
                            }
                        }
                        out.flush()
                    }
                }
                onProgress(1f)
                return total
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Too many redirects while saving song")
    }
}
