package com.example.ui.components

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.ui.graphics.TransformOrigin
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
 * Shared cubic-bezier motion system for Gala Player.
 *
 * Every app switch, tab change, mode toggle, overlay push/pop, sheet expansion,
 * and indicator glide derives from tuned cubic-bezier curves so acceleration and
 * deceleration feel unified, organic, and silky smooth at 60/120 Hz.
 */
object GalaMotion {
    // Duration tokens (ms)
    const val NAV_ENTER_MS = 320
    const val NAV_EXIT_MS = 230
    const val OVERLAY_ENTER_MS = 360
    const val OVERLAY_EXIT_MS = 250
    const val SHEET_ENTER_MS = 400
    const val SHEET_EXIT_MS = 280
    const val MODE_SWAP_ENTER_MS = 300
    const val MODE_SWAP_EXIT_MS = 210
    const val SUBVIEW_ENTER_MS = 300
    const val SUBVIEW_EXIT_MS = 220
    const val MINI_ENTER_MS = 280
    const val MINI_EXIT_MS = 200
    const val PANEL_ENTER_MS = 220
    const val PANEL_EXIT_MS = 160
    const val INDICATOR_MS = 320

    // Named cubic-bezier control-point tuples (x1, y1, x2, y2)
    val FLUID_EASE_POINTS = floatArrayOf(0.22f, 1.0f, 0.36f, 1.0f)
    val SHARED_AXIS_POINTS = floatArrayOf(0.18f, 0.88f, 0.24f, 1.0f)
    val EMPHASIZED_DECEL_POINTS = floatArrayOf(0.05f, 0.70f, 0.10f, 1.0f)
    val EMPHASIZED_ACCEL_POINTS = floatArrayOf(0.30f, 0.0f, 0.80f, 0.15f)
    val STANDARD_CUBIC_POINTS = floatArrayOf(0.20f, 0.0f, 0.0f, 1.0f)
    val TACTILE_POP_POINTS = floatArrayOf(0.34f, 1.24f, 0.64f, 1.0f)

    /** Exponential-out cubic curve: instant response, velvety zero-overshoot settle. */
    val FluidEase: Easing = CubicBezierEasing(
        FLUID_EASE_POINTS[0], FLUID_EASE_POINTS[1], FLUID_EASE_POINTS[2], FLUID_EASE_POINTS[3]
    )

    /** Balanced shared-axis cubic curve engineered for horizontal/vertical app switches. */
    val SharedAxisCubic: Easing = CubicBezierEasing(
        SHARED_AXIS_POINTS[0], SHARED_AXIS_POINTS[1], SHARED_AXIS_POINTS[2], SHARED_AXIS_POINTS[3]
    )

    /** Material 3 emphasized decelerate cubic curve for incoming sheets and overlays. */
    val EmphasizedDecel: Easing = CubicBezierEasing(
        EMPHASIZED_DECEL_POINTS[0], EMPHASIZED_DECEL_POINTS[1], EMPHASIZED_DECEL_POINTS[2], EMPHASIZED_DECEL_POINTS[3]
    )

    /** Crisp asymmetric accelerate cubic curve for outgoing dismissals. */
    val EmphasizedAccel: Easing = CubicBezierEasing(
        EMPHASIZED_ACCEL_POINTS[0], EMPHASIZED_ACCEL_POINTS[1], EMPHASIZED_ACCEL_POINTS[2], EMPHASIZED_ACCEL_POINTS[3]
    )

    /** Symmetrical fluid cubic curve for crossfades, color shifts, and in-place morphs. */
    val StandardCubic: Easing = CubicBezierEasing(
        STANDARD_CUBIC_POINTS[0], STANDARD_CUBIC_POINTS[1], STANDARD_CUBIC_POINTS[2], STANDARD_CUBIC_POINTS[3]
    )

    /** Gentle tactile overshoot cubic curve reserved for small indicators/pills/icons. */
    val TactilePopCubic: Easing = CubicBezierEasing(
        TACTILE_POP_POINTS[0], TACTILE_POP_POINTS[1], TACTILE_POP_POINTS[2], TACTILE_POP_POINTS[3]
    )

    // Typed cubic-bezier FiniteAnimationSpec helpers
    fun cubicFloatSpec(
        durationMs: Int = NAV_ENTER_MS,
        easing: Easing = FluidEase
    ): TweenSpec<Float> = tween(durationMillis = durationMs, easing = easing)

    fun cubicDpSpec(
        durationMs: Int = INDICATOR_MS,
        easing: Easing = FluidEase
    ): TweenSpec<Dp> = tween(durationMillis = durationMs, easing = easing)

    fun cubicOffsetSpec(
        durationMs: Int = NAV_ENTER_MS,
        easing: Easing = SharedAxisCubic
    ): TweenSpec<IntOffset> = tween(durationMillis = durationMs, easing = easing)

    fun cubicIntSizeSpec(
        durationMs: Int = NAV_ENTER_MS,
        easing: Easing = FluidEase
    ): TweenSpec<IntSize> = tween(durationMillis = durationMs, easing = easing)

    // Legacy spring helpers retained for physics-driven gesture settle (sliders/switches/drags)
    fun floatSpring() = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    fun bouncyFloatSpring() = spring<Float>(
        dampingRatio = 0.62f,
        stiffness = Spring.StiffnessMedium
    )

    fun dpSpring() = spring<Dp>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    fun bouncyDpSpring() = spring<Dp>(
        dampingRatio = 0.68f,
        stiffness = 380f
    )

    fun intSizeSpring() = spring<IntSize>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    fun intOffsetSpring() = cubicOffsetSpec(durationMs = OVERLAY_ENTER_MS, easing = EmphasizedDecel)

    fun bouncyIntOffsetSpring() = cubicOffsetSpec(durationMs = NAV_ENTER_MS, easing = SharedAxisCubic)

    /**
     * Fluid cubic-bezier directional slide + subtle depth scale + synchronized crossfade
     * for bottom-navigation and top-level tab switching.
     */
    fun directionalTabTransition(forward: Boolean): ContentTransform {
        val dir = if (forward) 1 else -1
        val enter = slideInHorizontally(
            animationSpec = cubicOffsetSpec(durationMs = NAV_ENTER_MS, easing = SharedAxisCubic),
            initialOffsetX = { fullWidth -> (fullWidth * 0.16f * dir).toInt() }
        ) + scaleIn(
            initialScale = 0.976f,
            transformOrigin = TransformOrigin(0.5f, 0.5f),
            animationSpec = cubicFloatSpec(durationMs = NAV_ENTER_MS, easing = FluidEase)
        ) + fadeIn(
            animationSpec = cubicFloatSpec(durationMs = 240, easing = EmphasizedDecel)
        )
        val exit = slideOutHorizontally(
            animationSpec = cubicOffsetSpec(durationMs = NAV_EXIT_MS, easing = StandardCubic),
            targetOffsetX = { fullWidth -> -(fullWidth * 0.10f * dir).toInt() }
        ) + scaleOut(
            targetScale = 0.986f,
            transformOrigin = TransformOrigin(0.5f, 0.5f),
            animationSpec = cubicFloatSpec(durationMs = NAV_EXIT_MS, easing = StandardCubic)
        ) + fadeOut(
            animationSpec = cubicFloatSpec(durationMs = 155, easing = EmphasizedAccel)
        )
        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false)
        )
    }

    /**
     * Smooth nested drill-in / drill-out transition for folders, playlists, search, and video subviews.
     */
    fun subviewSlideTransition(forward: Boolean): ContentTransform {
        val dir = if (forward) 1 else -1
        val enter = slideInHorizontally(
            animationSpec = cubicOffsetSpec(durationMs = SUBVIEW_ENTER_MS, easing = EmphasizedDecel),
            initialOffsetX = { fullWidth -> (fullWidth * (if (forward) 0.22f else -0.14f)).toInt() }
        ) + scaleIn(
            initialScale = if (forward) 0.97f else 0.985f,
            animationSpec = cubicFloatSpec(durationMs = SUBVIEW_ENTER_MS, easing = FluidEase)
        ) + fadeIn(
            animationSpec = cubicFloatSpec(durationMs = 220, easing = EmphasizedDecel)
        )
        val exit = slideOutHorizontally(
            animationSpec = cubicOffsetSpec(durationMs = SUBVIEW_EXIT_MS, easing = EmphasizedAccel),
            targetOffsetX = { fullWidth -> (fullWidth * (if (forward) -0.10f else 0.18f)).toInt() }
        ) + scaleOut(
            targetScale = 0.982f,
            animationSpec = cubicFloatSpec(durationMs = SUBVIEW_EXIT_MS, easing = StandardCubic)
        ) + fadeOut(
            animationSpec = cubicFloatSpec(durationMs = 150, easing = EmphasizedAccel)
        )
        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false)
        )
    }

    /**
     * Silky Online <-> Offline home mode swap: subtle opposite-direction vertical glide + depth morph.
     */
    fun modeSwitchTransition(toOnline: Boolean): ContentTransform {
        val dir = if (toOnline) 1 else -1
        val enter = slideInVertically(
            animationSpec = cubicOffsetSpec(durationMs = MODE_SWAP_ENTER_MS, easing = FluidEase),
            initialOffsetY = { fullHeight -> (fullHeight * 0.035f * dir).toInt() }
        ) + scaleIn(
            initialScale = 0.985f,
            animationSpec = cubicFloatSpec(durationMs = MODE_SWAP_ENTER_MS, easing = FluidEase)
        ) + fadeIn(
            animationSpec = cubicFloatSpec(durationMs = 240, easing = EmphasizedDecel)
        )
        val exit = slideOutVertically(
            animationSpec = cubicOffsetSpec(durationMs = MODE_SWAP_EXIT_MS, easing = StandardCubic),
            targetOffsetY = { fullHeight -> -(fullHeight * 0.025f * dir).toInt() }
        ) + scaleOut(
            targetScale = 0.99f,
            animationSpec = cubicFloatSpec(durationMs = MODE_SWAP_EXIT_MS, easing = StandardCubic)
        ) + fadeOut(
            animationSpec = cubicFloatSpec(durationMs = 150, easing = EmphasizedAccel)
        )
        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false)
        )
    }

    /**
     * Fixed-slot transition for switching between Online Mini Player, Local Mini Player, and Hidden
     * without ever stacking both bars vertically.
     */
    fun miniPlayerTransition(toOnline: Boolean): ContentTransform {
        val dir = if (toOnline) 1 else -1
        val enter = slideInVertically(
            animationSpec = cubicOffsetSpec(durationMs = MINI_ENTER_MS, easing = FluidEase),
            initialOffsetY = { h -> (h * 0.45f * dir).toInt() }
        ) + scaleIn(
            initialScale = 0.97f,
            animationSpec = cubicFloatSpec(durationMs = MINI_ENTER_MS, easing = FluidEase)
        ) + fadeIn(
            animationSpec = cubicFloatSpec(durationMs = 210, easing = EmphasizedDecel)
        )
        val exit = slideOutVertically(
            animationSpec = cubicOffsetSpec(durationMs = MINI_EXIT_MS, easing = EmphasizedAccel),
            targetOffsetY = { h -> -(h * 0.30f * dir).toInt() }
        ) + scaleOut(
            targetScale = 0.975f,
            animationSpec = cubicFloatSpec(durationMs = MINI_EXIT_MS, easing = StandardCubic)
        ) + fadeOut(
            animationSpec = cubicFloatSpec(durationMs = 140, easing = EmphasizedAccel)
        )
        return ContentTransform(
            targetContentEnter = enter,
            initialContentExit = exit,
            sizeTransform = SizeTransform(clip = false)
        )
    }

    /** Hierarchical push-in overlay (Studio, Glass Studio, Fonts, Equalizer). */
    fun overlaySlideIn(): EnterTransition =
        slideInHorizontally(
            animationSpec = cubicOffsetSpec(durationMs = OVERLAY_ENTER_MS, easing = EmphasizedDecel),
            initialOffsetX = { (it * 0.92f).toInt() }
        ) + fadeIn(
            animationSpec = cubicFloatSpec(durationMs = 240, easing = EmphasizedDecel)
        )

    /** Hierarchical pop-out overlay (Studio, Glass Studio, Fonts, Equalizer). */
    fun overlaySlideOut(): ExitTransition =
        slideOutHorizontally(
            animationSpec = cubicOffsetSpec(durationMs = OVERLAY_EXIT_MS, easing = EmphasizedAccel),
            targetOffsetX = { (it * 0.92f).toInt() }
        ) + fadeOut(
            animationSpec = cubicFloatSpec(durationMs = 180, easing = EmphasizedAccel)
        )

    /** Bottom-to-top silky cubic-bezier sheet reveal (Now Playing, Full Queue). */
    fun sheetExpandEnter(): EnterTransition =
        slideInVertically(
            animationSpec = cubicOffsetSpec(durationMs = SHEET_ENTER_MS, easing = EmphasizedDecel),
            initialOffsetY = { it }
        ) + scaleIn(
            initialScale = 0.955f,
            transformOrigin = TransformOrigin(0.5f, 0.72f),
            animationSpec = cubicFloatSpec(durationMs = SHEET_ENTER_MS, easing = FluidEase)
        ) + fadeIn(
            animationSpec = cubicFloatSpec(durationMs = 260, easing = EmphasizedDecel)
        )

    /** Top-to-bottom crisp cubic-bezier sheet dismiss (Now Playing, Full Queue). */
    fun sheetExpandExit(): ExitTransition =
        slideOutVertically(
            animationSpec = cubicOffsetSpec(durationMs = SHEET_EXIT_MS, easing = EmphasizedAccel),
            targetOffsetY = { it }
        ) + scaleOut(
            targetScale = 0.965f,
            transformOrigin = TransformOrigin(0.5f, 0.72f),
            animationSpec = cubicFloatSpec(durationMs = SHEET_EXIT_MS, easing = StandardCubic)
        ) + fadeOut(
            animationSpec = cubicFloatSpec(durationMs = 190, easing = EmphasizedAccel)
        )

    /** Cinema reveal/dismiss for fullscreen Video Player Viewer. */
    fun viewerFadeEnter(): EnterTransition =
        fadeIn(animationSpec = cubicFloatSpec(durationMs = 260, easing = EmphasizedDecel)) +
            scaleIn(
                initialScale = 0.96f,
                animationSpec = cubicFloatSpec(durationMs = 300, easing = FluidEase)
            )

    fun viewerFadeExit(): ExitTransition =
        fadeOut(animationSpec = cubicFloatSpec(durationMs = 200, easing = EmphasizedAccel)) +
            scaleOut(
                targetScale = 0.97f,
                animationSpec = cubicFloatSpec(durationMs = 200, easing = StandardCubic)
            )

    /** Soft panel / controls fade with subtle vertical settle. */
    fun panelFadeEnter(): EnterTransition =
        fadeIn(animationSpec = cubicFloatSpec(durationMs = PANEL_ENTER_MS, easing = EmphasizedDecel))

    fun panelFadeExit(): ExitTransition =
        fadeOut(animationSpec = cubicFloatSpec(durationMs = PANEL_EXIT_MS, easing = EmphasizedAccel))

    /** Dock chrome slide+fade when entering/exiting fullscreen browser or video viewer. */
    fun dockShowEnter(): EnterTransition =
        slideInVertically(
            animationSpec = cubicOffsetSpec(durationMs = 280, easing = FluidEase),
            initialOffsetY = { it / 2 }
        ) + fadeIn(cubicFloatSpec(durationMs = 220, easing = EmphasizedDecel))

    fun dockHideExit(): ExitTransition =
        slideOutVertically(
            animationSpec = cubicOffsetSpec(durationMs = 200, easing = EmphasizedAccel),
            targetOffsetY = { it / 2 }
        ) + fadeOut(cubicFloatSpec(durationMs = 150, easing = EmphasizedAccel))

    /** Smooth expandable vertical section (quick search bar, inline panels). */
    fun sectionExpandEnter(): EnterTransition =
        expandVertically(animationSpec = cubicIntSizeSpec(durationMs = 260, easing = FluidEase)) +
            fadeIn(animationSpec = cubicFloatSpec(durationMs = 200, easing = EmphasizedDecel))

    fun sectionShrinkExit(): ExitTransition =
        shrinkVertically(animationSpec = cubicIntSizeSpec(durationMs = 200, easing = EmphasizedAccel)) +
            fadeOut(animationSpec = cubicFloatSpec(durationMs = 140, easing = EmphasizedAccel))

    /** Pure-Kotlin cubic-bezier evaluator (`x1, x2` in `[0, 1]`) for math verification and custom shaders. */
    fun evaluateCubicBezier(x1: Float, y1: Float, x2: Float, y2: Float, fraction: Float): Float {
        val x = fraction.coerceIn(0f, 1f)
        if (x <= 0f) return 0f
        if (x >= 1f) return 1f
        // Binary search parameter t where B_x(t) == x (monotonic for x1, x2 in [0, 1])
        var lo = 0f
        var hi = 1f
        repeat(16) {
            val mid = (lo + hi) * 0.5f
            val bx = sampleBezier(x1, x2, mid)
            if (bx < x) lo = mid else hi = mid
        }
        val t = (lo + hi) * 0.5f
        return sampleBezier(y1, y2, t)
    }

    private fun sampleBezier(p1: Float, p2: Float, t: Float): Float {
        val inv = 1f - t
        return 3f * inv * inv * t * p1 + 3f * inv * t * t * p2 + t * t * t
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
        animationSpec = GalaMotion.cubicFloatSpec(durationMs = 240, easing = GalaMotion.FluidEase),
        label = "galaSwitchFraction"
    )
    val thumbScale by animateFloatAsState(
        targetValue = if (isPressed) 1.14f else 1f,
        animationSpec = GalaMotion.cubicFloatSpec(durationMs = 180, easing = GalaMotion.TactilePopCubic),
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
        animationSpec = GalaMotion.cubicDpSpec(durationMs = GalaMotion.INDICATOR_MS, easing = GalaMotion.FluidEase),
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
