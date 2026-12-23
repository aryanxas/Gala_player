package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalGalaAtmosphere
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Retractable floating auto-scroll controller with a compact finger icon bubble
 * and an expandable vertical speed slider tailored for effortless page & manga reading.
 */
@Composable
fun BrowserAutoScrollOverlay(
    isPlaying: Boolean,
    speed: Float,
    minSpeed: Float = 0.5f,
    maxSpeed: Float = 8.0f,
    onSpeedChange: (Float) -> Unit,
    onTogglePlaying: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalGalaAtmosphere.current
    var isExpanded by remember { mutableStateOf(false) }
    var verticalOffsetPx by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier
            .offset { IntOffset(0, verticalOffsetPx.roundToInt()) }
            .padding(end = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Expandable vertical speed slider & playback controls
        AnimatedVisibility(
            visible = isExpanded,
            enter = scaleIn(
                initialScale = 0.85f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium)
            ) + fadeIn(),
            exit = scaleOut(targetScale = 0.85f) + fadeOut()
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = Color(0xEE10141A),
                border = BorderStroke(1.dp, atm.primary.copy(alpha = 0.45f)),
                shadowElevation = 10.dp,
                modifier = Modifier.testTag("auto_scroll_panel")
            ) {
                Column(
                    modifier = Modifier
                        .width(52.dp)
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("auto_scroll_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Turn off auto scroll",
                            tint = atm.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Text(
                        text = String.format(Locale.US, "%.1fx", speed),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = atm.primary
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    // Vertical speed slider (slow at bottom -> fast at top)
                    VerticalSpeedSlider(
                        value = speed,
                        min = minSpeed,
                        max = maxSpeed,
                        activeColor = atm.primary,
                        trackColor = Color(0xFF2B323C),
                        onValueChange = onSpeedChange,
                        modifier = Modifier
                            .width(48.dp)
                            .height(148.dp)
                            .testTag("auto_scroll_vertical_slider")
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = if (isPlaying) "ON" else "HOLD",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        color = if (isPlaying) atm.primary else atm.textTertiary
                    )

                    IconButton(
                        onClick = onTogglePlaying,
                        modifier = Modifier.testTag("auto_scroll_play_pause_btn")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause auto scroll" else "Resume auto scroll",
                            tint = if (isPlaying) atm.primary else atm.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // Compact retractable finger circle (tap to expand/retract, drag vertically to reposition)
        Surface(
            shape = CircleShape,
            color = if (isPlaying) Color(0xEE101A21) else Color(0xEE14171D),
            border = BorderStroke(
                width = if (isPlaying) 1.6.dp else 1.dp,
                color = if (isPlaying) atm.primary else atm.hairline
            ),
            shadowElevation = 8.dp,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        verticalOffsetPx = (verticalOffsetPx + dragAmount.y).coerceIn(-650f, 650f)
                    }
                }
                .clickable { isExpanded = !isExpanded }
                .testTag("auto_scroll_toggle_circle")
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                if (isPlaying) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(atm.primary.copy(alpha = 0.16f))
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.TouchApp,
                    contentDescription = if (isExpanded) "Collapse auto scroll controls" else "Expand auto scroll controls",
                    tint = if (isPlaying) atm.primary else atm.textSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun VerticalSpeedSlider(
    value: Float,
    min: Float,
    max: Float,
    activeColor: Color,
    trackColor: Color,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var heightPx by remember { mutableFloatStateOf(1f) }
    val normalized = ((value - min) / (max - min)).coerceIn(0f, 1f)

    fun updateFromY(y: Float) {
        val paddingPx = 14f
        val usable = (heightPx - paddingPx * 2f).coerceAtLeast(1f)
        val clamped = (y - paddingPx).coerceIn(0f, usable)
        val fraction = 1f - (clamped / usable)
        val raw = min + fraction * (max - min)
        val snapped = (raw * 10f).roundToInt() / 10f
        onValueChange(snapped.coerceIn(min, max))
    }

    Box(
        modifier = modifier
            .onSizeChanged { size ->
                if (size.height > 0) heightPx = size.height.toFloat()
            }
            .pointerInput(min, max) {
                detectTapGestures { offset -> updateFromY(offset.y) }
            }
            .pointerInput(min, max) {
                detectVerticalDragGestures { change, _ ->
                    change.consume()
                    updateFromY(change.position.y)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .width(30.dp)
                .fillMaxHeight()
        ) {
            val centerX = size.width / 2f
            val pad = 14f
            val topY = pad
            val bottomY = (size.height - pad).coerceAtLeast(topY + 1f)
            val thumbY = bottomY - normalized * (bottomY - topY)

            drawLine(
                color = trackColor,
                start = Offset(centerX, topY),
                end = Offset(centerX, bottomY),
                strokeWidth = 6.dp.toPx(),
                cap = StrokeCap.Round
            )

            drawLine(
                color = activeColor,
                start = Offset(centerX, bottomY),
                end = Offset(centerX, thumbY),
                strokeWidth = 6.dp.toPx(),
                cap = StrokeCap.Round
            )

            drawCircle(
                color = activeColor.copy(alpha = 0.25f),
                radius = 12.dp.toPx(),
                center = Offset(centerX, thumbY)
            )

            drawCircle(
                color = activeColor,
                radius = 7.dp.toPx(),
                center = Offset(centerX, thumbY)
            )
            drawCircle(
                color = Color(0xFF0A0F14),
                radius = 2.5.dp.toPx(),
                center = Offset(centerX, thumbY)
            )
        }
    }
}
