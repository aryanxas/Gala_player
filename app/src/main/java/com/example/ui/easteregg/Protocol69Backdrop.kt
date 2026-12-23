package com.example.ui.easteregg

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.AtmosphereMode
import com.example.ui.theme.GalaAtmosphereColors
import java.io.File
import kotlin.math.abs

data class Protocol69Slide(
    val id: String,
    val assetName: String,
    val atmosphere: GalaAtmosphereColors,
    val filePath: String? = null,
    val isCustom: Boolean = false
)

val PROTOCOL_69_SLIDES: List<Protocol69Slide> = listOf(
    // Neon bar with pink cocktail & electric blue bottles
    Protocol69Slide(
        id = "bg_69_bar",
        assetName = "bg_69_bar.webp",
        atmosphere = GalaAtmosphereColors(
            mode = AtmosphereMode.OLED_NEON,
            backgroundBase = Color(0xFF070412),
            backgroundTop = Color(0xFF1A0B2E),
            surfaceCard = Color(0xB3120824),
            surfaceElevated = Color(0xCC210F3C),
            hairline = Color(0x55FF4FD8),
            primary = Color(0xFFFF4FD8),
            secondary = Color(0xFF38BDF8),
            glowPrimary = Color(0x66FF4FD8),
            glowSecondary = Color(0x5538BDF8),
            textPrimary = Color(0xFFFFF5FD),
            textSecondary = Color(0xFFE0B8D9),
            textTertiary = Color(0xFF9C7696)
        )
    ),
    // White sweater portrait with deep crimson glow
    Protocol69Slide(
        id = "bg_69_crimson",
        assetName = "bg_69_crimson.jpg",
        atmosphere = GalaAtmosphereColors(
            mode = AtmosphereMode.OLED_NEON,
            backgroundBase = Color(0xFF0D0406),
            backgroundTop = Color(0xFF280910),
            surfaceCard = Color(0xB319070C),
            surfaceElevated = Color(0xCC2B0C14),
            hairline = Color(0x55FF3358),
            primary = Color(0xFFFF3358),
            secondary = Color(0xFFFFA3B5),
            glowPrimary = Color(0x66FF3358),
            glowSecondary = Color(0x55FFA3B5),
            textPrimary = Color(0xFFFFF4F6),
            textSecondary = Color(0xFFE0B4BE),
            textTertiary = Color(0xFF9E707A)
        )
    ),
    // Evening dress portrait with fiery gala ruby & shimmering highlights
    Protocol69Slide(
        id = "bg_69_gala",
        assetName = "bg_69_gala.jpg",
        atmosphere = GalaAtmosphereColors(
            mode = AtmosphereMode.OLED_NEON,
            backgroundBase = Color(0xFF0C0203),
            backgroundTop = Color(0xFF2A050A),
            surfaceCard = Color(0xB31A0408),
            surfaceElevated = Color(0xCC2D080E),
            hairline = Color(0x55E61C2E),
            primary = Color(0xFFFF2E43),
            secondary = Color(0xFFFFCBD1),
            glowPrimary = Color(0x66E61C2E),
            glowSecondary = Color(0x4CFFCBD1),
            textPrimary = Color(0xFFFFF5F6),
            textSecondary = Color(0xFFE3B8BD),
            textTertiary = Color(0xFFA17076)
        )
    )
)

fun protocol69SlideFor(
    pageKey: String,
    tick: Int,
    slides: List<Protocol69Slide> = PROTOCOL_69_SLIDES,
    shuffledOrder: List<Int> = emptyList()
): Protocol69Slide {
    val activeSlides = slides.ifEmpty { PROTOCOL_69_SLIDES }
    val count = activeSlides.size
    val pageOffset = when (pageKey) {
        "HOME" -> 0
        "LIBRARY" -> 1
        "PLAYLISTS" -> 2
        "EQUALIZER" -> 3
        "BROWSER" -> 4
        "STUDIO" -> 5
        "NOW_PLAYING" -> 6
        else -> abs(pageKey.hashCode())
    }.mod(count)
    val slot = (pageOffset + tick).mod(count)
    val index = if (shuffledOrder.size == count) shuffledOrder[slot].mod(count) else slot
    return activeSlides[index]
}

/**
 * Renders the active Protocol 69 background image at full opacity with a very light blur
 * behind app content, plus a gentle dark scrim so foreground UI stays crisp and readable.
 */
@Composable
fun Protocol69BackdropImages(
    slide: Protocol69Slide,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Box(modifier = modifier.fillMaxSize()) {
        Crossfade(
            targetState = slide,
            animationSpec = tween(durationMillis = 1200),
            label = "protocol69_bg_crossfade",
            modifier = Modifier.fillMaxSize()
        ) { target ->
            val request = remember(target.id, target.filePath, target.assetName, context) {
                val modelData: Any = if (!target.filePath.isNullOrBlank()) {
                    File(target.filePath)
                } else {
                    "file:///android_asset/${target.assetName}"
                }
                ImageRequest.Builder(context)
                    .data(modelData)
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(3.dp)
            )
        }
        // Subtle dark readability scrim tinted slightly by the image's own atmosphere
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            slide.atmosphere.backgroundBase.copy(alpha = 0.42f),
                            slide.atmosphere.backgroundBase.copy(alpha = 0.56f),
                            slide.atmosphere.backgroundBase.copy(alpha = 0.72f)
                        )
                    )
                )
        )
    }
}
