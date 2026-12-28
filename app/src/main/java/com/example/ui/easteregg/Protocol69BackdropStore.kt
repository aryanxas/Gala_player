package com.example.ui.easteregg

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.example.model.AtmosphereMode
import com.example.ui.theme.ExtractedArtColors
import com.example.ui.theme.GalaAtmosphereColors
import com.example.ui.theme.extractArtColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Persists user-picked images for THE 69 Effect inside app-private storage,
 * along with a matched dark neon color theme extracted from each photo.
 */
class Protocol69BackdropStore(private val context: Context) {
    private val backdropsDir: File by lazy { File(context.applicationContext.filesDir, "protocol69_backdrops").apply { mkdirs() } }
    private val indexFile: File by lazy { File(backdropsDir, "index.json") }
    private val tmpFile: File by lazy { File(backdropsDir, "index.json.tmp") }
    private val mutex = Mutex()
    @Volatile
    private var loaded = false

    private val _customSlides = MutableStateFlow<List<Protocol69Slide>>(emptyList())
    val customSlides: StateFlow<List<Protocol69Slide>> = _customSlides.asStateFlow()

    suspend fun loadIfNeeded() = withContext(Dispatchers.IO) {
        if (loaded) return@withContext
        mutex.withLock {
            if (loaded) return@withLock
            _customSlides.value = loadFromDisk()
            loaded = true
        }
    }

    suspend fun addBackdrops(uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext 0
        val added = mutableListOf<Protocol69Slide>()
        for (uri in uris) {
            val bitmap = decodeDownsampled(uri, maxDim = 1600) ?: continue
            val id = "custom_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val outFile = File(backdropsDir, "$id.jpg")
            val saved = runCatching {
                FileOutputStream(outFile).use { stream ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, stream)
                }
                true
            }.getOrDefault(false)
            val artColors = extractArtColors(bitmap)
            if (!bitmap.isRecycled) bitmap.recycle()
            if (!saved || !outFile.exists() || outFile.length() == 0L) {
                outFile.delete()
                continue
            }
            added.add(
                Protocol69Slide(
                    id = id,
                    assetName = "",
                    filePath = outFile.absolutePath,
                    atmosphere = buildAtmosphereFromArt(artColors),
                    isCustom = true
                )
            )
        }
        if (added.isNotEmpty()) {
            mutex.withLock {
                if (!loaded) {
                    _customSlides.value = loadFromDisk()
                    loaded = true
                }
                val next = _customSlides.value + added
                if (writeToDisk(next)) {
                    _customSlides.value = next
                } else {
                    added.forEach { slide -> slide.filePath?.let { runCatching { File(it).delete() } } }
                    return@withContext 0
                }
            }
        }
        added.size
    }

    suspend fun removeBackdrop(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!loaded) {
                _customSlides.value = loadFromDisk()
                loaded = true
            }
            val current = _customSlides.value
            val target = current.firstOrNull { it.id == id } ?: return@withLock
            val next = current.filterNot { it.id == id }
            if (writeToDisk(next)) {
                target.filePath?.let { path -> runCatching { File(path).delete() } }
                _customSlides.value = next
            }
        }
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!loaded) {
                _customSlides.value = loadFromDisk()
                loaded = true
            }
            val current = _customSlides.value
            if (writeToDisk(emptyList())) {
                current.forEach { slide ->
                    slide.filePath?.let { path -> runCatching { File(path).delete() } }
                }
                _customSlides.value = emptyList()
            }
        }
    }

    private fun loadFromDisk(): List<Protocol69Slide> = runCatching {
        if (!indexFile.exists()) return emptyList()
        val array = JSONArray(indexFile.readText())
        val loaded = mutableListOf<Protocol69Slide>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
            val path = obj.optString("path").takeIf { it.isNotBlank() } ?: continue
            val file = File(path)
            if (!file.exists() || file.length() == 0L) continue
            val primary = Color(obj.optInt("primary", 0xFFFF4FD8.toInt()))
            val secondary = Color(obj.optInt("secondary", 0xFF38BDF8.toInt()))
            val bgBase = Color(obj.optInt("bgBase", 0xFF090512.toInt()))
            val bgTop = Color(obj.optInt("bgTop", 0xFF1A0D2E.toInt()))
            loaded.add(
                Protocol69Slide(
                    id = id,
                    assetName = "",
                    filePath = path,
                    atmosphere = buildAtmosphere(primary, secondary, bgBase, bgTop),
                    isCustom = true
                )
            )
        }
        loaded
    }.getOrDefault(emptyList())

    private fun writeToDisk(slides: List<Protocol69Slide>): Boolean {
        return runCatching {
            val array = JSONArray()
            slides.forEach { slide ->
                val path = slide.filePath ?: return@forEach
                val obj = JSONObject()
                    .put("id", slide.id)
                    .put("path", path)
                    .put("primary", slide.atmosphere.primary.toArgb())
                    .put("secondary", slide.atmosphere.secondary.toArgb())
                    .put("bgBase", slide.atmosphere.backgroundBase.toArgb())
                    .put("bgTop", slide.atmosphere.backgroundTop.toArgb())
                array.put(obj)
            }
            val bytes = array.toString().toByteArray(Charsets.UTF_8)
            FileOutputStream(tmpFile, false).use { fos ->
                fos.write(bytes)
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            if (!tmpFile.renameTo(indexFile)) {
                tmpFile.copyTo(indexFile, overwrite = true)
                tmpFile.delete()
            }
            true
        }.getOrDefault(false)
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
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return@runCatching null

        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val rotated = applyExifRotation(decoded, orientation)
        val scale = maxDim.toFloat() / maxOf(rotated.width, rotated.height).coerceAtLeast(1)
        if (scale < 1f) {
            val targetW = (rotated.width * scale).toInt().coerceAtLeast(1)
            val targetH = (rotated.height * scale).toInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(rotated, targetW, targetH, true)
            if (scaled !== rotated && !rotated.isRecycled) rotated.recycle()
            scaled
        } else {
            rotated
        }
    }.getOrNull()

    private fun applyExifRotation(bitmap: Bitmap, orientation: Int): Bitmap {
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap && !bitmap.isRecycled) bitmap.recycle()
        return rotated
    }

    private fun buildAtmosphereFromArt(art: ExtractedArtColors): GalaAtmosphereColors {
        val primary = tuneColor(art.dominant, satMul = 1.08f, minL = 0.56f, maxL = 0.72f)
        val secondary = tuneColor(art.secondary, satMul = 0.96f, minL = 0.62f, maxL = 0.80f)
        val bgBase = tuneColor(art.ambient, satMul = 0.78f, minL = 0.03f, maxL = 0.06f)
        val bgTop = tuneColor(art.ambient, satMul = 0.92f, minL = 0.09f, maxL = 0.14f)
        return buildAtmosphere(primary, secondary, bgBase, bgTop)
    }

    private fun buildAtmosphere(
        primary: Color,
        secondary: Color,
        bgBase: Color,
        bgTop: Color
    ): GalaAtmosphereColors {
        val cardColor = Color(ColorUtils.blendARGB(bgBase.toArgb(), primary.toArgb(), 0.08f)).copy(alpha = 0.72f)
        val elevatedColor = Color(ColorUtils.blendARGB(bgTop.toArgb(), primary.toArgb(), 0.14f)).copy(alpha = 0.82f)
        val textSecondary = Color(ColorUtils.blendARGB(0xFFEAECEF.toInt(), primary.toArgb(), 0.18f))
        val textTertiary = Color(ColorUtils.blendARGB(0xFF9EA6B2.toInt(), primary.toArgb(), 0.22f))
        return GalaAtmosphereColors(
            mode = AtmosphereMode.OLED_NEON,
            backgroundBase = bgBase,
            backgroundTop = bgTop,
            surfaceCard = cardColor,
            surfaceElevated = elevatedColor,
            hairline = primary.copy(alpha = 0.34f),
            primary = primary,
            secondary = secondary,
            glowPrimary = primary.copy(alpha = 0.40f),
            glowSecondary = secondary.copy(alpha = 0.32f),
            textPrimary = Color(0xFFF9F7FC),
            textSecondary = textSecondary,
            textTertiary = textTertiary
        )
    }

    private fun tuneColor(color: Color, satMul: Float, minL: Float, maxL: Float): Color {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color.toArgb(), hsl)
        val baseSat = if (hsl[1] < 0.08f) 0.18f else hsl[1]
        hsl[1] = (baseSat * satMul).coerceIn(0f, 0.95f)
        hsl[2] = hsl[2].coerceIn(minL, maxL)
        return Color(ColorUtils.HSLToColor(hsl))
    }
}
