package com.example.ui.theme

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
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

private const val TAG = "GalaFontManager"

enum class FontScope(val label: String, val shortLabel: String) {
    UI_ONLY("App UI Only", "UI Only"),
    WHOLE_APP("Whole App (Titles + Lists + Player)", "Whole App")
}

enum class TextWeightLevel(
    val label: String,
    val stepBoost: Int,
    val previewSampleWeight: FontWeight
) {
    REGULAR("Regular", 0, FontWeight.Normal),
    MEDIUM("Medium", 1, FontWeight.Medium),
    SEMIBOLD("SemiBold", 2, FontWeight.SemiBold),
    BOLD("Bold", 3, FontWeight.Bold);

    companion object {
        fun fromName(raw: String?): TextWeightLevel =
            entries.firstOrNull { it.name == raw } ?: REGULAR
    }
}

/**
 * Pure-Kotlin helper that raises a base [FontWeight] by [steps] weight notches (100 per notch),
 * clamped within valid Android font weight bounds so text stays crisp and legible.
 */
fun shiftFontWeight(base: FontWeight?, steps: Int): FontWeight {
    val startWeight = (base ?: FontWeight.Normal).weight
    val boosted = (startWeight + steps.coerceIn(0, 4) * 100).coerceIn(100, 900)
    return when {
        boosted >= 850 -> FontWeight.Black
        boosted >= 750 -> FontWeight.ExtraBold
        boosted >= 650 -> FontWeight.Bold
        boosted >= 550 -> FontWeight.SemiBold
        boosted >= 450 -> FontWeight.Medium
        boosted >= 350 -> FontWeight.Normal
        boosted >= 250 -> FontWeight.Light
        boosted >= 150 -> FontWeight.ExtraLight
        else -> FontWeight.Thin
    }
}

enum class BuiltInFontPreset(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val assetOverrideFile: String?,
    val fallbackResId: Int?,
    val fallbackLabel: String,
    val sizeMultiplier: Float,
    val letterSpacingOffsetSp: Float
) {
    SYSTEM_DEFAULT(
        id = "system_default",
        displayName = "System Default",
        subtitle = "Native Android sans-serif",
        assetOverrideFile = null,
        fallbackResId = null,
        fallbackLabel = "System",
        sizeMultiplier = 1.0f,
        letterSpacingOffsetSp = 0.0f
    ),
    AGENCY_FB(
        id = "agency_fb",
        displayName = "Agency FB",
        subtitle = "Tall condensed geometric",
        assetOverrideFile = "agency_fb.ttf",
        fallbackResId = R.font.barlow_condensed,
        fallbackLabel = "Barlow Condensed",
        sizeMultiplier = 1.04f,
        letterSpacingOffsetSp = 0.12f
    ),
    COMIC_SANS(
        id = "comic_sans",
        displayName = "Comic Sans",
        subtitle = "Playful rounded casual",
        assetOverrideFile = "comic_sans.ttf",
        fallbackResId = R.font.comic_neue,
        fallbackLabel = "Comic Neue",
        sizeMultiplier = 0.94f,
        letterSpacingOffsetSp = -0.10f
    ),
    NOTHING_DOT(
        id = "nothing_dot",
        displayName = "Nothing Dot",
        subtitle = "Dot-matrix display style",
        assetOverrideFile = "ndot.ttf",
        fallbackResId = R.font.doto,
        fallbackLabel = "Doto",
        sizeMultiplier = 0.91f,
        letterSpacingOffsetSp = -0.22f
    )
}

@Immutable
data class CustomFontEntry(
    val id: String,
    val displayName: String,
    val fileName: String
) {
    val selectionId: String get() = "custom:$id"
}

@Immutable
data class ResolvedFontOption(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val badge: String, // "System", "Built-in", "Fallback", "Imported"
    val fontFamily: FontFamily,
    val sizeMultiplier: Float,
    val letterSpacingOffsetSp: Float,
    val customEntry: CustomFontEntry? = null
)

@Immutable
data class ActiveFontMeta(
    val id: String = BuiltInFontPreset.SYSTEM_DEFAULT.id,
    val displayName: String = BuiltInFontPreset.SYSTEM_DEFAULT.displayName,
    val scope: FontScope = FontScope.WHOLE_APP
)

val LocalActiveFontMeta = staticCompositionLocalOf { ActiveFontMeta() }

/**
 * Resolves built-in presets (checking optional drop-in files under app/src/main/assets/fonts/ first,
 * then bundled Google Font fallbacks in res/font/) and imported .ttf/.otf files stored in app-private storage.
 */
object GalaFontResolver {
    private val cache = HashMap<String, Pair<Boolean, FontFamily>>()
    @Volatile
    private var cachedAssetFonts: Set<String>? = null

    fun hasAssetFont(context: Context, fileName: String): Boolean {
        val fonts = cachedAssetFonts ?: runCatching {
            context.assets.list("fonts")?.toSet().orEmpty()
        }.getOrDefault(emptySet()).also { cachedAssetFonts = it }
        return fileName in fonts
    }

    fun resolveBuiltIn(context: Context, preset: BuiltInFontPreset): Pair<String, FontFamily> {
        if (preset == BuiltInFontPreset.SYSTEM_DEFAULT) {
            return "System" to FontFamily.Default
        }
        val key = "builtin:${preset.id}"
        cache[key]?.let { (usingOverride, family) ->
            val badge = if (usingOverride) "Built-in" else "Fallback"
            return badge to family
        }

        // 1. Check optional original binary in app/src/main/assets/fonts/<file>
        val overrideFile = preset.assetOverrideFile
        if (overrideFile != null && hasAssetFont(context, overrideFile)) {
            val loaded = runCatching {
                val tf = android.graphics.Typeface.createFromAsset(context.assets, "fonts/$overrideFile")
                FontFamily(tf)
            }.onFailure { err ->
                Log.w(TAG, "Failed loading bundled asset fonts/$overrideFile, falling back: ${err.message}")
            }.getOrNull()
            if (loaded != null) {
                cache[key] = true to loaded
                return "Built-in" to loaded
            }
        }

        // 2. Fall back to locally bundled Google Font in res/font/
        val resId = preset.fallbackResId
        if (resId != null) {
            val loaded = runCatching {
                FontFamily(
                    Font(resId, FontWeight.Normal),
                    Font(resId, FontWeight.Medium),
                    Font(resId, FontWeight.SemiBold),
                    Font(resId, FontWeight.Bold)
                )
            }.onFailure { err ->
                Log.w(TAG, "Failed loading fallback font ${preset.fallbackLabel}: ${err.message}")
            }.getOrNull()
            if (loaded != null) {
                cache[key] = false to loaded
                return "Fallback" to loaded
            }
        }

        return "System" to FontFamily.Default
    }

    fun resolveCustom(file: File): FontFamily {
        val key = "custom:${file.absolutePath}:${file.lastModified()}"
        cache[key]?.let { return it.second }
        val family = runCatching {
            if (!file.exists() || file.length() <= 0L) return FontFamily.Default
            val tf = android.graphics.Typeface.createFromFile(file)
            FontFamily(tf)
        }.onFailure { err ->
            Log.w(TAG, "Failed loading custom font ${file.name}, using system default: ${err.message}")
        }.getOrDefault(FontFamily.Default)
        cache[key] = true to family
        return family
    }

    fun allOptions(
        context: Context,
        customFonts: List<CustomFontEntry>,
        fontStore: CustomFontStore
    ): List<ResolvedFontOption> {
        val builtIns = BuiltInFontPreset.entries.map { preset ->
            val (badge, family) = resolveBuiltIn(context, preset)
            val subtitle = if (badge == "Fallback") {
                "${preset.subtitle} · using ${preset.fallbackLabel}"
            } else preset.subtitle
            ResolvedFontOption(
                id = preset.id,
                displayName = preset.displayName,
                subtitle = subtitle,
                badge = badge,
                fontFamily = family,
                sizeMultiplier = preset.sizeMultiplier,
                letterSpacingOffsetSp = preset.letterSpacingOffsetSp
            )
        }
        val imported = customFonts.map { entry ->
            ResolvedFontOption(
                id = entry.selectionId,
                displayName = entry.displayName,
                subtitle = "Imported font · offline ready",
                badge = "Imported",
                fontFamily = resolveCustom(fontStore.fileFor(entry)),
                sizeMultiplier = 0.98f,
                letterSpacingOffsetSp = 0.0f,
                customEntry = entry
            )
        }
        return builtIns + imported
    }

    fun findOption(
        context: Context,
        selectedId: String,
        customFonts: List<CustomFontEntry>,
        fontStore: CustomFontStore
    ): ResolvedFontOption {
        val options = allOptions(context, customFonts, fontStore)
        return options.firstOrNull { it.id == selectedId } ?: options.first()
    }
}

/**
 * Applies a [ResolvedFontOption] and [FontScope] across Material 3 Typography
 * with gentle per-font size & letter-spacing tuning so labels, BPM values, and bottom nav never clip.
 * Vector icons (Icons.Rounded.*) are unaffected.
 */
fun buildGalaTypography(
    option: ResolvedFontOption,
    scope: FontScope,
    textWeightLevel: TextWeightLevel = TextWeightLevel.REGULAR
): Typography {
    val boost = textWeightLevel.stepBoost
    if (option.id == BuiltInFontPreset.SYSTEM_DEFAULT.id) {
        fun TextStyle.sysWeighted(): TextStyle = copy(
            fontFamily = FontFamily.Default,
            fontWeight = if (boost > 0) shiftFontWeight(fontWeight, boost) else fontWeight
        )
        return Typography(
            displayLarge = GalaTypography.displayLarge.sysWeighted(),
            displayMedium = GalaTypography.displayMedium.sysWeighted(),
            displaySmall = GalaTypography.displaySmall.sysWeighted(),
            headlineLarge = GalaTypography.headlineLarge.sysWeighted(),
            headlineMedium = GalaTypography.headlineMedium.sysWeighted(),
            headlineSmall = GalaTypography.headlineSmall.sysWeighted(),
            titleLarge = GalaTypography.titleLarge.sysWeighted(),
            titleMedium = GalaTypography.titleMedium.sysWeighted(),
            titleSmall = GalaTypography.titleSmall.sysWeighted(),
            bodyLarge = GalaTypography.bodyLarge.sysWeighted(),
            bodyMedium = GalaTypography.bodyMedium.sysWeighted(),
            bodySmall = GalaTypography.bodySmall.sysWeighted(),
            labelLarge = GalaTypography.labelLarge.sysWeighted(),
            labelMedium = GalaTypography.labelMedium.sysWeighted(),
            labelSmall = GalaTypography.labelSmall.sysWeighted()
        )
    }

    fun TextStyle.tuned(applyFont: Boolean): TextStyle {
        val weighted = if (boost > 0) shiftFontWeight(fontWeight, boost) else fontWeight
        if (!applyFont) return copy(fontWeight = weighted)
        val scaledSize = (fontSize.value * option.sizeMultiplier).sp
        val scaledLine = (lineHeight.value * option.sizeMultiplier).sp
        val baseLs = if (letterSpacing.isSp) letterSpacing.value else 0f
        return copy(
            fontFamily = option.fontFamily,
            fontWeight = weighted,
            fontSize = scaledSize,
            lineHeight = scaledLine,
            letterSpacing = (baseLs + option.letterSpacingOffsetSp).sp
        )
    }

    val whole = scope == FontScope.WHOLE_APP
    return Typography(
        displayLarge = GalaTypography.displayLarge.tuned(true),
        displayMedium = GalaTypography.displayMedium.tuned(true),
        displaySmall = GalaTypography.displaySmall.tuned(true),
        headlineLarge = GalaTypography.headlineLarge.tuned(true),
        headlineMedium = GalaTypography.headlineMedium.tuned(true),
        headlineSmall = GalaTypography.headlineSmall.tuned(true),
        titleLarge = GalaTypography.titleLarge.tuned(true),
        titleMedium = GalaTypography.titleMedium.tuned(whole),
        titleSmall = GalaTypography.titleSmall.tuned(whole),
        bodyLarge = GalaTypography.bodyLarge.tuned(whole),
        bodyMedium = GalaTypography.bodyMedium.tuned(whole),
        bodySmall = GalaTypography.bodySmall.tuned(whole),
        labelLarge = GalaTypography.labelLarge.tuned(true),
        labelMedium = GalaTypography.labelMedium.tuned(whole),
        labelSmall = GalaTypography.labelSmall.tuned(whole)
    )
}

/**
 * Local app-private store for imported `.ttf` / `.otf` fonts (zero broad storage permissions).
 */
class CustomFontStore(private val context: Context) {
    private val fontsDir: File by lazy { File(context.applicationContext.filesDir, "custom_fonts").apply { mkdirs() } }
    private val registryFile: File by lazy { File(fontsDir, "registry.json") }
    private val tmpFile: File by lazy { File(fontsDir, "registry.json.tmp") }
    private val mutex = Mutex()
    @Volatile
    private var loaded = false

    private val _fonts = MutableStateFlow<List<CustomFontEntry>>(emptyList())
    val fonts: StateFlow<List<CustomFontEntry>> = _fonts.asStateFlow()

    suspend fun loadIfNeeded() = withContext(Dispatchers.IO) {
        if (loaded) return@withContext
        mutex.withLock {
            if (loaded) return@withLock
            _fonts.value = readRegistry()
            loaded = true
        }
    }

    fun fileFor(entry: CustomFontEntry): File = File(fontsDir, entry.fileName)

    private fun readRegistry(): List<CustomFontEntry> {
        if (!registryFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(registryFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val name = obj.optString("displayName").trim()
                    val file = obj.optString("fileName").trim()
                    if (id.isNotEmpty() && name.isNotEmpty() && file.isNotEmpty()) {
                        val f = File(fontsDir, file)
                        if (f.exists() && f.length() > 0L) {
                            add(CustomFontEntry(id, name, file))
                        }
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeRegistry(list: List<CustomFontEntry>): Boolean {
        return runCatching {
            val arr = JSONArray()
            list.forEach { entry ->
                arr.put(
                    JSONObject().apply {
                        put("id", entry.id)
                        put("displayName", entry.displayName)
                        put("fileName", entry.fileName)
                    }
                )
            }
            val bytes = arr.toString().toByteArray(Charsets.UTF_8)
            FileOutputStream(tmpFile, false).use { fos ->
                fos.write(bytes)
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            if (!tmpFile.renameTo(registryFile)) {
                tmpFile.copyTo(registryFile, overwrite = true)
                tmpFile.delete()
            }
            true
        }.getOrDefault(false)
    }

    suspend fun importFont(uri: Uri, displayName: String, originalFileName: String? = null): Result<CustomFontEntry> =
        withContext(Dispatchers.IO) {
            runCatching {
                val id = UUID.randomUUID().toString().take(8)
                val ext = when {
                    originalFileName?.endsWith(".otf", ignoreCase = true) == true -> "otf"
                    else -> "ttf"
                }
                val targetName = "font_$id.$ext"
                val destFile = File(fontsDir, targetName)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    destFile.outputStream().use { output -> input.copyTo(output) }
                } ?: error("Could not read the selected font file.")

                if (destFile.length() <= 128L) {
                    destFile.delete()
                    error("Selected file is empty or not a valid font.")
                }

                // Validate that Android can actually parse this typeface before persisting
                val validated = runCatching {
                    android.graphics.Typeface.createFromFile(destFile)
                }.getOrNull()
                if (validated == null) {
                    destFile.delete()
                    error("This file could not be loaded as a .ttf or .otf font.")
                }

                val cleanName = displayName.trim().ifBlank {
                    originalFileName?.substringBeforeLast('.')?.replace('_', ' ')?.trim() ?: "Custom Font"
                }.take(28)

                val entry = CustomFontEntry(id = id, displayName = cleanName, fileName = targetName)
                mutex.withLock {
                    if (!loaded) {
                        _fonts.value = readRegistry()
                        loaded = true
                    }
                    val updated = _fonts.value + entry
                    if (writeRegistry(updated)) {
                        _fonts.value = updated
                    } else {
                        destFile.delete()
                        error("Could not save font registry.")
                    }
                }
                entry
            }
        }

    suspend fun deleteFont(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!loaded) {
                _fonts.value = readRegistry()
                loaded = true
            }
            val current = _fonts.value
            val target = current.firstOrNull { it.id == id } ?: return@withLock
            val updated = current.filterNot { it.id == id }
            if (writeRegistry(updated)) {
                runCatching { fileFor(target).delete() }
                _fonts.value = updated
            }
        }
    }
}
