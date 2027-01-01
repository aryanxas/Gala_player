package com.example.video

import android.app.PendingIntent
import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Self-contained repository for scanning local device videos via MediaStore,
 * loading & caching video thumbnails, managing hidden/private folders, video playlists,
 * resume positions, aliases, and GALA Video Player settings.
 */
class VideoPlayerStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): VideoPlayerSettings {
        val resume = runCatching {
            VideoResumeMode.valueOf(prefs.getString(KEY_RESUME_MODE, VideoResumeMode.ASK.name) ?: VideoResumeMode.ASK.name)
        }.getOrDefault(VideoResumeMode.ASK)
        val orientation = runCatching {
            VideoOrientationMode.valueOf(
                prefs.getString(KEY_ORIENTATION, VideoOrientationMode.LANDSCAPE.name)
                    ?: VideoOrientationMode.LANDSCAPE.name
            )
        }.getOrDefault(VideoOrientationMode.LANDSCAPE)
        val aspect = runCatching {
            VideoAspectMode.valueOf(
                prefs.getString(KEY_SAVED_ASPECT, VideoAspectMode.FIT.name) ?: VideoAspectMode.FIT.name
            )
        }.getOrDefault(VideoAspectMode.FIT)
        val sortField = runCatching {
            VideoSortField.valueOf(
                prefs.getString(KEY_SORT_FIELD, VideoSortField.NAME.name) ?: VideoSortField.NAME.name
            )
        }.getOrDefault(VideoSortField.NAME)

        return VideoPlayerSettings(
            showNomediaFiles = prefs.getBoolean(KEY_SHOW_NOMEDIA, false),
            showHiddenFiles = prefs.getBoolean(KEY_SHOW_HIDDEN, false),
            resumeMode = resume,
            rememberBrightness = prefs.getBoolean(KEY_REMEMBER_BRIGHTNESS, true),
            savedBrightness = prefs.getFloat(KEY_SAVED_BRIGHTNESS, -1f),
            rememberBackgroundPlay = prefs.getBoolean(KEY_REMEMBER_BG_PLAY, false),
            rememberAspectRatio = prefs.getBoolean(KEY_REMEMBER_ASPECT, true),
            savedAspectMode = aspect,
            rememberSpeed = prefs.getBoolean(KEY_REMEMBER_SPEED, false),
            savedSpeed = prefs.getFloat(KEY_SAVED_SPEED, 1.0f).coerceIn(0.25f, 3.0f),
            defaultOrientation = orientation,
            seekStepSeconds = prefs.getInt(KEY_SEEK_STEP, 10).coerceIn(5, 60),
            autoplayNext = prefs.getBoolean(KEY_AUTOPLAY_NEXT, true),
            autoPip = prefs.getBoolean(KEY_AUTO_PIP, false),
            showRemainingTime = prefs.getBoolean(KEY_SHOW_REMAINING, true),
            showClock = prefs.getBoolean(KEY_SHOW_CLOCK, true),
            showBattery = prefs.getBoolean(KEY_SHOW_BATTERY, true),
            gestureControl = prefs.getBoolean(KEY_GESTURES, true),
            preferredAudioLanguage = prefs.getString(KEY_AUDIO_LANG, "System default") ?: "System default",
            showSubtitles = prefs.getBoolean(KEY_SHOW_SUBTITLES, true),
            preferredSubtitleLanguage = prefs.getString(KEY_SUB_LANG, "No language preference") ?: "No language preference",
            showRecentlyPlayed = prefs.getBoolean(KEY_SHOW_RECENT, true),
            showFloatingPlayButton = prefs.getBoolean(KEY_SHOW_FLOATING_BTN, true),
            isGridLayout = prefs.getBoolean(KEY_GRID_LAYOUT, false),
            sortField = sortField,
            sortAscending = prefs.getBoolean(KEY_SORT_ASC, true),
            subtitleStyle = VideoSubtitleStyle(
                size = SubtitleSize.fromName(prefs.getString(KEY_SUB_SIZE, null)),
                color = SubtitleColorPreset.fromName(prefs.getString(KEY_SUB_COLOR, null)),
                background = SubtitleBgMode.fromName(prefs.getString(KEY_SUB_BG, null)),
                position = SubtitlePosition.fromName(prefs.getString(KEY_SUB_POS, null)),
                positionMode = SubtitlePositionMode.fromName(prefs.getString(KEY_SUB_POS_MODE, null)),
                customX = prefs.getFloat(KEY_SUB_POS_X, VideoSubtitleStyle.DEFAULT_CUSTOM_X).coerceIn(0f, 1f),
                customY = prefs.getFloat(KEY_SUB_POS_Y, VideoSubtitleStyle.DEFAULT_CUSTOM_Y).coerceIn(0f, 1f)
            ),
            vaultAutoLockMode = VaultAutoLockMode.fromName(prefs.getString(KEY_VAULT_AUTOLOCK, null))
        )
    }

    fun saveSettings(s: VideoPlayerSettings) {
        prefs.edit()
            .putBoolean(KEY_SHOW_NOMEDIA, s.showNomediaFiles)
            .putBoolean(KEY_SHOW_HIDDEN, s.showHiddenFiles)
            .putString(KEY_RESUME_MODE, s.resumeMode.name)
            .putBoolean(KEY_REMEMBER_BRIGHTNESS, s.rememberBrightness)
            .putFloat(KEY_SAVED_BRIGHTNESS, s.savedBrightness)
            .putBoolean(KEY_REMEMBER_BG_PLAY, s.rememberBackgroundPlay)
            .putBoolean(KEY_REMEMBER_ASPECT, s.rememberAspectRatio)
            .putString(KEY_SAVED_ASPECT, s.savedAspectMode.name)
            .putBoolean(KEY_REMEMBER_SPEED, s.rememberSpeed)
            .putFloat(KEY_SAVED_SPEED, s.savedSpeed)
            .putString(KEY_ORIENTATION, s.defaultOrientation.name)
            .putInt(KEY_SEEK_STEP, s.seekStepSeconds)
            .putBoolean(KEY_AUTOPLAY_NEXT, s.autoplayNext)
            .putBoolean(KEY_AUTO_PIP, s.autoPip)
            .putBoolean(KEY_SHOW_REMAINING, s.showRemainingTime)
            .putBoolean(KEY_SHOW_CLOCK, s.showClock)
            .putBoolean(KEY_SHOW_BATTERY, s.showBattery)
            .putBoolean(KEY_GESTURES, s.gestureControl)
            .putString(KEY_AUDIO_LANG, s.preferredAudioLanguage)
            .putBoolean(KEY_SHOW_SUBTITLES, s.showSubtitles)
            .putString(KEY_SUB_LANG, s.preferredSubtitleLanguage)
            .putBoolean(KEY_SHOW_RECENT, s.showRecentlyPlayed)
            .putBoolean(KEY_SHOW_FLOATING_BTN, s.showFloatingPlayButton)
            .putBoolean(KEY_GRID_LAYOUT, s.isGridLayout)
            .putString(KEY_SORT_FIELD, s.sortField.name)
            .putBoolean(KEY_SORT_ASC, s.sortAscending)
            .putString(KEY_SUB_SIZE, s.subtitleStyle.size.name)
            .putString(KEY_SUB_COLOR, s.subtitleStyle.color.name)
            .putString(KEY_SUB_BG, s.subtitleStyle.background.name)
            .putString(KEY_SUB_POS, s.subtitleStyle.position.name)
            .putString(KEY_SUB_POS_MODE, s.subtitleStyle.positionMode.name)
            .putFloat(KEY_SUB_POS_X, s.subtitleStyle.customX.coerceIn(0f, 1f))
            .putFloat(KEY_SUB_POS_Y, s.subtitleStyle.customY.coerceIn(0f, 1f))
            .putString(KEY_VAULT_AUTOLOCK, s.vaultAutoLockMode.name)
            .apply()
    }

    fun loadHiddenFolders(): Set<String> =
        prefs.getStringSet(KEY_HIDDEN_FOLDERS, emptySet())?.toSet().orEmpty()

    fun saveHiddenFolders(paths: Set<String>) {
        prefs.edit().putStringSet(KEY_HIDDEN_FOLDERS, paths).apply()
    }

    fun loadPrivateFolders(): Set<String> =
        prefs.getStringSet(KEY_PRIVATE_FOLDERS, emptySet())?.toSet().orEmpty()

    fun savePrivateFolders(paths: Set<String>) {
        prefs.edit().putStringSet(KEY_PRIVATE_FOLDERS, paths).apply()
    }

    fun loadPrivateVideos(): Set<String> =
        prefs.getStringSet(KEY_PRIVATE_VIDEOS, emptySet())?.toSet().orEmpty()

    fun savePrivateVideos(keys: Set<String>) {
        prefs.edit().putStringSet(KEY_PRIVATE_VIDEOS, keys).apply()
    }

    fun loadHiddenVideos(): Set<String> =
        prefs.getStringSet(KEY_HIDDEN_VIDEOS, emptySet())?.toSet().orEmpty()

    fun saveHiddenVideos(keys: Set<String>) {
        prefs.edit().putStringSet(KEY_HIDDEN_VIDEOS, keys).apply()
    }

    fun loadAliases(): Map<String, String> {
        val raw = prefs.getString(KEY_ALIASES_JSON, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val map = linkedMapOf<String, String>()
            val it = obj.keys()
            while (it.hasNext()) {
                val k = it.next()
                map[k] = obj.optString(k)
            }
            map
        }.getOrDefault(emptyMap())
    }

    fun saveAliases(map: Map<String, String>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString(KEY_ALIASES_JSON, obj.toString()).apply()
    }

    fun loadPlaylists(): List<VideoPlaylist> {
        val raw = prefs.getString(KEY_PLAYLISTS_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").ifBlank { UUID.randomUUID().toString() }
                    val name = o.optString("name").ifBlank { "Playlist" }
                    val keysArr = o.optJSONArray("keys") ?: JSONArray()
                    val keys = buildList {
                        for (j in 0 until keysArr.length()) {
                            val k = keysArr.optString(j)
                            if (k.isNotBlank()) add(k)
                        }
                    }
                    add(VideoPlaylist(id = id, name = name, videoKeys = keys))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun savePlaylists(playlists: List<VideoPlaylist>) {
        val arr = JSONArray()
        playlists.forEach { pl ->
            val o = JSONObject()
            o.put("id", pl.id)
            o.put("name", pl.name)
            val keysArr = JSONArray()
            pl.videoKeys.distinct().forEach { keysArr.put(it) }
            o.put("keys", keysArr)
            arr.put(o)
        }
        prefs.edit().putString(KEY_PLAYLISTS_JSON, arr.toString()).apply()
    }

    fun loadRecentKeys(): List<String> {
        val raw = prefs.getString(KEY_RECENT_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i)
                    if (s.isNotBlank()) add(s)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun recordRecent(videoKey: String) {
        val updated = (listOf(videoKey) + loadRecentKeys().filterNot { it == videoKey }).take(40)
        val arr = JSONArray()
        updated.forEach { arr.put(it) }
        prefs.edit().putString(KEY_RECENT_JSON, arr.toString()).apply()
    }

    private fun legacyPosKey(videoKey: String): String = "$KEY_POS_PREFIX${videoKey.hashCode()}"

    private fun posKey(videoKey: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(videoKey.toByteArray(Charsets.UTF_8))
        val hex = buildString(16) {
            for (i in 0 until 8) {
                val b = digest[i].toInt() and 0xFF
                append("0123456789abcdef"[b ushr 4])
                append("0123456789abcdef"[b and 0x0F])
            }
        }
        return "$KEY_POS_V2_PREFIX$hex"
    }

    fun getPosition(videoKey: String): Long {
        val v2Key = posKey(videoKey)
        if (prefs.contains(v2Key)) {
            return prefs.getLong(v2Key, 0L)
        }
        // Backward-compatible fallback for positions saved before SHA-256 keys
        return prefs.getLong(legacyPosKey(videoKey), 0L)
    }

    fun savePosition(videoKey: String, positionMs: Long, durationMs: Long) {
        val safePos = if (durationMs > 0L && positionMs >= durationMs - 3_000L) 0L else positionMs.coerceAtLeast(0L)
        prefs.edit().putLong(posKey(videoKey), safePos).apply()
    }

    /** Removes a moved/vaulted/deleted video key from recent history, playlists, hidden/private sets, aliases, and saved position. */
    fun removeVideoKeyFromAllStores(videoKey: String) {
        val nextRecent = loadRecentKeys().filterNot { it == videoKey }
        val arr = JSONArray()
        nextRecent.forEach { arr.put(it) }
        val nextHidden = loadHiddenVideos() - videoKey
        val nextPrivate = loadPrivateVideos() - videoKey
        val nextAliases = loadAliases().toMutableMap().apply { remove(videoKey) }
        val aliasObj = JSONObject().apply { nextAliases.forEach { (k, v) -> put(k, v) } }
        val nextPlaylists = loadPlaylists().map { pl ->
            pl.copy(videoKeys = pl.videoKeys.filterNot { it == videoKey })
        }
        savePlaylists(nextPlaylists)
        prefs.edit()
            .putString(KEY_RECENT_JSON, arr.toString())
            .putStringSet(KEY_HIDDEN_VIDEOS, nextHidden)
            .putStringSet(KEY_PRIVATE_VIDEOS, nextPrivate)
            .putString(KEY_ALIASES_JSON, aliasObj.toString())
            .remove(posKey(videoKey))
            .remove(legacyPosKey(videoKey))
            .remove(trackMemKey(videoKey))
            .apply()
    }

    private fun trackMemKey(videoKey: String): String =
        "$KEY_TRACK_MEM_PREFIX${posKey(videoKey).removePrefix(KEY_POS_V2_PREFIX)}"

    private fun isVaultKey(videoKey: String): Boolean =
        videoKey.startsWith("${VaultVideoEntry.VAULT_URI_SCHEME}:") || videoKey.isBlank()

    fun getTrackMemory(videoKey: String): VideoTrackMemory? {
        if (isVaultKey(videoKey)) return null
        val raw = prefs.getString(trackMemKey(videoKey), null) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            VideoTrackMemory(
                audioTrackId = o.optString("audioId").takeIf { it.isNotBlank() },
                audioLanguage = o.optString("audioLang").takeIf { it.isNotBlank() },
                subtitleTrackId = o.optString("subId").takeIf { it.isNotBlank() },
                subtitleLanguage = o.optString("subLang").takeIf { it.isNotBlank() },
                subtitlesEnabled = if (o.has("subEnabled")) o.optBoolean("subEnabled") else null,
                externalSubtitleUri = o.optString("extUri").takeIf { it.isNotBlank() },
                externalSubtitleName = o.optString("extName").takeIf { it.isNotBlank() },
                subtitleOffsetMs = o.optLong("subOffsetMs", 0L).coerceIn(-10_000L, 10_000L)
            )
        }.getOrNull()
    }

    fun saveTrackMemory(videoKey: String, memory: VideoTrackMemory) {
        if (isVaultKey(videoKey)) return
        val o = JSONObject().apply {
            memory.audioTrackId?.let { put("audioId", it) }
            memory.audioLanguage?.let { put("audioLang", it) }
            memory.subtitleTrackId?.let { put("subId", it) }
            memory.subtitleLanguage?.let { put("subLang", it) }
            memory.subtitlesEnabled?.let { put("subEnabled", it) }
            memory.externalSubtitleUri?.let { put("extUri", it) }
            memory.externalSubtitleName?.let { put("extName", it) }
            put("subOffsetMs", memory.subtitleOffsetMs.coerceIn(-10_000L, 10_000L))
        }
        prefs.edit().putString(trackMemKey(videoKey), o.toString()).apply()
    }

    fun getVaultFailedAttempts(): Int = prefs.getInt(KEY_VAULT_FAILED_ATTEMPTS, 0).coerceAtLeast(0)

    fun getVaultLockoutUntilMs(): Long = prefs.getLong(KEY_VAULT_LOCKOUT_UNTIL, 0L).coerceAtLeast(0L)

    fun recordVaultFailedAttempt(nowEpochMs: Long = System.currentTimeMillis()): Long {
        val nextCount = getVaultFailedAttempts() + 1
        val durationMs = VaultCooldownPolicy.cooldownDurationMs(nextCount)
        val lockoutUntil = if (durationMs > 0L) nowEpochMs + durationMs else 0L
        prefs.edit()
            .putInt(KEY_VAULT_FAILED_ATTEMPTS, nextCount)
            .putLong(KEY_VAULT_LOCKOUT_UNTIL, lockoutUntil)
            .apply()
        return lockoutUntil
    }

    fun clearVaultFailures() {
        prefs.edit()
            .remove(KEY_VAULT_FAILED_ATTEMPTS)
            .remove(KEY_VAULT_LOCKOUT_UNTIL)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "gala_video_player_prefs"
        private const val KEY_SHOW_NOMEDIA = "show_nomedia"
        private const val KEY_SHOW_HIDDEN = "show_hidden"
        private const val KEY_RESUME_MODE = "resume_mode"
        private const val KEY_REMEMBER_BRIGHTNESS = "remember_brightness"
        private const val KEY_SAVED_BRIGHTNESS = "saved_brightness"
        private const val KEY_REMEMBER_BG_PLAY = "remember_bg_play"
        private const val KEY_REMEMBER_ASPECT = "remember_aspect"
        private const val KEY_SAVED_ASPECT = "saved_aspect"
        private const val KEY_REMEMBER_SPEED = "remember_speed"
        private const val KEY_SAVED_SPEED = "saved_speed"
        private const val KEY_ORIENTATION = "default_orientation"
        private const val KEY_SEEK_STEP = "seek_step_sec"
        private const val KEY_AUTOPLAY_NEXT = "autoplay_next"
        private const val KEY_AUTO_PIP = "auto_pip"
        private const val KEY_SHOW_REMAINING = "show_remaining"
        private const val KEY_SHOW_CLOCK = "show_clock"
        private const val KEY_SHOW_BATTERY = "show_battery"
        private const val KEY_GESTURES = "gestures"
        private const val KEY_AUDIO_LANG = "audio_lang"
        private const val KEY_SHOW_SUBTITLES = "show_subtitles"
        private const val KEY_SUB_LANG = "sub_lang"
        private const val KEY_SHOW_RECENT = "show_recent"
        private const val KEY_SHOW_FLOATING_BTN = "show_floating_btn"
        private const val KEY_GRID_LAYOUT = "grid_layout"
        private const val KEY_SORT_FIELD = "sort_field"
        private const val KEY_SORT_ASC = "sort_asc"
        private const val KEY_HIDDEN_FOLDERS = "hidden_folders"
        private const val KEY_PRIVATE_FOLDERS = "private_folders"
        private const val KEY_HIDDEN_VIDEOS = "hidden_videos"
        private const val KEY_PRIVATE_VIDEOS = "private_videos"
        private const val KEY_ALIASES_JSON = "aliases_json"
        private const val KEY_PLAYLISTS_JSON = "playlists_json"
        private const val KEY_RECENT_JSON = "recent_json"
        private const val KEY_POS_PREFIX = "pos_"
        private const val KEY_POS_V2_PREFIX = "pos2_"
        private const val KEY_TRACK_MEM_PREFIX = "tmem_"
        private const val KEY_SUB_SIZE = "sub_style_size"
        private const val KEY_SUB_COLOR = "sub_style_color"
        private const val KEY_SUB_BG = "sub_style_bg"
        private const val KEY_SUB_POS = "sub_style_pos"
        private const val KEY_SUB_POS_MODE = "subtitle_pos_mode"
        private const val KEY_SUB_POS_X = "subtitle_pos_x"
        private const val KEY_SUB_POS_Y = "subtitle_pos_y"
        private const val KEY_VAULT_AUTOLOCK = "vault_autolock_mode"
        private const val KEY_VAULT_FAILED_ATTEMPTS = "vault_failed_attempts"
        private const val KEY_VAULT_LOCKOUT_UNTIL = "vault_lockout_until"
    }
}

object VideoLibraryRepository {
    private val videoExtensions = setOf(
        "mp4", "mkv", "mov", "avi", "webm", "flv", "f4v", "wmv", "asf",
        "m4v", "3gp", "3g2", "ts", "mts", "m2ts", "mpg", "mpeg", "vob",
        "ogv", "rm", "rmvb", "divx", "xvid", "mxf", "dv", "hevc", "h264",
        "wtv", "dat"
    )

    fun mimeTypeForExtension(fileNameOrPath: String): String {
        return when (fileNameOrPath.substringAfterLast('.', "").lowercase(Locale.US)) {
            "mp4", "m4v", "f4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "avi", "divx", "xvid" -> "video/x-msvideo"
            "flv" -> "video/x-flv"
            "wmv" -> "video/x-ms-wmv"
            "asf" -> "video/x-ms-asf"
            "3gp" -> "video/3gpp"
            "3g2" -> "video/3gpp2"
            "ts", "mts", "m2ts" -> "video/mp2t"
            "mpg", "mpeg", "vob", "dat" -> "video/mpeg"
            "ogv" -> "video/ogg"
            "mxf" -> "application/mxf"
            "m3u8" -> "application/x-mpegURL"
            "mpd" -> "application/dash+xml"
            "rm", "rmvb" -> "application/vnd.rn-realmedia"
            else -> "video/*"
        }
    }

    // Shared in-memory thumbnail cache (strict 18 MB byte budget using allocationByteCount)
    private val thumbCache = object : LruCache<String, Bitmap>(18 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
    }
    private val thumbScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlightThumbs = ConcurrentHashMap<String, Deferred<Bitmap?>>()

    suspend fun scanVideos(
        context: Context,
        settings: VideoPlayerSettings
    ): List<LocalVideoItem> = withContext(Dispatchers.IO) {
        val result = LinkedHashMap<String, LocalVideoItem>()

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.DATE_ADDED)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            add(MediaStore.Video.Media.MIME_TYPE)
            @Suppress("DEPRECATION")
            add(MediaStore.Video.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
                add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            }
        }.toTypedArray()

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                } else -1
                val bucketCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                } else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(collection, id)
                    val rawPath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                    val relPath = if (relCol >= 0) cursor.getString(relCol).orEmpty() else ""
                    val bucketName = if (bucketCol >= 0) cursor.getString(bucketCol).orEmpty() else ""
                    val file = rawPath.takeIf { it.isNotBlank() }?.let { File(it) }
                    val fileName = file?.name?.takeIf { it.isNotBlank() }
                        ?: cursor.getString(nameCol)?.takeIf { it.isNotBlank() }
                        ?: "video_$id.mp4"
                    val isDotHidden = fileName.startsWith(".") || rawPath.contains("/.")
                    if (isDotHidden && !settings.showHiddenFiles) continue

                    val folderPath = file?.parent?.takeIf { it.isNotBlank() }
                        ?: relPath.trimEnd('/').ifBlank { bucketName.ifBlank { "Internal Storage" } }
                    val folderName = file?.parentFile?.name?.takeIf { it.isNotBlank() }
                        ?: bucketName.ifBlank {
                            folderPath.substringAfterLast('/').ifBlank { "Videos" }
                        }

                    val item = LocalVideoItem(
                        id = id,
                        contentUri = uri,
                        fileName = fileName,
                        folderPath = folderPath,
                        folderName = folderName,
                        fullPath = rawPath,
                        sizeBytes = cursor.getLong(sizeCol).coerceAtLeast(0L),
                        durationMs = cursor.getLong(durCol).coerceAtLeast(0L),
                        dateAddedSec = cursor.getLong(dateCol).coerceAtLeast(0L),
                        width = cursor.getInt(wCol).coerceAtLeast(0),
                        height = cursor.getInt(hCol).coerceAtLeast(0),
                        mimeType = cursor.getString(mimeCol)?.takeIf { it.isNotBlank() }
                            ?: mimeTypeForExtension(fileName),
                        isHiddenFile = isDotHidden
                    )
                    result[item.stableKey] = item
                }
            }
        }

        // Optional lightweight direct-disk pass when user enables .nomedia or hidden files
        if (settings.showNomediaFiles || settings.showHiddenFiles) {
            runCatching {
                val root = Environment.getExternalStorageDirectory()
                if (root != null && root.exists() && root.canRead()) {
                    scanDirectoryForExtraVideos(
                        dir = root,
                        maxDepth = 5,
                        depth = 0,
                        includeNomedia = settings.showNomediaFiles,
                        includeHidden = settings.showHiddenFiles,
                        out = result
                    )
                }
            }
        }

        result.values.toList()
    }

    private fun scanDirectoryForExtraVideos(
        dir: File,
        maxDepth: Int,
        depth: Int,
        includeNomedia: Boolean,
        includeHidden: Boolean,
        out: MutableMap<String, LocalVideoItem>
    ) {
        if (depth > maxDepth || !dir.isDirectory || !dir.canRead()) return
        val name = dir.name
        if (name.equals(PrivateVaultManager.VAULT_DIR_NAME, ignoreCase = true)) return
        if (name.startsWith(".") && !includeHidden) return
        if (name.equals("data", ignoreCase = true) && dir.parentFile?.name.equals("Android", ignoreCase = true)) return
        if (name.equals("obb", ignoreCase = true) && dir.parentFile?.name.equals("Android", ignoreCase = true)) return

        val children = dir.listFiles() ?: return
        val hasNomedia = children.any { it.name.equals(".nomedia", ignoreCase = true) }
        if (hasNomedia && !includeNomedia) return

        for (child in children) {
            if (child.isDirectory) {
                scanDirectoryForExtraVideos(child, maxDepth, depth + 1, includeNomedia, includeHidden, out)
            } else if (child.isFile) {
                val ext = child.extension.lowercase(Locale.US)
                if (ext !in videoExtensions) continue
                val isHidden = child.name.startsWith(".") || child.absolutePath.contains("/.")
                if (isHidden && !includeHidden) continue
                val abs = child.absolutePath
                if (out.containsKey(abs)) continue
                out[abs] = LocalVideoItem(
                    id = abs.hashCode().toLong(),
                    contentUri = Uri.fromFile(child),
                    fileName = child.name,
                    folderPath = child.parent.orEmpty(),
                    folderName = child.parentFile?.name.orEmpty().ifBlank { "Videos" },
                    fullPath = abs,
                    sizeBytes = child.length().coerceAtLeast(0L),
                    durationMs = 0L,
                    dateAddedSec = (child.lastModified() / 1000L).coerceAtLeast(0L),
                    width = 0,
                    height = 0,
                    mimeType = mimeTypeForExtension(child.name),
                    isHiddenFile = isHidden
                )
            }
        }
    }

    fun groupIntoFolders(videos: List<LocalVideoItem>): List<VideoFolder> {
        return videos
            .groupBy { it.folderPath }
            .map { (path, items) ->
                val name = items.firstOrNull()?.folderName ?: path.substringAfterLast('/').ifBlank { "Videos" }
                VideoFolder(
                    folderPath = path,
                    name = name,
                    videos = items,
                    totalSizeBytes = items.sumOf { it.sizeBytes },
                    latestDateSec = items.maxOfOrNull { it.dateAddedSec } ?: 0L
                )
            }
    }

    suspend fun loadThumbnail(context: Context, video: LocalVideoItem): Bitmap? {
        val key = video.stableKey
        thumbCache.get(key)?.let { return it }

        val appCtx = context.applicationContext
        val deferred = synchronized(inFlightThumbs) {
            inFlightThumbs[key]?.let { return@synchronized it }
            thumbScope.async(start = kotlinx.coroutines.CoroutineStart.LAZY) {
                try {
                    thumbCache.get(key)?.let { return@async it }
                    val bmp = runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && video.contentUri.scheme == "content") {
                            appCtx.contentResolver.loadThumbnail(video.contentUri, Size(320, 180), null)
                        } else {
                            null
                        }
                    }.getOrNull() ?: runCatching {
                        val retriever = MediaMetadataRetriever()
                        try {
                            if (video.contentUri.scheme == "file" && video.fullPath.isNotBlank()) {
                                retriever.setDataSource(video.fullPath)
                            } else {
                                retriever.setDataSource(appCtx, video.contentUri)
                            }
                            val frameTimeUs = if (video.durationMs > 2_000L) 1_000_000L else 0L
                            val raw = retriever.getFrameAtTime(frameTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            if (raw != null && raw.width > 360) {
                                val targetW = 320
                                val targetH = ((raw.height.toFloat() / raw.width.toFloat()) * targetW).toInt().coerceAtLeast(1)
                                val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
                                if (scaled !== raw) raw.recycle()
                                scaled
                            } else {
                                raw
                            }
                        } finally {
                            runCatching { retriever.release() }
                        }
                    }.getOrNull()

                    if (bmp != null) {
                        thumbCache.put(key, bmp)
                    }
                    bmp
                } finally {
                    synchronized(inFlightThumbs) { inFlightThumbs.remove(key) }
                }
            }.also { inFlightThumbs[key] = it }
        }
        deferred.start()
        return deferred.await()
    }

    fun shareVideo(context: Context, video: LocalVideoItem) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = video.mimeType.ifBlank { "video/*" }
            putExtra(Intent.EXTRA_STREAM, video.contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share ${video.fileName}"))
        }
    }

    fun shareFolder(context: Context, folder: VideoFolder) {
        val uris = ArrayList<Uri>(folder.videos.map { it.contentUri })
        if (uris.isEmpty()) return
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = "video/*"
                putExtra(Intent.EXTRA_STREAM, uris.first())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "video/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Share ${folder.name}"))
        }
    }

    fun openInExternalPlayer(context: Context, video: LocalVideoItem): Boolean {
        if (video.contentUri.scheme == VaultVideoEntry.VAULT_URI_SCHEME) return false
        val uri = when {
            video.contentUri.scheme == "content" -> video.contentUri
            video.fullPath.isNotBlank() -> runCatching {
                androidx.core.content.FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    File(video.fullPath)
                )
            }.getOrDefault(video.contentUri)
            else -> video.contentUri
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, video.mimeType.ifBlank { mimeTypeForExtension(video.fileName) })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        return runCatching {
            context.startActivity(Intent.createChooser(intent, "Open ${video.fileName}"))
            true
        }.getOrDefault(false)
    }

    suspend fun deleteVideo(context: Context, video: LocalVideoItem): Boolean =
        deleteVideoWithResult(context, video).first

    suspend fun deleteVideoWithResult(
        context: Context,
        video: LocalVideoItem
    ): Pair<Boolean, IntentSender?> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        if (video.contentUri.scheme == "content") {
            val directDeleted = runCatching {
                appCtx.contentResolver.delete(video.contentUri, null, null) > 0
            }.getOrElse { err ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && err is RecoverableSecurityException) {
                    return@withContext false to err.userAction.actionIntent.intentSender
                }
                false
            }
            if (directDeleted) {
                thumbCache.remove(video.stableKey)
                return@withContext true to null
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val pending: PendingIntent? = runCatching {
                    MediaStore.createDeleteRequest(appCtx.contentResolver, listOf(video.contentUri))
                }.getOrNull()
                if (pending != null) {
                    return@withContext false to pending.intentSender
                }
            }
            false to null
        } else if (video.fullPath.isNotBlank()) {
            val deleted = runCatching { File(video.fullPath).delete() }.getOrDefault(false)
            if (deleted) thumbCache.remove(video.stableKey)
            deleted to null
        } else {
            false to null
        }
    }

    fun createBatchDeleteIntentSender(
        context: Context,
        videos: List<LocalVideoItem>
    ): IntentSender? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val contentUris = videos.map { it.contentUri }.filter { it.scheme == "content" }
        if (contentUris.isEmpty()) return null
        return runCatching {
            MediaStore.createDeleteRequest(context.applicationContext.contentResolver, contentUris).intentSender
        }.getOrNull()
    }

    fun removeFromThumbCache(key: String) {
        thumbCache.remove(key)
    }
}
