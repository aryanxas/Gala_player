package com.example.data.preferences

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

data class TrackOverrides(
    val customTitles: Map<String, String> = emptyMap(),
    val customArtPaths: Map<String, String> = emptyMap(),
    val customAppLogoPath: String? = null
)

/**
 * Persists user-edited song titles and custom uploaded cover art paths keyed by track fingerprint.
 * Kept in app-private storage so overrides survive library rescans, restarts, and require zero Room migrations.
 */
class TrackOverridesStore(private val context: Context) {
    private val storeFile: File by lazy { File(context.applicationContext.filesDir, "track_overrides.json") }
    private val tmpFile: File by lazy { File(context.applicationContext.filesDir, "track_overrides.json.tmp") }
    private val artDir: File by lazy { File(context.applicationContext.filesDir, "custom_art").apply { mkdirs() } }
    private val mutex = Mutex()
    @Volatile
    private var loaded = false

    private val _overrides = MutableStateFlow(TrackOverrides())
    val overrides: StateFlow<TrackOverrides> = _overrides.asStateFlow()

    suspend fun loadIfNeeded() = withContext(Dispatchers.IO) {
        if (loaded) return@withContext
        mutex.withLock {
            if (loaded) return@withLock
            _overrides.value = readFromDisk()
            loaded = true
        }
    }

    private fun readFromDisk(): TrackOverrides {
        if (!storeFile.exists()) return TrackOverrides()
        return runCatching {
            val root = JSONObject(storeFile.readText(Charsets.UTF_8))
            val titles = mutableMapOf<String, String>()
            root.optJSONObject("titles")?.let { obj ->
                obj.keys().forEach { key ->
                    val v = obj.optString(key).trim()
                    if (v.isNotEmpty()) titles[key] = v
                }
            }
            val arts = mutableMapOf<String, String>()
            root.optJSONObject("arts")?.let { obj ->
                obj.keys().forEach { key ->
                    val path = obj.optString(key).trim()
                    if (path.isNotEmpty() && File(path).exists()) arts[key] = path
                }
            }
            val logoPath = root.optString("appLogo").trim().takeIf { it.isNotEmpty() && File(it).exists() }
            TrackOverrides(customTitles = titles, customArtPaths = arts, customAppLogoPath = logoPath)
        }.getOrDefault(TrackOverrides())
    }

    private fun writeToDisk(state: TrackOverrides): Boolean {
        return runCatching {
            val root = JSONObject()
            val titlesObj = JSONObject()
            state.customTitles.forEach { (k, v) -> titlesObj.put(k, v) }
            val artsObj = JSONObject()
            state.customArtPaths.forEach { (k, v) -> artsObj.put(k, v) }
            root.put("titles", titlesObj)
            root.put("arts", artsObj)
            if (!state.customAppLogoPath.isNullOrBlank()) {
                root.put("appLogo", state.customAppLogoPath)
            }
            val bytes = root.toString().toByteArray(Charsets.UTF_8)
            FileOutputStream(tmpFile, false).use { fos ->
                fos.write(bytes)
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            if (!tmpFile.renameTo(storeFile)) {
                tmpFile.copyTo(storeFile, overwrite = true)
                tmpFile.delete()
            }
            true
        }.getOrDefault(false)
    }

    suspend fun setCustomTitle(fingerprint: String, newTitle: String?) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!loaded) {
                _overrides.value = readFromDisk()
                loaded = true
            }
            val current = _overrides.value
            val cleaned = newTitle?.trim().orEmpty()
            val updatedTitles = current.customTitles.toMutableMap()
            if (cleaned.isEmpty()) updatedTitles.remove(fingerprint) else updatedTitles[fingerprint] = cleaned
            val next = current.copy(customTitles = updatedTitles)
            if (writeToDisk(next)) {
                _overrides.value = next
            }
        }
    }

    suspend fun saveCustomArtwork(fingerprint: String, sourceUri: Uri): String? = withContext(Dispatchers.IO) {
        val decoded = decodeDownsampled(sourceUri, maxDim = 720) ?: return@withContext null
        val safeKey = sha1Short(fingerprint)
        val outFile = File(artDir, "cover_${safeKey}_${System.currentTimeMillis()}.jpg")
        val saved = runCatching {
            FileOutputStream(outFile).use { stream ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 90, stream)
            }
            true
        }.getOrDefault(false)
        if (!decoded.isRecycled) decoded.recycle()
        if (!saved) {
            outFile.delete()
            return@withContext null
        }

        mutex.withLock {
            if (!loaded) {
                _overrides.value = readFromDisk()
                loaded = true
            }
            val current = _overrides.value
            val updatedArts = current.customArtPaths.toMutableMap().apply {
                put(fingerprint, outFile.absolutePath)
            }
            val next = current.copy(customArtPaths = updatedArts)
            if (writeToDisk(next)) {
                current.customArtPaths[fingerprint]?.let { oldPath ->
                    runCatching { if (oldPath != outFile.absolutePath) File(oldPath).delete() }
                }
                _overrides.value = next
                outFile.absolutePath
            } else {
                outFile.delete()
                null
            }
        }
    }

    suspend fun removeCustomArtwork(fingerprint: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!loaded) {
                _overrides.value = readFromDisk()
                loaded = true
            }
            val current = _overrides.value
            val removed = current.customArtPaths[fingerprint]
            val updatedArts = current.customArtPaths.toMutableMap().apply { remove(fingerprint) }
            val next = current.copy(customArtPaths = updatedArts)
            if (writeToDisk(next)) {
                if (removed != null) runCatching { File(removed).delete() }
                _overrides.value = next
            }
        }
    }

    suspend fun saveCustomAppLogo(sourceUri: Uri): String? = withContext(Dispatchers.IO) {
        val decoded = decodeDownsampled(sourceUri, maxDim = 512) ?: return@withContext null
        val outFile = File(artDir, "app_logo_${System.currentTimeMillis()}.png")
        val saved = runCatching {
            FileOutputStream(outFile).use { stream ->
                decoded.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
            true
        }.getOrDefault(false)
        if (!decoded.isRecycled) decoded.recycle()
        if (!saved) {
            outFile.delete()
            return@withContext null
        }

        mutex.withLock {
            if (!loaded) {
                _overrides.value = readFromDisk()
                loaded = true
            }
            val current = _overrides.value
            val next = current.copy(customAppLogoPath = outFile.absolutePath)
            if (writeToDisk(next)) {
                current.customAppLogoPath?.let { oldPath ->
                    runCatching { if (oldPath != outFile.absolutePath) File(oldPath).delete() }
                }
                _overrides.value = next
                outFile.absolutePath
            } else {
                outFile.delete()
                null
            }
        }
    }

    suspend fun removeCustomAppLogo() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!loaded) {
                _overrides.value = readFromDisk()
                loaded = true
            }
            val current = _overrides.value
            val oldPath = current.customAppLogoPath
            val next = current.copy(customAppLogoPath = null)
            if (writeToDisk(next)) {
                oldPath?.let { runCatching { File(it).delete() } }
                _overrides.value = next
            }
        }
    }

    private fun decodeDownsampled(uri: Uri, maxDim: Int): Bitmap? = runCatching {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) return@runCatching null

        var sample = 1
        while ((rawW / sample) > maxDim * 2 || (rawH / sample) > maxDim * 2) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return@runCatching null

        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxDim) return@runCatching bitmap
        val scale = maxDim.toFloat() / largest.toFloat()
        val resized = Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
            true
        )
        if (resized !== bitmap && !bitmap.isRecycled) bitmap.recycle()
        resized
    }.getOrNull()

    private fun sha1Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }
}
