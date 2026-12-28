package com.example.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.random.Random

/**
 * Low-opacity "Crystal Glass" preset definitions for Gala Player.
 */
enum class GlassPreset(
    val label: String,
    val shortLabel: String,
    val surfaceAlpha: Float,
    val sheetAlpha: Float,
    val blurDp: Float,
    val rimAlpha: Float
) {
    CRYSTAL("Crystal", "10%", 0.10f, 0.30f, 14f, 0.24f),
    BALANCED("Balanced Glass", "18%", 0.18f, 0.38f, 16f, 0.22f),
    FROSTED("Frosted", "34%", 0.34f, 0.52f, 20f, 0.20f),
    DARK_SOLID("Dark Solid", "78%", 0.78f, 0.92f, 0f, 0.14f)
}

/**
 * Persisted parameters for the locked Crystal Glass UI (On/Off + Tint only).
 * All blur radii are locked to match the bottom navigation bar identically.
 */
const val LOCKED_BOTTOM_BAR_BLUR_DP: Float = 18.4f
const val DEFAULT_GLASS_TINT_ALPHA: Float = 0.18f

@Immutable
data class GlassConfig(
    val preset: GlassPreset = GlassPreset.BALANCED,
    val surfaceAlpha: Float = DEFAULT_GLASS_TINT_ALPHA,
    val blurRadiusDp: Float = LOCKED_BOTTOM_BAR_BLUR_DP,
    val wallpaperDimAlpha: Float = 0.15f,
    val rimIntensity: Float = 1.0f,
    val antiBandingGrain: Boolean = true,
    val dynamicCoverAccent: Boolean = false,
    val autoReduceBlur: Boolean = true,
    val wallpaperPath: String? = null
)

/**
 * Resolved optical-glass surface tokens derived from [GlassConfig] and runtime hardware state.
 * Keep scrolling Z2 rows at zero blur for locked 60–120fps scrolling.
 */
@Immutable
data class GlassTokens(
    val config: GlassConfig,
    val effectiveBlurEnabled: Boolean,
    val effectiveBlurDp: Float,
    val fallbackReason: String?,
    val headerFill: Color,
    val searchFill: Color,
    val pillUnselectedFill: Color,
    val pillActiveFill: Color,
    val rowFill: Color,
    val tileFrameFill: Color,
    val dockFill: Color,
    val bottomNavFill: Color,
    val sheetFill: Color,
    val modalFill: Color,
    val rimTopColor: Color,
    val rimBottomColor: Color,
    val activeRimTopColor: Color,
    val activeRimBottomColor: Color,
    val sheenTopColor: Color,
    val innerTopHighlight: Color,
    val shadowColor: Color,
    val accentCyan: Color,
    val accentGlow: Color,
    val onlineBadgeFill: Color,
    val onlineBadgeBorder: Color,
    val onlineBadgeText: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val textShadow: Shadow
) {
    fun bevelBrush(isActive: Boolean = false): Brush = Brush.linearGradient(
        colors = listOf(
            if (isActive) activeRimTopColor else rimTopColor,
            if (isActive) activeRimBottomColor else rimBottomColor
        ),
        start = Offset.Zero,
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
    )

    fun sheenBrush(): Brush = Brush.linearGradient(
        colors = listOf(sheenTopColor, Color.Transparent),
        start = Offset.Zero,
        end = Offset(260f, 260f)
    )
}

val LocalGlassConfig = staticCompositionLocalOf { GlassConfig() }
val LocalGlassTokens = staticCompositionLocalOf {
    computeGlassTokens(
        config = GlassConfig(),
        accentColor = Color(0xFF00E5FF),
        isApiBlurCapable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
        isPowerSaveMode = false
    )
}

fun isDevicePowerSaveMode(context: Context): Boolean = runCatching {
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    pm?.isPowerSaveMode == true
}.getOrDefault(false)

fun computeGlassTokens(
    config: GlassConfig,
    accentColor: Color,
    isApiBlurCapable: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
    isPowerSaveMode: Boolean = false
): GlassTokens {
    val glassOn = config.blurRadiusDp > 0.5f
    val reduceForHardware = config.autoReduceBlur && (!isApiBlurCapable || isPowerSaveMode)
    val fallbackReason = when {
        !glassOn -> "Off"
        config.autoReduceBlur && !isApiBlurCapable -> "Tint fallback (Android < 12)"
        config.autoReduceBlur && isPowerSaveMode -> "Tint fallback (Power Saver)"
        else -> null
    }
    val effectiveBlurEnabled = glassOn && !reduceForHardware
    // Lock all app blur identically to the bottom navigation bar blur strength.
    val effectiveBlurDp = if (effectiveBlurEnabled) LOCKED_BOTTOM_BAR_BLUR_DP else 0f

    val base = config.surfaceAlpha.coerceIn(0.06f, 0.48f)
    val effectiveAccent = if (config.dynamicCoverAccent) accentColor else Color(0xFF00E5FF)

    // Unified bottom-bar-matched glass opacity & base color applied across the whole app from launch.
    val unifiedBarAlpha = if (effectiveBlurEnabled) {
        (base + 0.17f).coerceIn(0.24f, 0.56f)
    } else {
        (base + 0.46f).coerceIn(0.54f, 0.88f)
    }
    val barBase = Color(0xFF0A0D16)
    val baseRim = if (effectiveBlurEnabled) 0.24f else 0.16f

    val headerFill = barBase.copy(alpha = unifiedBarAlpha)
    val searchFill = barBase.copy(alpha = (unifiedBarAlpha * 0.90f).coerceIn(0.18f, 0.82f))
    val pillUnselectedFill = Color.White.copy(alpha = if (effectiveBlurEnabled) (base * 0.44f).coerceIn(0.05f, 0.18f) else 0.10f)
    val pillActiveFill = effectiveAccent.copy(alpha = (0.14f + base * 0.42f).coerceIn(0.16f, 0.34f))
    val rowFill = barBase.copy(alpha = (unifiedBarAlpha * 0.72f).coerceIn(0.12f, 0.76f))
    val tileFrameFill = barBase.copy(alpha = (unifiedBarAlpha * 0.88f).coerceIn(0.16f, 0.84f))
    val dockFill = barBase.copy(alpha = unifiedBarAlpha)
    val bottomNavFill = barBase.copy(alpha = unifiedBarAlpha)
    val sheetFill = barBase.copy(alpha = if (effectiveBlurEnabled) (unifiedBarAlpha + 0.34f).coerceIn(0.62f, 0.90f) else 0.94f)
    val modalFill = barBase.copy(alpha = if (effectiveBlurEnabled) (unifiedBarAlpha + 0.44f).coerceIn(0.76f, 0.94f) else 0.96f)
    val rimScale = 1.0f

    return GlassTokens(
        config = config,
        effectiveBlurEnabled = effectiveBlurEnabled,
        effectiveBlurDp = effectiveBlurDp,
        fallbackReason = fallbackReason,
        headerFill = headerFill,
        searchFill = searchFill,
        pillUnselectedFill = pillUnselectedFill,
        pillActiveFill = pillActiveFill,
        rowFill = rowFill,
        tileFrameFill = tileFrameFill,
        dockFill = dockFill,
        bottomNavFill = bottomNavFill,
        sheetFill = sheetFill,
        modalFill = modalFill,
        rimTopColor = Color.White.copy(alpha = baseRim),
        rimBottomColor = Color.White.copy(alpha = (baseRim * 0.36f).coerceIn(0f, 0.20f)),
        activeRimTopColor = effectiveAccent.copy(alpha = (0.62f * rimScale.coerceAtLeast(0.45f)).coerceIn(0.25f, 0.78f)),
        activeRimBottomColor = effectiveAccent.copy(alpha = (0.24f * rimScale.coerceAtLeast(0.45f)).coerceIn(0.10f, 0.36f)),
        sheenTopColor = Color.White.copy(alpha = if (effectiveBlurEnabled) 0.10f else 0.04f),
        innerTopHighlight = Color.White.copy(alpha = (baseRim * 0.80f).coerceIn(0f, 0.26f)),
        shadowColor = Color.Black.copy(alpha = 0.34f),
        accentCyan = effectiveAccent,
        accentGlow = effectiveAccent.copy(alpha = 0.28f),
        onlineBadgeFill = effectiveAccent.copy(alpha = 0.16f),
        onlineBadgeBorder = effectiveAccent.copy(alpha = 0.42f),
        onlineBadgeText = effectiveAccent,
        textPrimary = Color(0xFFF8FAFC),
        textSecondary = Color(0xFFF1F5F9).copy(alpha = 0.78f),
        textMuted = Color(0xFFE2E8F0).copy(alpha = 0.68f),
        textShadow = Shadow(
            color = Color.Black.copy(alpha = 0.50f),
            offset = Offset(0f, 1.2f),
            blurRadius = 6f
        )
    )
}

/**
 * Helper to apply crisp anti-washout glass shadow to typography over translucent surfaces.
 */
fun TextStyle.withGlassShadow(tokens: GlassTokens): TextStyle =
    copy(shadow = tokens.textShadow)

/**
 * Z3 floating glass chrome surface: directional 1px bevel rim, subtle diagonal sheen,
 * inner top-edge specular highlight, and soft ambient shadow.
 */
fun Modifier.crystalGlassChrome(
    tokens: GlassTokens,
    shape: Shape = RoundedCornerShape(22.dp),
    fill: Color = tokens.dockFill,
    isActive: Boolean = false,
    elevation: Dp = 8.dp
): Modifier = this
    .shadow(
        elevation = elevation,
        shape = shape,
        ambientColor = if (isActive) tokens.accentGlow else tokens.shadowColor,
        spotColor = if (isActive) tokens.accentGlow else tokens.shadowColor
    )
    .clip(shape)
    .background(fill, shape)
    .background(tokens.sheenBrush(), shape)
    .border(
        width = 1.dp,
        brush = tokens.bevelBrush(isActive = isActive),
        shape = shape
    )

/**
 * Z2 scroll-safe translucent row surface: strictly ZERO live blur so 60–120fps scrolling stays silky.
 */
fun Modifier.crystalGlassRow(
    tokens: GlassTokens,
    shape: Shape = RoundedCornerShape(14.dp),
    isActive: Boolean = false
): Modifier = this
    .clip(shape)
    .background(if (isActive) tokens.pillActiveFill else tokens.rowFill, shape)
    .border(
        width = if (isActive) 1.dp else 0.75.dp,
        brush = if (isActive) tokens.bevelBrush(isActive = true) else Brush.linearGradient(
            listOf(
                tokens.rimTopColor.copy(alpha = (tokens.rimTopColor.alpha * 0.42f).coerceIn(0f, 0.14f)),
                tokens.rimBottomColor.copy(alpha = (tokens.rimBottomColor.alpha * 0.35f).coerceIn(0f, 0.06f))
            )
        ),
        shape = shape
    )

/**
 * Z4 elevated frosted glass sheet/card with higher legibility opacity floor.
 */
fun Modifier.crystalGlassSheet(
    tokens: GlassTokens,
    shape: Shape = RoundedCornerShape(20.dp),
    useModalFloor: Boolean = false
): Modifier = this
    .clip(shape)
    .background(if (useModalFloor) tokens.modalFill else tokens.sheetFill, shape)
    .background(tokens.sheenBrush(), shape)
    .border(
        width = 1.dp,
        brush = tokens.bevelBrush(isActive = false),
        shape = shape
    )

/**
 * Outer floating glass rim (elevation shadow + clip + directional 1px specular bevel)
 * without painting an opaque background underneath a [FrostedGlassBackdropLayer].
 */
fun Modifier.crystalGlassRim(
    tokens: GlassTokens,
    shape: Shape = RoundedCornerShape(22.dp),
    isActive: Boolean = false,
    elevation: Dp = 8.dp
): Modifier = this
    .shadow(
        elevation = elevation,
        shape = shape,
        ambientColor = if (isActive) tokens.accentGlow else tokens.shadowColor,
        spotColor = if (isActive) tokens.accentGlow else tokens.shadowColor
    )
    .clip(shape)
    .border(
        width = 1.dp,
        brush = tokens.bevelBrush(isActive = isActive),
        shape = shape
    )

/**
 * Shared live backdrop capture state for real GPU-accelerated frosted glass blur (API 31+).
 * Record only Z0–Z2 (wallpaper/ambient + scrolling screens); never include Z3 chrome inside
 * the source box to avoid recursive self-blurring.
 */
@Stable
class GlassBackdropState(val layer: GraphicsLayer) {
    var rootOrigin: Offset = Offset.Zero
    @Volatile
    var isRecording: Boolean = false
        internal set
    var isReady by mutableStateOf(false)
        internal set
    var isCaptureActive by mutableStateOf(true)
        internal set
}

val LocalGlassBackdropState = staticCompositionLocalOf<GlassBackdropState?> { null }

@Composable
fun rememberGlassBackdropState(): GlassBackdropState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassBackdropState(layer) }
}

/**
 * Attach to the container wrapping Z0 (wallpaper/ambient) + Z2 (scrolling content).
 * Records the subtree into [state.layer] only when [enabled] is true and the layer is active.
 * Always pass enabled = false while hosting a WebView or when hardware blur is off.
 */
fun Modifier.glassBackdropSource(
    state: GlassBackdropState,
    enabled: Boolean = true
): Modifier = this
    .onGloballyPositioned { coords ->
        val pos = coords.positionInRoot()
        if (pos.x.isFinite() && pos.y.isFinite()) {
            state.rootOrigin = pos
        }
        val active = enabled && !state.layer.isReleased
        if (state.isCaptureActive != active) {
            state.isCaptureActive = active
        }
        if (!active && state.isReady) {
            state.isReady = false
        }
    }
    .drawWithContent {
        val canRecord = enabled &&
            !state.isRecording &&
            !state.layer.isReleased &&
            size.width > 1f &&
            size.height > 1f &&
            size.width.isFinite() &&
            size.height.isFinite()
        if (canRecord) {
            state.isRecording = true
            val recorded = try {
                state.layer.record {
                    this@drawWithContent.drawContent()
                }
                true
            } catch (_: Throwable) {
                false
            } finally {
                state.isRecording = false
            }
            if (recorded) {
                if (!state.isReady) state.isReady = true
                drawLayer(state.layer)
            } else {
                if (state.isReady) state.isReady = false
                drawContent()
            }
        } else {
            drawContent()
        }
    }

private class RootOffsetHolder {
    var value: Offset = Offset.Zero
}

/**
 * Real hardware-accelerated frosted backdrop layer placed as the FIRST child inside a Z3
 * floating glass chrome container (behind foreground text/icons so text stays 100% crisp).
 *
 * Strict optical draw order:
 * 1. API 31+ (Android 12+): live Gaussian blur + 1.38x saturation lift via RenderEffect.
 * 2. Smoked crystal [tintFill] (automatically higher-opacity when blur is unavailable).
 * 3. Diagonal top-left specular sheen.
 */
@Composable
fun FrostedGlassBackdropLayer(
    tokens: GlassTokens,
    shape: Shape,
    modifier: Modifier = Modifier,
    tintFill: Color = tokens.dockFill,
    useSheen: Boolean = true,
    blurMultiplier: Float = 1.0f
) {
    val backdrop = LocalGlassBackdropState.current
    val canHardwareBlur = backdrop != null &&
        backdrop.isCaptureActive &&
        !backdrop.layer.isReleased &&
        tokens.effectiveBlurEnabled &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val density = LocalDensity.current
    val blurPx = remember(tokens.effectiveBlurDp, blurMultiplier, density, canHardwareBlur) {
        if (canHardwareBlur) {
            with(density) {
                val maxBlurPx = 24.dp.toPx()
                (tokens.effectiveBlurDp * blurMultiplier).dp.toPx().coerceIn(0f, maxBlurPx)
            }
        } else 0f
    }

    // Use a single clamped Gaussian BlurEffect (avoid chained ColorFilter+Blur which can fault RenderThread on Skia/emulators).
    val renderEffect: RenderEffect? = remember(blurPx) {
        if (blurPx >= 1f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AndroidRenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                .asComposeRenderEffect()
        } else {
            null
        }
    }

    val posHolder = remember { RootOffsetHolder() }

    Box(modifier = modifier.clip(shape)) {
        // Layer 1: Live GPU-blurred backdrop slice (only when API 31+, blur > 0, and capture is active)
        if (backdrop != null && backdrop.isCaptureActive && renderEffect != null) {
            Spacer(
                modifier = Modifier
                    .matchParentSize()
                    .onGloballyPositioned { coords ->
                        val pos = coords.positionInRoot()
                        if (pos.x.isFinite() && pos.y.isFinite()) {
                            posHolder.value = pos
                        }
                    }
                    .graphicsLayer {
                        this.shape = shape
                        clip = true
                        this.renderEffect = renderEffect
                    }
                    .drawBehind {
                        if (!backdrop.isReady || !backdrop.isCaptureActive || backdrop.isRecording || backdrop.layer.isReleased) {
                            return@drawBehind
                        }
                        val dx = posHolder.value.x - backdrop.rootOrigin.x
                        val dy = posHolder.value.y - backdrop.rootOrigin.y
                        if (!dx.isFinite() || !dy.isFinite()) return@drawBehind
                        translate(left = -dx, top = -dy) {
                            drawLayer(backdrop.layer)
                        }
                    }
            )
        }
        // Layer 2 & 3: Smoked crystal frost tint + optional diagonal glass sheen
        Spacer(
            modifier = Modifier
                .matchParentSize()
                .background(tintFill, shape)
                .then(
                    if (useSheen) Modifier.background(tokens.sheenBrush(), shape) else Modifier
                )
        )
    }
}

/**
 * Draws a subtle diagonal top-edge specular hairline for preview/hero chrome elements.
 */
fun Modifier.crystalSpecularTopEdge(
    tokens: GlassTokens,
    cornerRadiusDp: Dp = 20.dp
): Modifier = this.drawBehind {
    val radius = cornerRadiusDp.toPx()
    drawRoundRect(
        color = tokens.innerTopHighlight,
        cornerRadius = CornerRadius(radius, radius),
        style = Stroke(width = 1.dp.toPx())
    )
}

/**
 * Z0 Ambient Wallpaper + Z1 Optical Scrim/Vignette + Anti-Banding Micro-Grain overlay.
 */
@Composable
fun GlassWallpaperBackdrop(
    wallpaperPath: String?,
    dimAlpha: Float,
    antiBandingGrain: Boolean,
    fallbackTop: Color,
    fallbackBase: Color,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resolvedPath by produceState<String?>(initialValue = null, wallpaperPath) {
        value = if (wallpaperPath.isNullOrBlank()) null else {
            withContext(Dispatchers.IO) {
                wallpaperPath.takeIf { File(it).exists() }
            }
        }
    }
    Box(modifier = modifier.fillMaxSize()) {
        // Z0: Smooth 450ms crossfade between default dark ambient gradient and user wallpaper
        Crossfade(
            targetState = resolvedPath,
            animationSpec = tween(durationMillis = 450),
            label = "glassWallpaperCrossfade"
        ) { path ->
            if (path != null) {
                AsyncImage(
                    model = remember(path) {
                        ImageRequest.Builder(context)
                            .data(File(path))
                            .crossfade(400)
                            .build()
                    },
                    contentDescription = "Custom app wallpaper",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(fallbackTop, fallbackBase)))
                )
            }
        }

        // Z1: User-configurable dark optical scrim (0%..45%)
        val safeDim = dimAlpha.coerceIn(0f, 0.45f)
        if (safeDim > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = safeDim))
            )
        }

        // Z1: Edge vignette for crisp status-bar glyphs & bottom nav labels on bright wallpapers
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.28f),
                        0.24f to Color.Black.copy(alpha = 0.06f),
                        0.76f to Color.Black.copy(alpha = 0.08f),
                        1.0f to Color.Black.copy(alpha = 0.34f)
                    )
                )
        )

        // Z1: Cached tiled anti-banding micro-grain shader (replaces 320 drawCircle calls per frame)
        if (antiBandingGrain) {
            val noiseBrush = remember { cachedNoiseShaderBrush() }
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRect(brush = noiseBrush)
                    }
            )
        }
    }
}

private var cachedGrainBrush: ShaderBrush? = null

private fun cachedNoiseShaderBrush(): ShaderBrush {
    cachedGrainBrush?.let { return it }
    val size = 64
    val pixels = IntArray(size * size)
    val rng = Random(69420)
    for (i in pixels.indices) {
        val v = if (rng.nextBoolean()) 255 else 0
        val a = rng.nextInt(0, 7) // ~2.5% subtle monochrome noise
        pixels[i] = android.graphics.Color.argb(a, v, v, v)
    }
    val bmp = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    val shader = ImageShader(bmp.asImageBitmap(), TileMode.Repeated, TileMode.Repeated)
    return ShaderBrush(shader).also { cachedGrainBrush = it }
}

/**
 * Copies a picked wallpaper image into app-private storage so it remains available offline
 * and survives URI permission revocation across reboots.
 */
object GalaWallpaperStore {
    private const val DIR_NAME = "wallpapers"
    private const val FILE_NAME = "custom_wallpaper.jpg"

    suspend fun saveFromUri(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
            val dest = File(dir, FILE_NAME)
            val tmp = File(dir, "$FILE_NAME.tmp")
            val input = context.contentResolver.openInputStream(uri)
                ?: error("Could not open selected wallpaper image.")
            input.use { src ->
                tmp.outputStream().use { out ->
                    src.copyTo(out)
                }
            }
            if (tmp.length() <= 0L) {
                tmp.delete()
                error("Selected wallpaper file is empty.")
            }
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
            dest.absolutePath
        }
    }

    fun clear(context: Context) {
        runCatching {
            val dest = File(File(context.filesDir, DIR_NAME), FILE_NAME)
            if (dest.exists()) dest.delete()
        }
    }
}
