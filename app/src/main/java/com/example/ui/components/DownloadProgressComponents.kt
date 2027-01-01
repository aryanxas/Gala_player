package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.example.share.DownloadTelemetryPolicy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.share.ShareDownloadTask
import com.example.share.ShareTaskStatus
import kotlin.math.roundToInt

/**
 * Top-bar animated download progress icon button:
 * - While downloading: draws an animated arc reflecting real progress + gently bobbing download arrow.
 * - When completed: shows a crisp green check dot indicator.
 * - Preserves full 48.dp touch target.
 */
@Composable
fun AnimatedDownloadProgressIconButton(
    isDownloading: Boolean,
    progress: Float,
    completedCount: Int = 0,
    accentColor: Color = Color(0xFFFFD21E),
    onClick: () -> Unit,
    testTag: String = "video_download_progress_btn",
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "dlIconAnim")
    val bobOffsetY by transition.animateFloat(
        initialValue = -2.2f,
        targetValue = 2.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(680, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dlArrowBob"
    )
    val spinAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dlRingSpin"
    )

    IconButton(
        onClick = onClick,
        modifier = modifier.testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(34.dp)) {
            if (isDownloading) {
                Canvas(modifier = Modifier.size(30.dp)) {
                    val strokePx = 2.6.dp.toPx()
                    val inset = strokePx / 2f
                    val arcSize = Size(size.width - strokePx, size.height - strokePx)
                    // Subtle background ring
                    drawArc(
                        color = Color.White.copy(alpha = 0.16f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx)
                    )
                    // Real progress arc
                    val sweep = (progress.coerceIn(0.06f, 1f) * 360f)
                    drawArc(
                        color = accentColor,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                    // Subtle orbiting shimmer segment
                    drawArc(
                        color = Color.White.copy(alpha = 0.65f),
                        startAngle = spinAngle,
                        sweepAngle = 34f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Downloading ${(progress * 100).toInt()}%",
                    tint = accentColor,
                    modifier = Modifier
                        .size(16.dp)
                        .offset { IntOffset(0, bobOffsetY.roundToInt()) }
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Downloads",
                    tint = if (completedCount > 0) Color(0xFF4ADE80) else Color.White.copy(alpha = 0.84f),
                    modifier = Modifier.size(22.dp)
                )
                if (completedCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 1.dp, y = (-1).dp)
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF4ADE80))
                    )
                }
            }
        }
    }
}

/**
 * Compact download progress card displaying active/recent tasks with progress bar,
 * percentage, speed (KB/s or MB/s), and ETA/time remaining.
 */
@Composable
fun ActiveShareDownloadsStrip(
    tasks: List<ShareDownloadTask>,
    accentColor: Color = Color(0xFFFFD21E),
    onDismissTask: (String) -> Unit,
    onRowClick: ((ShareDownloadTask) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (tasks.isEmpty()) return
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        tasks.take(3).forEach { task ->
            val pct = (task.progress * 100f).toInt().coerceIn(0, 100)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF171B22).copy(alpha = 0.96f),
                border = BorderStroke(
                    0.8.dp,
                    when (task.status) {
                        ShareTaskStatus.RUNNING -> accentColor.copy(alpha = 0.45f)
                        ShareTaskStatus.COMPLETED -> Color(0xFF4ADE80).copy(alpha = 0.42f)
                        ShareTaskStatus.FAILED -> Color(0xFFFF6B6B).copy(alpha = 0.45f)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (onRowClick != null) Modifier.clickable { onRowClick(task) } else Modifier)
                    .testTag("download_progress_card_${task.id}")
            ) {
                Column(
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when (task.status) {
                            ShareTaskStatus.RUNNING -> Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(16.dp)
                            )
                            ShareTaskStatus.COMPLETED -> Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF4ADE80),
                                modifier = Modifier.size(16.dp)
                            )
                            ShareTaskStatus.FAILED -> Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = Color(0xFFFF6B6B),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subLine = when (task.status) {
                                ShareTaskStatus.RUNNING -> buildString {
                                    append("$pct% · ${task.stageLabel}")
                                    val t = task.telemetryLine
                                    if (t.isNotBlank()) append(" · $t")
                                }
                                ShareTaskStatus.COMPLETED -> "Saved · ${task.displayPath}"
                                ShareTaskStatus.FAILED -> task.errorMessage.ifBlank { "Download failed" }
                            }
                            Text(
                                text = subLine,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = when (task.status) {
                                    ShareTaskStatus.RUNNING -> accentColor.copy(alpha = 0.92f)
                                    ShareTaskStatus.COMPLETED -> Color(0xFF4ADE80)
                                    ShareTaskStatus.FAILED -> Color(0xFFFF6B6B)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!task.isRunning) {
                            IconButton(
                                onClick = { onDismissTask(task.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss",
                                    tint = Color.White.copy(alpha = 0.65f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else {
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = accentColor,
                                modifier = Modifier.padding(end = 10.dp)
                            )
                        }
                    }
                    if (task.isRunning) {
                        LinearProgressIndicator(
                            progress = { task.progress.coerceIn(0.03f, 1f) },
                            color = accentColor,
                            trackColor = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 8.dp)
                                .height(3.5.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact 0..15 preload slider with small stops ("toppers") for every count:
 * Off, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15.
 * Each stop is also directly tappable.
 */
@Composable
fun PreloadStopSlider(
    preloadCount: Int,
    onSelectPreloadCount: (Int) -> Unit,
    accentColor: Color = Color(0xFFFFD21E),
    testTag: String = "preload_15_stop_slider",
    modifier: Modifier = Modifier
) {
    val activeStop = DownloadTelemetryPolicy.preloadStopIndex(preloadCount)
    val stops = DownloadTelemetryPolicy.PRELOAD_SLIDER_STOPS
    val maxStop = DownloadTelemetryPolicy.MAX_PRELOAD_COUNT.toFloat()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        Slider(
            value = activeStop.toFloat(),
            onValueChange = { raw ->
                onSelectPreloadCount(DownloadTelemetryPolicy.preloadCountForStop(raw))
            },
            valueRange = 0f..maxStop,
            steps = DownloadTelemetryPolicy.MAX_PRELOAD_COUNT - 1, // 16 exact stops: 0..15
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = Color.White.copy(alpha = 0.16f),
                activeTickColor = Color(0xFF04080C).copy(alpha = 0.72f),
                inactiveTickColor = Color.White.copy(alpha = 0.36f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .testTag(testTag)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            stops.forEach { stop ->
                val isSelected = stop == activeStop
                val isIncluded = activeStop > 0 && stop in 1..activeStop
                val label = if (stop == 0) "Off" else "$stop"
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { onSelectPreloadCount(stop) }
                        .padding(horizontal = 1.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = if (isSelected) 9.sp else 8.sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else if (isIncluded) FontWeight.SemiBold else FontWeight.Normal,
                            lineHeight = 10.sp
                        ),
                        color = when {
                            isSelected -> accentColor
                            isIncluded -> Color.White.copy(alpha = 0.85f)
                            else -> Color.White.copy(alpha = 0.40f)
                        },
                        maxLines = 1
                    )
                }
            }
        }
    }
}
