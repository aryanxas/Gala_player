package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.TrackEntity
import com.example.model.AtmosphereMode
import com.example.model.VisualizerFrame
import com.example.model.VisualizerSettings
import com.example.model.VisualizerStyle
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.OutfitFontFamily
import kotlinx.coroutines.delay

/**
 * Minimalist box icon whose four side edges are cleanly cut open in the middle
 * (rounded corner-bracket fullscreen frame). Used when the phone tilts to horizontal.
 */
@Composable
fun MinimalCutFrameIcon(
    color: Color,
    isExit: Boolean = false,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val inset = w * 0.14f
        val left = inset
        val right = w - inset
        val top = inset
        val bottom = h - inset
        val arm = w * 0.24f
        val corner = w * 0.08f
        val stroke = Stroke(
            width = (w * 0.095f).coerceAtLeast(1.8f),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )

        if (!isExit) {
            // Outer rounded box with centered gaps cut out of all 4 sides
            val path = Path().apply {
                // Top-left corner bracket
                moveTo(left, top + arm)
                lineTo(left, top + corner)
                quadraticTo(left, top, left + corner, top)
                lineTo(left + arm, top)

                // Top-right corner bracket
                moveTo(right - arm, top)
                lineTo(right - corner, top)
                quadraticTo(right, top, right, top + corner)
                lineTo(right, top + arm)

                // Bottom-right corner bracket
                moveTo(right, bottom - arm)
                lineTo(right, bottom - corner)
                quadraticTo(right, bottom, right - corner, bottom)
                lineTo(right - arm, bottom)

                // Bottom-left corner bracket
                moveTo(left + arm, bottom)
                lineTo(left + corner, bottom)
                quadraticTo(left, bottom, left, bottom - corner)
                lineTo(left, bottom - arm)
            }
            drawPath(path = path, color = color, style = stroke)
        } else {
            // Compact inward corner brackets for exiting fullscreen visualizer
            val inPad = w * 0.30f
            val rIn = w - inPad
            val bIn = h - inPad
            val path = Path().apply {
                moveTo(left, inPad)
                lineTo(inPad, inPad)
                lineTo(inPad, top)

                moveTo(rIn, top)
                lineTo(rIn, inPad)
                lineTo(right, inPad)

                moveTo(right, bIn)
                lineTo(rIn, bIn)
                lineTo(rIn, bottom)

                moveTo(inPad, bottom)
                lineTo(inPad, bIn)
                lineTo(left, bIn)
            }
            drawPath(path = path, color = color, style = stroke)
        }
    }
}

/**
 * Full-screen landscape beat visualizer mode.
 * - Full-bleed visualizer radiating across the horizontal screen on the dynamic theme backdrop
 * - Centered circular thumbnail disc with flowing energy outline (no hollow center cutout)
 * - Tap the centered thumbnail to pause / resume playback
 * - Swipe left / right anywhere to change songs with fluid 3D tilt + energy theme emergence
 */
@Composable
fun LandscapeFullscreenVisualizerOverlay(
    track: TrackEntity,
    isPlaying: Boolean,
    discRotation: Float,
    visualizerFrame: VisualizerFrame,
    visualizerStyle: VisualizerStyle,
    visualizerSettings: VisualizerSettings,
    swipeToChangeEnabled: Boolean,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onExitFullscreen: () -> Unit,
    progressFraction: Float = 0.25f,
    studioAccent: Color? = null,
    studioSecondaryAccent: Color? = null,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val themeRipple = LocalThemeRippleController.current
    val discSurge = if (themeRipple?.activeOriginMode == EnergyOriginMode.NOW_PLAYING_DISC) {
        themeRipple.originEnergySurge.value
    } else 0f

    var feedbackTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(feedbackTick) {
        if (feedbackTick > 0) {
            delay(650L)
            feedbackTick = 0
        }
    }

    val artScale by animateFloatAsState(
        targetValue = if (isPlaying) {
            1f + visualizerFrame.beatPulse * 0.04f * visualizerSettings.bounce
        } else 0.92f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "fsArtScale"
    )

    val swipeModifier = rememberSwipeToChangeModifier(
        enabled = swipeToChangeEnabled,
        onSwipeNext = onSkipNext,
        onSwipePrevious = onSkipPrevious,
        travelDistanceDp = 300.dp,
        thresholdDp = 68.dp,
        maxTiltDegrees = 14f
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(swipeModifier)
            .testTag("np_fullscreen_visualizer_root")
    ) {
        // 1. Full-screen ambient radial beat aura (skipped in OLED Neon for true #000000 black background)
        if (atm.mode != AtmosphereMode.OLED_NEON) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                atm.glowPrimary.copy(
                                    alpha = ((0.22f + visualizerFrame.beatPulse * 0.24f) * visualizerSettings.glow)
                                        .coerceIn(0.08f, 0.52f)
                                ),
                                atm.glowSecondary.copy(alpha = 0.08f),
                                Color.Transparent
                            ),
                            radius = 1200f
                        )
                    )
            )
        }

        // 2. Full-screen Beat Visualizer canvas filling the horizontal viewport
        val activeAccent = studioAccent ?: atm.primary
        val activeSecondary = studioSecondaryAccent ?: atm.secondary
        val isStudioPreset = visualizerStyle == VisualizerStyle.WALL_ECG_3D ||
            visualizerStyle == VisualizerStyle.NEON_MATRIX ||
            visualizerStyle == VisualizerStyle.IRIS_PULSE

        when (visualizerStyle) {
            VisualizerStyle.WALL_ECG_3D -> WallEcg3dVisualizer(
                track = track,
                frame = visualizerFrame,
                isPlaying = isPlaying,
                progressFraction = progressFraction,
                accent = activeAccent,
                secondaryAccent = activeSecondary,
                settings = visualizerSettings,
                discRotation = discRotation,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        onPlayPause()
                        feedbackTick++
                    }
            )
            VisualizerStyle.NEON_MATRIX -> NeonMatrixLiquidFloorVisualizer(
                track = track,
                frame = visualizerFrame,
                isPlaying = isPlaying,
                progressFraction = progressFraction,
                accent = activeAccent,
                secondaryAccent = activeSecondary,
                settings = visualizerSettings,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        onPlayPause()
                        feedbackTick++
                    }
            )
            VisualizerStyle.IRIS_PULSE -> IrisBeatPulseVisualizer(
                track = track,
                frame = visualizerFrame,
                isPlaying = isPlaying,
                progressFraction = progressFraction,
                accent = activeAccent,
                settings = visualizerSettings,
                discRotation = discRotation,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        onPlayPause()
                        feedbackTick++
                    }
            )
            VisualizerStyle.HALO -> BeatVisualizer(
                frame = visualizerFrame,
                style = VisualizerStyle.HALO,
                isPlaying = isPlaying,
                bounce = visualizerSettings.bounce,
                glowIntensity = visualizerSettings.glow,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxHeight(0.96f)
                    .aspectRatio(1f)
            )
            else -> BeatVisualizer(
                frame = visualizerFrame,
                style = visualizerStyle,
                isPlaying = isPlaying,
                bounce = visualizerSettings.bounce,
                glowIntensity = visualizerSettings.glow,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 20.dp)
            )
        }

        // 3. Centered circular thumbnail — tap to pause/play (shown for classic presets)
        if (!isStudioPreset) Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxHeight(if (visualizerStyle == VisualizerStyle.HALO) 0.60f else 0.56f)
                .aspectRatio(1f)
                .onGloballyPositioned { coords ->
                    val pos = coords.positionInRoot()
                    val sz = coords.size
                    themeRipple?.nowPlayingDiscCenter = Offset(
                        x = pos.x + sz.width / 2f,
                        y = pos.y + sz.height / 2f
                    )
                }
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    onPlayPause()
                    feedbackTick++
                }
                .testTag("np_fullscreen_thumb_play_pause"),
            contentAlignment = Alignment.Center
        ) {
            Crossfade(
                targetState = track,
                animationSpec = tween(280),
                label = "fsDiscArt",
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = artScale
                        scaleY = artScale
                        rotationZ = discRotation
                    }
            ) { current ->
                TrackArtwork(
                    albumId = current.albumId,
                    title = current.title,
                    isCircle = true,
                    ringColor = atm.primary.copy(
                        alpha = (0.48f + visualizerFrame.beatPulse * 0.44f).coerceAtMost(0.96f)
                    ),
                    fingerprint = current.fingerprint,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Fluid energy-flowing outline hugging the centered thumbnail rim
            EnergyDiscOutlineOverlay(
                primary = atm.primary,
                secondary = atm.secondary,
                surge = discSurge,
                isPlaying = isPlaying,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = artScale
                        scaleY = artScale
                    }
            )

            // Brief translucent Play/Pause feedback badge on tap (or subtle indicator when paused)
            AnimatedVisibility(
                visible = feedbackTick > 0 || !isPlaying,
                enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.78f),
                exit = fadeOut(tween(240)) + scaleOut(targetScale = 0.85f)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.48f),
                    border = BorderStroke(1.dp, atm.primary.copy(alpha = 0.65f)),
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }
        }

        // 4. Minimal top-right exit button (48dp touch target)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(12.dp)
        ) {
            IconButton(
                onClick = onExitFullscreen,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.36f))
                    .testTag("np_exit_fullscreen_visualizer_button")
            ) {
                MinimalCutFrameIcon(
                    color = Color.White,
                    isExit = true,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // 5. Minimal bottom track pill
        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.38f),
            border = BorderStroke(0.8.dp, atm.hairline.copy(alpha = 0.5f)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 14.dp, start = 24.dp, end = 24.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = track.title,
                    fontFamily = OutfitFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "· ${track.artist}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
