package com.example.ui.components

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.feedback.LocalUiFeedback
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.isBorderless
import com.example.ui.theme.trackBackground

/**
 * Shared motion tokens for Gala Player.
 * Critically damped springs keep indicators, toggles, and container resizes fluid without overshoot.
 */
object GalaMotion {
    const val NAV_ENTER_MS = 250
    const val NAV_EXIT_MS = 200

    fun floatSpring() = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    fun bouncyFloatSpring() = spring<Float>(
        dampingRatio = 0.58f,
        stiffness = Spring.StiffnessMedium
    )

    fun dpSpring() = spring<Dp>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    fun bouncyDpSpring() = spring<Dp>(
        dampingRatio = 0.64f,
        stiffness = 380f
    )

    fun intSizeSpring() = spring<IntSize>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    fun intOffsetSpring() = spring<IntOffset>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    fun bouncyIntOffsetSpring() = spring<IntOffset>(
        dampingRatio = 0.72f,
        stiffness = 360f
    )

    /**
     * Fluid, spring-driven directional slide + subtle scale bounce + crossfade for tab switching.
     */
    fun directionalTabTransition(forward: Boolean): ContentTransform {
        val dir = if (forward) 1 else -1
        return (slideInHorizontally(
            animationSpec = bouncyIntOffsetSpring(),
            initialOffsetX = { fullWidth -> (fullWidth * 0.24f * dir).toInt() }
        ) + scaleIn(
            initialScale = 0.955f,
            animationSpec = spring(dampingRatio = 0.66f, stiffness = 360f)
        ) + fadeIn(
            animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
        )) togetherWith (slideOutHorizontally(
            animationSpec = tween(durationMillis = NAV_EXIT_MS, easing = FastOutSlowInEasing),
            targetOffsetX = { fullWidth -> -(fullWidth * 0.14f * dir).toInt() }
        ) + scaleOut(
            targetScale = 0.97f,
            animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing)
        ) + fadeOut(
            animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing)
        ))
    }
}

/**
 * Smoothly animated Material-inspired toggle switch using a critically damped spring
 * and graphicsLayer thumb translation to avoid layout thrash.
 */
@Composable
fun GalaSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    checkedTrackColor: Color = LocalGalaAtmosphere.current.primary,
    uncheckedTrackColor: Color = LocalGalaAtmosphere.current.surfaceElevated,
    checkedThumbColor: Color = Color(0xFF04080C),
    uncheckedThumbColor: Color = LocalGalaAtmosphere.current.textSecondary,
    playFeedback: Boolean = true
) {
    val atm = LocalGalaAtmosphere.current
    val feedback = LocalUiFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val fraction by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = GalaMotion.floatSpring(),
        label = "galaSwitchFraction"
    )
    val thumbScale by animateFloatAsState(
        targetValue = if (isPressed) 1.14f else 1f,
        animationSpec = GalaMotion.floatSpring(),
        label = "galaSwitchThumbScale"
    )

    val trackWidth = 50.dp
    val trackHeight = 28.dp
    val thumbSize = 22.dp
    val horizontalPadding = 3.dp
    val maxOffsetPx = with(LocalDensity.current) {
        (trackWidth - thumbSize - horizontalPadding * 2).toPx()
    }

    val trackColor = lerpColor(uncheckedTrackColor, checkedTrackColor, fraction)
    val thumbColor = lerpColor(uncheckedThumbColor, checkedThumbColor, fraction)
    val borderColor = if (atm.isBorderless) {
        Color.Transparent
    } else {
        lerpColor(atm.trackBackground, checkedTrackColor.copy(alpha = 0.7f), fraction)
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .width(trackWidth)
            .height(trackHeight)
            .clip(RoundedCornerShape(50))
            .background(trackColor)
            .then(
                if (atm.isBorderless) Modifier
                else Modifier.border(0.9.dp, borderColor, RoundedCornerShape(50))
            )
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = null,
                onValueChange = { next ->
                    if (playFeedback) feedback?.toggleChanged(next)
                    onCheckedChange(next)
                }
            )
            .padding(horizontal = horizontalPadding),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(thumbSize)
                .graphicsLayer {
                    translationX = maxOffsetPx * fraction
                    scaleX = thumbScale
                    scaleY = thumbScale
                }
                .clip(CircleShape)
                .background(thumbColor)
        )
    }
}

/**
 * Custom animated Slider with:
 * - Smoothed active track width & thumb offset via animateFloatAsState
 * - Subtle press/drag feedback (thumb scale + expanding cyan halo) via MutableInteractionSource
 * - Optional center-anchored track mode for bipolar sliders (e.g. Slowed <-> Speed up)
 * - GPU-only graphicsLayer / drawBehind animations (zero extra layout passes)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalaSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
    activeColor: Color = LocalGalaAtmosphere.current.primary,
    inactiveColor: Color = LocalGalaAtmosphere.current.surfaceElevated,
    centerAnchored: Boolean = false,
    centerValue: Float = (valueRange.start + valueRange.endInclusive) * 0.5f,
    trackHeight: Dp = 5.dp,
    thumbSize: Dp = 18.dp,
    playFeedback: Boolean = true
) {
    val feedback = LocalUiFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isDragged by interactionSource.collectIsDraggedAsState()
    val isInteracting = isPressed || isDragged

    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val rawFraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val centerFraction = ((centerValue - valueRange.start) / span).coerceIn(0f, 1f)

    // Smooth non-drag value jumps with a critically damped spring while keeping active drags crisp
    val smoothFraction by animateFloatAsState(
        targetValue = rawFraction,
        animationSpec = if (isDragged) {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh)
        } else {
            GalaMotion.floatSpring()
        },
        label = "galaSliderFraction"
    )
    val thumbScale by animateFloatAsState(
        targetValue = when {
            isDragged -> 1.24f
            isPressed -> 1.15f
            else -> 1f
        },
        animationSpec = GalaMotion.floatSpring(),
        label = "galaSliderThumbScale"
    )
    val haloAlpha by animateFloatAsState(
        targetValue = if (isInteracting && enabled) 0.28f else 0f,
        animationSpec = GalaMotion.floatSpring(),
        label = "galaSliderHaloAlpha"
    )
    val haloScale by animateFloatAsState(
        targetValue = if (isInteracting && enabled) 1.55f else 0.7f,
        animationSpec = GalaMotion.floatSpring(),
        label = "galaSliderHaloScale"
    )

    val effectiveActive = if (enabled) activeColor else activeColor.copy(alpha = 0.35f)
    val effectiveInactive = if (enabled) inactiveColor else inactiveColor.copy(alpha = 0.5f)
    val density = LocalDensity.current
    val trackHeightPx = with(density) { trackHeight.toPx() }
    val thumbHalfPx = with(density) { (thumbSize / 2).toPx() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val usablePx = (widthPx - thumbHalfPx * 2f).coerceAtLeast(1f)
        val thumbCenterX = thumbHalfPx + usablePx * smoothFraction

        // Track rendered in drawBehind for zero recomposition layout overhead
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .drawBehind {
                    val corner = CornerRadius(trackHeightPx / 2f, trackHeightPx / 2f)
                    val trackStart = thumbHalfPx
                    val trackLen = (size.width - thumbHalfPx * 2f).coerceAtLeast(1f)

                    // Inactive base track
                    drawRoundRect(
                        color = effectiveInactive,
                        topLeft = Offset(trackStart, 0f),
                        size = Size(trackLen, size.height),
                        cornerRadius = corner
                    )

                    // Active track (either from left edge or from center anchor)
                    val startX = if (centerAnchored) {
                        trackStart + trackLen * minOf(centerFraction, smoothFraction)
                    } else {
                        trackStart
                    }
                    val endX = if (centerAnchored) {
                        trackStart + trackLen * maxOf(centerFraction, smoothFraction)
                    } else {
                        trackStart + trackLen * smoothFraction
                    }
                    val activeW = (endX - startX).coerceAtLeast(0f)
                    if (activeW > 0.5f) {
                        drawRoundRect(
                            color = effectiveActive,
                            topLeft = Offset(startX, 0f),
                            size = Size(activeW, size.height),
                            cornerRadius = corner
                        )
                    }

                    // Center notch marker for bipolar sliders
                    if (centerAnchored) {
                        val cx = trackStart + trackLen * centerFraction
                        drawCircle(
                            color = Color.White.copy(alpha = 0.65f),
                            radius = size.height * 0.65f,
                            center = Offset(cx, size.height / 2f)
                        )
                    }
                }
        )

        // Expanding press/drag halo behind thumb
        Box(
            modifier = Modifier
                .size(thumbSize)
                .graphicsLayer {
                    translationX = thumbCenterX - thumbHalfPx
                    scaleX = haloScale
                    scaleY = haloScale
                    alpha = haloAlpha
                }
                .clip(CircleShape)
                .background(effectiveActive)
        )

        // Solid crisp thumb
        Box(
            modifier = Modifier
                .size(thumbSize)
                .graphicsLayer {
                    translationX = thumbCenterX - thumbHalfPx
                    scaleX = thumbScale
                    scaleY = thumbScale
                }
                .clip(CircleShape)
                .background(effectiveActive)
                .border(1.5.dp, Color(0xFF04080C).copy(alpha = 0.65f), CircleShape)
        )

        // Transparent accessible Material Slider handling touch, drag, keyboard & TalkBack
        Slider(
            value = value,
            onValueChange = { next ->
                if (playFeedback) feedback?.sliderTick()
                onValueChange(next)
            },
            valueRange = valueRange,
            enabled = enabled,
            onValueChangeFinished = onValueChangeFinished,
            interactionSource = interactionSource,
            colors = SliderDefaults.colors(
                thumbColor = Color.Transparent,
                activeTrackColor = Color.Transparent,
                inactiveTrackColor = Color.Transparent,
                disabledThumbColor = Color.Transparent,
                disabledActiveTrackColor = Color.Transparent,
                disabledInactiveTrackColor = Color.Transparent
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * Convenience helper for a smooth gliding pill indicator offset inside a row of equal-width tabs.
 */
@Composable
fun rememberGlidingTabOffset(selectedIndex: Int, tabWidth: Dp): Dp {
    val offset by animateDpAsState(
        targetValue = tabWidth * selectedIndex,
        animationSpec = GalaMotion.bouncyDpSpring(),
        label = "glidingTabOffset"
    )
    return offset
}

private fun lerpColor(start: Color, stop: Color, fraction: Float): Color {
    val f = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (stop.red - start.red) * f,
        green = start.green + (stop.green - start.green) * f,
        blue = start.blue + (stop.blue - start.blue) * f,
        alpha = start.alpha + (stop.alpha - start.alpha) * f
    )
}
