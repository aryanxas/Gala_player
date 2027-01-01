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
import androidx.compose.foundation.border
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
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
import com.example.model.isEyePreset
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.withGlassShadow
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
    isOnlineStream: Boolean = false,
    onSelectVisualizerStyle: ((VisualizerStyle) -> Unit)? = null,
    eyeLayoutModeName: String = "AUTO",
    eyeSpinIntensityName: String = "SYNC",
    onSelectEyeLayoutMode: ((String) -> Unit)? = null,
    onSelectEyeSpinIntensity: ((String) -> Unit)? = null,
    onlineThumbnailUrl: String? = null,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val glass = LocalGlassTokens.current
    val themeRipple = LocalThemeRippleController.current
    var showOverlayControls by remember { mutableStateOf(true) }
    var eyeLayoutMode by remember(eyeLayoutModeName) {
        mutableStateOf(EyeLayoutMode.entries.firstOrNull { it.name == eyeLayoutModeName } ?: EyeLayoutMode.AUTO)
    }
    var eyeSpinIntensity by remember(eyeSpinIntensityName) {
        mutableStateOf(EyeSpinIntensity.entries.firstOrNull { it.name == eyeSpinIntensityName } ?: EyeSpinIntensity.SYNC)
    }
    var controlInteractTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(showOverlayControls, controlInteractTick) {
        if (showOverlayControls) {
            delay(3800L)
            showOverlayControls = false
        }
    }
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
        val isFullSimple = visualizerStyle == VisualizerStyle.FULL_SIMPLE
        // 1. Song thumbnail (crisp & unblurred for Full Simple, softly blurred behind visualizers otherwise)
        val fsThumb = onlineThumbnailUrl?.takeIf { it.isNotBlank() }
        if (fsThumb != null) {
            coil.compose.AsyncImage(
                model = if (isFullSimple) {
                    com.example.online.OnlineArtworkUtils.upgradeArtworkUrl(fsThumb, targetSizePx = 1080)
                } else {
                    fsThumb
                },
                contentDescription = if (isFullSimple) "Artwork for ${track.title}" else null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = if (isFullSimple) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.06f
                            scaleY = 1.06f
                        }
                        .blur(radius = 8.dp, edgeTreatment = androidx.compose.ui.draw.BlurredEdgeTreatment.Rectangle)
                }
            )
        } else {
            TrackArtwork(
                albumId = track.albumId,
                title = track.title,
                cornerRadius = 0.dp,
                fingerprint = track.fingerprint,
                modifier = if (isFullSimple) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.06f
                            scaleY = 1.06f
                        }
                        .blur(radius = 8.dp, edgeTreatment = androidx.compose.ui.draw.BlurredEdgeTreatment.Rectangle)
                }
            )
        }
        if (!isFullSimple) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (atm.mode == AtmosphereMode.OLED_NEON) 0.56f else 0.42f))
            )
            if (atm.mode != AtmosphereMode.OLED_NEON) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    atm.glowPrimary.copy(
                                        alpha = ((0.20f + visualizerFrame.beatPulse * 0.22f) * visualizerSettings.glow)
                                            .coerceIn(0.06f, 0.46f)
                                    ),
                                    atm.glowSecondary.copy(alpha = 0.08f),
                                    Color.Transparent
                                ),
                                radius = 1200f
                            )
                        )
                )
            }
        }

        // 2. Full-screen Beat Visualizer canvas filling the horizontal viewport
        val isEye = visualizerStyle.isEyePreset()
        val isStudioPreset = isEye || isFullSimple

        when {
            isEye -> UchihaEyeVisualizer(
                style = visualizerStyle,
                frame = visualizerFrame,
                isPlaying = isPlaying,
                bpm = track.bpm,
                settings = visualizerSettings,
                layoutMode = eyeLayoutMode,
                spinIntensity = eyeSpinIntensity,
                onTapMorphOrPlay = {
                    showOverlayControls = true
                    controlInteractTick++
                },
                modifier = Modifier.fillMaxSize()
            )
            isFullSimple -> Box(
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
            visualizerStyle == VisualizerStyle.HALO -> BeatVisualizer(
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
                targetState = track.fingerprint,
                animationSpec = tween(280),
                label = "fsDiscArt",
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = artScale
                        scaleY = artScale
                        rotationZ = discRotation
                    }
            ) { targetFp ->
                if (fsThumb != null) {
                    coil.compose.SubcomposeAsyncImage(
                        model = fsThumb,
                        contentDescription = "Artwork for ${track.title}",
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        error = {
                            TrackArtwork(
                                albumId = track.albumId,
                                title = track.title,
                                isCircle = true,
                                ringColor = atm.primary.copy(
                                    alpha = (0.48f + visualizerFrame.beatPulse * 0.44f).coerceAtMost(0.96f)
                                ),
                                fingerprint = targetFp,
                                modifier = Modifier.fillMaxSize()
                            )
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .border(
                                1.8.dp,
                                atm.primary.copy(
                                    alpha = (0.48f + visualizerFrame.beatPulse * 0.44f).coerceAtMost(0.96f)
                                ),
                                CircleShape
                            )
                    )
                } else {
                    TrackArtwork(
                        albumId = track.albumId,
                        title = track.title,
                        isCircle = true,
                        ringColor = atm.primary.copy(
                            alpha = (0.48f + visualizerFrame.beatPulse * 0.44f).coerceAtMost(0.96f)
                        ),
                        fingerprint = targetFp,
                        modifier = Modifier.fillMaxSize()
                    )
                }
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

        // 5. Auto-hiding Eye Visualizer glass pill control bar + minimal bottom track pill
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 12.dp, start = 16.dp, end = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isEye && onSelectVisualizerStyle != null) {
                EyeVisualizerControlBar(
                    visible = showOverlayControls,
                    activeStyle = visualizerStyle,
                    layoutMode = eyeLayoutMode,
                    spinIntensity = eyeSpinIntensity,
                    onSelectStyle = {
                        controlInteractTick++
                        onSelectVisualizerStyle(it)
                    },
                    onSelectLayout = {
                        controlInteractTick++
                        eyeLayoutMode = it
                        onSelectEyeLayoutMode?.invoke(it.name)
                    },
                    onSelectSpinIntensity = {
                        controlInteractTick++
                        eyeSpinIntensity = it
                        onSelectEyeSpinIntensity?.invoke(it.name)
                    }
                )
            }
            AnimatedVisibility(
                visible = !isEye || showOverlayControls,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(260))
            ) {
                Surface(
                    shape = CircleShape,
                    color = glass.dockFill,
                    border = BorderStroke(0.9.dp, glass.rimTopColor.copy(alpha = 0.55f)),
                    modifier = Modifier.clickable {
                        showOverlayControls = true
                        controlInteractTick++
                        onPlayPause()
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (isOnlineStream) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = glass.onlineBadgeFill,
                                border = BorderStroke(0.8.dp, glass.onlineBadgeBorder)
                            ) {
                                Text(
                                    text = "YT",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = glass.onlineBadgeText,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(7.dp))
                        }
                        Text(
                            text = track.title,
                            fontFamily = OutfitFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.5.sp,
                            color = glass.textPrimary,
                            style = MaterialTheme.typography.bodyMedium.withGlassShadow(glass),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "· ${track.artist}",
                            style = MaterialTheme.typography.bodySmall.withGlassShadow(glass),
                            color = glass.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = glass.accentCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
