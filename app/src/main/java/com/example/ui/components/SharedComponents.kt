package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.local.TrackEntity
import com.example.model.TrackUtils
import com.example.model.VisualizerFrame
import com.example.online.ResolvedAudioStream
import com.example.ui.theme.LocalGalaAtmosphere
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.activeOutline
import com.example.ui.theme.FrostedGlassBackdropLayer
import com.example.ui.theme.crystalGlassChrome
import com.example.ui.theme.crystalGlassRim
import com.example.ui.theme.crystalGlassRow
import com.example.ui.theme.trackBackground
import com.example.ui.theme.withGlassShadow

val LocalCustomAppLogo = compositionLocalOf<String?> { null }
val LocalCustomTrackArtwork = compositionLocalOf<Map<String, String>> { emptyMap() }

@Composable
fun TrackArtwork(
    albumId: Long,
    title: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    isCircle: Boolean = false,
    ringColor: Color? = null,
    fingerprint: String? = null
) {
    val atm = LocalGalaAtmosphere.current
    val customArtMap = LocalCustomTrackArtwork.current
    val customPath = fingerprint?.let { customArtMap[it] }?.takeIf { it.isNotBlank() }
    val model: Any? = remember(customPath, albumId) {
        when {
            customPath != null -> java.io.File(customPath)
            albumId > 0L -> Uri.parse("content://media/external/audio/albumart/$albumId")
            else -> null
        }
    }
    val shape = if (isCircle) CircleShape else RoundedCornerShape(cornerRadius)
    val borderStroke = when {
        ringColor != null -> BorderStroke(1.5.dp, ringColor)
        else -> BorderStroke(0.7.dp, atm.hairline)
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(atm.surfaceElevated, atm.surfaceCard)
                )
            )
            .border(borderStroke, shape),
        contentAlignment = Alignment.Center
    ) {
        StudioThemeArtworkPlaceholder(title = title)
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = "Artwork for $title",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun StudioThemeArtworkPlaceholder(title: String) {
    val atm = LocalGalaAtmosphere.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        atm.backgroundTop,
                        atm.surfaceCard,
                        atm.backgroundBase
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = "No artwork for $title",
            tint = atm.primary.copy(alpha = 0.85f),
            modifier = Modifier.fillMaxSize(0.46f)
        )
    }
}

@Composable
fun FormatBadgePill(
    text: String,
    highlight: Boolean = false,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = if (highlight) atm.primary.copy(alpha = 0.16f) else atm.surfaceElevated,
        border = BorderStroke(0.5.dp, if (highlight) atm.activeOutline(atm.primary.copy(alpha = 0.45f)) else atm.hairline)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlight) atm.primary else atm.textSecondary,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            maxLines = 1
        )
    }
}

@Composable
fun TrackRowItem(
    track: TrackEntity,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val glassTokens = LocalGlassTokens.current
    val titleColor by animateColorAsState(
        if (isCurrent) glassTokens.accentCyan else glassTokens.textPrimary,
        label = "trackTitle"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isCurrent) {
                    Modifier.crystalGlassRow(glassTokens, RoundedCornerShape(14.dp), isActive = true)
                } else {
                    Modifier.clip(RoundedCornerShape(12.dp))
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("track_row_${track.fingerprint.take(6)}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(42.dp), contentAlignment = Alignment.Center) {
            TrackArtwork(
                albumId = track.albumId,
                title = track.title,
                cornerRadius = 9.dp,
                fingerprint = track.fingerprint,
                modifier = Modifier.fillMaxSize()
            )
            if (isCurrent && isPlaying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color.Black.copy(alpha = 0.50f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Currently playing",
                        tint = atm.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = atm.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (track.isFavorite) {
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = "Favorited",
                tint = atm.secondary,
                modifier = Modifier
                    .padding(end = 2.dp)
                    .size(16.dp)
            )
        }

        IconButton(
            onClick = onMoreClick,
            modifier = Modifier.testTag("track_more_${track.fingerprint.take(6)}")
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Track options for ${track.title}",
                tint = atm.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun rememberSwipeToChangeModifier(
    enabled: Boolean,
    onSwipeNext: () -> Unit,
    onSwipePrevious: () -> Unit,
    travelDistanceDp: Dp = 260.dp,
    thresholdDp: Dp = 74.dp,
    maxTiltDegrees: Float = 14f
): Modifier {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val currentOnNext by rememberUpdatedState(onSwipeNext)
    val currentOnPrev by rememberUpdatedState(onSwipePrevious)

    val offsetX = remember { Animatable(0f) }
    val tiltZ = remember { Animatable(0f) }
    val tiltY = remember { Animatable(0f) }

    if (!enabled) return Modifier

    val travelPx = with(density) { travelDistanceDp.toPx() }
    val thresholdPx = with(density) { thresholdDp.toPx() }

    return Modifier
        .pointerInput(enabled) {
            detectHorizontalDragGestures(
                onDragStart = {
                    scope.launch {
                        offsetX.stop()
                        tiltZ.stop()
                        tiltY.stop()
                    }
                },
                onHorizontalDrag = { change, dragAmount ->
                    change.consume()
                    scope.launch {
                        val raw = offsetX.value + dragAmount
                        val damped = if (abs(raw) <= travelPx * 0.7f) raw
                        else {
                            val sign = if (raw >= 0f) 1f else -1f
                            sign * (travelPx * 0.7f + (abs(raw) - travelPx * 0.7f) * 0.4f)
                        }
                        offsetX.snapTo(damped)
                        val frac = (damped / (travelPx * 0.75f)).coerceIn(-1.2f, 1.2f)
                        tiltZ.snapTo(frac * maxTiltDegrees)
                        tiltY.snapTo(frac * (maxTiltDegrees * 0.65f))
                    }
                },
                onDragEnd = {
                    scope.launch {
                        val dx = offsetX.value
                        when {
                            dx <= -thresholdPx -> {
                                // Left swipe -> next song (fluid tilt exit, enter from right, spring center)
                                launch {
                                    offsetX.animateTo(
                                        targetValue = -travelPx,
                                        animationSpec = tween(145, easing = FastOutLinearInEasing)
                                    )
                                }
                                launch {
                                    tiltZ.animateTo(-maxTiltDegrees * 1.35f, tween(145, easing = FastOutLinearInEasing))
                                }
                                tiltY.animateTo(-maxTiltDegrees * 0.85f, tween(145, easing = FastOutLinearInEasing))
                                currentOnNext()
                                offsetX.snapTo(travelPx * 0.72f)
                                tiltZ.snapTo(maxTiltDegrees * 0.9f)
                                tiltY.snapTo(maxTiltDegrees * 0.55f)
                                val springSpec = spring<Float>(dampingRatio = 0.70f, stiffness = Spring.StiffnessMediumLow)
                                launch { offsetX.animateTo(0f, springSpec) }
                                launch { tiltZ.animateTo(0f, springSpec) }
                                tiltY.animateTo(0f, springSpec)
                            }
                            dx >= thresholdPx -> {
                                // Right swipe -> previous song (fluid tilt exit, enter from left, spring center)
                                launch {
                                    offsetX.animateTo(
                                        targetValue = travelPx,
                                        animationSpec = tween(145, easing = FastOutLinearInEasing)
                                    )
                                }
                                launch {
                                    tiltZ.animateTo(maxTiltDegrees * 1.35f, tween(145, easing = FastOutLinearInEasing))
                                }
                                tiltY.animateTo(maxTiltDegrees * 0.85f, tween(145, easing = FastOutLinearInEasing))
                                currentOnPrev()
                                offsetX.snapTo(-travelPx * 0.72f)
                                tiltZ.snapTo(-maxTiltDegrees * 0.9f)
                                tiltY.snapTo(-maxTiltDegrees * 0.55f)
                                val springSpec = spring<Float>(dampingRatio = 0.70f, stiffness = Spring.StiffnessMediumLow)
                                launch { offsetX.animateTo(0f, springSpec) }
                                launch { tiltZ.animateTo(0f, springSpec) }
                                tiltY.animateTo(0f, springSpec)
                            }
                            else -> {
                                val springSpec = spring<Float>(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
                                launch { offsetX.animateTo(0f, springSpec) }
                                launch { tiltZ.animateTo(0f, springSpec) }
                                tiltY.animateTo(0f, springSpec)
                            }
                        }
                    }
                },
                onDragCancel = {
                    scope.launch {
                        val springSpec = spring<Float>(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium)
                        launch { offsetX.animateTo(0f, springSpec) }
                        launch { tiltZ.animateTo(0f, springSpec) }
                        tiltY.animateTo(0f, springSpec)
                    }
                }
            )
        }
        .graphicsLayer {
            val dx = offsetX.value
            val frac = (abs(dx) / travelPx).coerceIn(0f, 1f)
            translationX = dx
            rotationZ = tiltZ.value
            rotationY = tiltY.value
            cameraDistance = 14f * density.density
            alpha = (1f - frac * 0.32f).coerceIn(0.68f, 1f)
            val s = 1f - frac * 0.045f
            scaleX = s
            scaleY = s
        }
}

@Composable
fun FloatingMiniPlayer(
    track: TrackEntity,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    visualizerFrame: VisualizerFrame,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    swipeToChangeEnabled: Boolean = true,
    onSkipPrevious: () -> Unit = {}
) {
    val atm = LocalGalaAtmosphere.current
    val glassTokens = LocalGlassTokens.current
    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val pulseScale by animateFloatAsState(
        targetValue = if (isPlaying) 1f + visualizerFrame.beatPulse * 0.03f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "miniPulse"
    )
    val swipeTiltModifier = rememberSwipeToChangeModifier(
        enabled = swipeToChangeEnabled,
        onSwipeNext = onSkipNext,
        onSwipePrevious = onSkipPrevious,
        travelDistanceDp = 260.dp,
        thresholdDp = 70.dp,
        maxTiltDegrees = 10f
    )

    val swipeUpExpandModifier = Modifier.pointerInput(onExpand) {
        var dragY = 0f
        detectVerticalDragGestures(
            onDragStart = { dragY = 0f },
            onDragEnd = {
                if (dragY < -44f) onExpand()
                dragY = 0f
            },
            onVerticalDrag = { _, dragAmount ->
                dragY += dragAmount
            }
        )
    }

    val miniShape = RoundedCornerShape(24.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(swipeTiltModifier)
            .then(swipeUpExpandModifier)
            .graphicsLayer {
                scaleX = pulseScale
                scaleY = pulseScale
            }
            .crystalGlassRim(
                tokens = glassTokens,
                shape = miniShape,
                isActive = isPlaying,
                elevation = 10.dp
            )
            .clickable(onClick = onExpand)
            .testTag("mini_player_bar")
    ) {
        FrostedGlassBackdropLayer(
            tokens = glassTokens,
            shape = miniShape,
            tintFill = glassTokens.dockFill.copy(
                alpha = maxOf(glassTokens.dockFill.alpha, if (glassTokens.effectiveBlurEnabled) 0.76f else 0.90f)
            ),
            blurMultiplier = 1.25f,
            modifier = Modifier.matchParentSize()
        )
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(atm.glowPrimary.copy(alpha = 0.22f), Color.Transparent)
                        )
                    )
                    .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val themeRipple = LocalThemeRippleController.current
                TrackArtwork(
                    albumId = track.albumId,
                    title = track.title,
                    cornerRadius = 14.dp,
                    fingerprint = track.fingerprint,
                    modifier = Modifier
                        .size(48.dp)
                        .onGloballyPositioned { coords ->
                            val pos = coords.positionInRoot()
                            val sz = coords.size
                            themeRipple?.miniThumbCenter = androidx.compose.ui.geometry.Offset(
                                x = pos.x + sz.width / 2f,
                                y = pos.y + sz.height / 2f
                            )
                        }
                )
                Spacer(modifier = Modifier.width(12.dp))
                androidx.compose.animation.AnimatedContent(
                    targetState = track,
                    transitionSpec = {
                        (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(160)) +
                            androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(160)) { it / 4 }) togetherWith
                            (androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)) +
                                androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(120)) { -it / 4 })
                    },
                    contentKey = { it.fingerprint },
                    modifier = Modifier.weight(1f),
                    label = "miniTrackInfo"
                ) { t ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = t.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = atm.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = t.artist,
                                style = MaterialTheme.typography.bodyMedium,
                                color = atm.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (t.bpm != null) {
                                Text(
                                    text = "· ${t.bpm} BPM",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = atm.primary
                                )
                            }
                        }
                    }
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (track.isFavorite) "Remove favorite" else "Favorite",
                        tint = if (track.isFavorite) atm.secondary else atm.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onPlayPause,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(atm.primary.copy(alpha = 0.2f))
                        .testTag("mini_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = atm.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                IconButton(
                    onClick = onSkipNext,
                    modifier = Modifier.testTag("mini_next_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next track",
                        tint = atm.textPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = glassTokens.accentCyan,
                trackColor = Color.White.copy(alpha = 0.12f)
            )
        }
    }
}

@Composable
fun EmptyLibraryHero(
    isScanning: Boolean,
    onImportFiles: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        NoMediaLoopVideo(
            height = 230.dp,
            cornerRadius = 24.dp
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "Your real music lives here",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = atm.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (isScanning) {
                "Spinning vinyl & scanning your device for audio files…"
            } else {
                "Pull down to scan your device storage, or pick audio files (FLAC, MP3, WAV, OPUS, M4A, OGG & more) to unlock BPM sorting, smart mixes, lyrics, and live visualizers."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = atm.textSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(22.dp))
        Button(
            onClick = onImportFiles,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("import_audio_files_button"),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = atm.primary,
                contentColor = Color(0xFF04080C)
            )
        ) {
            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Text("Pick Audio Files", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun GalaMusicSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit = {},
    placeholder: String = "Type to search",
    tagPrefix: String = "library",
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val glassTokens = LocalGlassTokens.current
    val searchShape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .crystalGlassRim(
                tokens = glassTokens,
                shape = searchShape,
                elevation = 2.dp
            )
            .background(
                glassTokens.searchFill.copy(alpha = maxOf(glassTokens.searchFill.alpha, 0.52f)),
                searchShape
            )
            .background(glassTokens.sheenBrush(), searchShape)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium.withGlassShadow(glassTokens),
                    color = glassTokens.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = glassTokens.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.testTag("${tagPrefix}_search_clear")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = glassTokens.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            },
            singleLine = true,
            shape = searchShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent,
                focusedTextColor = glassTokens.textPrimary,
                unfocusedTextColor = glassTokens.textPrimary,
                cursorColor = glassTokens.accentCyan
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() }),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("${tagPrefix}_search_input")
        )
    }
}

@Composable
fun OnlineMiniPlayerBar(
    stream: ResolvedAudioStream,
    isPlaying: Boolean,
    isBuffering: Boolean,
    positionMs: Long,
    durationMs: Long,
    onExpand: () -> Unit = {},
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit = {},
    onClose: () -> Unit,
    isResolvingNext: Boolean = false,
    swipeToChangeEnabled: Boolean = true,
    onSkipPrevious: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    val glassTokens = LocalGlassTokens.current
    val resolvedDurationMs = durationMs.coerceAtLeast(stream.durationSeconds * 1000L)
    val progress = if (resolvedDurationMs > 0L) {
        (positionMs.toFloat() / resolvedDurationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val swipeTiltModifier = rememberSwipeToChangeModifier(
        enabled = swipeToChangeEnabled && !isResolvingNext,
        onSwipeNext = onSkipNext,
        onSwipePrevious = onSkipPrevious,
        travelDistanceDp = 260.dp,
        thresholdDp = 64.dp,
        maxTiltDegrees = 9f
    )
    val swipeUpExpandModifier = Modifier.pointerInput(onExpand) {
        var dragY = 0f
        detectVerticalDragGestures(
            onDragStart = { dragY = 0f },
            onDragEnd = {
                if (dragY < -44f) onExpand()
                dragY = 0f
            },
            onVerticalDrag = { _, dragAmount ->
                dragY += dragAmount
            }
        )
    }

    val onlineMiniShape = RoundedCornerShape(24.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(swipeTiltModifier)
            .then(swipeUpExpandModifier)
            .crystalGlassRim(
                tokens = glassTokens,
                shape = onlineMiniShape,
                isActive = true,
                elevation = 10.dp
            )
            .clickable(onClick = onExpand)
            .testTag("online_mini_player_bar")
    ) {
        FrostedGlassBackdropLayer(
            tokens = glassTokens,
            shape = onlineMiniShape,
            tintFill = glassTokens.dockFill.copy(
                alpha = maxOf(glassTokens.dockFill.alpha, if (glassTokens.effectiveBlurEnabled) 0.76f else 0.90f)
            ),
            blurMultiplier = 1.25f,
            modifier = Modifier.matchParentSize()
        )
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(atm.glowPrimary.copy(alpha = 0.24f), Color.Transparent)
                        )
                    )
                    .padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(atm.surfaceCard),
                    contentAlignment = Alignment.Center
                ) {
                    if (stream.thumbnailUrl.isNotBlank()) {
                        AsyncImage(
                            model = stream.thumbnailUrl,
                            contentDescription = "Artwork for ${stream.title}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = atm.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                androidx.compose.animation.AnimatedContent(
                    targetState = stream,
                    transitionSpec = {
                        (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(160)) +
                            androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(160)) { it / 4 }) togetherWith
                            (androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)) +
                                androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(120)) { -it / 4 })
                    },
                    contentKey = { "${it.sourcePageUrl}|${it.title}" },
                    modifier = Modifier.weight(1f),
                    label = "onlineMiniInfo"
                ) { s ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = s.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = atm.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${s.artist} · ${s.providerLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = atm.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onPlayPause,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(atm.primary.copy(alpha = 0.2f))
                        .testTag("online_mini_play_pause")
                ) {
                    if (isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = atm.primary
                        )
                    } else {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = atm.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onSkipNext,
                    enabled = !isResolvingNext,
                    modifier = Modifier.testTag("online_mini_skip_next")
                ) {
                    if (isResolvingNext) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = atm.primary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next song",
                            tint = atm.textPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("online_mini_close")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Stop online stream",
                        tint = atm.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = atm.primary,
                trackColor = atm.trackBackground.copy(alpha = 0.5f)
            )
        }
    }
}

