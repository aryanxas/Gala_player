package com.example.ui.theme

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.os.PowerManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import com.example.model.AtmosphereMode

@Immutable
data class ExtractedArtColors(
    val dominant: Color = Color(0xFF00E5FF),
    val secondary: Color = Color(0xFF22D3EE),
    val ambient: Color = Color(0xFF071A21),
    val hasArt: Boolean = false
)

@Immutable
data class GalaAtmosphereColors(
    val mode: AtmosphereMode,
    val backgroundBase: Color,
    val backgroundTop: Color,
    val surfaceCard: Color,
    val surfaceElevated: Color,
    val hairline: Color,
    val primary: Color,
    val secondary: Color,
    val glowPrimary: Color,
    val glowSecondary: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val onPrimary: Color = Color(0xFF04080C)
)

val LocalGalaAtmosphere = compositionLocalOf {
    GalaAtmosphereColors(
        mode = AtmosphereMode.VELVET,
        backgroundBase = Color(0xFF05070A),
        backgroundTop = Color(0xFF0B1218),
        surfaceCard = Color(0xFF0D131A),
        surfaceElevated = Color(0xFF131C26),
        hairline = Color(0x2600E5FF),
        primary = Color(0xFF00E5FF),
        secondary = Color(0xFF38BDF8),
        glowPrimary = Color(0x4400E5FF),
        glowSecondary = Color(0x2E0EA5E9),
        textPrimary = Color(0xFFF3F8FA),
        textSecondary = Color(0xFF9FB2BD),
        textTertiary = Color(0xFF5D707B)
    )
}

val GalaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp)
)

fun extractArtColors(bitmap: Bitmap?): ExtractedArtColors {
    if (bitmap == null || bitmap.isRecycled) return ExtractedArtColors()
    return runCatching {
        val softwareBitmap = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            bitmap.config == Bitmap.Config.HARDWARE
        ) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
        } else {
            bitmap
        }
        val palette = Palette.from(softwareBitmap)
            .maximumColorCount(24)
            .resizeBitmapArea(96 * 96)
            .generate()
        val vibrant = palette.vibrantSwatch?.rgb
            ?: palette.lightVibrantSwatch?.rgb
            ?: palette.darkVibrantSwatch?.rgb
            ?: palette.dominantSwatch?.rgb
            ?: 0xFF00E5FF.toInt()
        val secondary = palette.lightVibrantSwatch?.rgb?.takeIf { it != vibrant }
            ?: palette.mutedSwatch?.rgb?.takeIf { it != vibrant }
            ?: palette.lightMutedSwatch?.rgb?.takeIf { it != vibrant }
            ?: palette.darkVibrantSwatch?.rgb
            ?: vibrant
        val dark = palette.darkMutedSwatch?.rgb
            ?: palette.darkVibrantSwatch?.rgb
            ?: palette.dominantSwatch?.rgb
            ?: 0xFF071A21.toInt()
        if (softwareBitmap !== bitmap && !softwareBitmap.isRecycled) {
            softwareBitmap.recycle()
        }
        ExtractedArtColors(
            dominant = Color(vibrant),
            secondary = Color(secondary),
            ambient = Color(dark),
            hasArt = true
        )
    }.getOrDefault(ExtractedArtColors())
}

private fun tuneHsl(color: Color, saturationMul: Float, minLightness: Float, maxLightness: Float): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    val baseSat = if (hsl[1] < 0.08f) 0.14f else hsl[1]
    hsl[1] = (baseSat * saturationMul).coerceIn(0f, 0.95f)
    hsl[2] = hsl[2].coerceIn(minLightness, maxLightness)
    return Color(ColorUtils.HSLToColor(hsl))
}

private fun contrastInkFor(background: Color): Color {
    val lum = ColorUtils.calculateLuminance(background.toArgb())
    return if (lum < 0.42) Color(0xFFF6FAFC) else Color(0xFF04080C)
}

fun computeTargetAtmosphere(
    mode: AtmosphereMode,
    dynamicArtEnabled: Boolean,
    artColors: ExtractedArtColors
): GalaAtmosphereColors {
    val obsidianCyan = Color(0xFF00E5FF)
    val obsidianTeal = Color(0xFF22D3EE)
    val useDynamicArt = dynamicArtEnabled && artColors.hasArt
    val sourcePrimary = if (useDynamicArt) artColors.dominant else obsidianCyan
    val sourceSecondary = if (useDynamicArt) artColors.secondary else obsidianTeal
    val sourceAmbient = if (useDynamicArt) artColors.ambient else Color(0xFF081D24)

    return when (mode) {
        AtmosphereMode.VELVET -> {
            val pri = tuneHsl(
                sourcePrimary,
                saturationMul = if (useDynamicArt) 0.78f else 1.15f,
                minLightness = if (useDynamicArt) 0.58f else 0.54f,
                maxLightness = if (useDynamicArt) 0.72f else 0.68f
            )
            val sec = tuneHsl(
                sourceSecondary,
                saturationMul = if (useDynamicArt) 0.72f else 1.05f,
                minLightness = 0.56f,
                maxLightness = 0.72f
            )
            val bgBase = if (useDynamicArt) {
                lerp(Color(0xFF060709), tuneHsl(sourceAmbient, 0.50f, 0.05f, 0.10f), 0.58f)
            } else {
                Color(0xFF05070A)
            }
            val bgTop = if (useDynamicArt) {
                lerp(Color(0xFF0B1016), tuneHsl(sourcePrimary, 0.56f, 0.13f, 0.21f), 0.62f)
            } else {
                Color(0xFF0B1218)
            }
            val cardBg = if (useDynamicArt) {
                lerp(Color(0xFF0D1116), tuneHsl(sourceAmbient, 0.46f, 0.09f, 0.15f), 0.46f)
            } else {
                Color(0xFF0D131A)
            }
            val elevatedBg = if (useDynamicArt) {
                lerp(Color(0xFF131920), tuneHsl(sourceAmbient, 0.46f, 0.13f, 0.20f), 0.48f)
            } else {
                Color(0xFF131C26)
            }
            GalaAtmosphereColors(
                mode = mode,
                backgroundBase = bgBase,
                backgroundTop = bgTop,
                surfaceCard = cardBg,
                surfaceElevated = elevatedBg,
                hairline = pri.copy(alpha = if (useDynamicArt) 0.18f else 0.22f),
                primary = pri,
                secondary = sec,
                glowPrimary = pri.copy(alpha = if (useDynamicArt) 0.34f else 0.44f),
                glowSecondary = sec.copy(alpha = if (useDynamicArt) 0.20f else 0.26f),
                textPrimary = Color(0xFFF5F8FA),
                textSecondary = lerp(Color(0xFFA7B5BD), pri, if (useDynamicArt) 0.10f else 0f),
                textTertiary = Color(0xFF6E7D86),
                onPrimary = contrastInkFor(pri)
            )
        }
        AtmosphereMode.OLED_NEON -> {
            val pri = tuneHsl(
                sourcePrimary,
                saturationMul = if (useDynamicArt) 0.86f else 1.28f,
                minLightness = if (useDynamicArt) 0.58f else 0.54f,
                maxLightness = if (useDynamicArt) 0.72f else 0.66f
            )
            val sec = tuneHsl(
                sourceSecondary,
                saturationMul = if (useDynamicArt) 0.80f else 1.20f,
                minLightness = 0.56f,
                maxLightness = 0.72f
            )
            GalaAtmosphereColors(
                mode = mode,
                backgroundBase = Color(0xFF000000),
                backgroundTop = Color(0xFF000000),
                surfaceCard = if (useDynamicArt) lerp(Color(0xFF07090C), pri, 0.05f) else Color(0xFF070A0E),
                surfaceElevated = if (useDynamicArt) lerp(Color(0xFF0E1318), pri, 0.09f) else Color(0xFF0E141B),
                hairline = pri.copy(alpha = if (useDynamicArt) 0.24f else 0.32f),
                primary = pri,
                secondary = sec,
                glowPrimary = pri.copy(alpha = if (useDynamicArt) 0.40f else 0.56f),
                glowSecondary = sec.copy(alpha = if (useDynamicArt) 0.24f else 0.34f),
                textPrimary = Color(0xFFFFFFFF),
                textSecondary = lerp(Color(0xFFAAC0CC), pri, if (useDynamicArt) 0.10f else 0f),
                textTertiary = Color(0xFF687882),
                onPrimary = contrastInkFor(pri)
            )
        }
        AtmosphereMode.MATTE_CHARCOAL -> {
            val pri = tuneHsl(
                sourcePrimary,
                saturationMul = if (useDynamicArt) 0.62f else 0.78f,
                minLightness = 0.64f,
                maxLightness = 0.78f
            )
            val sec = tuneHsl(
                sourceSecondary,
                saturationMul = if (useDynamicArt) 0.56f else 0.68f,
                minLightness = 0.64f,
                maxLightness = 0.78f
            )
            val bgBase = if (useDynamicArt) {
                lerp(Color(0xFF101114), tuneHsl(sourceAmbient, 0.24f, 0.08f, 0.12f), 0.28f)
            } else Color(0xFF101114)
            val bgTop = if (useDynamicArt) {
                lerp(Color(0xFF141619), tuneHsl(sourcePrimary, 0.26f, 0.11f, 0.15f), 0.28f)
            } else Color(0xFF141619)
            GalaAtmosphereColors(
                mode = mode,
                backgroundBase = bgBase,
                backgroundTop = bgTop,
                surfaceCard = if (useDynamicArt) lerp(Color(0xFF23262C), pri, 0.03f) else Color(0xFF23262C),
                surfaceElevated = if (useDynamicArt) lerp(Color(0xFF2E323A), pri, 0.05f) else Color(0xFF2E323A),
                hairline = Color.Transparent,
                primary = pri,
                secondary = sec,
                glowPrimary = pri.copy(alpha = 0.12f),
                glowSecondary = sec.copy(alpha = 0.05f),
                textPrimary = Color(0xFFECF3F6),
                textSecondary = Color(0xFFA6B4BC),
                textTertiary = Color(0xFF72808A),
                onPrimary = contrastInkFor(pri)
            )
        }
    }
}

val GalaAtmosphereColors.isBorderless: Boolean
    get() = mode == AtmosphereMode.MATTE_CHARCOAL

val GalaAtmosphereColors.trackBackground: Color
    get() = if (isBorderless) Color.White.copy(alpha = 0.10f) else hairline

fun GalaAtmosphereColors.activeOutline(color: Color = primary.copy(alpha = 0.55f)): Color =
    if (isBorderless) Color.Transparent else color

private val UnifiedThemeEasing = CubicBezierEasing(0.26f, 0.0f, 0.14f, 1.0f)

private fun lerpAtmosphere(
    from: GalaAtmosphereColors,
    to: GalaAtmosphereColors,
    fraction: Float
): GalaAtmosphereColors {
    val t = fraction.coerceIn(0f, 1f)
    if (t <= 0.0005f) return from.copy(mode = to.mode)
    if (t >= 0.9995f) return to
    return to.copy(
        backgroundBase = lerp(from.backgroundBase, to.backgroundBase, t),
        backgroundTop = lerp(from.backgroundTop, to.backgroundTop, t),
        surfaceCard = lerp(from.surfaceCard, to.surfaceCard, t),
        surfaceElevated = lerp(from.surfaceElevated, to.surfaceElevated, t),
        hairline = lerp(from.hairline, to.hairline, t),
        primary = lerp(from.primary, to.primary, t),
        secondary = lerp(from.secondary, to.secondary, t),
        glowPrimary = lerp(from.glowPrimary, to.glowPrimary, t),
        glowSecondary = lerp(from.glowSecondary, to.glowSecondary, t),
        onPrimary = lerp(from.onPrimary, to.onPrimary, t)
    )
}

@Composable
fun GalaTheme(
    mode: AtmosphereMode,
    dynamicArtEnabled: Boolean,
    artColors: ExtractedArtColors,
    overrideAtmosphere: GalaAtmosphereColors? = null,
    typography: androidx.compose.material3.Typography = GalaTypography,
    glassConfig: GlassConfig = GlassConfig(),
    content: @Composable () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val target = remember(mode, dynamicArtEnabled, artColors, overrideAtmosphere) {
        overrideAtmosphere ?: computeTargetAtmosphere(mode, dynamicArtEnabled, artColors)
    }

    // Single unified transition clock driving every theme token in lockstep (replaces 10 animateColorAsState clocks).
    val transitionProgress = remember { Animatable(1f) }
    var fromAtm by remember { mutableStateOf(target) }
    var toAtm by remember { mutableStateOf(target) }

    LaunchedEffect(target) {
        if (target == toAtm) return@LaunchedEffect
        val currentSnapshot = lerpAtmosphere(fromAtm, toAtm, transitionProgress.value)
        fromAtm = currentSnapshot
        toAtm = target
        transitionProgress.snapTo(0f)
        transitionProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 940,
                easing = UnifiedThemeEasing
            )
        )
    }

    val p = transitionProgress.value
    val animated = remember(fromAtm, toAtm, p) {
        lerpAtmosphere(fromAtm, toAtm, p)
    }

    var powerSaveMode by remember(context, glassConfig.autoReduceBlur) {
        mutableStateOf(isDevicePowerSaveMode(context))
    }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                powerSaveMode = isDevicePowerSaveMode(context)
            }
        }
        val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        runCatching {
            ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
    // Quantize accent updates during mid-flight transitions to avoid redundant GlassTokens churn.
    val steppedTokenAccent = remember(fromAtm.primary, toAtm.primary, (p * 16f).toInt()) {
        val q = if (p >= 0.995f) 1f else ((p * 16f).toInt() / 16f)
        lerp(fromAtm.primary, toAtm.primary, q)
    }
    val glassTokens = remember(glassConfig, steppedTokenAccent, powerSaveMode) {
        computeGlassTokens(
            config = glassConfig,
            accentColor = steppedTokenAccent,
            isApiBlurCapable = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S,
            isPowerSaveMode = powerSaveMode
        )
    }

    val effectivePrimary = if (glassConfig.dynamicCoverAccent) animated.primary else glassTokens.accentCyan
    val colorScheme = remember(animated, effectivePrimary) {
        darkColorScheme(
            primary = effectivePrimary,
            onPrimary = animated.onPrimary,
            primaryContainer = lerp(animated.surfaceElevated, animated.primary, 0.20f),
            onPrimaryContainer = animated.textPrimary,
            secondary = animated.secondary,
            onSecondary = contrastInkFor(animated.secondary),
            secondaryContainer = lerp(animated.surfaceElevated, animated.secondary, 0.18f),
            onSecondaryContainer = animated.textPrimary,
            background = animated.backgroundBase,
            onBackground = animated.textPrimary,
            surface = animated.backgroundBase,
            onSurface = animated.textPrimary,
            surfaceVariant = animated.surfaceCard,
            onSurfaceVariant = animated.textSecondary,
            surfaceContainerLowest = animated.backgroundBase,
            surfaceContainerLow = animated.surfaceCard,
            surfaceContainer = animated.surfaceCard,
            surfaceContainerHigh = animated.surfaceElevated,
            surfaceContainerHighest = lerp(animated.surfaceElevated, Color.White, 0.06f),
            outline = animated.hairline,
            outlineVariant = animated.hairline.copy(alpha = animated.hairline.alpha * 0.6f)
        )
    }

    CompositionLocalProvider(
        LocalGalaAtmosphere provides animated,
        LocalGlassConfig provides glassConfig,
        LocalGlassTokens provides glassTokens
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = GalaShapes,
            content = content
        )
    }
}
