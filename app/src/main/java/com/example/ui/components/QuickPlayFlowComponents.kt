package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.ui.theme.LocalGalaAtmosphere
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.absoluteValue
import kotlin.math.sign
import kotlin.math.sin

/**
 * Thread-safe LRU cache for off-main-thread extracted dominant artwork colors.
 * Prevents jank & repeated Palette generation while scrolling or swiping the carousel.
 */
object PaletteAccentCache {
    private val cache = LruCache<String, Int>(64)

    fun get(key: String): Color? = cache.get(key)?.let { Color(it) }

    fun put(key: String, color: Color) {
        cache.put(key, color.toArgb())
    }
}

/**
 * Extracts a restrained, dark-mode-safe ambient tint color off the main thread for [model].
 * Returns a calm obsidian-tinted color suitable for low-opacity background radial lighting.
 */
@Composable
fun rememberRestrainedAmbientTint(
    cacheKey: String?,
    model: Any?,
    fallback: Color = Color(0xFF1A2838)
): Color {
    val context = LocalContext.current
    var targetTint by remember(cacheKey) {
        mutableStateOf(
            if (cacheKey != null) PaletteAccentCache.get(cacheKey) ?: fallback else fallback
        )
    }

    LaunchedEffect(cacheKey, model) {
        if (cacheKey.isNullOrBlank() || model == null) {
            targetTint = fallback
            return@LaunchedEffect
        }
        PaletteAccentCache.get(cacheKey)?.let { cached ->
            targetTint = cached
            return@LaunchedEffect
        }
        val extracted = withContext(Dispatchers.IO) {
            runCatching {
                val req = ImageRequest.Builder(context)
                    .data(model)
                    .size(96, 96)
                    .allowHardware(false)
                    .build()
                val res = context.imageLoader.execute(req)
                val bmp = ((res as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                    ?: return@runCatching null
                extractRestrainedTint(bmp)
            }.getOrNull()
        }
        if (extracted != null) {
            PaletteAccentCache.put(cacheKey, extracted)
            targetTint = extracted
        }
    }

    val animatedTint by animateColorAsState(
        targetValue = targetTint,
        animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing),
        label = "restrainedAmbientTint"
    )
    return animatedTint
}

private fun extractRestrainedTint(bitmap: Bitmap): Color {
    val palette = Palette.from(bitmap)
        .maximumColorCount(16)
        .resizeBitmapArea(64 * 64)
        .generate()
    val rgb = palette.darkVibrantSwatch?.rgb
        ?: palette.vibrantSwatch?.rgb
        ?: palette.dominantSwatch?.rgb
        ?: palette.mutedSwatch?.rgb
        ?: 0xFF1A2838.toInt()
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(rgb, hsl)
    hsl[1] = hsl[1].coerceIn(0.10f, 0.42f)
    hsl[2] = hsl[2].coerceIn(0.12f, 0.24f)
    return Color(ColorUtils.HSLToColor(hsl))
}

@Immutable
data class QuickPlayItem(
    val id: String,
    val title: String,
    val artist: String,
    val artworkUrl: String = "",
    val albumId: Long = 0L,
    val fingerprint: String? = null,
    val isCurrent: Boolean = false,
    val isPlaying: Boolean = false,
    val isResolving: Boolean = false
)

// Precomputed zero-allocation envelope tables for the card and row waveform glyphs.
private val CARD_WAVEFORM_WEIGHTS = floatArrayOf(
    0.16f, 0.24f, 0.18f, 0.36f, 0.56f, 0.34f, 0.72f, 0.46f, 0.90f, 0.58f,
    0.42f, 0.84f, 0.52f, 0.34f, 0.22f, 0.46f, 0.28f, 0.38f, 0.20f, 0.30f,
    0.18f, 0.26f, 0.36f, 0.20f, 0.52f, 0.34f, 0.24f, 0.18f
)

private val ROW_WAVEFORM_WEIGHTS = floatArrayOf(
    0.14f, 0.18f, 0.24f, 0.20f, 0.34f, 0.54f, 0.42f, 0.78f,
    0.96f, 0.68f, 0.86f, 0.52f, 0.64f, 0.36f, 0.26f, 0.18f, 0.14f
)

/**
 * Sleek pill-shaped "ONLINE" switch matching the refined matte header aesthetic:
 * no radio/signal icon inside, subtle matte border, smooth spring-sliding teal-mint knob,
 * zero harsh neon glow.
 */
@Composable
fun SleekOnlineSwitch(
    isOffline: Boolean,
    compact: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isOnline = !isOffline
    val slideFraction by animateFloatAsState(
        targetValue = if (isOnline) 1f else 0f,
        animationSpec = GalaMotion.cubicFloatSpec(
            durationMs = GalaMotion.INDICATOR_MS,
            easing = GalaMotion.FluidEase
        ),
        label = "sleekOnlineThumbSlide"
    )
    val thumbStretch = remember { Animatable(1f) }
    var initialized by remember { mutableStateOf(false) }
    LaunchedEffect(isOnline) {
        if (!initialized) {
            initialized = true
        } else {
            thumbStretch.snapTo(1.16f)
            thumbStretch.animateTo(
                targetValue = 1f,
                animationSpec = GalaMotion.cubicFloatSpec(
                    durationMs = 260,
                    easing = GalaMotion.TactilePopCubic
                )
            )
        }
    }

    val knobColor by animateColorAsState(
        targetValue = if (isOnline) Color(0xFF53D6C0) else Color(0xFF6E7785),
        animationSpec = tween(220, easing = GalaMotion.StandardCubic),
        label = "sleekOnlineKnobColor"
    )
    val trackFill by animateColorAsState(
        targetValue = if (isOnline) Color(0xFF284344).copy(alpha = 0.72f) else Color.White.copy(alpha = 0.08f),
        animationSpec = tween(220, easing = GalaMotion.StandardCubic),
        label = "sleekOnlineTrackColor"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isOnline) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.14f),
        animationSpec = tween(220, easing = GalaMotion.StandardCubic),
        label = "sleekOnlineBorder"
    )
    val labelColor by animateColorAsState(
        targetValue = if (isOnline) Color(0xFFF0F4F8) else Color(0xFF9BA6B6),
        animationSpec = tween(200, easing = GalaMotion.StandardCubic),
        label = "sleekOnlineLabelColor"
    )

    val switchWidth = if (compact) 32.dp else 36.dp
    val switchHeight = if (compact) 18.dp else 20.dp
    val knobSize = if (compact) 13.dp else 15.dp
    val knobInset = 2.5.dp
    val density = LocalDensity.current
    val travelPx = with(density) { (switchWidth - knobSize - knobInset * 2).toPx() }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 500f),
        label = "sleekOnlinePress"
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onToggle
            )
            .testTag("home_offline_toggle"),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .height(if (compact) 30.dp else 34.dp)
                .clip(RoundedCornerShape(50))
                .background(Color(0xFF141B26).copy(alpha = 0.72f))
                .border(0.9.dp, borderColor, RoundedCornerShape(50))
                .padding(
                    start = if (compact) 10.dp else 13.dp,
                    end = if (compact) 6.dp else 7.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 9.dp)
        ) {
            Text(
                text = if (isOnline) "ONLINE" else "OFFLINE",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (compact) 10.sp else 11.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.6.sp
                ),
                color = labelColor,
                maxLines = 1,
                softWrap = false
            )
            Box(
                modifier = Modifier
                    .width(switchWidth)
                    .height(switchHeight)
                    .clip(RoundedCornerShape(50))
                    .background(trackFill)
                    .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
                    .padding(horizontal = knobInset),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .size(knobSize)
                        .graphicsLayer {
                            translationX = travelPx * slideFraction
                            scaleX = thumbStretch.value
                            scaleY = 1f - (thumbStretch.value - 1f) * 0.25f
                        }
                        .clip(CircleShape)
                        .background(knobColor)
                )
            }
        }
    }
}

/**
 * Clean, flat translucent category chip with subtle matte border and zero neon glow.
 */
@Composable
fun SleekFlatChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    height: Dp = 34.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
        label = "chipPress_$testTag"
    )
    val fillColor by animateColorAsState(
        targetValue = if (selected) Color(0xFF283244).copy(alpha = 0.80f) else Color(0xFF151C28).copy(alpha = 0.60f),
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "chipFill_$testTag"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) Color.White.copy(alpha = 0.38f) else Color.White.copy(alpha = 0.18f),
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "chipBorder_$testTag"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) Color(0xFFF8FAFC) else Color(0xFFD5DCE8),
        animationSpec = tween(180),
        label = "chipText_$testTag"
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(fillColor)
            .border(0.9.dp, borderColor, RoundedCornerShape(50))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 15.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = textColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Circular translucent "+" pill button at the end of the category chip strip.
 */
@Composable
fun SleekPlusChipButton(
    onClick: () -> Unit,
    contentDescription: String = "More categories",
    testTag: String = "chips_more_button",
    modifier: Modifier = Modifier,
    size: Dp = 34.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 480f),
        label = "plusChipPress"
    )
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .size(size)
            .clip(CircleShape)
            .background(Color(0xFF151C28).copy(alpha = 0.62f))
            .border(0.9.dp, Color.White.copy(alpha = 0.20f), CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = contentDescription,
            tint = Color(0xFFE6ECF5),
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * Lightweight, zero-allocation vertical waveform glyph for Trending song rows.
 * Renders crisp symmetrically tapered vertical bars in soft muted lavender-slate;
 * subtly animates via frame clock only while actively playing (zero recompositions).
 */
@Composable
fun MinimalWaveformGlyph(
    isPlaying: Boolean,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying, isActive) {
        if (!isPlaying || !isActive) {
            phase.floatValue = 0f
            return@LaunchedEffect
        }
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    phase.floatValue = (phase.floatValue + dt * 5.2f) % (2f * PI.toFloat() * 10f)
                }
                lastNanos = nanos
            }
        }
    }

    val barColor = if (isActive) {
        Color(0xFF9EA6E0)
    } else {
        Color(0xFF7B82A8).copy(alpha = 0.78f)
    }
    val tailFadeColor = barColor.copy(alpha = 0.30f)

    Spacer(
        modifier = modifier
            .width(66.dp)
            .height(26.dp)
            .drawWithCache {
                val count = ROW_WAVEFORM_WEIGHTS.size
                val gapPx = 2.1.dp.toPx()
                val totalGap = gapPx * (count - 1)
                val barW = ((size.width - totalGap) / count).coerceAtLeast(1.4.dp.toPx())
                val corner = CornerRadius(barW / 2f, barW / 2f)
                val centerY = size.height / 2f
                val maxH = size.height * 0.92f
                val minH = 3.dp.toPx()
                val waveBrush = Brush.horizontalGradient(
                    colors = listOf(tailFadeColor, barColor, barColor, tailFadeColor)
                )
                onDrawBehind {
                    val p = phase.floatValue
                    for (i in 0 until count) {
                        val base = ROW_WAVEFORM_WEIGHTS[i]
                        val mod = if (isActive && isPlaying) {
                            0.72f + 0.36f * (0.5f + 0.5f * sin(p + i * 0.65f))
                        } else {
                            1f
                        }
                        val h = (maxH * base * mod).coerceIn(minH, maxH)
                        val x = i * (barW + gapPx)
                        drawRoundRect(
                            brush = waveBrush,
                            topLeft = Offset(x, centerY - h / 2f),
                            size = Size(barW, h),
                            cornerRadius = corner
                        )
                    }
                }
            }
    )
}

const val QUICK_PLAY_SIDE_COUNT = 5
const val QUICK_PLAY_LOAD_STEP = 5

data class QuickPlayWindow(
    val start: Int,
    val endExclusive: Int,
    val centerOffset: Int
)

/**
 * Computes a bounded slice around [anchorIndex] showing up to [leftCount] items on the left
 * and [rightCount] items on the right.
 */
fun computeQuickPlayWindow(
    totalSize: Int,
    anchorIndex: Int,
    leftCount: Int,
    rightCount: Int
): QuickPlayWindow {
    if (totalSize <= 0) return QuickPlayWindow(start = 0, endExclusive = 0, centerOffset = 0)
    val safeAnchor = anchorIndex.coerceIn(0, totalSize - 1)
    val start = (safeAnchor - leftCount.coerceAtLeast(0)).coerceAtLeast(0)
    val endExclusive = (safeAnchor + rightCount.coerceAtLeast(0) + 1).coerceAtMost(totalSize)
    return QuickPlayWindow(
        start = start,
        endExclusive = endExclusive,
        centerOffset = (safeAnchor - start).coerceIn(0, (endExclusive - start - 1).coerceAtLeast(0))
    )
}

/**
 * Overlapping Cover Flow / stacked card carousel for "Quick Play / Studio Flow".
 * Uses a finite HorizontalPager seeded around [initialIndex] (typically 5 cards per side)
 * and invokes [onNearStart] / [onNearEnd] as the user scrolls near either edge so more
 * items load progressively without flooding the initial carousel or network.
 */
@Composable
fun QuickPlayFlowCarousel(
    items: List<QuickPlayItem>,
    onActiveItemChanged: (QuickPlayItem) -> Unit,
    onPlayItem: (QuickPlayItem) -> Unit,
    modifier: Modifier = Modifier,
    initialIndex: Int = (items.size / 2).coerceAtLeast(0),
    onNearStart: (() -> Unit)? = null,
    onNearEnd: (() -> Unit)? = null,
    isLoadingMore: Boolean = false
) {
    if (items.isEmpty()) return

    val count = items.size
    val safeInitial = initialIndex.coerceIn(0, count - 1)
    val pagerState = rememberPagerState(
        initialPage = safeInitial,
        pageCount = { count }
    )
    val scope = rememberCoroutineScope()

    var previousFirstId by remember { mutableStateOf(items.firstOrNull()?.id) }
    var lastRequestedStartCount by remember { mutableStateOf(-1) }
    var lastRequestedEndCount by remember { mutableStateOf(-1) }

    // Keep the currently viewed card pinned when new items are prepended on the left,
    // and cleanly re-center only if the entire dataset was replaced (e.g. refresh/filter change).
    LaunchedEffect(items.firstOrNull()?.id, count) {
        val currentFirstId = items.firstOrNull()?.id
        val prevFirst = previousFirstId
        if (prevFirst != null && prevFirst != currentFirstId) {
            val shift = items.indexOfFirst { it.id == prevFirst }
            if (shift > 0) {
                val targetPage = (pagerState.currentPage + shift).coerceIn(0, (count - 1).coerceAtLeast(0))
                pagerState.scrollToPage(targetPage)
            } else if (shift < 0) {
                pagerState.scrollToPage(initialIndex.coerceIn(0, (count - 1).coerceAtLeast(0)))
                lastRequestedStartCount = -1
                lastRequestedEndCount = -1
            }
        } else if (pagerState.currentPage >= count) {
            pagerState.scrollToPage((count - 1).coerceAtLeast(0))
        }
        previousFirstId = currentFirstId
    }

    // Load more on the left once settled near the start edge so scrollToPage never cancels a fling.
    LaunchedEffect(pagerState.settledPage, count, onNearStart != null) {
        if (onNearStart != null && pagerState.settledPage <= 2 && lastRequestedStartCount != count) {
            lastRequestedStartCount = count
            onNearStart()
        }
    }

    // Load more on the right as soon as the user scrolls near the end edge (append never shifts index).
    LaunchedEffect(pagerState.currentPage, count, onNearEnd != null) {
        if (onNearEnd != null && pagerState.currentPage >= count - 3 && lastRequestedEndCount != count) {
            lastRequestedEndCount = count
            onNearEnd()
        }
    }

    LaunchedEffect(pagerState.currentPage, items) {
        items.getOrNull(pagerState.currentPage.coerceIn(0, (count - 1).coerceAtLeast(0)))?.let { active ->
            onActiveItemChanged(active)
        }
    }

    // Shared animation clock for the active center card waveform (zero recomposition).
    val activeItem = items.getOrNull(pagerState.currentPage.coerceIn(0, (count - 1).coerceAtLeast(0)))
    val wavePhase = remember { mutableFloatStateOf(0f) }
    val animateWave = activeItem?.isCurrent == true && activeItem.isPlaying
    LaunchedEffect(animateWave) {
        if (!animateWave) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    wavePhase.floatValue = (wavePhase.floatValue + dt * 4.8f) % (2f * PI.toFloat() * 12f)
                }
                lastNanos = nanos
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .testTag("quick_play_flow_carousel")
    ) {
        val centerCardWidth = (maxWidth * 0.43f).coerceIn(148.dp, 184.dp)
        val centerCardHeight = (centerCardWidth * 1.24f).coerceIn(184.dp, 224.dp)
        val horizontalInset = ((maxWidth - centerCardWidth) / 2f).coerceAtLeast(0.dp)
        val overlapSpacing = -centerCardWidth * 0.34f
        val density = LocalDensity.current
        val flingBehavior = PagerDefaults.flingBehavior(
            state = pagerState,
            snapAnimationSpec = spring(
                dampingRatio = 0.86f,
                stiffness = Spring.StiffnessMediumLow
            )
        )

        HorizontalPager(
            state = pagerState,
            pageSize = PageSize.Fixed(centerCardWidth),
            contentPadding = PaddingValues(horizontal = horizontalInset, vertical = 14.dp),
            pageSpacing = overlapSpacing,
            beyondViewportPageCount = 2,
            flingBehavior = flingBehavior,
            modifier = Modifier
                .fillMaxWidth()
                .height(centerCardHeight + 28.dp)
        ) { page ->
            val item = items[page]
            val rawOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
            val absOffset = rawOffset.absoluteValue
            val depthIndex = absOffset.coerceIn(0f, 3.5f)
            val isCentered = absOffset < 0.25f

            // Progressive depth scale, slight horizontal fan spread, soft opacity falloff.
            val scale = when {
                depthIndex <= 1f -> lerpFloat(1.0f, 0.82f, depthIndex)
                depthIndex <= 2f -> lerpFloat(0.82f, 0.72f, depthIndex - 1f)
                else -> lerpFloat(0.72f, 0.62f, (depthIndex - 2f).coerceIn(0f, 1f))
            }
            val fanSpreadPx = with(density) { 10.dp.toPx() }
            val extraTranslateX = -rawOffset.sign * (
                when {
                    depthIndex <= 1f -> depthIndex * fanSpreadPx * 0.65f
                    depthIndex <= 2f -> fanSpreadPx * 0.65f + (depthIndex - 1f) * fanSpreadPx * 0.85f
                    else -> fanSpreadPx * 1.50f + (depthIndex - 2f) * fanSpreadPx * 0.70f
                }
            )
            val cardAlpha = when {
                depthIndex <= 1f -> lerpFloat(1f, 0.94f, depthIndex)
                depthIndex <= 2f -> lerpFloat(0.94f, 0.82f, depthIndex - 1f)
                else -> lerpFloat(0.82f, 0.64f, (depthIndex - 2f).coerceIn(0f, 1f))
            }
            val activeChromeAlpha = (1f - (absOffset / 0.52f)).coerceIn(0f, 1f)
            val tiltY = (rawOffset.coerceIn(-2f, 2f) * 3.5f)

            Box(
                modifier = Modifier
                    .width(centerCardWidth)
                    .height(centerCardHeight)
                    .zIndex(10f - absOffset)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = extraTranslateX
                        rotationY = tiltY
                        cameraDistance = (16f * density.density).coerceAtLeast(8f)
                        alpha = cardAlpha
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (isCentered) {
                            onPlayItem(item)
                        } else {
                            scope.launch {
                                pagerState.animateScrollToPage(
                                    page = page,
                                    animationSpec = spring(
                                        dampingRatio = 0.84f,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                            }
                        }
                    }
                    .testTag("quick_play_card_${item.id.hashCode()}"),
                contentAlignment = Alignment.Center
            ) {
                // Outer matte double-rim glass frame (visible on the elevated center card)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = activeChromeAlpha }
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF1E2430).copy(alpha = 0.28f))
                        .border(
                            width = 1.dp,
                            brush = Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.34f),
                                    Color.White.copy(alpha = 0.14f)
                                )
                            ),
                            shape = RoundedCornerShape(22.dp)
                        )
                )

                val innerInset = 5.dp * activeChromeAlpha
                val innerShape = RoundedCornerShape(17.dp)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerInset)
                        .clip(innerShape)
                        .background(Color(0xFF121722))
                        .border(
                            width = 0.8.dp,
                            color = Color.White.copy(alpha = if (isCentered) 0.22f else 0.14f),
                            shape = innerShape
                        )
                ) {
                    if (item.artworkUrl.isNotBlank()) {
                        AsyncImage(
                            model = item.artworkUrl,
                            contentDescription = "Artwork for ${item.title}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        TrackArtwork(
                            albumId = item.albumId,
                            title = item.title,
                            cornerRadius = 17.dp,
                            fingerprint = item.fingerprint,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Bottom gradient scrim for crisp title & waveform legibility
                    if (activeChromeAlpha > 0.02f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = activeChromeAlpha }
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        0.48f to Color.Transparent,
                                        0.76f to Color.Black.copy(alpha = 0.56f),
                                        1f to Color.Black.copy(alpha = 0.88f)
                                    )
                                )
                        )

                        // Overlay waveform equalizer bars across lower-middle of active card
                        Spacer(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp)
                                .padding(bottom = 44.dp)
                                .height(30.dp)
                                .graphicsLayer { alpha = activeChromeAlpha * 0.92f }
                                .drawWithCache {
                                    val count = CARD_WAVEFORM_WEIGHTS.size
                                    val gap = 2.dp.toPx()
                                    val barW = ((size.width - gap * (count - 1)) / count)
                                        .coerceAtLeast(1.4.dp.toPx())
                                    val corner = CornerRadius(barW / 2f, barW / 2f)
                                    val cy = size.height / 2f
                                    val maxH = size.height * 0.90f
                                    val minH = 2.4.dp.toPx()
                                    onDrawBehind {
                                        val p = wavePhase.floatValue
                                        val playingNow = item.isCurrent && item.isPlaying
                                        for (i in 0 until count) {
                                            val w = CARD_WAVEFORM_WEIGHTS[i]
                                            val m = if (playingNow) {
                                                0.68f + 0.38f * (0.5f + 0.5f * sin(p + i * 0.52f))
                                            } else {
                                                1f
                                            }
                                            val h = (maxH * w * m).coerceIn(minH, maxH)
                                            val alphaFactor = if (i % 3 == 0) 0.92f else 0.72f
                                            drawRoundRect(
                                                color = Color.White.copy(alpha = alphaFactor),
                                                topLeft = Offset(i * (barW + gap), cy - h / 2f),
                                                size = Size(barW, h),
                                                cornerRadius = corner
                                            )
                                        }
                                    }
                                }
                        )

                        // Bottom title + circular play/pause button
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .graphicsLayer { alpha = activeChromeAlpha }
                                .padding(start = 12.dp, end = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = item.title.uppercase(),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.2.sp
                                ),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFD6DCE6).copy(alpha = 0.92f))
                                    .clickable { onPlayItem(item) }
                                    .testTag("quick_play_active_play_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                when {
                                    item.isResolving -> CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = Color(0xFF10151F)
                                    )
                                    item.isCurrent && item.isPlaying -> Icon(
                                        imageVector = Icons.Rounded.Pause,
                                        contentDescription = "Pause ${item.title}",
                                        tint = Color(0xFF10151F),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    else -> Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Play ${item.title}",
                                        tint = Color(0xFF10151F),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (isLoadingMore) {
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 16.dp)
                    .size(16.dp),
                strokeWidth = 2.dp,
                color = Color.White.copy(alpha = 0.72f)
            )
        }
    }
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float {
    val t = fraction.coerceIn(0f, 1f)
    return start + (stop - start) * t
}
